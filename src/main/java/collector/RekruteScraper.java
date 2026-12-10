package collector;

import exceptions.ScrapingException;
import model.JobOffer;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Collecteur d'offres d'emploi pour le portail marocain ReKrute (https://www.rekrute.com).
 */
public class RekruteScraper implements DataCollector {

    public static final String SOURCE_NAME = "Rekrute";
    public static final String DEFAULT_URL = "https://www.rekrute.com/offres.html";

    private final int maxOffers;
    private final boolean fetchDetailPages;

    public RekruteScraper() {
        this(DEFAULT_MAX_OFFERS, true);
    }

    public RekruteScraper(int maxOffers, boolean fetchDetailPages) {
        this.maxOffers = maxOffers > 0 ? maxOffers : DEFAULT_MAX_OFFERS;
        this.fetchDetailPages = fetchDetailPages;
    }

    @Override
    public String getSourceName() {
        return SOURCE_NAME;
    }

    @Override
    public String getDefaultUrl() {
        return DEFAULT_URL;
    }

    @Override
    public List<JobOffer> collect(String url) throws ScrapingException {
        String targetUrl = (url == null || url.isBlank()) ? DEFAULT_URL : url;
        Document doc = DataCollector.fetchDocument(targetUrl, SOURCE_NAME);
        return parseDocument(doc, fetchDetailPages);
    }

    @Override
    public List<JobOffer> parseDocument(Document doc) {
        return parseDocument(doc, false);
    }

    private List<JobOffer> parseDocument(Document doc, boolean enrichFromDetailPage) {
        List<JobOffer> offers = new ArrayList<>();
        if (doc == null) {
            return offers;
        }

        Elements cards = doc.select(
                "li.post-id, div.section-jobs > ul > li, div.content-rekrute, article.job-item, div.job-item"
        );

        for (Element card : cards) {
            if (offers.size() >= maxOffers) {
                break;
            }
            try {
                JobOffer offer = parseOfferCard(card, enrichFromDetailPage);
                if (offer != null && !DataCollector.isDuplicateInBatch(offers, offer)) {
                    offers.add(offer);
                }
            } catch (Exception e) {
                // BNF04 : ignorer une carte malformée sans interrompre le reste de la collecte
                System.err.println("[" + SOURCE_NAME + "] Carte ignorée : " + e.getMessage());
            }
        }
        return offers;
    }

    private JobOffer parseOfferCard(Element card, boolean enrichFromDetailPage) {
        Element titleLink = card.selectFirst(
                "a.titreJob, h2 a, h3 a, a[href*='/offre-emploi'], a[href*='/details/']"
        );
        String rawTitle = titleLink != null
                ? DataCollector.cleanText(titleLink.text())
                : DataCollector.firstNonEmptyText(card, ".titreJob", "h2", "h3");

        if (rawTitle.isEmpty()) {
            return null;
        }

        // Sur ReKrute, le titre suit souvent le format : "Intitulé du poste | Casablanca (Maroc)"
        String title = rawTitle;
        String cityFromTitle = "";
        int pipeIndex = rawTitle.indexOf('|');
        if (pipeIndex > 0) {
            title = DataCollector.cleanText(rawTitle.substring(0, pipeIndex));
            cityFromTitle = DataCollector.cleanText(rawTitle.substring(pipeIndex + 1));
        }

        if (title.isEmpty()) {
            return null;
        }

        String company = extractCompany(card);
        String city = !cityFromTitle.isEmpty()
                ? DataCollector.normalizeCity(cityFromTitle)
                : extractCity(card);

        LocalDate publicationDate = extractPublicationDate(card);
        String experienceLevel = "Non précisé";
        String degree = "Non précisé";

        // Extraction des métadonnées présentes dans la liste d'informations de la carte
        Elements metaItems = card.select("div.info ul li, ul.info li, .holder li");
        for (Element li : metaItems) {
            String itemText = DataCollector.cleanText(li.text());
            String lower = itemText.toLowerCase(Locale.ROOT);
            if (lower.contains("expérience") || lower.contains("experience")) {
                String value = extractValueAfterColon(itemText);
                if (!value.isEmpty()) {
                    experienceLevel = value;
                }
            } else if (lower.contains("niveau d'étude") || lower.contains("niveau d’étude")
                    || lower.contains("formation") || lower.contains("diplôme")) {
                String value = extractValueAfterColon(itemText);
                if (!value.isEmpty()) {
                    degree = value;
                }
            } else if ("Non précisé".equals(city)
                    && (lower.contains("région") || lower.contains("region") || lower.contains("ville"))) {
                String value = extractValueAfterColon(itemText);
                if (!value.isEmpty()) {
                    city = DataCollector.normalizeCity(value);
                }
            }
        }

        String description = extractCardDescription(card);

        // Enrichissement optionnel via la page de détail de l'offre
        if (enrichFromDetailPage && titleLink != null) {
            String detailUrl = titleLink.absUrl("href");
            if (!detailUrl.isEmpty()) {
                DataCollector.politeDelay(DETAIL_REQUEST_DELAY_MS);
                String fullDescription = fetchFullDescription(detailUrl);
                if (!fullDescription.isEmpty() && fullDescription.length() > description.length()) {
                    description = fullDescription;
                }
            }
        }

        if (description.isEmpty()) {
            description = title + " - " + company + " (" + city + ")";
        }

        JobOffer offer = new JobOffer(title, company, city, description, publicationDate, SOURCE_NAME);
        offer.setExperienceLevel(experienceLevel);
        offer.setDegree(degree);
        return offer;
    }

    private String extractCompany(Element card) {
        Element logo = card.selectFirst("img.photo[alt], img.photo[title], .col-sm-2 img[alt], .company-logo img[alt]");
        if (logo != null) {
            String alt = DataCollector.cleanText(logo.attr("alt"));
            if (alt.isEmpty()) {
                alt = DataCollector.cleanText(logo.attr("title"));
            }
            if (!alt.isEmpty() && !alt.equalsIgnoreCase("logo")) {
                return alt;
            }
        }
        String company = DataCollector.firstNonEmptyText(
                card, ".companyName", ".emp-name", ".company", "a[href*='/emploi-']"
        );
        return company.isEmpty() ? "Entreprise confidentielle" : company;
    }

    private String extractCity(Element card) {
        String raw = DataCollector.firstNonEmptyText(
                card, ".location", "span.ville", ".ville", ".region"
        );
        return DataCollector.normalizeCity(raw);
    }

    private LocalDate extractPublicationDate(Element card) {
        Element dateSpan = card.selectFirst("em.date span, .date span, em.date, time, .date");
        if (dateSpan != null) {
            return DataCollector.parseFlexibleDate(dateSpan.text());
        }
        return LocalDate.now();
    }

    private String extractCardDescription(Element card) {
        StringBuilder sb = new StringBuilder();
        Elements infoSpans = card.select("div.info > span, .holder .info span, .description, .job-description");
        for (Element span : infoSpans) {
            String txt = DataCollector.cleanText(span.text());
            if (!txt.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(" ");
                }
                sb.append(txt);
            }
        }
        return sb.toString().trim();
    }

    private String fetchFullDescription(String detailUrl) {
        Document detailDoc = DataCollector.fetchDetailDocumentSafely(detailUrl);
        if (detailDoc == null) {
            return "";
        }
        Elements sections = detailDoc.select(
                "div.contentbloc, div.col-md-12.blc, #poste, #profil, .abustext, .content-details"
        );
        StringBuilder sb = new StringBuilder();
        for (Element section : sections) {
            String text = DataCollector.cleanText(section.text());
            if (!text.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append(text);
            }
        }
        return sb.toString().trim();
    }

    private String extractValueAfterColon(String text) {
        int idx = text.indexOf(':');
        if (idx >= 0 && idx + 1 < text.length()) {
            return DataCollector.cleanText(text.substring(idx + 1));
        }
        return "";
    }
}
