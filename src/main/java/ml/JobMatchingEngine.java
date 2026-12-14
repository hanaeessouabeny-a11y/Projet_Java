
package ml;

import model.JobOffer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JobMatchingEngine {

    private BertEmbeddingService bertService;
    private EmbeddingCache embeddingCache;

    private Map<String, float[]> jobEmbeddings;

    // Constructeur
    public JobMatchingEngine() throws Exception {

        bertService = new BertEmbeddingService();

        embeddingCache = new EmbeddingCache();

        jobEmbeddings = embeddingCache.loadCache();
    }

    // Calculer les embeddings des offres
    public void indexJobs(List<JobOffer> offers) throws Exception {

        for (JobOffer offer : offers) {

            String text = offer.getTitle() + " "
                    + offer.getDescription();

            // Vérifier si le vecteur existe déjà
            if (!jobEmbeddings.containsKey(text)) {

                float[] vector = bertService.embed(text);

                jobEmbeddings.put(text, vector);
            }
        }

        // Sauvegarder les vecteurs
        embeddingCache.saveCache(jobEmbeddings);

        System.out.println("Indexation des offres terminée.");
    }

    // Rechercher les offres similaires à une recherche
    public List<MatchResult> findMatches(
            String query,
            List<JobOffer> offers,
            int maxResults) throws Exception {

        List<MatchResult> results = new ArrayList<>();

        if (query == null || query.trim().isEmpty()) {
            return results;
        }

        // Transformer la recherche en vecteur
        float[] queryVector = bertService.embed(query);

        // Comparer avec chaque offre
        for (JobOffer offer : offers) {

            String text = offer.getTitle() + " "
                    + offer.getDescription();

            float[] jobVector = jobEmbeddings.get(text);

            if (jobVector != null) {

                double score = bertService.cosineSimilarity(
                        queryVector, jobVector);

                results.add(new MatchResult(offer, score));
            }
        }

        // Trier les résultats du plus similaire au moins similaire
        results.sort(
                Comparator.comparingDouble(MatchResult::getScore)
                        .reversed()
        );

        // Garder uniquement les meilleurs résultats
        if (maxResults > 0 && results.size() > maxResults) {
            return new ArrayList<>(results.subList(0, maxResults));
        }

        return results;
    }

    // Fermer le modèle
    public void close() {

        if (bertService != null) {
            bertService.close();
        }
    }

    // Classe qui contient une offre et son score
    public static class MatchResult {

        private JobOffer offer;
        private double score;

        public MatchResult(JobOffer offer, double score) {
            this.offer = offer;
            this.score = score;
        }

        public JobOffer getOffer() {
            return offer;
        }

        public double getScore() {
            return score;
        }
    }
}
