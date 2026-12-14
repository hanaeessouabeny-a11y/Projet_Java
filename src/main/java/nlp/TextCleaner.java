package nlp;

import org.jsoup.parser.Parser;

/**
 * Classe chargée du nettoyage et de la normalisation du texte brut des offres d'emploi.
 * Fournit deux pipelines complémentaires :
 *  - clean() : normalisation stricte (minuscules, sans ponctuation) pour l'extraction de règles/compétences.
 *  - cleanForBert() : nettoyage léger (casse, accents et ponctuation préservés) pour le tokenizer BERT.
 */
public class TextCleaner {

    /**
     * Nettoie un texte brut pour l'extraction par règles (compétences, diplôme, expérience) :
     * 1. Décode les entités HTML et supprime les balises HTML résiduelles
     * 2. Convertit tout en minuscules
     * 3. Remplace la ponctuation par des espaces (tout en gardant +, #, . et - pour C++, C#, Node.js, Bac+5)
     * 4. Supprime les espaces multiples et ajoute un espace au début et à la fin
     */
    public String clean(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "";
        }

        // 1. Décoder les entités HTML et supprimer les balises HTML éventuelles
        String text = Parser.unescapeEntities(rawText, false)
                            .replaceAll("<[^>]*>", " ")
                            .replace("\u00A0", " ");

        // 2. Convertir tout le texte en minuscules pour uniformiser la recherche
        text = text.toLowerCase();

        // 3. Remplacer les signes de ponctuation courants par des espaces
        // Remarque : on conserve '+', '#', '.' et '-' pour ne pas casser C++, C#, .NET, Node.js ou Bac+5
        char[] separators = {
            ',', ';', ':', '!', '?', '(', ')', '[', ']', '{', '}',
            '"', '\'', '«', '»', '/', '\\', '|', '\n', '\r', '\t'
        };
        for (char sep : separators) {
            text = text.replace(sep, ' ');
        }

        // 4. Nettoyer les points en fin de phrase (ex: "java." -> "java ") sans casser ".net" ou "node.js"
        text = text.replace(". ", " ");
        if (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }

        // 5. Réduire les espaces multiples en un seul espace
        text = text.replaceAll("\\s+", " ").trim();

        // 6. Entourer d'un espace au début et à la fin pour rechercher des mots entiers
        return text.isEmpty() ? "" : " " + text + " ";
    }

    /**
     * Nettoyage léger destiné au modèle BERT (CamemBERT / Multilingual BERT).
     * Supprime le bruit HTML et les URLs mais conserve les majuscules, accents et ponctuation
     * indispensables au mécanisme d'attention contextuelle de BERT.
     */
    public String cleanForBert(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "";
        }

        String unescaped = Parser.unescapeEntities(rawText, false);

        return unescaped
                .replaceAll("<[^>]*>", " ")         // Balises HTML
                .replaceAll("https?://\\S+", " ")    // Liens web parasites
                .replace("\u00A0", " ")              // Espaces insécables
                .replaceAll("\\s+", " ")             // Espaces multiples et retours à la ligne
                .trim();
    }

    /**
     * Fusionne le titre et la description d'une offre puis nettoie l'ensemble pour les règles NLP.
     */
    public String cleanOfferText(String title, String description) {
        String safeTitle = (title != null) ? title : "";
        String safeDesc = (description != null) ? description : "";
        return clean(safeTitle + " " + safeDesc);
    }

    /**
     * Fusionne et nettoie le titre et la description en conservant la structure naturelle pour BERT.
     */
    public String cleanOfferTextForBert(String title, String description) {
        String safeTitle = cleanForBert(title);
        String safeDesc = cleanForBert(description);

        if (safeTitle.isEmpty()) return safeDesc;
        if (safeDesc.isEmpty()) return safeTitle;
        return safeTitle + ". " + safeDesc;
    }
}