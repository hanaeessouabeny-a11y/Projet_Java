package collector;

import exceptions.ScrapingException;
import model.JobOffer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Scraper pour le site Emploi.ma (https://www.emploi.ma/recherche-jobs-maroc).
 */
public class EmploiMaScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://www.emploi.ma/recherche-jobs-maroc";

    @Override
    public List<JobOffer> collect(String url) throws ScrapingException {
        if (url == null || url.isBlank()) {
            url = DEFAULT_URL;
        }
        try {
            Document doc = Jsoup.connect(url)
                    .userAgent(USER_AGENT)
                    .timeout(TIMEOUT)
                    .get();
            return parseDocument(doc);
        } catch (IOException | IllegalArgumentException e) {
            throw new ScrapingException("Erreur lors du scraping de Emploi.ma : " + e.getMessage(), e);
        }
    }

    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html));
    }

    private List<JobOffer> parseDocument(Document doc) {
        List<JobOffer> offers = new ArrayList<>();
        Elements cards = doc.select("div.card-job, article.job-item-card");

        for (Element card : cards) {
            Element titleEl = card.selectFirst("h3 a, h2 a");
            if (titleEl == null || titleEl.text().isBlank()) {
                continue;
            }
            String title = titleEl.text().trim();

            Element compEl = card.selectFirst("a.card-job-company, .company-name");
            String company = (compEl != null && !compEl.text().isBlank())
                    ? compEl.text().trim()
                    : "Entreprise confidentielle";

            Element descEl = card.selectFirst("div.card-job-description, .job-snippet");
            String description = (descEl != null && !descEl.text().isBlank())
                    ? descEl.text().trim()
                    : title + " - " + company;

            String city = "Non précisé";
            String experience = "Non précisé";
            String degree = "Non précisé";

            for (Element li : card.select("ul li")) {
                String text = li.text().trim();
                String lower = text.toLowerCase();
                if ((lower.contains("région") || lower.contains("ville")) && text.contains(":")) {
                    city = text.split(":", 2)[1].trim();
                } else if (lower.contains("expérience") && text.contains(":")) {
                    experience = text.split(":", 2)[1].trim();
                } else if (lower.contains("niveau d'étude") && text.contains(":")) {
                    degree = text.split(":", 2)[1].trim();
                }
            }

            LocalDate pubDate = LocalDate.now();
            Element timeEl = card.selectFirst("time[datetime]");
            if (timeEl != null) {
                try {
                    pubDate = LocalDate.parse(timeEl.attr("datetime").trim());
                } catch (Exception ignored) {
                }
            }

            JobOffer offer = new JobOffer(title, company, city, description, pubDate, "EmploiMa");
            offer.setExperienceLevel(experience);
            offer.setDegree(degree);
            offers.add(offer);
        }
        return offers;
    }
}
