package collector;
import java.util.List;

import model.JobOffer;
import nlp.NLPService;

public class ScrapingAndNlpTest {

    public static void main(String[] args) {
        NLPService nlpService = new NLPService();

        System.out.println("=== 1. TEST FALLBACKS LOCAUX + NLP ===\n");

        testFallback("Anapec", new AnapecScraper(), "Anapec.html", nlpService);
        testFallback("Emploi.ma", new EmploiMaScraper(), "Emploi.ma.html", nlpService);
        testFallback("Indeed", new IndeedScraper(), "Indeed.html", nlpService);

        System.out.println("\n=== 2. TEST SCRAPING COMPLET (EN LIGNE + FALLBACK) + NLP ===\n");

        testFullCollect("Anapec", new AnapecScraper(), AnapecScraper.DEFAULT_URL, nlpService);
        testFullCollect("Emploi.ma", new EmploiMaScraper(), EmploiMaScraper.DEFAULT_URL, nlpService);
        testFullCollect("Indeed", new IndeedScraper(), IndeedScraper.DEFAULT_URL, nlpService);
        testFullCollect("LinkedIn", new LinkedInScraper(), LinkedInScraper.DEFAULT_URL, nlpService);
        testFullCollect("ReKrute", new RekruteScraper(), RekruteScraper.DEFAULT_URL, nlpService);
        testFullCollect("AnnonceMaroc", new AnnonceMarocScraper(), AnnonceMarocScraper.DEFAULT_URL, nlpService);
    }

    private static void testFallback(String siteName, DataCollector scraper, String fileName, NLPService nlp) {
        System.out.println("--- Fallback : " + siteName + " (" + fileName + ") ---");
        try {
            List<JobOffer> offers = scraper.loadFallback(fileName);
            System.out.println("Offres extraites : " + offers.size());

            for (int i = 0; i < Math.min(3, offers.size()); i++) {
                JobOffer o = offers.get(i);
                nlp.analyzeOffer(o); // Remplacez "enrich" par le nom exact de votre méthode dans NLPService
                afficherOffre(i + 1, o);
            }
        } catch (Exception e) {
            System.err.println("Erreur sur " + fileName + " : " + e.getMessage());
        }
        System.out.println();
    }

    private static void testFullCollect(String siteName, DataCollector scraper, String url, NLPService nlp) {
        System.out.println("--- Collecte complète : " + siteName + " ---");
        try {
            List<JobOffer> offers = scraper.collect(url);
            System.out.println("Succès ! Total offres : " + offers.size());

            for (int i = 0; i < Math.min(3, offers.size()); i++) {
                JobOffer o = offers.get(i);
                nlp.analyzeOffer(o); // Remplacez "enrich" par le nom exact de votre méthode dans NLPService
                afficherOffre(i + 1, o);
            }
        } catch (Exception e) {
            System.err.println("Échec pour " + siteName + " : " + e.getMessage());
        }
        System.out.println();
    }

    private static void afficherOffre(int index, JobOffer o) {
        System.out.println("  [" + index + "] " + o.getTitle() + " | " + o.getCompany() + " | " + o.getCity());
        System.out.println("      -> NLP Diplôme : " + o.getDegree() + " | Expérience : " + o.getExperienceLevel());
    }
}