package com.pfe.gestionstages.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import com.pfe.gestionstages.dto.LoginRequest;
import com.pfe.gestionstages.dto.LoginResponse;
import com.pfe.gestionstages.dto.RegisterRequest;
import com.pfe.gestionstages.model.OptionParcours;
import com.pfe.gestionstages.model.Role;
import com.pfe.gestionstages.model.User;
import com.pfe.gestionstages.repository.UserRepository;
import com.pfe.gestionstages.service.JwtService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @PostMapping("/register")
public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
    // Email unique
    if (userRepository.findByEmail(request.getEmail()).isPresent()) {
        return ResponseEntity.badRequest().body("Email déjà utilisé !");
    }

    // Rôle par défaut
    Role role = request.getRole() != null ? request.getRole() : Role.ETUDIANT;

    // Option (peut être null si l’utilisateur n’en choisit pas)
    OptionParcours option = request.getOptionParcours();

    // Règle métier : si l’option est ENCADRANT => rôle ENCADRANT
    if (option == OptionParcours.ENCADRANT) {
        role = Role.ENCADRANT;
    }

    User user = User.builder()
            .fullName(request.getFullName())
            .email(request.getEmail())
            .password(passwordEncoder.encode(request.getPassword()))
            .role(role)
            .optionParcours(option)   // ✅ on sauvegarde directement l’enum
            .build();

    userRepository.save(user);

    return ResponseEntity.ok("Inscription réussie !");
}


    @PostMapping("/login")
public ResponseEntity<?> login(@RequestBody LoginRequest request) {
    User user = userRepository.findByEmail(request.getEmail()).orElse(null);
    if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
        return ResponseEntity.status(401).body("Email ou mot de passe incorrect !");
    }

    String token = jwtService.generateToken(user.getEmail());
    String opt = user.getOptionParcours() != null ? user.getOptionParcours().name() : null;

    return ResponseEntity.ok(new LoginResponse(token, user.getRole().name(), user.getId(), opt));
}


    @GetMapping("/login")
    public ResponseEntity<?> fakeLogin() {
        return ResponseEntity
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .body("Ce endpoint accepte uniquement les requêtes POST.");
    }

    // --- Helpers ---

    /**
     * Normalise et convertit la chaîne d’option venant du front en enum OptionParcours.
     * Gère ERP/BI -> ERP_BI, ArcTIC -> ARCTIC, espaces, casse, accents non nécessaires ici.
     */
    private OptionParcours parseOption(OptionParcours raw) {
        String n = raw.trim()
                .replace('/', '_')
                .replace(' ', '_')
                .toUpperCase();

        // Quelques alias ergonomiques :
        if (n.equals("ARCTIC") || n.equals("ARC_TIC")) n = "ARCTIC";
        if (n.equals("ERP_BI") || n.equals("ERPBI")) n = "ERP_BI";

        return OptionParcours.valueOf(n);
    }
}
