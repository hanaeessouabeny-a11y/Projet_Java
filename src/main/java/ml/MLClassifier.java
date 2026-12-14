
package ml;

import weka.core.Attribute;
import weka.core.DenseInstance;
import weka.core.Instance;
import weka.core.Instances;
import weka.filters.Filter;
import weka.filters.unsupervised.attribute.StringToWordVector;
import weka.classifiers.bayes.NaiveBayes;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public class MLClassifier {

    // Lecture du fichier CSV
    public static List<List<String>> readCSV(String path) throws Exception {

        String content = Files.readString(
                new File(path).toPath(), StandardCharsets.UTF_8);

        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder value = new StringBuilder();

        boolean insideQuotes = false;

        for (int i = 0; i < content.length(); i++) {

            char c = content.charAt(i);

            if (c == '"') {

                if (insideQuotes && i + 1 < content.length()
                        && content.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    insideQuotes = !insideQuotes;
                }

            } else if (c == ',' && !insideQuotes) {

                row.add(value.toString());
                value.setLength(0);

            } else if ((c == '\n' || c == '\r') && !insideQuotes) {

                if (c == '\r' && i + 1 < content.length()
                        && content.charAt(i + 1) == '\n') {
                    i++;
                }

                row.add(value.toString());
                value.setLength(0);

                if (!row.isEmpty()) {
                    rows.add(row);
                }

                row = new ArrayList<>();

            } else {
                value.append(c);
            }
        }

        if (value.length() > 0 || !row.isEmpty()) {
            row.add(value.toString());
            rows.add(row);
        }

        return rows;
    }

    public static void main(String[] args) {

        try {

            // 1. Lire le fichier d'apprentissage
            List<List<String>> trainingRows =
                    readCSV("dataset_apprentissage.csv");

            if (trainingRows.size() < 2) {
                System.out.println("Dataset d'apprentissage vide.");
                return;
            }

            List<String> trainingHeader = trainingRows.get(0);

            int titleIndex = trainingHeader.indexOf("title");
            int descriptionIndex = trainingHeader.indexOf("description");
            int categoryIndex = trainingHeader.indexOf("category");

            if (titleIndex < 0 || descriptionIndex < 0
                    || categoryIndex < 0) {
                System.out.println("Colonnes manquantes dans dataset_apprentissage.csv.");
                return;
            }

            // 2. Recuperer les categories
            LinkedHashSet<String> categorySet = new LinkedHashSet<>();

            for (int i = 1; i < trainingRows.size(); i++) {

                List<String> offer = trainingRows.get(i);

                if (offer.size() <= Math.max(titleIndex,
                        Math.max(descriptionIndex, categoryIndex))) {
                    continue;
                }

                String category = offer.get(categoryIndex).trim();

                if (!category.isEmpty()) {
                    categorySet.add(category);
                }
            }

            ArrayList<String> categories =
                    new ArrayList<>(categorySet);

            if (categories.isEmpty()) {
                System.out.println("Aucune categorie disponible.");
                return;
            }

            // 3. Creer les attributs Weka
            ArrayList<Attribute> attributes = new ArrayList<>();

            attributes.add(new Attribute("texte", (ArrayList<String>) null));
            attributes.add(new Attribute("categorie", categories));

            Instances trainingData =
                    new Instances("Apprentissage", attributes, 0);

            trainingData.setClassIndex(1);

            // 4. Ajouter les offres d'apprentissage
            for (int i = 1; i < trainingRows.size(); i++) {

                List<String> offer = trainingRows.get(i);

                if (offer.size() <= Math.max(titleIndex,
                        Math.max(descriptionIndex, categoryIndex))) {
                    continue;
                }

                String title = offer.get(titleIndex);
                String description = offer.get(descriptionIndex);
                String category = offer.get(categoryIndex).trim();

                if (category.isEmpty()) {
                    continue;
                }

                String text = title + " " + description;

                DenseInstance instance = new DenseInstance(2);
                instance.setDataset(trainingData);

                instance.setValue(trainingData.attribute("texte"), text);
                instance.setValue(trainingData.attribute("categorie"), category);

                trainingData.add(instance);
            }

            if (trainingData.numInstances() == 0) {
                System.out.println("Aucune offre valide pour l'apprentissage.");
                return;
            }

            // 5. Lire les nouvelles offres
            List<List<String>> newRows = readCSV("offres_ml.csv");

            if (newRows.size() < 2) {
                System.out.println("Aucune nouvelle offre a classifier.");
                return;
            }

            List<String> newHeader = newRows.get(0);

            int newTitleIndex = newHeader.indexOf("title");
            int newDescriptionIndex = newHeader.indexOf("description");

            if (newTitleIndex < 0 || newDescriptionIndex < 0) {
                System.out.println("Colonnes manquantes dans offres_ml.csv.");
                return;
            }

            // 6. Preparer les nouvelles offres
            Instances newOffers =
                    new Instances(trainingData, 0);

            for (int i = 1; i < newRows.size(); i++) {

                List<String> offer = newRows.get(i);

                if (offer.size() <= Math.max(
                        newTitleIndex, newDescriptionIndex)) {
                    continue;
                }

                String title = offer.get(newTitleIndex);
                String description = offer.get(newDescriptionIndex);

                String text = title + " " + description;

                DenseInstance instance = new DenseInstance(2);
                instance.setDataset(newOffers);
                instance.setValue(newOffers.attribute("texte"), text);
                instance.setMissing(newOffers.classIndex());

                newOffers.add(instance);
            }

            if (newOffers.numInstances() == 0) {
                System.out.println("Aucune nouvelle offre valide.");
                return;
            }

            // 7. Transformation TF-IDF
            StringToWordVector tfidf = new StringToWordVector();

            tfidf.setLowerCaseTokens(true);
            tfidf.setWordsToKeep(1000);
            tfidf.setTFTransform(true);
            tfidf.setIDFTransform(true);

            tfidf.setInputFormat(trainingData);

            Instances transformedTraining =
                    Filter.useFilter(trainingData, tfidf);

            Instances transformedOffers =
                    Filter.useFilter(newOffers, tfidf);

            // 8. Entrainement du modele
            NaiveBayes model = new NaiveBayes();

            model.buildClassifier(transformedTraining);

            // 9. Prediction des nouvelles offres
            System.out.println("\n==================================");
            System.out.println("       RESULTATS MACHINE LEARNING");
            System.out.println("==================================");

            for (int i = 0; i < transformedOffers.numInstances(); i++) {

                Instance offer = transformedOffers.instance(i);

                double prediction = model.classifyInstance(offer);

                String category = transformedTraining
                        .classAttribute()
                        .value((int) prediction);

                System.out.println("\nOffre numero : " + (i + 1));
                System.out.println("Categorie predite : " + category);
            }

            System.out.println("\nOffres d'apprentissage : "
                    + transformedTraining.numInstances());

            System.out.println("Nouvelles offres classees : "
                    + transformedOffers.numInstances());

            System.out.println("Nombre de categories : "
                    + categories.size());

            System.out.println("\nModele Naive Bayes entraine avec succes.");

        } catch (Exception e) {

            System.out.println("Erreur ML : " + e.getMessage());
            e.printStackTrace();
        }
    }
}
