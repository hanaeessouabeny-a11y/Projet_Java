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

import model.JobOffer;
import model.Skill;

/**
 * Service de Traitement Automatique du Langage (NLP) bilingue (FR/EN).
 * Extrait et normalise : entreprise, ville, compétences, expérience, diplôme et catégorie.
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

    public void analyzeOffer(JobOffer offer) {
        if (offer == null) {
            return;
        }

        // 1. Normalisation de l'entreprise et de la ville
        offer.setCompany(normalizeCompany(offer.getCompany()));
        offer.setCity(normalizeCity(offer.getCity()));

        String cleanedText = textCleaner.cleanOfferText(offer.getTitle(), offer.getDescription());
        String titleClean = textCleaner.clean(offer.getTitle());

        // 2. Extraction des compétences (sans doublon si ré-analysée)
        List<Skill> detectedSkills = extractSkills(cleanedText);
        for (Skill skill : detectedSkills) {
            boolean alreadyExists = offer.getSkills().stream()
                    .anyMatch(s -> s.getName().equalsIgnoreCase(skill.getName()));
            if (!alreadyExists) {
                offer.addSkill(skill);
            }
        }

        // 3. Normalisation de l'expérience (priorité absolue aux mots-clés du titre)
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

        // 5. Classification automatique (réévalue aussi "IT et Tech" pour corriger Software Engineer et Vendeur)
        String rawCat = offer.getCategory();
        if (rawCat == null || rawCat.isBlank()
                || rawCat.equalsIgnoreCase("Non précisé")
                || rawCat.equalsIgnoreCase("Non classé")
                || rawCat.equalsIgnoreCase("Autre Secteur")
                || rawCat.equalsIgnoreCase("IT et Tech")
                || rawCat.equalsIgnoreCase("Informatique & Tech")
                || rawCat.equalsIgnoreCase("Informatique / IT")) {
            offer.setCategory(detectCategory(titleClean, cleanedText));
        }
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

    public String detectCategory(String titleClean, String fullCleanText) {
        String title = titleClean != null ? titleClean : "";
        String full = fullCleanText != null ? fullCleanText : "";

        // 1. Vendeur / Caissier en priorité (évite que "Vendeur en Magasin Informatique" aille en IT)
        if (title.contains(" vendeur ") || title.contains(" vendeuse ")
                || title.contains(" caissier ") || title.contains(" caissiere ")
                || title.contains(" caissière ") || title.contains(" magasin ")
                || title.contains(" chef de rayon ") || title.contains(" conseiller de vente ")) {
            return "Commerce, Vente & Marketing";
        }

        // 2. Catégorie IA
        if (title.contains(" ia ") || title.contains(" ai ")
                || title.contains(" intelligence artificielle ") || title.contains(" artificial intelligence ")
                || title.contains(" machine learning ") || title.contains(" deep learning ")
                || title.contains(" data scientist ") || title.contains(" data analyst ")
                || title.contains(" data engineer ") || title.contains(" big data ")
                || title.contains(" nlp ") || title.contains(" computer vision ")
                || title.contains(" llm ") || title.contains(" generative ai ")) {
            return "IA";
        }

        // 3. Catégorie Developpement (inclut Software Engineer, Développeur, Full Stack, etc.)
        if (title.contains(" développeur ") || title.contains(" developpeur ")
                || title.contains(" développeuse ") || title.contains(" developpeuse ")
                || title.contains(" developer ") || title.contains(" software engineer ")
                || title.contains(" software ") || title.contains(" fullstack ")
                || title.contains(" full stack ") || title.contains(" frontend ")
                || title.contains(" front end ") || title.contains(" backend ")
                || title.contains(" back end ") || title.contains(" logiciel ")
                || title.contains(" web ") || title.contains(" mobile ")
                || title.contains(" java ") || title.contains(" python ")
                || title.contains(" php ") || title.contains(" angular ")
                || title.contains(" react ") || title.contains(" flutter ")
                || title.contains(" node ") || title.contains(" spring ")
                || title.contains(" dot net ") || title.contains(" dotnet ")
                || title.contains(" net ") || title.contains(" csharp ")
                || title.contains(" qa ") || title.contains(" testeur ")) {
            return "Developpement";
        }

        // 4. Catégorie IT et Tech (Cloud, DevOps, Réseaux, Systèmes, Sécurité, ERP, Support, Data)
        if (title.contains(" it ") || title.contains(" tech ")
                || title.contains(" devops ") || title.contains(" cloud ")
                || title.contains(" informatique ") || title.contains(" réseaux ")
                || title.contains(" reseaux ") || title.contains(" réseau ")
                || title.contains(" reseau ") || title.contains(" network ")
                || title.contains(" système ") || title.contains(" systeme ")
                || title.contains(" systèmes ") || title.contains(" systemes ")
                || title.contains(" cybersécurité ") || title.contains(" cybersecurite ")
                || title.contains(" cybersecurity ") || title.contains(" sécurité si ")
                || title.contains(" sap ") || title.contains(" erp ")
                || title.contains(" helpdesk ") || title.contains(" support technique ")
                || title.contains(" administrateur ") || title.contains(" sysadmin ")
                || title.contains(" architecte si ") || title.contains(" ingénieur si ")
                || title.contains(" ingenieur si ") || title.contains(" data ")
                || title.contains(" bi ") || title.contains(" business intelligence ")
                || title.contains(" scrum master ") || title.contains(" product owner ")) {
            return "IT et Tech";
        }

        // 5. Commerce, Vente & Marketing (autres intitulés commerciaux)
        if (title.contains(" commercial ") || title.contains(" commerciale ")
                || title.contains(" chargé de compte ") || title.contains(" charge de compte ")
                || title.contains(" chargée de compte ") || title.contains(" chargee de compte ")
                || title.contains(" account manager ") || title.contains(" sales ")
                || title.contains(" business developer ") || title.contains(" vente ")
                || title.contains(" télévente ") || title.contains(" televente ")
                || title.contains(" marketing ") || title.contains(" category manager ")
                || title.contains(" trade ") || title.contains(" téléconseiller ")
                || title.contains(" teleconseiller ") || title.contains(" conseiller client ")) {
            return "Commerce, Vente & Marketing";
        }

        // 6. Administration & RH
        if (title.contains(" assistant ") || title.contains(" assistante ")
                || title.contains(" administratif ") || title.contains(" administrative ")
                || title.contains(" secrétaire ") || title.contains(" secretaire ")
                || title.contains(" ressources humaines ") || title.contains(" human resources ")
                || title.contains(" rh ") || title.contains(" hr ")
                || title.contains(" accueil ") || title.contains(" juridique ")) {
            return "Administration & RH";
        }

        // 7. Finance, Comptabilité & Banque
        if (title.contains(" comptable ") || title.contains(" comptabilité ")
                || title.contains(" accounting ") || title.contains(" finance ")
                || title.contains(" financier ") || title.contains(" financial ")
                || title.contains(" audit ") || title.contains(" contrôle de gestion ")
                || title.contains(" banque ") || title.contains(" agence ")) {
            return "Finance, Comptabilité & Banque";
        }

        // 8. Achats & Logistique
        if (title.contains(" acheteur ") || title.contains(" achat ")
                || title.contains(" procurement ") || title.contains(" buyer ")
                || title.contains(" logistique ") || title.contains(" logistics ")
                || title.contains(" supply chain ") || title.contains(" transport ")
                || title.contains(" stock ") || title.contains(" mersh ")) {
            return "Achats & Logistique";
        }

        // 9. Santé & Médical
        if (title.contains(" clinique ") || title.contains(" médical ")
                || title.contains(" medical ") || title.contains(" infirmier ")
                || title.contains(" pharmacie ") || title.contains(" santé ")) {
            return "Santé & Médical";
        }

        // 10. Industrie & Ingénierie
        if (title.contains(" production ") || title.contains(" maintenance ")
                || title.contains(" qualité ") || title.contains(" qualite ")
                || title.contains(" industrie ") || title.contains(" génie civil ")
                || title.contains(" mécanique ") || title.contains(" électrique ")) {
            return "Industrie & Ingénierie";
        }

        // 11. Direction & Management
        if (title.contains(" dirigeant ") || title.contains(" directeur ")
                || title.contains(" directeur général ") || title.contains(" manager ")) {
            return "Direction & Management";
        }

        // 12. Fallback sur la description complète si le titre était trop vague
        if (full.contains(" intelligence artificielle ") || full.contains(" artificial intelligence ")
                || full.contains(" machine learning ") || full.contains(" deep learning ")) {
            return "IA";
        }
        if (full.contains(" développement logiciel ") || full.contains(" software development ")
                || full.contains(" développement web ") || full.contains(" programmation ")
                || full.contains(" développeur ")) {
            return "Developpement";
        }
        if (full.contains(" informatique ") || full.contains(" base de données ")
                || full.contains(" administration système ") || full.contains(" infrastructure it ")
                || full.contains(" cloud ") || full.contains(" cybersécurité ")) {
            return "IT et Tech";
        }
        if (full.contains(" prospection ") || full.contains(" portefeuille client ")
                || full.contains(" chiffre d'affaires ")) {
            return "Commerce, Vente & Marketing";
        }
        if (full.contains(" bilan ") || full.contains(" fiscalité ") || full.contains(" trésorerie ")) {
            return "Finance, Comptabilité & Banque";
        }
        if (full.contains(" secrétariat ") || full.contains(" classement ") || full.contains(" recrutement ")) {
            return "Administration & RH";
        }

        return "Autre Secteur";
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

        // Uniformise les espaces autour du '+' (ex: "bac +5" -> "bac+5", "bac + 3" -> "bac+3")
        String text = cleanedText.replaceAll("bac\\s*\\+\\s*", "bac+");

        // Toujours tester du diplôme le plus élevé au plus bas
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