import collector.AnapecScraper;
import collector.DataCollector;
import collector.EmploiMaScraper;
import collector.RekruteScraper;
import exceptions.ScrapingException;
import model.JobOffer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.time.LocalDate;
import java.util.List;

/**
 * Tests de validation du module collecte (parsing HTML hors-ligne + validation des URLs).
 */
public class CollectorTest {

    public static void main(String[] args) {
        System.out.println("=== TEST DE VALIDATION MODULE COLLECTE ===");

        testHelpers();
        testInvalidUrlHandling();
        testRekruteParsing();
        testEmploiMaParsing();
        testAnapecParsing();

        System.out.println("\n=== MODULE COLLECTE VALIDÉ À 100 % ! ===");
    }

    private static void testHelpers() {
        assertEquals(LocalDate.of(2026, 11, 15), DataCollector.parseFlexibleDate("Publication : du 15/11/2026 au 15/12/2026"), "Date dd/MM/yyyy");
        assertEquals(LocalDate.of(2026, 11, 10), DataCollector.parseFlexibleDate("2026-11-10"), "Date ISO");
        assertEquals(LocalDate.of(2026, 11, 5), DataCollector.parseFlexibleDate("5 novembre 2026"), "Date texte FR");
        assertEquals(LocalDate.now().minusDays(2), DataCollector.parseFlexibleDate("Il y a 2 jours"), "Date relative FR");

        assertEquals("Casablanca", DataCollector.normalizeCity("Casablanca (Maroc)"), "Ville parenthèses");
        assertEquals("Rabat", DataCollector.normalizeCity("Région de : Rabat - Maroc"), "Ville avec préfixe");
        assertEquals("Non précisé", DataCollector.normalizeCity("   "), "Ville vide");
        System.out.println("[OK] 1. Helpers (dates & normalisation villes) validés.");
    }

    private static void testInvalidUrlHandling() {
        DataCollector scraper = new RekruteScraper();
        boolean thrown = false;
        try {
            scraper.collect("ftp://invalid-protocol.example");
        } catch (ScrapingException e) {
            thrown = true;
        }
        assertTrue(thrown, "Une URL invalide doit lever ScrapingException");
        System.out.println("[OK] 2. Validation d'URL et ScrapingException validées.");
    }

    private static void testRekruteParsing() {
        String html = """
                <html><body>
                  <ul class="jobList">
                    <li class="post-id" data-id="101">
                      <img class="photo" alt="TechSolutions Maroc" />
                      <div class="holder">
                        <h2><a class="titreJob" href="/offre-emploi-java-101.html">Développeur Java Senior | Casablanca (Maroc)</a></h2>
                        <em class="date"><span>15/11/2026</span></em>
                        <div class="info">
                          <span>Conception et développement d'API Java Spring Boot et SQL.</span>
                          <ul>
                            <li>Expérience requise : De 3 à 5 ans</li>
                            <li>Niveau d'étude demandé : Bac +5 et plus</li>
                          </ul>
                        </div>
                      </div>
                    </li>
                    <li class="post-id" data-id="102">
                      <img class="photo" alt="TechSolutions Maroc" />
                      <div class="holder">
                        <h2><a class="titreJob" href="/offre-emploi-java-101.html">Développeur Java Senior | Casablanca (Maroc)</a></h2>
                      </div>
                    </li>
                  </ul>
                </body></html>
                """;
        Document doc = Jsoup.parse(html, RekruteScraper.DEFAULT_URL);
        List<JobOffer> offers = new RekruteScraper().parseDocument(doc);

        assertEquals(1, offers.size(), "Rekrute doit dédupliquer le lot");
        JobOffer offer = offers.get(0);
        assertEquals("Développeur Java Senior", offer.getTitle(), "Titre Rekrute");
        assertEquals("TechSolutions Maroc", offer.getCompany(), "Entreprise Rekrute");
        assertEquals("Casablanca", offer.getCity(), "Ville Rekrute");
        assertEquals("De 3 à 5 ans", offer.getExperienceLevel(), "Expérience Rekrute");
        assertEquals("Bac +5 et plus", offer.getDegree(), "Diplôme Rekrute");
        assertEquals("Rekrute", offer.getSourceSite(), "Source Rekrute");
        assertEquals(LocalDate.of(2026, 11, 15), offer.getPublicationDate(), "Date Rekrute");
        System.out.println("[OK] 3. RekruteScraper (parsing + déduplication) validé.");
    }

    private static void testEmploiMaParsing() {
        String html = """
                <html><body>
                  <div class="card-job" data-href="/offre-emploi-maroc/devops-202">
                    <div class="card-job-detail">
                      <h3><a href="/offre-emploi-maroc/devops-202">Ingénieur DevOps Cloud</a></h3>
                      <a class="card-job-company">CloudServices MA</a>
                      <div class="card-job-description"><p>Automatisation Docker, Kubernetes et pipelines CI/CD sur AWS.</p></div>
                      <ul>
                        <li>Niveau d'études : Bac+5 / Ingénieur</li>
                        <li>Niveau d'expérience : Expérience entre 2 ans et 5 ans</li>
                        <li>Région de : Rabat</li>
                      </ul>
                      <time datetime="2026-11-12">12.11.2026</time>
                    </div>
                  </div>
                </body></html>
                """;
        Document doc = Jsoup.parse(html, EmploiMaScraper.DEFAULT_URL);
        List<JobOffer> offers = new EmploiMaScraper().parseDocument(doc);

        assertEquals(1, offers.size(), "EmploiMa nombre d'offres");
        JobOffer offer = offers.get(0);
        assertEquals("Ingénieur DevOps Cloud", offer.getTitle(), "Titre EmploiMa");
        assertEquals("CloudServices MA", offer.getCompany(), "Entreprise EmploiMa");
        assertEquals("Rabat", offer.getCity(), "Ville EmploiMa");
        assertEquals("Bac+5 / Ingénieur", offer.getDegree(), "Diplôme EmploiMa");
        assertEquals("EmploiMa", offer.getSourceSite(), "Source EmploiMa");
        assertEquals(LocalDate.of(2026, 11, 12), offer.getPublicationDate(), "Date EmploiMa");
        System.out.println("[OK] 4. EmploiMaScraper validé.");
    }

    private static void testAnapecParsing() {
        String htmlTable = """
                <html><body>
                  <table id="myTable">
                    <thead>
                      <tr><th>Réf</th><th>Date</th><th>Intitulé</th><th>Postes</th><th>Secteur</th><th>Lieu</th></tr>
                    </thead>
                    <tbody>
                      <tr>
                        <td>ANP-301</td>
                        <td>10/11/2026</td>
                        <td><a href="/offre/301">Data Analyst Python / Power BI</a></td>
                        <td>2</td>
                        <td>DataTech Maroc</td>
                        <td>Tanger</td>
                      </tr>
                    </tbody>
                  </table>
                </body></html>
                """;
        Document doc = Jsoup.parse(htmlTable, AnapecScraper.DEFAULT_URL);
        List<JobOffer> offers = new AnapecScraper().parseDocument(doc);

        assertEquals(1, offers.size(), "Anapec tableau nombre d'offres");
        JobOffer offer = offers.get(0);
        assertEquals("Data Analyst Python / Power BI", offer.getTitle(), "Titre Anapec");
        assertEquals("DataTech Maroc", offer.getCompany(), "Entreprise Anapec");
        assertEquals("Tanger", offer.getCity(), "Ville Anapec");
        assertEquals("Anapec", offer.getSourceSite(), "Source Anapec");
        assertEquals(LocalDate.of(2026, 11, 10), offer.getPublicationDate(), "Date Anapec");
        System.out.println("[OK] 5. AnapecScraper (mode tableau SIGEC) validé.");
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Échec [" + label + "] : attendu=" + expected + ", obtenu=" + actual);
        }
    }

    private static void assertTrue(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("Échec [" + label + "] : condition fausse");
        }
    }
}
