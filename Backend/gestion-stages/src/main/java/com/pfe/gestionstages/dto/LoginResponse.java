package com.pfe.gestionstages.dto;

public class LoginResponse {
    private String token;
    private String role;
    private Long id;
    private String optionParcours; // <-- NEW

    public LoginResponse(String token, String role, Long id, String optionParcours) {
        this.token = token;
        this.role = role;
        this.id = id;
        this.optionParcours = optionParcours;
    }

    // getters/setters…
    public String getToken() { return token; }
    public String getRole() { return role; }
    public Long getId() { return id; }
    public String getOptionParcours() { return optionParcours; }

    public void setToken(String token) { this.token = token; }
    public void setRole(String role) { this.role = role; }
    public void setId(Long id) { this.id = id; }
    public void setOptionParcours(String optionParcours) { this.optionParcours = optionParcours; }
}
