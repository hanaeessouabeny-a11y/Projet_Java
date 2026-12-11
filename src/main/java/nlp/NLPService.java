package nlp;

import model.JobOffer;
import model.Skill;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service NLP d'extraction automatique des compétences, de l'expérience et du diplôme (BF05).
 */
public class NLPService {

    private final TextCleaner cleaner;
    private final List<String> skillsDictionary;

    public NLPService() {
        this.cleaner = new TextCleaner();
        this.skillsDictionary = loadSkillsDictionary();
    }

    /**
     * Extrait les compétences techniques présentes dans un texte en utilisant skills_dict.txt.
     */
    public List<Skill> extractSkills(String description) {
        List<Skill> foundSkills = new ArrayList<>();
        String cleaned = cleaner.clean(description);
        if (cleaned.isEmpty()) {
            return foundSkills;
        }

        for (String skillName : skillsDictionary) {
            String skillLower = skillName.toLowerCase();
            // Vérifie que la compétence apparaît comme mot entier (ex: "Java" ne matche pas "JavaScript")
            Pattern pattern = Pattern.compile("(?<![a-z0-9])" + Pattern.quote(skillLower) + "(?![a-z0-9])");
            if (pattern.matcher(cleaned).find()) {
                Skill skill = new Skill(skillName);
                if (!foundSkills.contains(skill)) {
                    foundSkills.add(skill);
                }
            }
        }
        return foundSkills;
    }

    /**
     * Analyse une offre complète et enrichit ses compétences, son expérience et son diplôme.
     */
    public void extractDetails(JobOffer offer) {
        if (offer == null) {
            return;
        }

        String fullText = (offer.getTitle() != null ? offer.getTitle() : "")
                + " "
                + (offer.getDescription() != null ? offer.getDescription() : "");

        // 1. Extraction des compétences
        List<Skill> skills = extractSkills(fullText);
        for (Skill skill : skills) {
            offer.addSkill(skill);
        }

        // 2. Extraction du niveau d'expérience (si non déjà renseigné par le scraper)
        if (offer.getExperienceLevel() == null || offer.getExperienceLevel().isBlank()
                || "Non précisé".equalsIgnoreCase(offer.getExperienceLevel())) {
            offer.setExperienceLevel(extractExperience(fullText));
        }

        // 3. Extraction du diplôme requis (si non déjà renseigné par le scraper)
        if (offer.getDegree() == null || offer.getDegree().isBlank()
                || "Non précisé".equalsIgnoreCase(offer.getDegree())) {
            offer.setDegree(extractDegree(fullText));
        }
    }

    /**
     * Détecte le niveau d'expérience mentionné dans le texte d'une annonce.
     */
    public String extractExperience(String text) {
        String cleaned = cleaner.clean(text);
        if (cleaned.isEmpty()) {
            return "Non précisé";
        }

        // Intervalle explicite, ex : "2 à 5 ans" ou "1-3 ans"
        Matcher rangeMatcher = Pattern.compile("(\\d+)\\s*(?:à|a|-)\\s*(\\d+)\\s*ans?").matcher(cleaned);
        if (rangeMatcher.find()) {
            return rangeMatcher.group(1) + " à " + rangeMatcher.group(2) + " ans";
        }

        // Nombre d'années, ex : "3 ans", "5+ ans", "plus de 5 ans"
        Matcher yearsMatcher = Pattern.compile("(\\d+)\\s*\\+?\\s*ans?").matcher(cleaned);
        if (yearsMatcher.find()) {
            int years = Integer.parseInt(yearsMatcher.group(1));
            if (years <= 1) {
                return "Débutant (0-1 an)";
            } else if (years <= 3) {
                return "1 à 3 ans";
            } else if (years <= 5) {
                return "3 à 5 ans";
            } else {
                return "5 ans et plus";
            }
        }

        if (cleaned.contains("débutant") || cleaned.contains("debutant")
                || cleaned.contains("junior") || cleaned.contains("stage")) {
            return "Débutant (0-1 an)";
        }
        if (cleaned.contains("senior") || cleaned.contains("confirmé") || cleaned.contains("confirme")) {
            return "5 ans et plus";
        }

        return "Non précisé";
    }

    /**
     * Détecte le niveau de diplôme mentionné dans le texte d'une annonce.
     */
    public String extractDegree(String text) {
        String cleaned = cleaner.clean(text);
        if (cleaned.isEmpty()) {
            return "Non précisé";
        }

        if (cleaned.contains("doctorat") || cleaned.contains("phd")) {
            return "Doctorat";
        }
        if (cleaned.contains("bac+5") || cleaned.contains("bac +5") || cleaned.contains("bac + 5")
                || cleaned.contains("ingénieur") || cleaned.contains("ingenieur") || cleaned.contains("master")) {
            return "Bac+5 / Ingénieur / Master";
        }
        if (cleaned.contains("bac+4") || cleaned.contains("bac +4") || cleaned.contains("maîtrise")) {
            return "Bac+4";
        }
        if (cleaned.contains("bac+3") || cleaned.contains("bac +3")
                || cleaned.contains("licence") || cleaned.contains("bachelor")) {
            return "Bac+3 / Licence";
        }
        if (cleaned.contains("bac+2") || cleaned.contains("bac +2")
                || cleaned.contains("dut") || cleaned.contains("bts")
                || cleaned.contains("deug") || cleaned.contains("technicien spécialisé")) {
            return "Bac+2 / Technicien Spécialisé";
        }
        if (Pattern.compile("(?<![a-z0-9])bac(?![a-z0-9+])").matcher(cleaned).find()) {
            return "Bac";
        }

        return "Non précisé";
    }

    /**
     * Charge la liste des compétences depuis src/main/resources/skills_dict.txt.
     */
    private List<String> loadSkillsDictionary() {
        List<String> list = new ArrayList<>();
        try {
            InputStream input = getClass().getClassLoader().getResourceAsStream("skills_dict.txt");
            if (input == null) {
                input = new FileInputStream("src/main/resources/skills_dict.txt");
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String skill = line.replace("\uFEFF", "").trim();
                    if (!skill.isEmpty()) {
                        list.add(skill);
                    }
                }
            }
        } catch (IOException e) {
            // Liste de secours si le fichier est introuvable
            list.addAll(Arrays.asList(
                    "Java", "Spring Boot", "Python", "SQL", "MySQL", "React", "Angular",
                    "JavaScript", "HTML", "CSS", "Docker", "Git", "Linux", "Machine Learning"
            ));
        }
        return list;
    }
}
