
package ml;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.HashMap;
import java.util.Map;

public class EmbeddingCache {

    private final String filePath = "embeddings_cache/job_embeddings.bin";

    // Charger les vecteurs sauvegardés
    @SuppressWarnings("unchecked")
    public Map<String, float[]> loadCache() {

        File file = new File(filePath);

        if (!file.exists()) {
            return new HashMap<>();
        }

        try {
            ObjectInputStream input = new ObjectInputStream(
                    new FileInputStream(file));

            Map<String, float[]> cache =
                    (Map<String, float[]>) input.readObject();

            input.close();

            System.out.println("Cache chargé avec succès.");

            return cache;

        } catch (Exception e) {
            System.out.println("Impossible de charger le cache.");
            return new HashMap<>();
        }
    }

    // Sauvegarder les vecteurs
    public void saveCache(Map<String, float[]> cache) {

        try {
            File file = new File(filePath);

            // Créer le dossier s'il n'existe pas
            file.getParentFile().mkdirs();

            ObjectOutputStream output = new ObjectOutputStream(
                    new FileOutputStream(file));

            output.writeObject(cache);
            output.close();

            System.out.println("Cache sauvegardé avec succès.");

        } catch (Exception e) {
            System.out.println("Erreur lors de la sauvegarde du cache : "
                    + e.getMessage());
        }
    }
}
