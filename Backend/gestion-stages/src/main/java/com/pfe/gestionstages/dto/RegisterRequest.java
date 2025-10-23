package com.pfe.gestionstages.dto;

import com.pfe.gestionstages.model.OptionParcours;
import com.pfe.gestionstages.model.Role;
import lombok.Data;

@Data
public class RegisterRequest {
    private String fullName;
    private String email;
    private String password;

    // 👉 IMPORTANT: on transporte l'ENUM directement
    private OptionParcours optionParcours; // ex: SIM, ERP_BI, ENCADRANT, ...

    // optionnel (sinon on mettra ETUDIANT par défaut)
    private Role role;
}
