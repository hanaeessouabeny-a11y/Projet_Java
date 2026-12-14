
package ml;

import model.JobOffer;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class MLTest {

    public static void main(String[] args) {

        JobMatchingEngine engine = null;

        try {
            // 1. Lecture du fichier CSV
            List<List<String>> rows =
                    MLClassifier.readCSV("offres_ml.csv");

            List<JobOffer> offers = new ArrayList<>();

            if (rows.isEmpty()) {
                System.out.println("Le fichier CSV est vide.");
                return;
            }

            // Première ligne : noms des colonnes
            List<String> headers = rows.get(0);

            int titleIndex = headers.indexOf("title");
            int descriptionIndex = headers.indexOf("description");
            int companyIndex = headers.indexOf("company");
            int cityIndex = headers.indexOf("city");
            int sourceIndex = headers.indexOf("sourceSite");

            // Lecture des offres
            for (int i = 1; i < rows.size(); i++) {

                List<String> row = rows.get(i);

                String title = getValue(row, titleIndex);
                String description = getValue(row, descriptionIndex);
                String company = getValue(row, companyIndex);
                String city = getValue(row, cityIndex);
                String source = getValue(row, sourceIndex);

                if (title.isEmpty() && description.isEmpty()) {
                    continue;
                }

                JobOffer offer = new JobOffer(
                        title,
                        company,
                        city,
                        description,
                        LocalDate.now(),
                        source
                );

                offers.add(offer);
            }

            System.out.println("Nombre d'offres chargées : " + offers.size());

            if (offers.isEmpty()) {
                System.out.println("Aucune offre disponible.");
                return;
            }

            // 2. Chargement de BERT
            engine = new JobMatchingEngine();

            // 3. Indexation
            System.out.println("\nIndexation des offres...");
            engine.indexJobs(offers);

            // 4. Recherche utilisateur
            Scanner scanner = new Scanner(System.in);

            System.out.print("\nEntrez votre recherche : ");
            String query = scanner.nextLine();

            // 5. Recherche des offres similaires
            List<JobMatchingEngine.MatchResult> results =
                    engine.findMatches(query, offers, 5);

            // 6. Affichage des résultats
            System.out.println("\n====================================");
            System.out.println("       RESULTATS DE RECHERCHE");
            System.out.println("====================================");

            if (results.isEmpty()) {
                System.out.println("Aucun résultat trouvé.");
            }

            int i = 1;

            for (JobMatchingEngine.MatchResult result : results) {

                JobOffer offer = result.getOffer();

                System.out.println("\nOffre " + i++);
                System.out.println("Titre : " + offer.getTitle());
                System.out.println("Entreprise : " + offer.getCompany());
                System.out.println("Ville : " + offer.getCity());

                System.out.printf("Similarité : %.2f%%%n",
                        result.getScore() * 100);
            }

        } catch (Exception e) {
            System.out.println("Erreur : " + e.getMessage());
            e.printStackTrace();

        } finally {
            if (engine != null) {
                engine.close();
            }
        }
    }

    // Récupérer une valeur dans une colonne du CSV
    private static String getValue(List<String> row, int index) {

        if (index < 0 || index >= row.size()) {
            return "";
        }

        String value = row.get(index);

        return value == null ? "" : value.trim();
    }
}
