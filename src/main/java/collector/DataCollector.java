package collector;

import exceptions.ScrapingException;
import model.JobOffer;

import java.util.List;

/**
 * Interface commune pour les scrapers d'offres d'emploi (ReKrute, Emploi.ma, Anapec).
 */
public interface DataCollector {

    String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36";
    int TIMEOUT = 10000;

    List<JobOffer> collect(String url) throws ScrapingException;
}
