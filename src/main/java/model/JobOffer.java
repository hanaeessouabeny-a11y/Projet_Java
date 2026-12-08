package model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class JobOffer {
    private int id;
    private String title;
    private String company;
    private String city;
    private String description;
    private LocalDate publicationDate;
    private String experienceLevel;
    private String degree;
    private String category;
    private String sourceSite;
    private List<Skill> skills;

    public JobOffer() {
        this.skills = new ArrayList<>();
        this.publicationDate = LocalDate.now();
        this.experienceLevel = "Non précisé";
        this.degree = "Non précisé";
        this.category = "Non classé";
    }

    public JobOffer(String title, String company, String city, String description, LocalDate publicationDate, String sourceSite) {
        this();
        this.title = title;
        this.company = company;
        this.city = city;
        this.description = description;
        this.publicationDate = publicationDate != null ? publicationDate : LocalDate.now();
        this.sourceSite = sourceSite;
    }

    // Méthodes métier de gestion des compétences (Composition)
    public void addSkill(Skill skill) {
        if (skill != null && !this.skills.contains(skill)) {
            this.skills.add(skill);
        }
    }

    public void removeSkill(Skill skill) {
        this.skills.remove(skill);
    }

    public boolean hasSkill(String skillName) {
        return this.skills.stream()
                .anyMatch(s -> s.getName().equalsIgnoreCase(skillName));
    }

    public boolean isRecent() {
        return publicationDate != null && ChronoUnit.DAYS.between(publicationDate, LocalDate.now()) <= 7;
    }

    public String getFormattedSkills() {
        if (skills == null || skills.isEmpty()) return "Aucune compétence détectée";
        return skills.stream().map(Skill::getName).collect(Collectors.joining(", "));
    }

    // Getters & Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public LocalDate getPublicationDate() { return publicationDate; }
    public void setPublicationDate(LocalDate publicationDate) { this.publicationDate = publicationDate; }

    public String getExperienceLevel() { return experienceLevel; }
    public void setExperienceLevel(String experienceLevel) { this.experienceLevel = experienceLevel; }

    public String getDegree() { return degree; }
    public void setDegree(String degree) { this.degree = degree; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getSourceSite() { return sourceSite; }
    public void setSourceSite(String sourceSite) { this.sourceSite = sourceSite; }

    public List<Skill> getSkills() { return skills; }
    public void setSkills(List<Skill> skills) { this.skills = skills != null ? skills : new ArrayList<>(); }

    @Override
    public String toString() {
        return title + " - " + company + " (" + city + ") [" + category + "]";
    }
}