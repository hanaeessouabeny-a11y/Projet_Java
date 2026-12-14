package collector;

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
 * Scraper chargé de récupérer les offres d'emploi depuis ReKrute.com.
 */
public class RekruteScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://www.rekrute.com/fr/offres.html?clear=1";
    private static final String FALLBACK_FILE = "Rekrute.html";
    private static final int MAX_PAGES = 5;
    private static final int MAX_OFFERS = 100;

    @Override
    public List<JobOffer> collect(String urlOrKeyword) throws ScrapingException {
        List<JobOffer> allOffers = new ArrayList<>();
        String baseUrl;

        if (urlOrKeyword == null || urlOrKeyword.isBlank()) {
            baseUrl = "https://www.rekrute.com/fr/offres.html?s=1&o=1";
        } else if (urlOrKeyword.startsWith("http")) {
            baseUrl = urlOrKeyword;
        } else {
            String encoded = java.net.URLEncoder.encode(urlOrKeyword, java.nio.charset.StandardCharsets.UTF_8);
            baseUrl = "https://www.rekrute.com/fr/offres.html?s=1&o=1&keyword=" + encoded;
        }

        try {
            for (int page = 1; page <= MAX_PAGES; page++) {
                if (allOffers.size() >= MAX_OFFERS) break;
                String pageUrl = baseUrl + "&p=" + page;
                Document doc = Jsoup.connect(pageUrl)
                        .userAgent(USER_AGENT)
                        .header("Accept-Language", "fr-FR,fr;q=0.9")
                        .timeout(TIMEOUT)
                        .get();
                List<JobOffer> pageOffers = parseDocument(doc);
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
            System.err.println("Échec Jsoup sur ReKrute (" + e.getMessage() + ") -> Bascule sur le fallback local.");
        }

        List<JobOffer> fallbackOffers = loadFallback(FALLBACK_FILE);
        if (!fallbackOffers.isEmpty()) {
            return fallbackOffers;
        }
        throw new ScrapingException("Aucune offre récupérée sur ReKrute.");
    }
    @Override
    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html));
    }

    private List<JobOffer> parseDocument(Document doc) {
        List<JobOffer> offers = new ArrayList<>();
        Elements cards = doc.select("ul#post-data li.post-id, li.post-id");

        for (Element card : cards) {
            if (offers.size() >= MAX_OFFERS) break;

            // 1. Titre brut et extraction de la ville après le dernier "|"
            // Ex: "Category Manager | Casablanca (Maroc)"
            Element titleEl = card.selectFirst("h2 a.titreJob, a.titreJob");
            if (titleEl == null || titleEl.text().isBlank()) {
                continue;
            }
            String rawTitle = cleanText(titleEl.text());
            String title = rawTitle;
            String city = "Maroc";

            int lastPipe = rawTitle.lastIndexOf("|");
            if (lastPipe != -1) {
                title = rawTitle.substring(0, lastPipe).trim();
                String rawLocation = rawTitle.substring(lastPipe + 1)
                        .replaceAll("(?i)\\(Maroc\\)", "")
                        .trim();
                if (!rawLocation.isBlank()) {
                    city = rawLocation;
                }
            }

            if (title.length() < 3) {
                continue;
            }

            // 2. Entreprise (attribut alt du logo ou "Confidentiel" si logo-confidentiel)
            Element logoEl = card.selectFirst("img.photo");
            String company = "Entreprise partenaire ReKrute";
            if (logoEl != null) {
                String alt = cleanText(logoEl.attr("alt"));
                String src = logoEl.attr("src");
                if (!alt.isBlank()) {
                    company = alt;
                } else if (src.contains("confidentiel")) {
                    company = "Confidentiel";
                }
            }

            // 3. Extraction de l'expérience et du niveau d'étude depuis div.info ul li
            String experienceLevel = "Non précisé";
            String degree = "Non précisé";

            for (Element li : card.select("div.info ul li")) {
                String txt = cleanText(li.text());
                if (txt.startsWith("Expérience requise")) {
                    String val = txt.replaceFirst("(?i)^Expérience requise\\s*:\\s*", "").trim();
                    if (!val.isBlank()) experienceLevel = val;
                } else if (txt.startsWith("Niveau d'étude demandé")) {
                    String val = txt.replaceFirst("(?i)^Niveau d'étude demandé\\s*:\\s*", "").trim();
                    if (!val.isBlank()) degree = val;
                }
            }

            // 4. Description complète (résumé IA + liste des critères)
            Elements infoBlocks = card.select("div.info");
            String description = !infoBlocks.isEmpty()
                    ? cleanText(infoBlocks.text())
                    : title + " - " + company + " (" + city + ")";

            // 5. Construction de JobOffer
            JobOffer offer = new JobOffer();
            offer.setTitle(title);
            offer.setCompany(company);
            offer.setCity(city);
            offer.setDescription(description);
            offer.setPublicationDate(LocalDate.now());
            offer.setExperienceLevel(experienceLevel);
            offer.setDegree(degree);
            offer.setSourceSite("Rekrute");

            if (!isDuplicate(offers, offer)) {
                offers.add(offer);
            }
        }
        return offers;
    }

    private boolean isDuplicate(List<JobOffer> offers, JobOffer candidate) {
        for (JobOffer existing : offers) {
            if (existing.getTitle().equalsIgnoreCase(candidate.getTitle())
                    && existing.getCompany().equalsIgnoreCase(candidate.getCompany())) {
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