package collector;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import exceptions.ScrapingException;
import model.JobOffer;

/**
 * Scraper pour Indeed Maroc (ma.indeed.com).
 */
public class IndeedScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://ma.indeed.com/jobs?q=informatique&l=Maroc";
    private static final String FALLBACK_FILE = "Indeed.html";
    private static final int MAX_OFFERS = 45;

    @Override
    public List<JobOffer> collect(String urlOrKeyword) throws ScrapingException {
        List<JobOffer> allOffers = new ArrayList<>();
        String baseUrl;

        if (urlOrKeyword == null || urlOrKeyword.isBlank() || urlOrKeyword.contains("q=&")) {
            baseUrl = DEFAULT_URL;
        } else if (urlOrKeyword.startsWith("http")) {
            baseUrl = urlOrKeyword;
        } else {
            String encoded = URLEncoder.encode(urlOrKeyword, StandardCharsets.UTF_8);
            baseUrl = "https://ma.indeed.com/jobs?q=" + encoded + "&l=Maroc";
        }

        try {
            // Parcourt les 3 premières pages (start=0, 10, 20)
            for (int start = 0; start <= 20; start += 10) {
                if (allOffers.size() >= MAX_OFFERS) break;
                String pageUrl = baseUrl + "&start=" + start;

                String html = SeleniumFetcher.fetchRenderedHtml(pageUrl, 5000);
                // fetchDetails = false pour extraire rapidement le snippet complet sans blocage Cloudflare
                List<JobOffer> pageOffers = parseDocument(Jsoup.parse(html), false);
                if (pageOffers.isEmpty()) break;

                allOffers.addAll(pageOffers);
            }
            if (!allOffers.isEmpty()) {
                return allOffers;
            }
        } catch (Exception e) {
            System.err.println("Échec réseau/Selenium sur Indeed (" + e.getMessage() + ") -> Bascule sur le fallback.");
        }

        List<JobOffer> fallbackOffers = loadFallback(FALLBACK_FILE);
        if (!fallbackOffers.isEmpty()) {
            return fallbackOffers;
        }
        throw new ScrapingException("Aucune offre trouvée sur Indeed (en ligne et fallback/" + FALLBACK_FILE + ").");
    }

    @Override
    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html), false);
    }

    private List<JobOffer> parseDocument(Document doc, boolean fetchDetails) {
        List<JobOffer> offers = new ArrayList<>();
        Elements cards = doc.select("div.job_seen_beacon");
        if (cards.isEmpty()) {
            cards = doc.select("td.resultContent");
        }

        Set<String> seenKeys = new HashSet<>();

        for (Element card : cards) {
            if (offers.size() >= MAX_OFFERS) break;

            Element titleEl = card.selectFirst("a[data-jk] span[title], h2.jobTitle span, h2 a");
            if (titleEl == null || titleEl.text().isBlank()) continue;
            String title = cleanText(titleEl.text());

            Element compEl = card.selectFirst("[data-testid='company-name'], span.companyName");
            String company = (compEl != null && !compEl.text().isBlank()) ? cleanText(compEl.text()) : "Non précisé";

            String uniqueKey = (title + "|" + company).toLowerCase();
            if (!seenKeys.add(uniqueKey)) continue;

            Element cityEl = card.selectFirst("[data-testid='text-location'], div.companyLocation");
            String city = (cityEl != null && !cityEl.text().isBlank()) ? cleanText(cityEl.text()) : "Maroc";

            Element snippetEl = card.selectFirst("div.job-snippet, [data-testid='jobsnippet_footer'] ul, td.snip ul");
            String description = (snippetEl != null && !snippetEl.text().isBlank()) ? cleanText(snippetEl.text()) : title;

            if (fetchDetails) {
                Element linkEl = card.selectFirst("h2.jobTitle a");
                if (linkEl != null) {
                    String jk = linkEl.attr("data-jk");
                    String detailUrl = !jk.isBlank()
                            ? "https://ma.indeed.com/viewjob?jk=" + jk
                            : "https://ma.indeed.com" + linkEl.attr("href");

                    String fullDesc = fetchFullDescription(detailUrl);
                    if (!fullDesc.isBlank()) description = fullDesc;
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
            offer.setSourceSite("Indeed");

            offers.add(offer);
        }
        return offers;
    }

    private String fetchFullDescription(String detailUrl) {
        try {
            String detailHtml = SeleniumFetcher.fetchRenderedHtml(detailUrl, 3000);
            Document detailDoc = Jsoup.parse(detailHtml);
            Element descEl = detailDoc.selectFirst("#jobDescriptionText, div.jobsearch-JobComponent-description");
            if (descEl != null) return cleanText(descEl.text());
        } catch (Exception ignored) {
        }
        return "";
    }

    private String cleanText(String text) {
        if (text == null) return "";
        return text.replace("\u00A0", " ").replaceAll("\\s+", " ").trim();
    }
}