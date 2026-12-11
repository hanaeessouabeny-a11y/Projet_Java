import model.JobOffer;
import model.Skill;
import nlp.NLPService;
import nlp.TextCleaner;

import java.time.LocalDate;
import java.util.List;

public class NLPTest {
    public static void main(String[] args) {
        System.out.println("=== TEST DU MODULE NLP ===");

        // 1. Test TextCleaner
        TextCleaner cleaner = new TextCleaner();
        String brut = "<p>Nous recherchons un Développeur Java / Spring Boot (Bac+5) !!</p>";
        System.out.println("[OK] 1. Texte nettoyé : " + cleaner.clean(brut));
        System.out.println("[OK] 1b. Sans stop-words : " + cleaner.removeStopWords(brut));

        // 2. Test extraction des compétences (JavaScript ne doit pas matcher Java)
        NLPService nlp = new NLPService();
        List<Skill> skills = nlp.extractSkills("Développeur Frontend JavaScript, React, HTML et CSS.");
        System.out.println("[OK] 2. Compétences détectées : " + skills);

        // 3. Test extractDetails sur une JobOffer complète
        JobOffer offer = new JobOffer(
                "Ingénieur Data & Backend",
                "DataTech Maroc",
                "Casablanca",
                "Profil Bac+5 / Ingénieur avec 2 à 5 ans d'expérience en Python, SQL, Docker et Machine Learning.",
                LocalDate.now(),
                "Rekrute"
        );
        nlp.extractDetails(offer);

        System.out.println("[OK] 3. Offre enrichie :");
        System.out.println("     * Compétences : " + offer.getFormattedSkills());
        System.out.println("     * Expérience  : " + offer.getExperienceLevel());
        System.out.println("     * Diplôme     : " + offer.getDegree());

        System.out.println("=== TESTS NLP TERMINÉS ===");
    }
}
