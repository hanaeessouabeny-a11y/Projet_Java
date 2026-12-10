CREATE DATABASE IF NOT EXISTS job_market_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE job_market_db;

-- Table des utilisateurs (Administrateurs et Chercheurs d'emploi)
CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    target_city VARCHAR(100) NULL
);

-- Table des offres d'emploi
CREATE TABLE IF NOT EXISTS job_offers (
    id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    company VARCHAR(150),
    city VARCHAR(100),
    description TEXT,
    publication_date DATE,
    experience_level VARCHAR(50),
    degree VARCHAR(100),
    category VARCHAR(100),
    source_site VARCHAR(100)
);

-- Table normalisée des compétences
CREATE TABLE IF NOT EXISTS skills (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

-- Table d'association Many-to-Many (Offres <-> Compétences)
CREATE TABLE IF NOT EXISTS offer_skills (
    offer_id INT NOT NULL,
    skill_id INT NOT NULL,
    PRIMARY KEY (offer_id, skill_id),
    FOREIGN KEY (offer_id) REFERENCES job_offers(id) ON DELETE CASCADE,
    FOREIGN KEY (skill_id) REFERENCES skills(id) ON DELETE CASCADE
);

-- Compte Administrateur par défaut pour vos collègues
INSERT IGNORE INTO users (username, email, password, role, target_city)
VALUES ('Admin', 'admin@jobmarket.ma', 'admin123', 'ADMIN', NULL);