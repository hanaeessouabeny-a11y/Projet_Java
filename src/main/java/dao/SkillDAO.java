package dao;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import exceptions.DatabaseException;
import model.Skill;

public class SkillDAO implements DAO<Skill> {

    @Override
    public void save(Skill skill) throws DatabaseException {
        String sql = "INSERT IGNORE INTO skills (name) VALUES (?)";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, skill.getName().trim());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    skill.setId(rs.getInt(1));
                } else {
                    Skill existing = findByName(skill.getName().trim());
                    if (existing != null) skill.setId(existing.getId());
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de l'enregistrement de la compétence : " + skill.getName(), e);
        }
    }

    @Override
    public void update(Skill skill) throws DatabaseException {
        String sql = "UPDATE skills SET name = ? WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setString(1, skill.getName().trim());
            ps.setInt(2, skill.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la mise à jour de la compétence", e);
        }
    }

    @Override
    public void delete(int id) throws DatabaseException {
        String sql = "DELETE FROM skills WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la suppression de la compétence", e);
        }
    }

    @Override
    public Skill findById(int id) throws DatabaseException {
        String sql = "SELECT * FROM skills WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Skill(rs.getInt("id"), rs.getString("name"));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la recherche de compétence par ID", e);
        }
        return null;
    }

    @Override
    public List<Skill> findAll() throws DatabaseException {
        List<Skill> skills = new ArrayList<>();
        String sql = "SELECT * FROM skills ORDER BY name ASC";
        try (Statement st = DBConnection.getInstance().getConnection().createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                skills.add(new Skill(rs.getInt("id"), rs.getString("name")));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la lecture des compétences", e);
        }
        return skills;
    }

    public Skill findByName(String name) throws DatabaseException {
        String sql = "SELECT * FROM skills WHERE LOWER(name) = LOWER(?)";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Skill(rs.getInt("id"), rs.getString("name"));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la recherche de compétence par nom", e);
        }
        return null;
    }

    public Skill findOrCreate(String skillName) throws DatabaseException {
        Skill existing = findByName(skillName);
        if (existing != null) {
            return existing;
        }
        Skill created = new Skill(skillName.trim());
        save(created);
        return created;
    }

    public void linkSkillToOffer(int offerId, int skillId) throws DatabaseException {
        String sql = "INSERT IGNORE INTO offer_skills (offer_id, skill_id) VALUES (?, ?)";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setInt(1, offerId);
            ps.setInt(2, skillId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la liaison offre-compétence", e);
        }
    }

    public List<Skill> findByOfferId(int offerId) throws DatabaseException {
        List<Skill> skills = new ArrayList<>();
        String sql = "SELECT s.id, s.name FROM skills s " +
                     "INNER JOIN offer_skills os ON s.id = os.skill_id " +
                     "WHERE os.offer_id = ? ORDER BY s.name ASC";
        try (PreparedStatement ps = DBConnection.getInstance().getConnection().prepareStatement(sql)) {
            ps.setInt(1, offerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    skills.add(new Skill(rs.getInt("id"), rs.getString("name")));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors du chargement des compétences de l'offre", e);
        }
        return skills;
    }
}