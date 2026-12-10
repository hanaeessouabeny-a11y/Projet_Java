package collector;

import exceptions.ScrapingException;
import model.JobOffer;
import org.jsoup.HttpStatusException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interface commune pour tous les collecteurs (scrapers) d'offres d'emploi.
 * Chaque portail (ReKrute, Emploi.ma, Anapec) implémente cette interface.
 */
public interface DataCollector {

    String DEFAULT_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/125.0.0.0 Safari/537.36";

    int DEFAULT_TIMEOUT_MS = 15_000;
    int DEFAULT_MAX_OFFERS = 25;
    long DETAIL_REQUEST_DELAY_MS = 250L;

    Pattern NUMERIC_DATE_DMY = Pattern.compile("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})");
    Pattern NUMERIC_DATE_YMD = Pattern.compile("(\\d{4})[/.-](\\d{1,2})[/.-](\\d{1,2})");
    Pattern FRENCH_TEXT_DATE = Pattern.compile(
            "(\\d{1,2})\\s+(janv?\\.?|janvier|f[eé]vr?\\.?|f[eé]vrier|mars|avr\\.?|avril|mai|juin|juil\\.?|juillet|ao[uû]t|sept?\\.?|septembre|oct\\.?|octobre|nov\\.?|novembre|d[eé]c\\.?|d[eé]cembre)\\s+(\\d{4})",
            Pattern.CASE_INSENSITIVE
    );
    Pattern RELATIVE_DATE_FR = Pattern.compile(
            "il\\s+y\\s+a\\s+(\\d+)\\s+(jour|jours|semaine|semaines|mois|heure|heures)",
            Pattern.CASE_INSENSITIVE
    );
   //associe chaque numero 1-12 a un mois et abreviation !! matalan fé(e)vrier maghadozch
   //dictionnaire {clé : valeur }
    Map<String, Integer> FRENCH_MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("janv", 1), Map.entry("janvier", 1),
            Map.entry("fev", 2), Map.entry("fevr", 2), Map.entry("fevrier", 2),
            Map.entry("mars", 3),
            Map.entry("avr", 4), Map.entry("avril", 4),
            Map.entry("mai", 5),
            Map.entry("juin", 6),
            Map.entry("juil", 7), Map.entry("juillet", 7),
            Map.entry("aout", 8),
            Map.entry("sep", 9), Map.entry("sept", 9), Map.entry("septembre", 9),
            Map.entry("oct", 10), Map.entry("octobre", 10),
            Map.entry("nov", 11), Map.entry("novembre", 11),
            Map.entry("dec", 12), Map.entry("decembre", 12)
    );

    /**
     * Collecte les offres d'emploi à partir de l'URL fournie.
     *
     * @param url URL de la page de résultats du portail d'emploi
     * @return liste des offres extraites
     * @throws ScrapingException en cas d'URL invalide, d'erreur réseau ou d'échec HTTP
     */
    List<JobOffer> collect(String url) throws ScrapingException;

    /**
     * Nom normalisé de la source (ex. "Rekrute", "EmploiMa", "Anapec").
     */
    String getSourceName();

    /**
     * URL par défaut du portail de recherche d'offres.
     */
    String getDefaultUrl();

    /**
     * Collecte les offres à partir de l'URL par défaut du portail.
     */
    default List<JobOffer> collect() throws ScrapingException {
        return collect(getDefaultUrl());
    }

    /**
     * Parse un document HTML déjà chargé (utile pour les tests hors-ligne).
     */
    List<JobOffer> parseDocument(Document doc);

    /**
     * Télécharge et parse un document HTML via Jsoup avec en-têtes navigateur et gestion d'erreurs.
     */
    static Document fetchDocument(String url, String sourceName) throws ScrapingException {
        String validUrl = validateUrl(url, sourceName);
        try {
            return Jsoup.connect(validUrl)
                    .userAgent(DEFAULT_USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
                    .referrer("https://www.google.com/")
                    .timeout(DEFAULT_TIMEOUT_MS)
                    .followRedirects(true)
                    .get();
        } catch (HttpStatusException e) {
            throw new ScrapingException(
                    "[" + sourceName + "] Erreur HTTP " + e.getStatusCode() + " lors de l'accès à : " + validUrl, e
            );
        } catch (IOException | IllegalArgumentException e) {
            throw new ScrapingException(
                    "[" + sourceName + "] Impossible de récupérer la page (" + validUrl + ") : " + e.getMessage(), e
            );
        }
    }

    /**
     * Tente de récupérer une page de détail sans interrompre le pipeline global si elle échoue (BNF04).
     */
    static Document fetchDetailDocumentSafely(String detailUrl) {
        if (detailUrl == null || detailUrl.isBlank()) {
            return null;
        }
        try {
            String trimmed = detailUrl.trim();
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                return null;
            }
            return Jsoup.connect(trimmed)
                    .userAgent(DEFAULT_USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.7")
                    .timeout(DEFAULT_TIMEOUT_MS)
                    .followRedirects(true)
                    .get();
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Vérifie que l'URL est non vide et utilise le protocole HTTP ou HTTPS.
     */
    static String validateUrl(String url, String sourceName) throws ScrapingException {
        if (url == null || url.isBlank()) {
            throw new ScrapingException("[" + sourceName + "] L'URL de collecte ne peut pas être vide.");
        }
        String trimmed = url.trim();
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new ScrapingException("[" + sourceName + "] URL invalide (http/https requis) : " + trimmed);
            }
            return trimmed;
        } catch (URISyntaxException e) {
            throw new ScrapingException("[" + sourceName + "] Syntaxe d'URL invalide : " + trimmed, e);
        }
    }

    /**
     * Nettoie une chaîne (trim + compression des espaces multiples et espaces insécables).
     */
    static String cleanText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace('\u00A0', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    /**
     * Retourne le texte du premier sélecteur CSS correspondant dans l'élément donné.
     */
    static String firstNonEmptyText(Element root, String... selectors) {
        if (root == null || selectors == null) {
            return "";
        }
        for (String selector : selectors) {
            Element el = root.selectFirst(selector);
            if (el != null) {
                String text = cleanText(el.text());
                if (!text.isEmpty()) {
                    return text;
                }
            }
        }
        return "";
    }

    /**
     * Normalise un nom de ville extrait d'une annonce marocaine.
     */
    static String normalizeCity(String rawCity) {
        String text = cleanText(rawCity);
        if (text.isEmpty()) {
            return "Non précisé";
        }
        // Retire les préfixes fréquents des portails
        text = text.replaceAll("(?i)^(ville|r[eé]gion(\\s+de)?|lieu(\\s+de\\s+travail)?|localisation)\\s*[:\\-]?\\s*", "");
        // Retire les mentions pays / région génériques entre parenthèses ou après tiret
        text = text.replaceAll("(?i)\\(\\s*maroc\\s*\\)", "");
        text = text.replaceAll("(?i)\\s*[-,/|]\\s*maroc\\b.*", "");
        text = text.replaceAll("(?i)\\s+et\\s+r[eé]gion\\b.*", "");
        text = text.replaceAll("(?i)^r[eé]gion\\s+de\\s+", "");

        // Si plusieurs villes séparées par virgule/slash, garder la première ville principale
        if (text.contains(",")) {
            text = text.split(",")[0];
        }
        if (text.contains("/")) {
            text = text.split("/")[0];
        }
        if (text.contains(" - ")) {
            text = text.split(" - ")[0];
        }

        text = cleanText(text);
        if (text.isEmpty() || text.equalsIgnoreCase("maroc")) {
            return text.isEmpty() ? "Non précisé" : "Maroc";
        }
        return text;
    }

    /**
     * Parse différents formats de dates utilisés sur les portails marocains.
     * Retourne LocalDate.now() si la date est absente ou non reconnue.
     */
    static LocalDate parseFlexibleDate(String rawDate) {
        String text = cleanText(rawDate);
        if (text.isEmpty()) {
            return LocalDate.now();
        }
        String lower = text.toLowerCase(Locale.ROOT);

        if (lower.contains("aujourd")) {
            return LocalDate.now();
        }
        if (lower.contains("hier")) {
            return LocalDate.now().minusDays(1);
        }

        Matcher relMatcher = RELATIVE_DATE_FR.matcher(lower);
        if (relMatcher.find()) {
            int value = Integer.parseInt(relMatcher.group(1));
            String unit = relMatcher.group(2);
            if (unit.startsWith("jour")) {
                return LocalDate.now().minusDays(value);
            } else if (unit.startsWith("semaine")) {
                return LocalDate.now().minusWeeks(value);
            } else if (unit.startsWith("mois")) {
                return LocalDate.now().minusMonths(value);
            } else if (unit.startsWith("heure")) {
                return LocalDate.now();
            }
        }

        Matcher ymd = NUMERIC_DATE_YMD.matcher(text);
        if (ymd.find()) {
            try {
                int year = Integer.parseInt(ymd.group(1));
                int month = Integer.parseInt(ymd.group(2));
                int day = Integer.parseInt(ymd.group(3));
                return LocalDate.of(year, month, day);
            } catch (Exception ignored) {
                // Continue vers les autres formats
            }
        }

        Matcher dmy = NUMERIC_DATE_DMY.matcher(text);
        if (dmy.find()) {
            try {
                int day = Integer.parseInt(dmy.group(1));
                int month = Integer.parseInt(dmy.group(2));
                int year = Integer.parseInt(dmy.group(3));
                return LocalDate.of(year, month, day);
            } catch (Exception ignored) {
                // Continue vers les autres formats
            }
        }

        Matcher frText = FRENCH_TEXT_DATE.matcher(text);
        if (frText.find()) {
            try {
                int day = Integer.parseInt(frText.group(1));
                String monthKey = frText.group(2)
                        .toLowerCase(Locale.ROOT)
                        .replace(".", "")
                        .replace("é", "e")
                        .replace("û", "u");
                int year = Integer.parseInt(frText.group(3));
                Integer month = FRENCH_MONTHS.get(monthKey);
                if (month != null) {
                    return LocalDate.of(year, month, day);
                }
            } catch (Exception ignored) {
                // Fallback ci-dessous
            }
        }

        try {
            return LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ignored) {
            return LocalDate.now();
        }
    }

    /**
     * Vérifie si une offre similaire (même titre, entreprise et ville) existe déjà dans le lot collecté.
     */
    static boolean isDuplicateInBatch(List<JobOffer> offers, JobOffer candidate) {
        if (offers == null || candidate == null || candidate.getTitle() == null) {
            return false;
        }
        String cTitle = cleanText(candidate.getTitle()).toLowerCase(Locale.ROOT);
        String cCompany = cleanText(candidate.getCompany()).toLowerCase(Locale.ROOT);
        String cCity = cleanText(candidate.getCity()).toLowerCase(Locale.ROOT);

        for (JobOffer existing : offers) {
            String eTitle = cleanText(existing.getTitle()).toLowerCase(Locale.ROOT);
            String eCompany = cleanText(existing.getCompany()).toLowerCase(Locale.ROOT);
            String eCity = cleanText(existing.getCity()).toLowerCase(Locale.ROOT);
            if (eTitle.equals(cTitle) && eCompany.equals(cCompany) && eCity.equals(cCity)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Temporisation polie entre deux requêtes vers des pages de détail.
     */
    static void politeDelay(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
