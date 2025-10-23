package com.pfe.gestionstages.dto;

import com.pfe.gestionstages.model.Convention;
import com.pfe.gestionstages.model.StatutConvention;
import lombok.Data;

import java.time.LocalDate;

@Data
public class ConventionDTO {
    private Long id;
    private String nomEtudiant;
    private String emailEtudiant;

    private String entreprise;
    private String adresse;
    private String representant;
    private String emailEntreprise;

    private String option;   // "DS", "ERP_BI", etc.
    private String domaine;

    private LocalDate dateDebut;
    private LocalDate dateFin;

    private StatutConvention statut;

    public ConventionDTO(Convention c) {
        this.id = c.getId();

        // null-safe sur l'étudiant
        if (c.getEtudiant() != null) {
            this.nomEtudiant = c.getEtudiant().getFullName();
            this.emailEtudiant = c.getEtudiant().getEmail();
        } else {
            this.nomEtudiant = null;
            this.emailEtudiant = null;
        }

        this.entreprise = c.getEntreprise();
        this.adresse = c.getAdresse();
        this.representant = c.getRepresentant();
        this.emailEntreprise = c.getEmailEntreprise();

        // ✅ priorité à la valeur stockée dans la convention, sinon fallback à l'option de l'étudiant
        this.option = (c.getOption() != null && !c.getOption().isBlank())
                ? c.getOption()
                : (c.getEtudiant() != null && c.getEtudiant().getOptionParcours() != null
                    ? c.getEtudiant().getOptionParcours().name()
                    : null);

        this.domaine = c.getDomaine();
        this.dateDebut = c.getDateDebut();
        this.dateFin = c.getDateFin();
        this.statut = c.getStatut();
    }
}
