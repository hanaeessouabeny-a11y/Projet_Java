package nlp;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Nettoie et normalise le texte brut des offres d'emploi avant analyse NLP / ML (BF04).
 */
public class TextCleaner {

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "le", "la", "les", "un", "une", "des", "du", "de", "d", "l",
            "et", "ou", "en", "à", "a", "au", "aux", "pour", "par", "avec",
            "dans", "sur", "sous", "chez", "vers", "sans", "est", "sont",
            "nous", "vous", "ils", "elles", "qui", "que", "quoi", "dont",
            "ce", "cet", "cette", "ces", "son", "sa", "ses", "votre", "nos",
            "plus", "très", "bien", "être", "avoir", "faire"
    ));

    /**
     * Supprime les balises HTML, passe en minuscules et nettoie la ponctuation inutile.
     */
    public String clean(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        // 1. Suppression des balises HTML éventuelles
        String result = text.replaceAll("<[^>]*>", " ");

        // 2. Passage en minuscules
        result = result.toLowerCase();

        // 3. Suppression de la ponctuation inutile (on garde + et # pour C++, C#, Bac+5)
        result = result.replaceAll("[^a-zàâäéèêëïîôöùûüç0-9+#\\s-]", " ");

        // 4. Compression des espaces multiples
        result = result.replaceAll("\\s+", " ").trim();

        return result;
    }

    /**
     * Retire les mots vides (stop-words) français après nettoyage.
     * Utile notamment pour préparer le texte avant la classification ML.
     */
    public String removeStopWords(String text) {
        String cleaned = clean(text);
        if (cleaned.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        for (String word : cleaned.split(" ")) {
            if (word.length() > 1 && !STOP_WORDS.contains(word)) {
                if (sb.length() > 0) {
                    sb.append(" ");
                }
                sb.append(word);
            }
        }
        return sb.toString();
    }
}
