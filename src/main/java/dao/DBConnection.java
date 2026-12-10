package dao;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

import exceptions.DatabaseException;

public class DBConnection {
    private static DBConnection instance;
    private Connection connection;

    private DBConnection() throws DatabaseException {
        try {
            Properties props = new Properties();
            InputStream input = getClass().getClassLoader().getResourceAsStream("database.properties");

            if (input == null) {
                // Secours si VS Code ne copie pas src/main/resources dans le classpath
                input = new FileInputStream("src/main/resources/database.properties");
            }

            try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                props.load(reader);
            }

            // Nettoyage d'un éventuel caractère invisible UTF-8 BOM (\uFEFF)
            String url = props.getProperty("db.url");
            if (url == null) {
                url = props.getProperty("\uFEFFdb.url");
            }
            if (url == null || url.isBlank()) {
                url = "jdbc:mysql://localhost:3306/job_market_db?useSSL=false&serverTimezone=UTC&characterEncoding=UTF-8";
            }

            String user = props.getProperty("db.user", "root").trim();
            String password = props.getProperty("db.password", "").trim();

            Class.forName("com.mysql.cj.jdbc.Driver");
            this.connection = DriverManager.getConnection(url.trim(), user, password);

        } catch (IOException | ClassNotFoundException | SQLException e) {
            throw new DatabaseException("Erreur lors de la connexion à la base de données MySQL : " + e.getMessage(), e);
        }
    }

    public static synchronized DBConnection getInstance() throws DatabaseException {
        try {
            if (instance == null || instance.getConnection() == null || instance.getConnection().isClosed()) {
                instance = new DBConnection();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Impossible de vérifier l'état de la connexion MySQL", e);
        }
        return instance;
    }

    public Connection getConnection() {
        return connection;
    }
}