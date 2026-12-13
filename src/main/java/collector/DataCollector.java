package collector;

import java.io.File;
import java.io.IOException;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import exceptions.ScrapingException;
import model.JobOffer;

/**
 * Interface commune pour tous les scrapers (conforme au cours POO Java - Partie II, Diapos 51-62).
 * Définit les 3 modes d'extraction Jsoup :
 *   1. Depuis une URL distante : collect(String url)
 *   2. Depuis une chaîne de caractères HTML : parseHtml(String html)
 *   3. Depuis un fichier HTML local : parseFile(File htmlFile)
 */
public interface DataCollector {

    String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    int TIMEOUT = 10000;

    // Source 1 : Extraction depuis une URL (Cours diapo 54)
    List<JobOffer> collect(String url) throws ScrapingException;

    // Source 2 : Extraction depuis une chaîne HTML (Cours diapo 51)
    List<JobOffer> parseHtml(String html);

    // Source 3 : Extraction depuis un fichier HTML enregistré localement (Cours diapo 57)
    default List<JobOffer> parseFile(File htmlFile) throws ScrapingException {
        try {
            Document doc = Jsoup.parse(htmlFile, "UTF-8");
            return parseHtml(doc.html());
        } catch (IOException e) {
            throw new ScrapingException("Erreur lecture fichier HTML local : " + e.getMessage(), e);
        }
    }
    default List<JobOffer> loadFallback(String fileName) throws ScrapingException {
    try (var is = getClass().getClassLoader().getResourceAsStream("fallback/" + fileName)) {
        if (is != null) {
            Document doc = Jsoup.parse(is, "UTF-8", "");
            return parseHtml(doc.html());
        }
        // Secours via chemin relatif si lancé depuis l'IDE sans build Maven
        File file = new File("src/main/resources/fallback/" + fileName);
        if (file.exists()) {
            return parseFile(file);
        }
    } catch (IOException e) {
        throw new ScrapingException("Erreur lecture fallback " + fileName, e);
    }
    return List.of();
}
}