package collector;

import java.time.LocalDate;
import java.util.List;

import dao.JobOfferDAO;
import model.JobOffer;
import nlp.NLPService;

public class ScraperManager {

    private final List<DataCollector> scrapers;
    private final NLPService nlpService;
    private final JobOfferDAO jobOfferDAO;

    public ScraperManager() {
        this.nlpService = new NLPService();
        this.jobOfferDAO = new JobOfferDAO();
        this.scrapers = List.of(
            new AnapecScraper(),
            new EmploiMaScraper(),
            new IndeedScraper(),
            new LinkedInScraper(),
            new RekruteScraper(),
            new AnnonceMarocScraper()
        );
    }

    /**
     * Lance la collecte sur les 6 plateformes, applique le NLP et sauvegarde sans doublons.
     * @param keyword Mot-clé optionnel (null pour la collecte par défaut)
     * @return Nombre total de nouvelles offres ajoutées en base
     */
    public int collectAndSaveAll(String keyword) {
        int totalNewOffers = 0;

        for (DataCollector scraper : scrapers) {
            String siteName = scraper.getClass().getSimpleName();
            System.out.println("\n--- Démarrage collecte : " + siteName + " ---");

            try {
                List<JobOffer> offers = scraper.collect(keyword);
                int insertedForSite = 0;

                for (JobOffer offer : offers) {
                    // 1. Analyse NLP (compétences, diplôme, expérience)
                    nlpService.analyzeOffer(offer);

                    // 2. Valeurs par défaut si manquantes
                    if (offer.getPublicationDate() == null) {
                        offer.setPublicationDate(LocalDate.now());
                    }
                    if (offer.getCategory() == null || offer.getCategory().isBlank()) {
                        offer.setCategory("Informatique / IT");
                    }

                    // 3. Sauvegarde si nouvelle offre
                    if (!jobOfferDAO.exists(offer)) {
                        jobOfferDAO.save(offer);
                        insertedForSite++;
                    }
                }

                totalNewOffers += insertedForSite;
                System.out.println("Succès (" + siteName + ") : " + offers.size() + " extraites | " + insertedForSite + " nouvelles enregistrées.");

            } catch (Exception e) {
                System.err.println("Erreur sur " + siteName + " : " + e.getMessage());
            }
        }

        System.out.println("\n=== Collecte globale terminée : " + totalNewOffers + " nouvelles offres enregistrées ===");
        return totalNewOffers;
    }
    /**
     * Ré-analyse et met à jour toutes les offres déjà enregistrées en base
     * avec les nouvelles règles NLP (entreprises, villes, catégories, diplômes...).
     */
    public void reprocessExistingOffers() {
        try {
            List<JobOffer> existingOffers = jobOfferDAO.findAll();
            System.out.println("Mise à jour NLP de " + existingOffers.size() + " offres existantes...");

            for (JobOffer offer : existingOffers) {
                nlpService.analyzeOffer(offer);
                jobOfferDAO.update(offer);
            }

            System.out.println("Base de données nettoyée et mise à jour avec succès !");
        } catch (Exception e) {
            System.err.println("Erreur lors de la mise à jour : " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Point d'entrée pour lancer la collecte globale directement
    public static void main(String[] args) {
        ScraperManager manager = new ScraperManager();
        manager.collectAndSaveAll(null);
    }
}