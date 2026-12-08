package users;

public class JobSeeker extends User {
    private String targetCity;

    public JobSeeker() {}

    public JobSeeker(int id, String username, String email, String password, String targetCity) {
        super(id, username, email, password);
        this.targetCity = targetCity;
    }

    @Override
    public String getRole() {
        return "JOB_SEEKER";
    }

    public String getTargetCity() { return targetCity; }
    public void setTargetCity(String targetCity) { this.targetCity = targetCity; }
}