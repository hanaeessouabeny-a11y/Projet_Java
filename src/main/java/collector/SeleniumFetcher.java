package collector;

import java.time.Duration;
import java.util.Collections;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import io.github.bonigarcia.wdm.WebDriverManager;

/**
 * Utilitaire Selenium pour charger les pages web dynamiques (JavaScript / anti-bot)
 * et transmettre leur code HTML rendu à Jsoup (conforme au cours POO Java - Diapo 51).
 */
public class SeleniumFetcher {

    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    public static String fetchRenderedHtml(String url, int waitMillis) {
        // Configuration automatique du ChromeDriver compatible avec le navigateur installé
        WebDriverManager.chromedriver().setup();

        ChromeOptions options = new ChromeOptions();
        options.addArguments("--user-agent=" + USER_AGENT);
        options.addArguments("--lang=fr-FR");
        options.addArguments("--window-size=1366,768");
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.setExperimentalOption("excludeSwitches", Collections.singletonList("enable-automation"));
        options.setExperimentalOption("useAutomationExtension", false);
        options.addArguments("--headless=new"); // Exécution invisible en arrière-plan
         options.addArguments("--disable-gpu");
           options.addArguments("--no-sandbox");

        // Permet d'accéder aux sites dont le certificat SSL est expiré (ex: M-Job, ANAPEC)
        options.setAcceptInsecureCerts(true);

        // Mode visible (false = pas de --headless) pour passer les vérifications anti-bot
        // options.addArguments("--headless=new");

        WebDriver driver = new ChromeDriver(options);
        try {
            driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(20));
            driver.get(url);
            Thread.sleep(waitMillis);
            return driver.getPageSource();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return driver.getPageSource();
        } finally {
            driver.quit(); // Ferme proprement le navigateur et libère la mémoire
        }
    }
}