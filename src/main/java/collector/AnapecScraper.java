package collector;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import exceptions.ScrapingException;
import model.JobOffer;

/**
 * Scraper pour le portail national ANAPEC (anapec.org / sigec-app-rv).
 */
public class AnapecScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://www.anapec.org/sigec-app-rv/fr/chercheurs/resultat_recherche/tout:all";
    private static final String FALLBACK_FILE = "Anapec.html";
    private static final int MAX_OFFERS = 100;

    @Override
    public List<JobOffer> collect(String urlOrKeyword) throws ScrapingException {
        String targetUrl;
        if (urlOrKeyword == null || urlOrKeyword.isBlank() || urlOrKeyword.contains("anapec.ma")) {
            targetUrl = DEFAULT_URL;
        } else if (urlOrKeyword.startsWith("http")) {
            targetUrl = urlOrKeyword;
        } else {
            String encoded = URLEncoder.encode(urlOrKeyword, StandardCharsets.UTF_8);
            targetUrl = "https://www.anapec.org/sigec-app-rv/fr/chercheurs/resultat_recherche/motcle:" + encoded + "/tout:all";
        }

        // 1. Tentative de récupération en ligne via Selenium
        try {
            String html = SeleniumFetcher.fetchRenderedHtml(targetUrl, 6000);
            List<JobOffer> offers = parseDocument(Jsoup.parse(html), false);
            if (!offers.isEmpty()) {
                return offers;
            }
        } catch (Exception e) {
            System.err.println("Échec réseau/Selenium sur Anapec (" + e.getMessage() + ") -> Bascule sur le fallback local.");
        }

        // 2. Repli automatique vers le fichier local
        List<JobOffer> fallbackOffers = loadFallback(FALLBACK_FILE);
        if (!fallbackOffers.isEmpty()) {
            return fallbackOffers;
        }

        throw new ScrapingException("Aucune offre récupérée sur Anapec (ni en ligne, ni depuis fallback/" + FALLBACK_FILE + ").");
    }

    @Override
    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html), false);
    }

    private List<JobOffer> parseDocument(Document doc, boolean fetchDetails) {
        List<JobOffer> offers = new ArrayList<>();
        Elements rows = doc.select("table#myTable tbody tr, table.tablesorter tbody tr");

        for (Element row : rows) {
            if (offers.size() >= MAX_OFFERS) break;

            Elements cols = row.select("td");
            if (cols.size() < 7) {
                continue;
            }

            String ref = cleanText(cols.get(1).text());
            String date = cleanText(cols.get(2).text());
            String title = cleanText(cols.get(3).text());
            String nbPostes = cleanText(cols.get(4).text());
            String rawCompany = cleanText(cols.get(5).text());
            String city = cleanText(cols.get(6).text());

            if (title.isBlank() || title.length() < 3) {
                continue;
            }

            String company = (rawCompany.isBlank() || rawCompany.equals("-"))
                    ? "Entreprise partenaire ANAPEC"
                    : rawCompany;

            if (city.isBlank()) {
                city = "Maroc";
            }

            String description = title + " - Lieu : " + city
                    + " | Postes disponibles : " + nbPostes
                    + " | Réf : " + ref + " (" + date + ")";

            if (fetchDetails) {
                Element linkEl = cols.get(1).selectFirst("a");
                if (linkEl != null) {
                    String href = linkEl.attr("href");
                    if (!href.isBlank()) {
                        String detailUrl = href.startsWith("http") ? href : "https://www.anapec.org" + href;
                        String fullDesc = fetchFullDescription(detailUrl);
                        if (!fullDesc.isBlank()) {
                            description = fullDesc;
                        }
                    }
                }
            }

            JobOffer offer = new JobOffer();
            offer.setTitle(title);
            offer.setCompany(company);
            offer.setCity(city);
            offer.setDescription(description);
            offer.setPublicationDate(LocalDate.now());
            offer.setExperienceLevel("Non précisé");
            offer.setDegree("Non précisé");
            offer.setSourceSite("Anapec");

            if (!isDuplicate(offers, offer)) {
                offers.add(offer);
            }
        }
        return offers;
    }

    private String fetchFullDescription(String detailUrl) {
        try {
            String detailHtml = SeleniumFetcher.fetchRenderedHtml(detailUrl, 3000);
            Document detailDoc = Jsoup.parse(detailHtml);
            Element descEl = detailDoc.selectFirst("div.bloc-lot, div#content, table");
            if (descEl != null) {
                return cleanText(descEl.text());
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private boolean isDuplicate(List<JobOffer> offers, JobOffer candidate) {
        for (JobOffer existing : offers) {
            if (existing.getTitle().equalsIgnoreCase(candidate.getTitle())
                    && existing.getCity().equalsIgnoreCase(candidate.getCity())) {
                return true;
            }
        }
        return false;
    }

    private String cleanText(String text) {
        if (text == null) return "";
        return text.replace("\u00A0", " ").replaceAll("\\s+", " ").trim();
    }
}