package nlp;

/**
 * Classe chargée du nettoyage et de la normalisation du texte brut des offres d'emploi.
 * C'est la première étape du pipeline NLP (prétraitement des données).
 */
public class TextCleaner {

    /**
     * Nettoie un texte brut :
     * 1. Supprime les éventuelles balises HTML résiduelles
     * 2. Convertit tout en minuscules
     * 3. Remplace la ponctuation par des espaces (tout en gardant +, #, . et - pour C++, C#, Node.js, Bac+5)
     * 4. Supprime les espaces multiples et ajoute un espace au début et à la fin
     */
    public String clean(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "";
        }

        // 1. Supprimer les balises HTML éventuelles (ex: <br>, <p>, <li>) et entités (&nbsp;)
        String text = rawText.replaceAll("<[^>]*>", " ")
                             .replace("&nbsp;", " ")
                             .replace("&amp;", " ");

        // 2. Convertir tout le texte en minuscules pour uniformiser la recherche
        text = text.toLowerCase();

        // 3. Remplacer les signes de ponctuation courants par des espaces
        // Remarque : on conserve '+', '#', '.' et '-' pour ne pas casser C++, C#, .NET, Node.js ou Bac+5
        char[] separators = {',', ';', ':', '!', '?', '(', ')', '[', ']', '{', '}', '"', '\'', '«', '»', '/', '\\', '|', '\n', '\r', '\t'};
        for (char sep : separators) {
            text = text.replace(sep, ' ');
        }

        // 4. Nettoyer les points en fin de phrase (ex: "java." -> "java ") sans casser ".net" ou "node.js"
        text = text.replace(". ", " ");
        if (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }

        // 5. Réduire les espaces multiples en un seul espace
        while (text.contains("  ")) {
            text = text.replace("  ", " ");
        }

        // 6. Entourer d'un espace au début et à la fin pour rechercher des mots entiers
        return " " + text.trim() + " ";
    }

    /**
     * Fusionne le titre et la description d'une offre puis nettoie l'ensemble.
     */
    public String cleanOfferText(String title, String description) {
        String safeTitle = (title != null) ? title : "";
        String safeDesc = (description != null) ? description : "";
        return clean(safeTitle + " " + safeDesc);
    }
}