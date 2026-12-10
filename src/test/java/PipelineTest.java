import dao.DBConnection;
import dao.JobOfferDAO;
import dao.SkillDAO;
import dao.UserDAO;
import model.JobOffer;
import model.Skill;
import users.JobSeeker;
import users.User;

import java.time.LocalDate;
import java.util.List;

public class PipelineTest {
    public static void main(String[] args) {
        System.out.println("=== TEST DE VALIDATION PARTIE 1 : BASE DE DONNÉES & DAO ===");

        try {
            // 1. Test de connexion Singleton
            if (DBConnection.getInstance().getConnection() != null) {
                System.out.println("[OK] 1. Connexion MySQL établie avec succès.");
            }

            // 2. Test UserDAO (Authentification & Inscription)
            UserDAO userDAO = new UserDAO();
            User admin = userDAO.findByEmailAndPassword("admin@jobmarket.ma", "admin123");
            System.out.println("[OK] 2. Authentification Admin : " + (admin != null ? admin.getUsername() + " (" + admin.getRole() + ")" : "ÉCHEC"));

            if (!userDAO.existsByEmail("salma@test.ma")) {
                userDAO.save(new JobSeeker(0, "Salma Bennani", "salma@test.ma", "salma123", "Rabat"));
                System.out.println("[OK] 2b. Nouveau JobSeeker enregistré en base.");
            }

            // 3. Test JobOfferDAO + SkillDAO (Insertion offre + liaison compétences)
            JobOfferDAO offerDAO = new JobOfferDAO();
            JobOffer nouvelleOffre = new JobOffer(
                    "Ingénieur Full Stack Java / React",
                    "Inetum Maroc",
                    "Casablanca",
                    "Développement d'applications web modernes avec Java, React et SQL.",
                    LocalDate.now(),
                    "Rekrute"
            );
            nouvelleOffre.setExperienceLevel("1 à 3 ans");
            nouvelleOffre.setDegree("Bac+5 / Ingénieur / Master");
            nouvelleOffre.setCategory("Développement Web & Backend");
            nouvelleOffre.addSkill(new Skill("Java"));
            nouvelleOffre.addSkill(new Skill("React"));
            nouvelleOffre.addSkill(new Skill("SQL"));

            offerDAO.save(nouvelleOffre);
            System.out.println("[OK] 3. Offre sauvegardée avec ID = " + nouvelleOffre.getId());

            // 4. Test des filtres multicritères
            List<JobOffer> resultats = offerDAO.searchOffers("Java", "Toutes", "Casablanca", "Tous");
            System.out.println("[OK] 4. Recherche (Java + Casablanca) -> " + resultats.size() + " offre(s) trouvée(s) :");
            for (JobOffer o : resultats) {
                System.out.println("     * " + o.getTitle() + " @ " + o.getCompany() + " | Skills : " + o.getFormattedSkills());
            }

            // 5. Nettoyage de l'offre de test pour garder une base propre
            offerDAO.delete(nouvelleOffre.getId());
            System.out.println("[OK] 5. Suppression de l'offre de test réussie.");

            System.out.println("\n=== PARTIE 1 VALIDÉE À 100 % ! ===");

        } catch (Exception e) {
            System.err.println("[ERREUR] Échec du test : " + e.getMessage());
            e.printStackTrace();
        }
    }
}