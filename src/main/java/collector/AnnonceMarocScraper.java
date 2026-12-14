package collector;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import exceptions.ScrapingException;
import model.JobOffer;

public class AnnonceMarocScraper implements DataCollector {

    public static final String DEFAULT_URL = "https://www.marocannonces.com/maroc/offres-emploi-b309.html";
    private static final String FALLBACK_FILE = "MarocAnnonces.html";
    private static final int MAX_PAGES = 5;
    private static final int MAX_OFFERS = 100;

    private static final Map<String, Month> FRENCH_MONTHS = Map.ofEntries(
            Map.entry("jan", Month.JANUARY), Map.entry("janv", Month.JANUARY),
            Map.entry("fév", Month.FEBRUARY), Map.entry("fev", Month.FEBRUARY),
            Map.entry("mar", Month.MARCH), Map.entry("mars", Month.MARCH),
            Map.entry("avr", Month.APRIL),
            Map.entry("mai", Month.MAY),
            Map.entry("jun", Month.JUNE), Map.entry("juin", Month.JUNE),
            Map.entry("jul", Month.JULY), Map.entry("juil", Month.JULY),
            Map.entry("aoû", Month.AUGUST), Map.entry("aou", Month.AUGUST), Map.entry("aout", Month.AUGUST),
            Map.entry("sep", Month.SEPTEMBER), Map.entry("sept", Month.SEPTEMBER),
            Map.entry("oct", Month.OCTOBER),
            Map.entry("nov", Month.NOVEMBER),
            Map.entry("déc", Month.DECEMBER), Map.entry("dec", Month.DECEMBER)
    );

    @Override
    public List<JobOffer> collect(String urlOrKeyword) throws ScrapingException {
        List<JobOffer> allOffers = new ArrayList<>();
        String baseUrl;

        if (urlOrKeyword == null || urlOrKeyword.isBlank()) {
            baseUrl = DEFAULT_URL + "?";
        } else if (urlOrKeyword.startsWith("http")) {
            baseUrl = urlOrKeyword + (urlOrKeyword.contains("?") ? "&" : "?");
        } else {
            String encoded = URLEncoder.encode(urlOrKeyword, StandardCharsets.UTF_8);
            baseUrl = DEFAULT_URL + "?kw=" + encoded + "&";
        }

        try {
            for (int page = 1; page <= MAX_PAGES; page++) {
                if (allOffers.size() >= MAX_OFFERS) break;
                String pageUrl = baseUrl + "pge=" + page;

                String html = SeleniumFetcher.fetchRenderedHtml(pageUrl, 4000);
                // fetchDetails = false pour extraire rapidement les 5 pages sans timeout
                List<JobOffer> pageOffers = parseDocument(Jsoup.parse(html), false);
                if (pageOffers.isEmpty()) break;

                for (JobOffer offer : pageOffers) {
                    if (!isDuplicate(allOffers, offer)) {
                        allOffers.add(offer);
                    }
                }
            }
            if (!allOffers.isEmpty()) {
                return allOffers;
            }
        } catch (Exception e) {
            System.err.println("Échec réseau/Selenium sur MarocAnnonces (" + e.getMessage() + ") -> Bascule sur le fallback local.");
        }

        List<JobOffer> fallbackOffers = loadFallback(FALLBACK_FILE);
        if (!fallbackOffers.isEmpty()) {
            return fallbackOffers;
        }

        throw new ScrapingException("Aucune offre récupérée sur MarocAnnonces (ni en ligne, ni depuis fallback/" + FALLBACK_FILE + ").");
    }

    @Override
    public List<JobOffer> parseHtml(String html) {
        return parseDocument(Jsoup.parse(html), false);
    }

    private List<JobOffer> parseDocument(Document doc, boolean fetchDetails) {
        List<JobOffer> offers = new ArrayList<>();
        Elements items = doc.select("ul.cars-list > li:not(.adslistingpos)");

        for (Element item : items) {
            if (offers.size() >= MAX_OFFERS) break;

            Element titleEl = item.selectFirst("div.holder h3");
            Element linkEl = item.selectFirst("a[href]");
            Element locationEl = item.selectFirst("div.holder span.location");
            Element dateEl = item.selectFirst("div.time em.date");

            String title = titleEl != null ? cleanText(titleEl.text()) : "";
            if (title.isBlank() && linkEl != null) {
                title = cleanText(linkEl.attr("title"));
            }

            if (title.isBlank() || title.length() < 3) {
                continue;
            }

            String city = locationEl != null ? cleanText(locationEl.text()) : "Maroc";
            if (city.isBlank()) {
                city = "Maroc";
            }

            String dateText = dateEl != null ? cleanText(dateEl.text()) : "";
            LocalDate pubDate = parseMarocAnnoncesDate(dateText);

            String company = "Recruteur MarocAnnonces";
            String experienceLevel = "Non précisé";
            String degree = "Non précisé";
            String description = title + " - Ville : " + city + (dateText.isBlank() ? "" : " | Publiée : " + dateText);

            if (fetchDetails && linkEl != null) {
                String href = linkEl.attr("href");
                if (!href.isBlank()) {
                    String detailUrl = href.startsWith("http") ? href : "https://www.marocannonces.com/" + href.replaceFirst("^/", "");
                    DetailInfo details = fetchDetailInfo(detailUrl);
                    if (!details.description.isBlank()) description = details.description;
                    if (!details.company.isBlank()) company = details.company;
                    if (!details.experience.isBlank()) experienceLevel = details.experience;
                    if (!details.degree.isBlank()) degree = details.degree;
                }
            }

            JobOffer offer = new JobOffer();
            offer.setTitle(title);
            offer.setCompany(company);
            offer.setCity(city);
            offer.setDescription(description);
            offer.setPublicationDate(pubDate);
            offer.setExperienceLevel(experienceLevel);
            offer.setDegree(degree);
            offer.setSourceSite("MarocAnnonces");

            if (!isDuplicate(offers, offer)) {
                offers.add(offer);
            }
        }

        return offers;
    }

    private DetailInfo fetchDetailInfo(String detailUrl) {
        DetailInfo info = new DetailInfo();
        try {
            Document detailDoc = Jsoup.connect(detailUrl)
                    .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                    .timeout(5000)
                    .get();

            Element descEl = detailDoc.selectFirst("div.description, div.block_description, div#description");
            if (descEl != null) {
                info.description = cleanText(descEl.text());
            }

            for (Element li : detailDoc.select("ul.info-holder li, ul.extra-info li, div.parameter li")) {
                String text = cleanText(li.text());
                String lower = text.toLowerCase(Locale.ROOT);
                if (lower.contains("niveau d'études") || lower.contains("niveau d'etudes") || lower.contains("formation")) {
                    info.degree = text.replaceAll("(?i).*?:", "").trim();
                } else if (lower.contains("expérience") || lower.contains("experience")) {
                    info.experience = text.replaceAll("(?i).*?:", "").trim();
                } else if (lower.contains("entreprise") || lower.contains("société") || lower.contains("societe")) {
                    String comp = text.replaceAll("(?i).*?:", "").trim();
                    if (!comp.isBlank()) info.company = comp;
                }
            }
        } catch (Exception ignored) {
        }
        return info;
    }

    private LocalDate parseMarocAnnoncesDate(String dateText) {
        LocalDate today = LocalDate.now();
        if (dateText == null || dateText.isBlank()) return today;

        String lower = dateText.toLowerCase(Locale.ROOT);
        if (lower.contains("aujourd")) return today;
        if (lower.contains("hier")) return today.minusDays(1);

        Matcher m = Pattern.compile("(\\d{1,2})\\s+([a-zàâäéèêëîïôöùûüç]+)(?:\\s+(\\d{4}))?").matcher(lower);
        if (m.find()) {
            try {
                int day = Integer.parseInt(m.group(1));
                String monthStr = m.group(2);
                Month month = FRENCH_MONTHS.get(monthStr);
                if (month != null) {
                    int year = (m.group(3) != null) ? Integer.parseInt(m.group(3)) : today.getYear();
                    LocalDate parsed = LocalDate.of(year, month, day);
                    if (m.group(3) == null && parsed.isAfter(today)) {
                        parsed = parsed.minusYears(1);
                    }
                    return parsed;
                }
            } catch (Exception ignored) {
            }
        }
        return today;
    }

    private boolean isDuplicate(List<JobOffer> offers, JobOffer candidate) {
        for (JobOffer existing : offers) {
            if (existing.getTitle().equalsIgnoreCase(candidate.getTitle())
                    && existing.getCity().equalsIgnoreCase(candidate.getCity())) {
                return true;
            }
        }
        return false;
    }

    private String cleanText(String text) {
        if (text == null) return "";
        return text.replace("\u00A0", " ").replaceAll("\\s+", " ").trim();
    }

    private static class DetailInfo {
        String description = "";
        String company = "";
        String experience = "";
        String degree = "";
    }
}