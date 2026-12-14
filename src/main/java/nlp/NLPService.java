package nlp;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import model.JobOffer;
import model.Skill;

/**
 * Service de Traitement Automatique du Langage (NLP) bilingue (FR/EN).
 * Rôle :
 *  1. Normalisation des entités (entreprise, ville, expérience, diplôme).
 *  2. Extraction des compétences techniques via skills.dict.
 *  3. Préparation du texte contextuel pour la classification par le modèle BERT.
 */
public class NLPService {

    private final TextCleaner textCleaner;
    private final Map<String, String> skillsDictionary = new LinkedHashMap<>();

    public NLPService() {
        this.textCleaner = new TextCleaner();
        loadDictionaryFromResource("/skills.dict");
    }

    private void loadDictionaryFromResource(String resourcePath) {
        try {
            InputStream is = getClass().getResourceAsStream(resourcePath);

            if (is == null) {
                File file = new File("src/main/resources" + resourcePath);
                if (file.exists()) {
                    is = new FileInputStream(file);
                }
            }

            if (is == null) {
                System.out.println("Attention : fichier " + resourcePath + " introuvable dans resources.");
                return;
            }

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();

                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }

                    if (line.contains("=")) {
                        String[] parts = line.split("=", 2);
                        String keyword = parts[0].trim().toLowerCase();
                        String normalizedName = parts[1].trim();
                        skillsDictionary.put(keyword, normalizedName);
                    } else {
                        String keyword = line.toLowerCase();
                        String normalizedName = line.substring(0, 1).toUpperCase() + line.substring(1);
                        skillsDictionary.put(keyword, normalizedName);
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Erreur lors de la lecture de skills.dict : " + e.getMessage());
        }
    }

    /**
     * Analyse et normalise les entités d'une offre d'emploi.
     * La prédiction finale de la catégorie est déléguée au modèle BERT.
     */
    public void analyzeOffer(JobOffer offer) {
        if (offer == null) {
            return;
        }

        // 1. Normalisation de l'entreprise et de la ville
        offer.setCompany(normalizeCompany(offer.getCompany()));
        offer.setCity(normalizeCity(offer.getCity()));

        // Nettoyage pour extraction par règles (compétences, expérience, diplôme)
        String cleanedText = textCleaner.cleanOfferText(offer.getTitle(), offer.getDescription());
        String titleClean = textCleaner.clean(offer.getTitle());

        // 2. Extraction des compétences (sans doublon)
        List<Skill> detectedSkills = extractSkills(cleanedText);
        for (Skill skill : detectedSkills) {
            boolean alreadyExists = offer.getSkills().stream()
                    .anyMatch(s -> s.getName().equalsIgnoreCase(skill.getName()));
            if (!alreadyExists) {
                offer.addSkill(skill);
            }
        }

        // 3. Normalisation du niveau d'expérience (priorité aux mots-clés du titre)
        if (isJuniorTitle(titleClean)) {
            offer.setExperienceLevel("Junior");
        } else if (isSeniorTitle(titleClean)) {
            offer.setExperienceLevel("Senior");
        } else {
            String rawExp = offer.getExperienceLevel();
            if (rawExp == null || rawExp.isBlank() || rawExp.equalsIgnoreCase("Non précisé")) {
                offer.setExperienceLevel(extractExperienceLevel(cleanedText));
            } else {
                String normExp = extractExperienceLevel(textCleaner.clean(rawExp));
                offer.setExperienceLevel(!normExp.equals("Non précisé") ? normExp : extractExperienceLevel(cleanedText));
            }
        }

        // 4. Normalisation du diplôme (Stage PFE -> Bac+5 prioritaire)
        if (titleClean.contains(" stage pfe ") || titleClean.contains(" pfe ")
                || cleanedText.contains(" stage pfe ") || cleanedText.contains(" projet de fin d'études ")
                || cleanedText.contains(" projet de fin d'etudes ")) {
            offer.setDegree("Bac+5");
        } else {
            String rawDegree = offer.getDegree();
            String normalizedFromRaw = (rawDegree != null && !rawDegree.isBlank())
                    ? extractDegree(textCleaner.clean(rawDegree))
                    : "Non précisé";

            if (!normalizedFromRaw.equals("Non précisé")) {
                offer.setDegree(normalizedFromRaw);
            } else {
                String detected = extractDegree(cleanedText);
                offer.setDegree(!detected.equals("Non précisé") ? detected : "Non précisé");
            }
        }

        // 5. Catégorie par défaut en attente de la prédiction du modèle BERT
        if (offer.getCategory() == null || offer.getCategory().isBlank()) {
            offer.setCategory("En attente BERT");
        }
    }

    /**
     * Prépare une séquence textuelle propre et naturelle pour le tokenizer BERT.
     * Contrairement au sac de mots classique, BERT a besoin de la structure des phrases
     * (majuscules, ponctuation légère) et du contexte complet (Titre + Compétences + Description).
     */
    public String prepareTextForBert(JobOffer offer) {
        if (offer == null) {
            return "";
        }

        String title = sanitizeForBert(offer.getTitle());
        String desc = sanitizeForBert(offer.getDescription());
        String skills = offer.getSkills().stream()
                .map(Skill::getName)
                .collect(Collectors.joining(", "));

        StringBuilder sb = new StringBuilder();
        if (!title.isBlank()) {
            sb.append("Poste : ").append(title).append(". ");
        }
        if (!skills.isBlank()) {
            sb.append("Compétences : ").append(skills).append(". ");
        }
        if (!desc.isBlank()) {
            // Limite à ~1500 caractères pour rester dans la fenêtre de 512 tokens de BERT
            String truncatedDesc = desc.length() > 1500 ? desc.substring(0, 1500) : desc;
            sb.append("Description : ").append(truncatedDesc);
        }

        return sb.toString().trim();
    }

    /**
     * Nettoie le HTML et les caractères parasites tout en préservant la ponctuation
     * et la casse nécessaires au modèle BERT.
     */
    private String sanitizeForBert(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return text
                .replaceAll("<[^>]*>", " ")         // Supprime les balises HTML résiduelles
                .replaceAll("https?://\\S+", " ")    // Supprime les URLs
                .replace("\u00A0", " ")              // Supprime les espaces insécables
                .replaceAll("\\s+", " ")             // Normalise les espaces multiples
                .trim();
    }

    /**
     * Optionnel : Fournit une pré-étiquette heuristique (Weak Supervision) uniquement
     * si votre collègue a besoin d'amorcer l'annotation du dataset d'entraînement BERT.
     */
    public String suggestWeakLabelForTraining(JobOffer offer) {
        if (offer == null) return "Autre Secteur";
        String titleClean = textCleaner.clean(offer.getTitle());
        String cleanedText = textCleaner.cleanOfferText(offer.getTitle(), offer.getDescription());

        if (titleClean.contains(" vendeur ") || titleClean.contains(" vendeuse ")
                || titleClean.contains(" caissier ") || titleClean.contains(" magasin ")) {
            return "Commerce, Vente & Marketing";
        }
        if (titleClean.contains(" ia ") || titleClean.contains(" ai ")
                || titleClean.contains(" intelligence artificielle ") || titleClean.contains(" machine learning ")
                || titleClean.contains(" deep learning ") || titleClean.contains(" data scientist ")
                || titleClean.contains(" nlp ") || titleClean.contains(" computer vision ")) {
            return "IA";
        }
        if (titleClean.contains(" développeur ") || titleClean.contains(" developpeur ")
                || titleClean.contains(" developer ") || titleClean.contains(" software engineer ")
                || titleClean.contains(" fullstack ") || titleClean.contains(" full stack ")
                || titleClean.contains(" frontend ") || titleClean.contains(" backend ")
                || titleClean.contains(" web ") || titleClean.contains(" mobile ")) {
            return "Developpement";
        }
        if (titleClean.contains(" it ") || titleClean.contains(" devops ") || titleClean.contains(" cloud ")
                || titleClean.contains(" informatique ") || titleClean.contains(" réseaux ")
                || titleClean.contains(" système ") || titleClean.contains(" cybersécurité ")
                || titleClean.contains(" data ") || titleClean.contains(" sap ") || titleClean.contains(" erp ")) {
            return "IT et Tech";
        }
        if (titleClean.contains(" commercial ") || titleClean.contains(" vente ")
                || titleClean.contains(" marketing ") || titleClean.contains(" téléconseiller ")) {
            return "Commerce, Vente & Marketing";
        }
        if (titleClean.contains(" assistant ") || titleClean.contains(" administratif ")
                || titleClean.contains(" ressources humaines ") || titleClean.contains(" rh ")) {
            return "Administration & RH";
        }
        if (titleClean.contains(" comptable ") || titleClean.contains(" finance ")
                || titleClean.contains(" audit ") || titleClean.contains(" banque ")) {
            return "Finance, Comptabilité & Banque";
        }
        if (titleClean.contains(" acheteur ") || titleClean.contains(" logistique ")
                || titleClean.contains(" supply chain ")) {
            return "Achats & Logistique";
        }
        if (cleanedText.contains(" machine learning ") || cleanedText.contains(" intelligence artificielle ")) {
            return "IA";
        }
        return "Autre Secteur";
    }

    private boolean isJuniorTitle(String titleClean) {
        return titleClean.contains(" junior ") || titleClean.contains(" stage ")
                || titleClean.contains(" stagiaire ") || titleClean.contains(" pfe ")
                || titleClean.contains(" alternance ") || titleClean.contains(" intern ")
                || titleClean.contains(" internship ") || titleClean.contains(" entry level ")
                || titleClean.contains(" jeune diplômé ") || titleClean.contains(" jeunes diplômés ")
                || titleClean.contains(" jeune diplome ") || titleClean.contains(" jeunes diplomes ");
    }

    private boolean isSeniorTitle(String titleClean) {
        return titleClean.contains(" senior ") || titleClean.contains(" lead ")
                || titleClean.contains(" tech lead ") || titleClean.contains(" team lead ")
                || titleClean.contains(" architecte ") || titleClean.contains(" architect ")
                || titleClean.contains(" principal ") || titleClean.contains(" directeur ")
                || titleClean.contains(" head of ");
    }

    public String normalizeCompany(String rawCompany) {
        if (rawCompany == null || rawCompany.isBlank()) {
            return "Confidentiel";
        }
        String clean = rawCompany.replaceAll("\\s+", " ").trim();
        String lower = clean.toLowerCase();

        List<String> invalidCompanies = List.of(
            "rh", "drh", "recruteur", "recrutement", "confidentiel", "confidential",
            "anonyme", "non précisé", "non precise", "non renseigné", "non renseigne",
            "n/a", "cabinet", "entreprise", "société", "societe", "particulier",
            "recruteur marocannonces", "marocannonces", "employeur", "inconnu"
        );

        if (invalidCompanies.contains(lower) || lower.startsWith("recruteur ") || lower.length() <= 2) {
            return "Confidentiel";
        }
        return clean;
    }

    public String normalizeCity(String rawCity) {
        if (rawCity == null || rawCity.isBlank()) {
            return "Non précisée";
        }
        String lower = rawCity.trim().toLowerCase();
        if (lower.contains("casablanca") || lower.contains("casa")) return "Casablanca";
        if (lower.contains("rabat")) return "Rabat";
        if (lower.contains("salé") || lower.contains("sale")) return "Salé";
        if (lower.contains("tanger") || lower.contains("tangier")) return "Tanger";
        if (lower.contains("marrakech") || lower.contains("marrakesh")) return "Marrakech";
        if (lower.contains("fès") || lower.contains("fes")) return "Fès";
        if (lower.contains("agadir")) return "Agadir";
        if (lower.contains("kénitra") || lower.contains("kenitra")) return "Kénitra";
        if (lower.contains("oujda")) return "Oujda";
        if (lower.contains("mohammedia")) return "Mohammedia";
        if (lower.contains("meknès") || lower.contains("meknes")) return "Meknès";
        if (lower.contains("tétouan") || lower.contains("tetouan")) return "Tétouan";
        if (lower.contains("el jadida") || lower.contains("jadida")) return "El Jadida";
        if (lower.contains("beni mellal") || lower.contains("béni mellal")) return "Béni Mellal";
        if (lower.contains("nador")) return "Nador";
        if (lower.contains("laayoune") || lower.contains("laâyoune")) return "Laâyoune";
        if (lower.contains("télétravail") || lower.contains("teletravail")
                || lower.contains("remote") || lower.contains("hybride") || lower.contains("hybrid")) {
            return "Télétravail";
        }
        return rawCity.trim();
    }

    public List<Skill> extractSkills(String cleanedText) {
        List<Skill> foundSkills = new ArrayList<>();
        if (cleanedText == null || cleanedText.isBlank()) {
            return foundSkills;
        }

        for (Map.Entry<String, String> entry : skillsDictionary.entrySet()) {
            String keyword = entry.getKey();
            String standardName = entry.getValue();

            if (cleanedText.contains(" " + keyword + " ")) {
                foundSkills.add(new Skill(standardName));
            }
        }
        return foundSkills;
    }

    public String extractExperienceLevel(String cleanedText) {
        if (cleanedText == null || cleanedText.isBlank()) {
            return "Non précisé";
        }

        if (cleanedText.contains(" senior ") || cleanedText.contains(" expert ")
                || cleanedText.contains(" lead ") || cleanedText.contains(" architecte ")
                || cleanedText.contains(" architect ") || cleanedText.contains(" manager ")
                || cleanedText.contains(" directeur ")
                || cleanedText.matches(".*\\b([5-9]|1[0-5])\\s+(ans|years)\\b.*")) {
            return "Senior";
        }
        if (cleanedText.contains(" confirmé ") || cleanedText.contains(" confirme ")
                || cleanedText.contains(" intermédiaire ") || cleanedText.contains(" intermediaire ")
                || cleanedText.contains(" expérimenté ") || cleanedText.contains(" experimente ")
                || cleanedText.contains(" mid level ")
                || cleanedText.matches(".*\\b[2-4]\\s+(ans|years)\\b.*")
                || cleanedText.matches(".*\\b[2-3]\\s*(à|a|-|to)\\s*[4-5]\\s+(ans|years)\\b.*")) {
            return "Confirmé";
        }
        if (cleanedText.contains(" junior ") || cleanedText.contains(" débutant ")
                || cleanedText.contains(" debutant ") || cleanedText.contains(" stage ")
                || cleanedText.contains(" stagiaire ") || cleanedText.contains(" pfe ")
                || cleanedText.contains(" alternance ") || cleanedText.contains(" intern ")
                || cleanedText.contains(" entry level ") || cleanedText.contains(" fresh graduate ")
                || cleanedText.contains(" jeune diplômé ") || cleanedText.contains(" jeunes diplômés ")
                || cleanedText.contains(" jeune diplome ") || cleanedText.contains(" jeunes diplomes ")
                || cleanedText.contains(" 1 an ") || cleanedText.contains(" 1 year ")
                || cleanedText.matches(".*\\b0\\s*(à|a|-|to)\\s*[1-2]\\s+(ans?|years?)\\b.*")) {
            return "Junior";
        }
        return "Non précisé";
    }

    public String extractDegree(String cleanedText) {
        if (cleanedText == null || cleanedText.isBlank()) {
            return "Non précisé";
        }

        String text = cleanedText.replaceAll("bac\\s*\\+\\s*", "bac+");

        if (text.contains(" bac+5 ") || text.contains(" bac plus 5 ")
                || text.contains(" stage pfe ") || text.contains(" pfe ")
                || text.contains(" ingénieur ") || text.contains(" ingenieur ")
                || text.contains(" software engineer ") || text.contains(" engineer ")
                || text.contains(" master ") || text.contains(" msc ")
                || text.contains(" mba ") || text.contains(" m2 ")
                || text.contains(" encg ") || text.contains(" iscae ")
                || text.contains(" emi ") || text.contains(" ensias ")
                || text.contains(" inpt ") || text.contains(" ensa ")
                || text.contains(" cycle d'ingénieur ") || text.contains(" cycle ingenieur ")) {
            return "Bac+5";
        }
        if (text.contains(" bac+4 ") || text.contains(" bac plus 4 ")
                || text.contains(" maîtrise ") || text.contains(" maitrise ")
                || text.contains(" m1 ")) {
            return "Bac+4";
        }
        if (text.contains(" bac+3 ") || text.contains(" bac plus 3 ")
                || text.contains(" licence ") || text.contains(" bachelor ")
                || text.contains(" bsc ")) {
            return "Bac+3";
        }
        if (text.contains(" bac+2 ") || text.contains(" bac plus 2 ")
                || text.contains(" dut ") || text.contains(" bts ")
                || text.contains(" dts ") || text.contains(" deug ")
                || text.contains(" ofppt ") || text.contains(" technicien spécialisé ")
                || text.contains(" technicien specialise ") || text.contains(" technicien ")) {
            return "Bac+2";
        }
        if (text.contains(" niveau bac ") || text.contains(" bac minimum ")
                || text.contains(" baccalauréat ") || text.contains(" baccalaureat ")) {
            return "Niveau Bac";
        }
        return "Non précisé";
    }
}