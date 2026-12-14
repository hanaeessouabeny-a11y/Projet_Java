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
     * Lance la collecte sur les 6 plateformes pour un mot-clé donné,
     * applique le NLP et sauvegarde sans doublons.
     *
     * @param keyword Mot-clé optionnel (null pour la collecte par défaut)
     * @return Nombre total de nouvelles offres ajoutées en base
     */
    public int collectAndSaveAll(String keyword) {
        int totalNewOffers = 0;

        for (DataCollector scraper : scrapers) {
            String siteName = scraper.getClass().getSimpleName();
            System.out.println("\n--- Démarrage collecte : " + siteName
                    + (keyword != null ? " [mot-clé: " + keyword + "]" : " [défaut]") + " ---");

            try {
                List<JobOffer> offers = scraper.collect(keyword);
                int insertedForSite = 0;

                for (JobOffer offer : offers) {
                    // 1. Analyse NLP (entreprise, ville, compétences, expérience, diplôme, catégorie)
                    nlpService.analyzeOffer(offer);

                    // 2. Valeurs par défaut si manquantes
                    if (offer.getPublicationDate() == null) {
                        offer.setPublicationDate(LocalDate.now());
                    }
                    if (offer.getCategory() == null || offer.getCategory().isBlank()) {
                        offer.setCategory("Autre Secteur");
                    }

                    // 3. Sauvegarde anti-doublon
                    if (!jobOfferDAO.exists(offer)) {
                        jobOfferDAO.save(offer);
                        insertedForSite++;
                    }
                }

                totalNewOffers += insertedForSite;
                System.out.println("Succès (" + siteName + ") : " + offers.size()
                        + " extraites | " + insertedForSite + " nouvelles enregistrées.");

            } catch (Exception e) {
                System.err.println("Erreur sur " + siteName + " : " + e.getMessage());
            }
        }

        System.out.println("\n=== Vague terminée : " + totalNewOffers + " nouvelles offres enregistrées ===");
        return totalNewOffers;
    }

    /**
     * Lance une collecte étendue sur plusieurs mots-clés ciblés afin d'enrichir
     * et d'équilibrer toutes les catégories en base de données (100 % scraping réel).
     *
     * @return Nombre total de nouvelles offres insérées sur l'ensemble des vagues
     */
    public int collectMultiKeywords() {
        List<String> keywords = List.of(
            "developpeur",
            "software engineer",
            "intelligence artificielle",
            "data",
            "informatique",
            "commercial",
            "comptable",
            "ingenieur",
            "assistant",
            "stage pfe"
        );

        int grandTotal = 0;

        // 1. Collecte générale par défaut (dernières offres publiées)
        System.out.println("==========================================");
        System.out.println("Vague 0 : Collecte générale par défaut");
        System.out.println("==========================================");
        grandTotal += collectAndSaveAll(null);

        // 2. Collectes ciblées par mot-clé pour couvrir et équilibrer tous les secteurs
        for (int i = 0; i < keywords.size(); i++) {
            String kw = keywords.get(i);
            System.out.println("\n==========================================");
            System.out.println("Vague " + (i + 1) + "/" + keywords.size() + " : mot-clé '" + kw + "'");
            System.out.println("==========================================");

            grandTotal += collectAndSaveAll(kw);

            try {
                // Pause polie de 2 secondes entre deux vagues pour éviter le blocage IP
                Thread.sleep(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        System.out.println("\n==========================================");
        System.out.println("COLLECTE GLOBALE TERMINÉE : " + grandTotal + " nouvelles offres ajoutées en base !");
        System.out.println("==========================================");
        return grandTotal;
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

    // Point d'entrée pour lancer la collecte globale multi-mots-clés
    public static void main(String[] args) {
        ScraperManager manager = new ScraperManager();
        manager.collectMultiKeywords();
    }
}