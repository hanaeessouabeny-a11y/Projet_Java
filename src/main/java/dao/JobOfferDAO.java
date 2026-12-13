package dao;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import exceptions.DatabaseException;
import model.JobOffer;
import model.Skill;

public class JobOfferDAO implements DAO<JobOffer> {

    private final SkillDAO skillDAO = new SkillDAO();

    @Override
    public void save(JobOffer offer) throws DatabaseException {
        if (exists(offer)) {
            return; // Ignore les doublons
        }
        String sql = "INSERT INTO job_offers (title, company, city, description, publication_date, experience_level, degree, category, source_site) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, offer.getTitle());
            ps.setString(2, offer.getCompany());
            ps.setString(3, offer.getCity());
            ps.setString(4, offer.getDescription());
            ps.setDate(5, Date.valueOf(offer.getPublicationDate()));
            ps.setString(6, offer.getExperienceLevel());
            ps.setString(7, offer.getDegree());
            ps.setString(8, offer.getCategory());
            ps.setString(9, offer.getSourceSite());

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    offer.setId(rs.getInt(1));
                }
            }

            for (Skill s : offer.getSkills()) {
                Skill persisted = skillDAO.findOrCreate(s.getName());
                s.setId(persisted.getId());
                skillDAO.linkSkillToOffer(offer.getId(), persisted.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de l'enregistrement de l'offre : " + offer.getTitle(), e);
        }
    }

    @Override
    public void update(JobOffer offer) throws DatabaseException {
        String sql = "UPDATE job_offers SET title = ?, company = ?, city = ?, description = ?, " +
                     "publication_date = ?, experience_level = ?, degree = ?, category = ?, source_site = ? WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setString(1, offer.getTitle());
            ps.setString(2, offer.getCompany());
            ps.setString(3, offer.getCity());
            ps.setString(4, offer.getDescription());
            ps.setDate(5, Date.valueOf(offer.getPublicationDate()));
            ps.setString(6, offer.getExperienceLevel());
            ps.setString(7, offer.getDegree());
            ps.setString(8, offer.getCategory());
            ps.setString(9, offer.getSourceSite());
            ps.setInt(10, offer.getId());
            ps.executeUpdate();

            try (PreparedStatement delPs = DBConnection.getInstance().getConnection()
                    .prepareStatement("DELETE FROM offer_skills WHERE offer_id = ?")) {
                delPs.setInt(1, offer.getId());
                delPs.executeUpdate();
            }
            for (Skill s : offer.getSkills()) {
                Skill persisted = skillDAO.findOrCreate(s.getName());
                skillDAO.linkSkillToOffer(offer.getId(), persisted.getId());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la mise à jour de l'offre ID=" + offer.getId(), e);
        }
    }

    @Override
    public void delete(int id) throws DatabaseException {
        String sql = "DELETE FROM job_offers WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la suppression de l'offre ID=" + id, e);
        }
    }

    @Override
    public JobOffer findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM job_offers WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapResultSetToJobOffer(rs);
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la recherche de l'offre ID=" + id, e);
        }
        return null;
    }

    @Override
    public List<JobOffer> findAll() throws DatabaseException {
        List<JobOffer> offers = new ArrayList<>();
        String sql = "SELECT * FROM job_offers ORDER BY publication_date DESC";
        try (Statement st = DBConnection.getInstance().getConnection().createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                offers.add(mapResultSetToJobOffer(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la récupération des offres", e);
        }
        return offers;
    }

    public List<JobOffer> findBySkill(String skillName) throws DatabaseException {
        List<JobOffer> offers = new ArrayList<>();
        String sql = "SELECT jo.* FROM job_offers jo " +
                     "INNER JOIN offer_skills os ON jo.id = os.offer_id " +
                     "INNER JOIN skills s ON os.skill_id = s.id " +
                     "WHERE LOWER(s.name) = LOWER(?) ORDER BY jo.publication_date DESC";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setString(1, skillName.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    offers.add(mapResultSetToJobOffer(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur de filtrage par compétence", e);
        }
        return offers;
    }

    public List<JobOffer> findByCategory(String category) throws DatabaseException {
        return findBySingleColumn("category", category);
    }

    public List<JobOffer> findByCity(String city) throws DatabaseException {
        return findBySingleColumn("city", city);
    }

    public List<JobOffer> findByExperience(String experienceLevel) throws DatabaseException {
        return findBySingleColumn("experience_level", experienceLevel);
    }

    public List<JobOffer> searchOffers(String skill, String category, String city, String experience) throws DatabaseException {
        List<JobOffer> offers = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT DISTINCT jo.* FROM job_offers jo ");
        List<Object> params = new ArrayList<>();

        if (skill != null && !skill.isBlank() && !skill.equalsIgnoreCase("Toutes")) {
            sql.append("INNER JOIN offer_skills os ON jo.id = os.offer_id ")
               .append("INNER JOIN skills s ON os.skill_id = s.id ");
        }
        sql.append("WHERE 1=1 ");

        if (skill != null && !skill.isBlank() && !skill.equalsIgnoreCase("Toutes")) {
            sql.append("AND LOWER(s.name) = LOWER(?) ");
            params.add(skill.trim());
        }
        if (category != null && !category.isBlank() && !category.equalsIgnoreCase("Toutes")) {
            sql.append("AND jo.category = ? ");
            params.add(category.trim());
        }
        if (city != null && !city.isBlank() && !city.equalsIgnoreCase("Toutes")) {
            sql.append("AND jo.city = ? ");
            params.add(city.trim());
        }
        if (experience != null && !experience.isBlank() && !experience.equalsIgnoreCase("Tous")) {
            sql.append("AND jo.experience_level = ? ");
            params.add(experience.trim());
        }

        sql.append("ORDER BY jo.publication_date DESC");

        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    offers.add(mapResultSetToJobOffer(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la recherche multicritère", e);
        }
        return offers;
    }

    private List<JobOffer> findBySingleColumn(String columnName, String value) throws DatabaseException {
        List<JobOffer> offers = new ArrayList<>();
        String sql = "SELECT * FROM job_offers WHERE LOWER(" + columnName + ") = LOWER(?) ORDER BY publication_date DESC";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setString(1, value.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    offers.add(mapResultSetToJobOffer(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors du filtrage sur " + columnName, e);
        }
        return offers;
    }

    private JobOffer mapResultSetToJobOffer(ResultSet rs) throws SQLException, DatabaseException {
        JobOffer offer = new JobOffer();
        offer.setId(rs.getInt("id"));
        offer.setTitle(rs.getString("title"));
        offer.setCompany(rs.getString("company"));
        offer.setCity(rs.getString("city"));
        offer.setDescription(rs.getString("description"));
        Date pubDate = rs.getDate("publication_date");
        if (pubDate != null) {
            offer.setPublicationDate(pubDate.toLocalDate());
        }
        offer.setExperienceLevel(rs.getString("experience_level"));
        offer.setDegree(rs.getString("degree"));
        offer.setCategory(rs.getString("category"));
        offer.setSourceSite(rs.getString("source_site"));
        offer.setSkills(skillDAO.findByOfferId(offer.getId()));
        return offer;
    }
    public boolean exists(JobOffer offer) throws DatabaseException {
    String sql = "SELECT COUNT(*) FROM job_offers WHERE LOWER(title) = LOWER(?) AND LOWER(company) = LOWER(?) AND LOWER(city) = LOWER(?) AND LOWER(source_site) = LOWER(?)";
    try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
        ps.setString(1, offer.getTitle().trim());
        ps.setString(2, offer.getCompany().trim());
        ps.setString(3, offer.getCity().trim());
        ps.setString(4, offer.getSourceSite().trim());
        try (ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1) > 0;
            }
        }
    } catch (SQLException e) {
        throw new DatabaseException("Erreur lors de la vérification de doublon", e);
    }
    return false;
}
}