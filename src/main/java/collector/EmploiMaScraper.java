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
 * Collecteur d'offres d'emploi pour le portail marocain Emploi.ma (https://www.emploi.ma).
 */
public class EmploiMaScraper implements DataCollector {

    public static final String SOURCE_NAME = "EmploiMa";
    public static final String DEFAULT_URL = "https://www.emploi.ma/recherche-jobs-maroc";

    private final int maxOffers;
    private final boolean fetchDetailPages;

    public EmploiMaScraper() {
        this(DEFAULT_MAX_OFFERS, true);
    }

    public EmploiMaScraper(int maxOffers, boolean fetchDetailPages) {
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
                "div.card-job, div.job-description-wrapper, article.job-item-card, div.job-item, .search-results article"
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
                ".card-job-detail h3 a, h3 a, h2 a, a[href*='/offre-emploi-maroc/']"
        );
        String title = titleLink != null
                ? DataCollector.cleanText(titleLink.text())
                : DataCollector.firstNonEmptyText(card, ".card-job-detail h3", "h2.job-title", "h3", "h2");

        if (title.isEmpty()) {
            return null;
        }

        String detailUrl = "";
        if (titleLink != null) {
            detailUrl = titleLink.absUrl("href");
        }
        if (detailUrl.isEmpty() && card.hasAttr("data-href")) {
            detailUrl = card.absUrl("data-href");
        }

        String company = DataCollector.firstNonEmptyText(
                card,
                "a.card-job-company",
                ".card-job-company",
                ".company-name",
                ".job-recruiter a",
                ".company"
        );
        if (company.isEmpty()) {
            company = "Entreprise confidentielle";
        }

        String city = "Non précisé";
        String experienceLevel = "Non précisé";
        String degree = "Non précisé";

        // Parcours des puces de métadonnées de la carte Emploi.ma
        Elements metaItems = card.select(".card-job-detail ul li, ul li, .job-details span");
        for (Element item : metaItems) {
            String text = DataCollector.cleanText(item.text());
            String lower = text.toLowerCase(Locale.ROOT);

            if (lower.contains("région") || lower.contains("region") || lower.contains("ville")) {
                String value = extractValueAfterColon(text);
                city = DataCollector.normalizeCity(value.isEmpty() ? text : value);
            } else if (lower.contains("expérience") || lower.contains("experience")) {
                String value = extractValueAfterColon(text);
                if (!value.isEmpty()) {
                    experienceLevel = value;
                }
            } else if (lower.contains("niveau d'études") || lower.contains("niveau d’études")
                    || lower.contains("niveau d'étude") || lower.contains("formation")
                    || lower.contains("diplôme")) {
                String value = extractValueAfterColon(text);
                if (!value.isEmpty()) {
                    degree = value;
                }
            }
        }

        if ("Non précisé".equals(city)) {
            String fallbackCity = DataCollector.firstNonEmptyText(card, ".location", ".job-location", ".region");
            if (!fallbackCity.isEmpty()) {
                city = DataCollector.normalizeCity(fallbackCity);
            }
        }

        LocalDate publicationDate = extractPublicationDate(card);
        String description = DataCollector.firstNonEmptyText(
                card,
                "div.card-job-description p",
                "div.card-job-description",
                ".search-description",
                ".job-snippet"
        );

        // Enrichissement optionnel via la page de détail de l'offre
        if (enrichFromDetailPage && !detailUrl.isEmpty()) {
            DataCollector.politeDelay(DETAIL_REQUEST_DELAY_MS);
            String fullDescription = fetchFullDescription(detailUrl);
            if (!fullDescription.isEmpty() && fullDescription.length() > description.length()) {
                description = fullDescription;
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

    private LocalDate extractPublicationDate(Element card) {
        Element timeEl = card.selectFirst("time[datetime]");
        if (timeEl != null) {
            String dt = DataCollector.cleanText(timeEl.attr("datetime"));
            if (!dt.isEmpty()) {
                return DataCollector.parseFlexibleDate(dt);
            }
        }
        String dateText = DataCollector.firstNonEmptyText(
                card, "time", ".job-date", ".publication-date", "span.date"
        );
        return DataCollector.parseFlexibleDate(dateText);
    }

    private String fetchFullDescription(String detailUrl) {
        Document detailDoc = DataCollector.fetchDetailDocumentSafely(detailUrl);
        if (detailDoc == null) {
            return "";
        }
        Elements sections = detailDoc.select(
                ".job-description, .job-qualifications, div.card-block-content, .field-name-body, .job-ad-details"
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
