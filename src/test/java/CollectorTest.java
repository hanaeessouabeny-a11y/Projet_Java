import collector.AnapecScraper;
import collector.DataCollector;
import collector.EmploiMaScraper;
import collector.RekruteScraper;
import exceptions.ScrapingException;
import model.JobOffer;

import java.util.List;

public class CollectorTest {
    public static void main(String[] args) {
        System.out.println("=== TEST DU MODULE COLLECTE ===");

        // 1. Test ReKrute
        String htmlRekrute = "<li class='post-id'>"
                + "<img class='photo' alt='TechSolutions'/>"
                + "<a class='titreJob'>Développeur Java | Casablanca (Maroc)</a>"
                + "<em class='date'><span>15/11/2026</span></em>"
                + "<div class='info'><span>Poste Java Spring Boot et SQL.</span>"
                + "<ul><li>Expérience requise : 2 à 5 ans</li>"
                + "<li>Niveau d'étude demandé : Bac+5</li></ul></div>"
                + "</li>";
        List<JobOffer> rekruteOffers = new RekruteScraper().parseHtml(htmlRekrute);
        System.out.println("[OK] ReKrute : " + rekruteOffers.size() + " offre -> " + rekruteOffers.get(0));

        // 2. Test Emploi.ma
        String htmlEmploi = "<div class='card-job'>"
                + "<h3><a>Ingénieur DevOps</a></h3>"
                + "<a class='card-job-company'>CloudServices</a>"
                + "<div class='card-job-description'>Docker, Kubernetes et AWS.</div>"
                + "<ul><li>Région de : Rabat</li><li>Expérience : 3 ans</li><li>Niveau d'études : Bac+5</li></ul>"
                + "<time datetime='2026-11-12'></time>"
                + "</div>";
        List<JobOffer> emploiOffers = new EmploiMaScraper().parseHtml(htmlEmploi);
        System.out.println("[OK] Emploi.ma : " + emploiOffers.size() + " offre -> " + emploiOffers.get(0));

        // 3. Test ANAPEC (tableau)
        String htmlAnapec = "<table><tbody><tr>"
                + "<td>REF-01</td><td>10/11/2026</td><td>Data Analyst Python</td>"
                + "<td>2</td><td>DataTech</td><td>Tanger</td>"
                + "</tr></tbody></table>";
        List<JobOffer> anapecOffers = new AnapecScraper().parseHtml(htmlAnapec);
        System.out.println("[OK] ANAPEC : " + anapecOffers.size() + " offre -> " + anapecOffers.get(0));

        // 4. Test exception sur URL invalide
        try {
            DataCollector scraper = new RekruteScraper();
            scraper.collect("url_invalide");
        } catch (ScrapingException e) {
            System.out.println("[OK] ScrapingException bien levée : " + e.getMessage());
        }

        System.out.println("=== TESTS TERMINÉS ===");
    }
}
