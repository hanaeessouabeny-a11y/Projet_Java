package collector;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import exceptions.ScrapingException;
import model.JobOffer;

public class EmploiMaScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://www.emploi.ma/recherche-jobs-maroc";
    private static final String FALLBACK_FILE = "Emploi.ma.html";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final int MAX_PAGES = 5;
    private static final int MAX_OFFERS = 100;

    @Override
    public List<JobOffer> collect(String urlOrKeyword) throws ScrapingException {
        List<JobOffer> allOffers = new ArrayList<>();
        String baseUrl;

        if (urlOrKeyword == null || urlOrKeyword.isBlank()) {
            baseUrl = DEFAULT_URL + "?";
        } else if (urlOrKeyword.startsWith("http")) {
            baseUrl = urlOrKeyword + (urlOrKeyword.contains("?") ? "&" : "?");
        } else {
            String encoded = java.net.URLEncoder.encode(urlOrKeyword, java.nio.charset.StandardCharsets.UTF_8);
            baseUrl = DEFAULT_URL + "?search_api_views_fulltext=" + encoded + "&";
        }

        try {
            for (int page = 0; page < MAX_PAGES; page++) {
                if (allOffers.size() >= MAX_OFFERS) break;
                String pageUrl = baseUrl + "page=" + page;
                String html = SeleniumFetcher.fetchRenderedHtml(pageUrl, 4000);
                // fetchDetails = false pour aller 10x plus vite tout en gardant le résumé complet
                List<JobOffer> pageOffers = parseDocument(Jsoup.parse(html), false);
                if (pageOffers.isEmpty()) break;

                for (JobOffer offer : pageOffers) {
                    if (!isDuplicate(allOffers, offer)) {
                        allOffers.add(offer);
                    }
                }
            }
            if (!allOffers.isEmpty()) {
                return allOffers;
            }
        } catch (Exception e) {
            System.err.println("Échec réseau/Selenium sur Emploi.ma (" + e.getMessage() + ") -> Bascule sur le fallback.");
        }

        List<JobOffer> fallbackOffers = loadFallback(FALLBACK_FILE);
        if (!fallbackOffers.isEmpty()) {
            return fallbackOffers;
        }
        throw new ScrapingException("Aucune offre trouvée sur Emploi.ma (ni en ligne, ni depuis fallback/" + FALLBACK_FILE + ").");
    }
    @Override
    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html), false);
    }

    private List<JobOffer> parseDocument(Document doc, boolean fetchDetails) {
        List<JobOffer> offers = new ArrayList<>();
        Elements cards = doc.select("div.card-job");

        if (cards.isEmpty()) {
            cards = doc.select("div[data-href*='offre-emploi-maroc']");
        }

        for (Element card : cards) {
            if (offers.size() >= MAX_OFFERS) break;

            Element titleEl = card.selectFirst("h3 a, div.card-job-detail h3 a");
            if (titleEl == null) continue;

            String title = cleanText(titleEl.text());
            if (title.isBlank() || title.length() < 3) continue;

            String company = "Non précisé";
            Element compEl = card.selectFirst("a.card-job-company, div.card-job-company, a[href*='recruteur']");
            if (compEl != null && !compEl.text().isBlank()) {
                company = cleanText(compEl.text());
            }

            String description = "";
            Element descSummaryEl = card.selectFirst("div.card-job-description p, div.card-job-description");
            if (descSummaryEl != null) {
                description = cleanText(descSummaryEl.text());
            }

            String city = "Maroc";
            String degree = "Non précisé";
            String experienceLevel = "Non précisé";

            for (Element li : card.select("ul li")) {
                String text = cleanText(li.text());
                if (text.contains("Région de") || text.contains("Ville")) {
                    city = text.replace("Région de :", "")
                               .replace("Région de", "")
                               .replace("Ville :", "")
                               .split("-")[0].trim();
                } else if (text.contains("Niveau d'étude")) {
                    degree = text.replace("Niveau d'étude :", "")
                                 .replace("Niveau d'étude", "").trim();
                } else if (text.contains("Niveau d'expérience")) {
                    experienceLevel = text.replace("Niveau d'expérience :", "")
                                          .replace("Niveau d'expérience", "").trim();
                }
            }

            LocalDate pubDate = LocalDate.now();
            Element timeEl = card.selectFirst("time");
            if (timeEl != null && !timeEl.text().isBlank()) {
                try {
                    pubDate = LocalDate.parse(cleanText(timeEl.text()), DATE_FORMATTER);
                } catch (Exception ignored) {
                }
            }

            if (fetchDetails) {
                String href = card.hasAttr("data-href") ? card.attr("data-href") : titleEl.attr("href");
                if (!href.isBlank()) {
                    String detailUrl = href.startsWith("http") ? href : "https://www.emploi.ma" + href;
                    String fullDesc = fetchFullDescription(detailUrl);
                    if (!fullDesc.isBlank()) {
                        description = fullDesc;
                    }
                }
            }

            JobOffer offer = new JobOffer();
            offer.setTitle(title);
            offer.setCompany(company);
            offer.setCity(city.isBlank() ? "Maroc" : city);
            offer.setDescription(description.isBlank() ? cleanText(card.text()) : description);
            offer.setPublicationDate(pubDate);
            offer.setExperienceLevel(experienceLevel.isBlank() ? "Non précisé" : experienceLevel);
            offer.setDegree(degree.isBlank() ? "Non précisé" : degree);
            offer.setSourceSite("EmploiMa");

            if (!isDuplicate(offers, offer)) {
                offers.add(offer);
            }
        }
        return offers;
    }

    private String fetchFullDescription(String detailUrl) {
        try {
            Document detailDoc = Jsoup.connect(detailUrl)
                    .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                    .timeout(5000)
                    .get();
            Element descEl = detailDoc.selectFirst("div.job-description, div.jobs-ad-details, div.field-name-body, div.content-description");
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
                    && existing.getCompany().equalsIgnoreCase(candidate.getCompany())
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