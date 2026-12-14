
package ml;

import ai.djl.Application;
import ai.djl.huggingface.translator.TextEmbeddingTranslatorFactory;
import ai.djl.inference.Predictor;
import ai.djl.repository.zoo.Criteria;
import ai.djl.repository.zoo.ZooModel;
import ai.djl.training.util.ProgressBar;

public class BertEmbeddingService {

    private ZooModel<String, float[]> model;
    private Predictor<String, float[]> predictor;

    // Chargement du modèle pré-entraîné
    public BertEmbeddingService() throws Exception {

        Criteria<String, float[]> criteria = Criteria.builder()
                .optApplication(Application.NLP.TEXT_EMBEDDING)
                .setTypes(String.class, float[].class)
                .optModelUrls("djl://ai.djl.huggingface.pytorch/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2")
                .optEngine("PyTorch")
                .optTranslatorFactory(new TextEmbeddingTranslatorFactory())
                .optProgress(new ProgressBar())
                .build();

        model = criteria.loadModel();
        predictor = model.newPredictor();

        System.out.println("Modèle BERT chargé avec succès !");
    }

    // Transformer un texte en vecteur numérique
    public float[] embed(String text) throws Exception {

        if (text == null || text.trim().isEmpty()) {
            return new float[0];
        }

        return predictor.predict(text);
    }

    // Calculer la similarité entre deux vecteurs
    public double cosineSimilarity(float[] vector1, float[] vector2) {

        if (vector1 == null || vector2 == null
                || vector1.length == 0
                || vector1.length != vector2.length) {
            return 0;
        }

        double produit = 0;
        double norme1 = 0;
        double norme2 = 0;

        for (int i = 0; i < vector1.length; i++) {

            produit += vector1[i] * vector2[i];

            norme1 += vector1[i] * vector1[i];

            norme2 += vector2[i] * vector2[i];
        }

        if (norme1 == 0 || norme2 == 0) {
            return 0;
        }

        return produit / (Math.sqrt(norme1) * Math.sqrt(norme2));
    }

    // Fermer les ressources utilisées
    public void close() {

        if (predictor != null) {
            predictor.close();
        }

        if (model != null) {
            model.close();
        }
    }
}
