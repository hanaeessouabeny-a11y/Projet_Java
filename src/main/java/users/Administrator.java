package users;

public class Administrator extends User {

    public Administrator() {}

    public Administrator(int id, String username, String email, String password) {
        super(id, username, email, password);
    }

    @Override
    public String getRole() {
        return "ADMIN";
    }
}