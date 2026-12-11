package collector;

import exceptions.ScrapingException;
import model.JobOffer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Scraper pour le site ReKrute (https://www.rekrute.com/offres.html).
 */
public class RekruteScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://www.rekrute.com/offres.html";
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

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
            throw new ScrapingException("Erreur lors du scraping de ReKrute : " + e.getMessage(), e);
        }
    }

    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html));
    }

    private List<JobOffer> parseDocument(Document doc) {
        List<JobOffer> offers = new ArrayList<>();
        Elements cards = doc.select("li.post-id, div.job-item");

        for (Element card : cards) {
            Element titleEl = card.selectFirst("a.titreJob, h2 a");
            if (titleEl == null) {
                continue;
            }

            String rawTitle = titleEl.text().trim();
            if (rawTitle.isEmpty()) {
                continue;
            }

            // Sur ReKrute le titre contient souvent "Poste | Ville (Maroc)"
            String title = rawTitle;
            String city = "Non précisé";
            if (rawTitle.contains("|")) {
                String[] parts = rawTitle.split("\\|", 2);
                title = parts[0].trim();
                city = parts[1].replace("(Maroc)", "").trim();
            }

            // Entreprise (souvent dans l'attribut alt du logo)
            String company = "Entreprise confidentielle";
            Element logo = card.selectFirst("img.photo");
            if (logo != null && !logo.attr("alt").isBlank()) {
                company = logo.attr("alt").trim();
            } else {
                Element compEl = card.selectFirst(".companyName, .company");
                if (compEl != null && !compEl.text().isBlank()) {
                    company = compEl.text().trim();
                }
            }

            // Description courte
            Element descEl = card.selectFirst("div.info span, .description");
            String description = (descEl != null && !descEl.text().isBlank())
                    ? descEl.text().trim()
                    : title + " - " + company;

            // Date de publication
            LocalDate pubDate = LocalDate.now();
            Element dateEl = card.selectFirst("em.date span, .date");
            if (dateEl != null) {
                pubDate = parseDate(dateEl.text().trim());
            }

            JobOffer offer = new JobOffer(title, company, city, description, pubDate, "Rekrute");

            // Expérience et diplôme si présents dans la carte
            for (Element li : card.select("div.info li")) {
                String text = li.text().trim();
                if (text.toLowerCase().contains("expérience") && text.contains(":")) {
                    offer.setExperienceLevel(text.split(":", 2)[1].trim());
                } else if (text.toLowerCase().contains("niveau d'étude") && text.contains(":")) {
                    offer.setDegree(text.split(":", 2)[1].trim());
                }
            }

            offers.add(offer);
        }
        return offers;
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text, DATE_FORMAT);
        } catch (Exception e) {
            return LocalDate.now();
        }
    }
}
