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
 * Scraper pour le portail ANAPEC (https://anapec.org).
 */
public class AnapecScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://anapec.org/home-page-o1/chercheur-emploi/offres-demploi/";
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
            throw new ScrapingException("Erreur lors du scraping de l'ANAPEC : " + e.getMessage(), e);
        }
    }

    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html));
    }

    private List<JobOffer> parseDocument(Document doc) {
        List<JobOffer> offers = new ArrayList<>();

        // Cas 1 : affichage en cartes
        Elements cards = doc.select("div.offre, article.offre");
        if (!cards.isEmpty()) {
            for (Element card : cards) {
                Element titleEl = card.selectFirst("h2, h3, .offre-title");
                if (titleEl == null || titleEl.text().isBlank()) {
                    continue;
                }
                String title = titleEl.text().trim();
                Element compEl = card.selectFirst(".entreprise, .secteur");
                String company = (compEl != null && !compEl.text().isBlank())
                        ? compEl.text().trim()
                        : "ANAPEC";
                Element cityEl = card.selectFirst(".ville, .lieu");
                String city = (cityEl != null && !cityEl.text().isBlank())
                        ? cityEl.text().trim()
                        : "Non précisé";
                Element descEl = card.selectFirst(".description, p");
                String description = (descEl != null && !descEl.text().isBlank())
                        ? descEl.text().trim()
                        : title + " - " + company;

                offers.add(new JobOffer(title, company, city, description, LocalDate.now(), "Anapec"));
            }
            return offers;
        }

        // Cas 2 : affichage en tableau HTML (SIGEC)
        Elements rows = doc.select("table tbody tr");
        for (Element row : rows) {
            Elements cols = row.select("td");
            if (cols.size() < 6) {
                continue;
            }
            // Colonnes : [0] Réf | [1] Date | [2] Intitulé | [3] Postes | [4] Secteur/Entreprise | [5] Lieu
            LocalDate pubDate = parseDate(cols.get(1).text().trim());
            String title = cols.get(2).text().trim();
            String company = cols.get(4).text().trim();
            String city = cols.get(5).text().trim();

            if (title.isEmpty()) {
                continue;
            }
            if (company.isEmpty()) {
                company = "ANAPEC";
            }
            if (city.isEmpty()) {
                city = "Non précisé";
            }

            String description = "Offre ANAPEC : " + title + " (" + company + ", " + city + ")";
            offers.add(new JobOffer(title, company, city, description, pubDate, "Anapec"));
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
