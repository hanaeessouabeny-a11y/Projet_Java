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
 * Collecteur d'offres d'emploi pour le portail officiel ANAPEC (https://anapec.org).
 * Prend en charge aussi bien la mise en page moderne en cartes que le tableau SIGEC classique.
 */
public class AnapecScraper implements DataCollector {

    public static final String SOURCE_NAME = "Anapec";
    public static final String DEFAULT_URL = "https://anapec.org/home-page-o1/chercheur-emploi/offres-demploi/";

    private final int maxOffers;
    private final boolean fetchDetailPages;

    public AnapecScraper() {
        this(DEFAULT_MAX_OFFERS, true);
    }

    public AnapecScraper(int maxOffers, boolean fetchDetailPages) {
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

        // Stratégie 1 : Mise en page par cartes (portail anapec.org)
        Elements cards = doc.select(
                "div.offre, article.offre, div.offre-item, div.card-offre, article.job-item, div.offer-card"
        );
        if (!cards.isEmpty()) {
            for (Element card : cards) {
                if (offers.size() >= maxOffers) {
                    break;
                }
                try {
                    JobOffer offer = parseCardOffer(card, enrichFromDetailPage);
                    if (offer != null && !DataCollector.isDuplicateInBatch(offers, offer)) {
                        offers.add(offer);
                    }
                } catch (Exception e) {
                    System.err.println("[" + SOURCE_NAME + "] Carte ignorée : " + e.getMessage());
                }
            }
            return offers;
        }

        // Stratégie 2 : Mise en page en tableau HTML (SIGEC resultat_recherche)
        Elements rows = doc.select(
                "table#myTable tbody tr, table#resultat_recherche tbody tr, table.table tbody tr, table tr"
        );
        for (Element row : rows) {
            if (offers.size() >= maxOffers) {
                break;
            }
            try {
                JobOffer offer = parseTableRowOffer(row, enrichFromDetailPage);
                if (offer != null && !DataCollector.isDuplicateInBatch(offers, offer)) {
                    offers.add(offer);
                }
            } catch (Exception e) {
                System.err.println("[" + SOURCE_NAME + "] Ligne tableau ignorée : " + e.getMessage());
            }
        }
        return offers;
    }

    private JobOffer parseCardOffer(Element card, boolean enrichFromDetailPage) {
        Element titleLink = card.selectFirst("h2 a, h3 a, a.offre-title, a[href*='offre']");
        String title = titleLink != null
                ? DataCollector.cleanText(titleLink.text())
                : DataCollector.firstNonEmptyText(card, ".offre-title", "h2", "h3", ".title");

        if (title.isEmpty()) {
            return null;
        }

        String company = DataCollector.firstNonEmptyText(
                card, ".entreprise", ".company", ".secteur", ".organisme"
        );
        if (company.isEmpty()) {
            company = "ANAPEC / Entreprise partenaire";
        }

        String rawCity = DataCollector.firstNonEmptyText(
                card, ".ville", ".lieu", ".location", ".region"
        );
        String city = DataCollector.normalizeCity(rawCity);

        String dateText = DataCollector.firstNonEmptyText(card, "time", ".date", ".publication-date");
        LocalDate pubDate = DataCollector.parseFlexibleDate(dateText);

        String experienceLevel = "Non précisé";
        String degree = "Non précisé";

        for (Element li : card.select("li, .meta span, p")) {
            String text = DataCollector.cleanText(li.text());
            String lower = text.toLowerCase(Locale.ROOT);
            if (lower.contains("expérience") || lower.contains("experience")) {
                String val = extractValueAfterColon(text);
                if (!val.isEmpty()) {
                    experienceLevel = val;
                }
            } else if (lower.contains("diplôme") || lower.contains("diplome") || lower.contains("formation")) {
                String val = extractValueAfterColon(text);
                if (!val.isEmpty()) {
                    degree = val;
                }
            } else if ("Non précisé".equals(city) && (lower.contains("lieu") || lower.contains("ville"))) {
                String val = extractValueAfterColon(text);
                if (!val.isEmpty()) {
                    city = DataCollector.normalizeCity(val);
                }
            }
        }

        String description = DataCollector.firstNonEmptyText(
                card, ".description", ".offre-description", ".excerpt", "p"
        );

        if (enrichFromDetailPage && titleLink != null) {
            String detailUrl = titleLink.absUrl("href");
            if (!detailUrl.isEmpty()) {
                DataCollector.politeDelay(DETAIL_REQUEST_DELAY_MS);
                String fullDesc = fetchFullDescription(detailUrl);
                if (!fullDesc.isEmpty() && fullDesc.length() > description.length()) {
                    description = fullDesc;
                }
            }
        }

        if (description.isEmpty()) {
            description = title + " - " + company + " (" + city + ")";
        }

        JobOffer offer = new JobOffer(title, company, city, description, pubDate, SOURCE_NAME);
        offer.setExperienceLevel(experienceLevel);
        offer.setDegree(degree);
        return offer;
    }

    /**
     * Parse une ligne du tableau SIGEC ANAPEC.
     * Format habituel : [0] Réf | [1] Date | [2] Intitulé | [3] Postes | [4] Entreprise/Secteur | [5] Lieu
     * (ou variantes à 4-5 colonnes).
     */
    private JobOffer parseTableRowOffer(Element row, boolean enrichFromDetailPage) {
        if (!row.select("th").isEmpty()) {
            return null;
        }
        Elements cols = row.select("td");
        if (cols.size() < 3) {
            return null;
        }

        String title = "";
        String company = "ANAPEC / Entreprise partenaire";
        String city = "Non précisé";
        LocalDate pubDate = LocalDate.now();
        String detailUrl = "";

        Element link = row.selectFirst("a[href]");
        if (link != null) {
            detailUrl = link.absUrl("href");
        }

        if (cols.size() >= 6) {
            // Format SIGEC complet : Réf | Date | Intitulé | Nb postes | Secteur/Entreprise | Lieu
            pubDate = DataCollector.parseFlexibleDate(cols.get(1).text());
            title = DataCollector.cleanText(cols.get(2).text());
            String colCompany = DataCollector.cleanText(cols.get(4).text());
            if (!colCompany.isEmpty()) {
                company = colCompany;
            }
            city = DataCollector.normalizeCity(cols.get(5).text());
        } else if (cols.size() == 5) {
            // Variante : Date | Intitulé | Nb postes | Secteur/Entreprise | Lieu
            pubDate = DataCollector.parseFlexibleDate(cols.get(0).text());
            title = DataCollector.cleanText(cols.get(1).text());
            String colCompany = DataCollector.cleanText(cols.get(3).text());
            if (!colCompany.isEmpty()) {
                company = colCompany;
            }
            city = DataCollector.normalizeCity(cols.get(4).text());
        } else if (cols.size() == 4) {
            // Variante : Intitulé | Entreprise/Secteur | Lieu | Date
            title = DataCollector.cleanText(cols.get(0).text());
            String colCompany = DataCollector.cleanText(cols.get(1).text());
            if (!colCompany.isEmpty()) {
                company = colCompany;
            }
            city = DataCollector.normalizeCity(cols.get(2).text());
            pubDate = DataCollector.parseFlexibleDate(cols.get(3).text());
        } else {
            // 3 colonnes : Intitulé | Entreprise | Lieu
            title = DataCollector.cleanText(cols.get(0).text());
            String colCompany = DataCollector.cleanText(cols.get(1).text());
            if (!colCompany.isEmpty()) {
                company = colCompany;
            }
            city = DataCollector.normalizeCity(cols.get(2).text());
        }

        if (title.isEmpty() || title.matches("^\\d+$")) {
            return null;
        }

        String description = "Offre ANAPEC : " + title + " | Secteur/Entreprise : " + company + " | Lieu : " + city;
        if (enrichFromDetailPage && !detailUrl.isEmpty()) {
            DataCollector.politeDelay(DETAIL_REQUEST_DELAY_MS);
            String fullDesc = fetchFullDescription(detailUrl);
            if (!fullDesc.isEmpty()) {
                description = fullDesc;
            }
        }

        return new JobOffer(title, company, city, description, pubDate, SOURCE_NAME);
    }

    private String fetchFullDescription(String detailUrl) {
        Document detailDoc = DataCollector.fetchDetailDocumentSafely(detailUrl);
        if (detailDoc == null) {
            return "";
        }
        Elements sections = detailDoc.select(
                ".offre-detail, #detail_offre, .entry-content, .job-details, main article, .content"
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
