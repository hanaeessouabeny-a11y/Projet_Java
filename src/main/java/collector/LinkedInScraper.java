package collector;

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

public class LinkedInScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=informatique&location=Maroc&start=0";
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final String FALLBACK_FILE = "LinkdIn.html";
    private static final int MAX_OFFERS =100;

    @Override
    public List<JobOffer> collect(String urlOrKeyword) throws ScrapingException {
        List<JobOffer> allOffers = new ArrayList<>();
        String kw = (urlOrKeyword == null || urlOrKeyword.isBlank() || urlOrKeyword.startsWith("http"))
                ? "informatique"
                : urlOrKeyword;
        String encodedKw = java.net.URLEncoder.encode(kw, java.nio.charset.StandardCharsets.UTF_8);

        try {
            for (int start = 0; start < 100; start += 25) {
                if (allOffers.size() >= MAX_OFFERS) break;
                String apiUrl = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords="
                        + encodedKw + "&location=Maroc&start=" + start;

                Document doc = Jsoup.connect(apiUrl)
                        .userAgent(USER_AGENT)
                        .header("Accept-Language", "fr-FR,fr;q=0.9")
                        .timeout(TIMEOUT)
                        .get();

                // fetchDetails = false pour récupérer 25 offres par appel en 1 seconde sans blocage 429
                List<JobOffer> pageOffers = parseDocument(doc, false);
                if (pageOffers.isEmpty()) break;

                allOffers.addAll(pageOffers);
                Thread.sleep(1000);
            }
            if (!allOffers.isEmpty()) {
                return allOffers;
            }
        } catch (Exception e) {
            System.err.println("Erreur scraping en ligne LinkedIn : " + e.getMessage());
        }

        List<JobOffer> fallbackOffers = loadFallback(FALLBACK_FILE);
        if (!fallbackOffers.isEmpty()) {
            return fallbackOffers;
        }
        throw new ScrapingException("Aucune offre trouvée sur LinkedIn.");
    }
    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html), false);
    }

    private List<JobOffer> parseDocument(Document doc, boolean fetchDetails) {
        List<JobOffer> offers = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        // Récupère aussi la description du volet de droite si c'est un fichier HTML sauvegardé
        Element activeDetailPane = doc.selectFirst("div#job-details, div.jobs-description__content");
        String activePaneDesc = (activeDetailPane != null) ? cleanText(activeDetailPane.text()) : "";

        // Sélecteurs compatibles API guest + HTML navigateur connecté
        Elements cards = doc.select("li:has(div.base-card), li.scaffold-layout__list-item, div.job-card-container");

        for (Element card : cards) {
            if (offers.size() >= MAX_OFFERS) break;

            String jobId = extractJobId(card);
            if (!jobId.isEmpty() && seenIds.contains(jobId)) {
                continue;
            }
            if (!jobId.isEmpty()) {
                seenIds.add(jobId);
            }

            // 1. Titre (évite la duplication du texte causée par span.visually-hidden)
            Element titleEl = card.selectFirst(
                "h3.base-search-card__title, " +
                "a.job-card-container__link span[aria-hidden=true], " +
                "a.job-card-container__link strong, " +
                "a.job-card-list__title--link"
            );
            if (titleEl == null || titleEl.text().isBlank()) continue;
            String title = cleanText(titleEl.text());

            // 2. Entreprise
            Element compEl = card.selectFirst(
                "h4.base-search-card__subtitle, " +
                "div.artdeco-entity-lockup__subtitle span, " +
                "div.artdeco-entity-lockup__subtitle, " +
                "a.hidden-nested-link"
            );
            String company = (compEl != null && !compEl.text().isBlank()) ? cleanText(compEl.text()) : "Non précisé";

            // 3. Ville / Lieu
            Element cityEl = card.selectFirst(
                "span.job-search-card__location, " +
                "ul.job-card-container__metadata-wrapper li, " +
                "span.job-card-container__metadata-item"
            );
            String city = (cityEl != null && !cityEl.text().isBlank()) ? cleanText(cityEl.text()) : "Maroc";

            // 4. Description pour le NLP
            String description = title;
            if (fetchDetails && !jobId.isEmpty()) {
                String fullDesc = fetchFullDescription(jobId);
                if (!fullDesc.isBlank()) {
                    description = fullDesc;
                }
            } else if (!fetchDetails && card.selectFirst("div.jobs-search-results-list__list-item--active, div.job-card-list--is-active") != null && !activePaneDesc.isBlank()) {
                description = activePaneDesc;
            }

            JobOffer offer = new JobOffer();
            offer.setTitle(title);
            offer.setCompany(company);
            offer.setCity(city);
            offer.setDescription(description);
            offer.setPublicationDate(LocalDate.now());
            offer.setExperienceLevel("Non précisé");
            offer.setDegree("Non précisé");
            offer.setSourceSite("LinkedIn");

            offers.add(offer);
        }

        return offers;
    }

    private String fetchFullDescription(String jobId) {
        try {
            String detailUrl = "https://www.linkedin.com/jobs-guest/jobs/api/jobPosting/" + jobId;
            Document detailDoc = Jsoup.connect(detailUrl)
                    .userAgent(USER_AGENT)
                    .timeout(10_000)
                    .get();

            Element descEl = detailDoc.selectFirst("div.show-more-less-html__markup, div.description__text");
            Thread.sleep(1500);
            if (descEl != null) {
                return cleanText(descEl.text());
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private String extractJobId(Element card) {
        String directId = card.attr("data-job-id");
        if (!directId.isEmpty()) return directId;

        Element jobContainer = card.selectFirst("[data-job-id]");
        if (jobContainer != null) {
            return jobContainer.attr("data-job-id");
        }

        String occludableId = card.attr("data-occludable-job-id");
        if (!occludableId.isEmpty()) return occludableId;

        Element baseCard = card.selectFirst("div.base-card");
        if (baseCard != null) {
            String urn = baseCard.attr("data-entity-urn");
            if (urn.contains(":")) {
                return urn.substring(urn.lastIndexOf(":") + 1);
            }
        }
        return "";
    }

    private String cleanText(String text) {
        if (text == null) return "";
        return text.replace("\u00A0", " ").replaceAll("\\s+", " ").trim();
    }
}