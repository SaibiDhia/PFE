package com.pfe.gestionstages.controller;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.pfe.gestionstages.dto.ConventionDTO;
import com.pfe.gestionstages.model.Convention;
import com.pfe.gestionstages.model.OptionParcours;
import com.pfe.gestionstages.model.StatutConvention;
import com.pfe.gestionstages.model.User;
import com.pfe.gestionstages.repository.ConventionRepository;
import com.pfe.gestionstages.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.pfe.gestionstages.repository.FcmTokenRepository;
import com.pfe.gestionstages.service.NotificationService;


import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/convention")
@RequiredArgsConstructor
public class ConventionController {

    private final ConventionRepository conventionRepository;
    private final UserRepository userRepository;
    private final FcmTokenRepository fcmTokenRepository;
    private final NotificationService notificationService;

        // Dossier racine pour stocker les PDF de conventions
    private final Path rootDir = Paths.get("uploads/conventions");
    private void ensureDirs() throws IOException {
        if (!Files.exists(rootDir)) Files.createDirectories(rootDir);
    }


    private static final Logger log = LoggerFactory.getLogger(ConventionController.class);

private String mask(String t) {
    if (t == null || t.length() < 10) return "****";
    return t.substring(0, 6) + "..." + t.substring(t.length() - 4);
}


    private boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof User user && user.getRole().name().equals("ADMIN");
    }

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof User user) {
            return user;
        }
        return null;
    }

    // 1️⃣ Étudiant demande une convention
    @PostMapping("/demander")
public ResponseEntity<?> demanderConvention(@RequestBody Convention in) {
    User current = getCurrentUser();
    if (current == null) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Non authentifié");
    }

    // On ne fait pas confiance au body pour ces champs
    in.setId(null); // au cas où
    in.setEtudiant(current);
    in.setStatut(StatutConvention.EN_ATTENTE);

    // ✅ Alimente le champ String "option" depuis l'enum de l'utilisateur
    //    (null-safe : si l'user n’a pas d’option, on laisse null)
    if (current.getOptionParcours() != null) {
        in.setOption(current.getOptionParcours().name());
    } else {
        in.setOption(null);
    }

    Convention saved = conventionRepository.save(in);
    return ResponseEntity.ok("📄 Demande de convention enregistrée (id=" + saved.getId() + ").");
}

    // 2️⃣ Voir les conventions d’un étudiant
    @GetMapping("/by-user/{id}")
    public ResponseEntity<?> getByUser(@PathVariable Long id) {
        List<Convention> list = conventionRepository.findByEtudiantId(id);
        return ResponseEntity.ok(list);
    }

@GetMapping("/all")
public ResponseEntity<?> getAll(
        @RequestParam(required = false) String email,
        @RequestParam(required = false, name = "option") OptionParcours option, // ⬅️ front envoie `option`
        @RequestParam(required = false) StatutConvention statut               // ⬅️ pour le dropdown Statut
) {
    if (!isAdmin()) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé");
    }
    var list = conventionRepository.findAllWithFilters(email, option, statut);
    return ResponseEntity.ok(list);
}

    // 4️⃣ Valider la convention
    @PutMapping("/{id}/valider")
public ResponseEntity<?> valider(@PathVariable Long id) {
    if (!isAdmin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé");

    return conventionRepository.findById(id).map(conv -> {
        conv.setStatut(StatutConvention.VALIDEE);
        conventionRepository.save(conv);

        User etudiant = conv.getEtudiant();
        fcmTokenRepository.findByUser(etudiant).ifPresentOrElse(token -> {
            log.info("📌 [VALIDE] Token trouvé pour user {} ({}): {}", etudiant.getId(), etudiant.getEmail(), mask(token.getToken()));
            try {
                notificationService.envoyerNotification(
                        token.getToken(),
                        "✅ Convention validée",
                        "Votre convention a été validée."
                );
                log.info("✅ [VALIDE] Notification envoyée à {}", etudiant.getEmail());
            } catch (FirebaseMessagingException e) {
                log.error("❌ [VALIDE] Erreur envoi notification à {}", etudiant.getEmail(), e);
            }
        }, () -> log.warn("⚠️ [VALIDE] Aucun token FCM pour user {} ({})", etudiant.getId(), etudiant.getEmail()));

        return ResponseEntity.ok("✅ Convention validée");
    }).orElse(ResponseEntity.notFound().build());
}

    // 5️⃣ Rejeter la convention
   @PutMapping("/{id}/rejeter")
public ResponseEntity<?> rejeter(@PathVariable Long id) {
    if (!isAdmin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé");

    return conventionRepository.findById(id).map(conv -> {
        conv.setStatut(StatutConvention.REJETEE);
        conventionRepository.save(conv);

        User etudiant = conv.getEtudiant();
        fcmTokenRepository.findByUser(etudiant).ifPresentOrElse(token -> {
            log.info("📌 [REJETER] Token trouvé pour user {} ({}): {}", etudiant.getId(), etudiant.getEmail(), mask(token.getToken()));
            try {
                notificationService.envoyerNotification(
                        token.getToken(),
                        "❌ Convention rejetée",
                        "Votre convention a été rejetée. Merci de corriger et re-soumettre."
                );
                log.info("✅ [REJETER] Notification envoyée à {}", etudiant.getEmail());
            } catch (FirebaseMessagingException e) {
                log.error("❌ [REJETER] Erreur envoi notification à {}", etudiant.getEmail(), e);
            }
        }, () -> log.warn("⚠️ [REJETER] Aucun token FCM pour user {} ({})", etudiant.getId(), etudiant.getEmail()));

        return ResponseEntity.ok("❌ Convention rejetée");
    }).orElse(ResponseEntity.notFound().build());
}

    // 🔟 Endpoint pour récupérer la dernière convention de l’étudiant connecté
@GetMapping("/ma-convention")
public ResponseEntity<?> getMaConvention() {
    User current = getCurrentUser();
    if (current == null) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Non authentifié");
    }

    Convention convention = conventionRepository.findTopByEtudiantIdOrderByCreatedAtDesc(current.getId());

    if (convention == null) {
        return ResponseEntity.ok().body(null); // Aucun enregistrement trouvé
    }

    return ResponseEntity.ok(convention);
}


    @PostMapping("/{id}/upload-admin")
public ResponseEntity<?> uploadAdmin(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
    if (!isAdmin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé");
    try {
        ensureDirs(); // <— important
        String filename = UUID.randomUUID() + "_" + file.getOriginalFilename();
        Path path = rootDir.resolve(filename);
        Files.copy(file.getInputStream(), path, StandardCopyOption.REPLACE_EXISTING);

        return conventionRepository.findById(id).map(conv -> {
            conv.setCheminConventionAdmin(filename); // on sauve le NOM, pas le chemin complet
            conventionRepository.save(conv);
            return ResponseEntity.ok("✅ Fichier uploadé");
        }).orElse(ResponseEntity.notFound().build());

    } catch (IOException e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Erreur : " + e.getMessage());
    }
}

    // 7️⃣ Étudiant dépose la convention signée
    @PostMapping("/{id}/upload-signee")
    public ResponseEntity<?> uploadSignee(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        System.out.println(">>> Appel endpoint uploadSignee() OK !");
        User current = getCurrentUser();
        if (current == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Non authentifié");

        try {
            Files.createDirectories(rootDir);
            String filename = UUID.randomUUID() + "_" + file.getOriginalFilename();
            Path path = rootDir.resolve(filename);
            Files.copy(file.getInputStream(), path, StandardCopyOption.REPLACE_EXISTING);

            return conventionRepository.findById(id).map(conv -> {
                if (!conv.getEtudiant().getId().equals(current.getId())) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Non autorisé");
                }
                conv.setCheminConventionSignee(filename);
                conv.setStatut(StatutConvention.SIGNEE_EN_ATTENTE_VALIDATION);
                conventionRepository.save(conv);
                return ResponseEntity.ok("📎 Convention signée déposée");
            }).orElse(ResponseEntity.notFound().build());

        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Erreur : " + e.getMessage());
        }
    }

    // 8️⃣ Télécharger la convention (admin → étudiant)
    @GetMapping("/{id}/download-admin")
    public ResponseEntity<?> downloadAdmin(@PathVariable Long id) {
        User current = getCurrentUser();
        if (current == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Non authentifié");

        return conventionRepository.findById(id).map(conv -> {
            if (!conv.getEtudiant().getId().equals(current.getId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Non autorisé");
            }
            return serveFile(conv.getCheminConventionAdmin());
        }).orElse(ResponseEntity.notFound().build());
    }

    // 9️⃣ Télécharger la convention signée (admin)
    @GetMapping("/{id}/download-signee")
    public ResponseEntity<?> downloadSignee(@PathVariable Long id) {
        if (!isAdmin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé");

        return conventionRepository.findById(id).map(conv -> serveFile(conv.getCheminConventionSignee()))
                .orElse(ResponseEntity.notFound().build());
    }

    private ResponseEntity<?> serveFile(String filename) {
    if (filename == null || filename.isBlank()) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Fichier introuvable");
    }
    try {
        Path path = rootDir.resolve(filename);
        if (!Files.exists(path)) return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Fichier introuvable");
        byte[] bytes = Files.readAllBytes(path);
        String contentType = Files.probeContentType(path);
        if (contentType == null) contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + path.getFileName() + "\"")
                .contentType(MediaType.parseMediaType(contentType))
                .body(bytes);
    } catch (IOException e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Erreur lecture: " + e.getMessage());
    }
}

    @GetMapping("/by-user/{id}/latest-status")
public ResponseEntity<?> getLatestConventionStatus(@PathVariable Long id) {
    Convention latestConvention = conventionRepository
        .findTopByEtudiantIdOrderByCreatedAtDesc(id);

    if (latestConvention == null) {
        return ResponseEntity.ok("AUCUNE");
    }

    if (latestConvention.getStatut() == StatutConvention.SIGNEE_VALIDEE) {
        return ResponseEntity.ok("OK");
    }

    return ResponseEntity.ok("BLOQUE");
}

@PutMapping("/{id}/valider-signee")
public ResponseEntity<?> validerSignee(@PathVariable Long id) {
    if (!isAdmin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé");

    return conventionRepository.findById(id).map(conv -> {
        conv.setStatut(StatutConvention.SIGNEE_VALIDEE);
        conventionRepository.save(conv);

        User etudiant = conv.getEtudiant();
        fcmTokenRepository.findByUser(etudiant).ifPresentOrElse(token -> {
            log.info("📌 [VALIDE-SIGNEE] Token user {} ({}): {}", etudiant.getId(), etudiant.getEmail(), mask(token.getToken()));
            try {
                notificationService.envoyerNotification(
                        token.getToken(),
                        "✅ Convention signée validée",
                        "Votre convention signée a été validée."
                );
                log.info("✅ [VALIDE-SIGNEE] Notification envoyée à {}", etudiant.getEmail());
            } catch (FirebaseMessagingException e) {
                log.error("❌ [VALIDE-SIGNEE] Erreur envoi notification à {}", etudiant.getEmail(), e);
            }
        }, () -> log.warn("⚠️ [VALIDE-SIGNEE] Aucun token FCM pour user {} ({})", etudiant.getId(), etudiant.getEmail()));

        return ResponseEntity.ok("✅ Convention signée validée");
    }).orElse(ResponseEntity.notFound().build());
}

@PutMapping("/{id}/rejeter-signee")
public ResponseEntity<?> rejeterSignee(@PathVariable Long id) {
    if (!isAdmin()) return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé");

    return conventionRepository.findById(id).map(conv -> {
        conv.setStatut(StatutConvention.SIGNEE_REJETEE);
        conventionRepository.save(conv);

        User etudiant = conv.getEtudiant();
        fcmTokenRepository.findByUser(etudiant).ifPresentOrElse(token -> {
            log.info("📌 [REJETER-SIGNEE] Token user {} ({}): {}", etudiant.getId(), etudiant.getEmail(), mask(token.getToken()));
            try {
                notificationService.envoyerNotification(
                        token.getToken(),
                        "❌ Convention signée rejetée",
                        "Votre convention signée a été rejetée. Merci de corriger."
                );
                log.info("✅ [REJETER-SIGNEE] Notification envoyée à {}", etudiant.getEmail());
            } catch (FirebaseMessagingException e) {
                log.error("❌ [REJETER-SIGNEE] Erreur envoi notification à {}", etudiant.getEmail(), e);
            }
        }, () -> log.warn("⚠️ [REJETER-SIGNEE] Aucun token FCM pour user {} ({})", etudiant.getId(), etudiant.getEmail()));

        return ResponseEntity.ok("❌ Convention signée rejetée");
    }).orElse(ResponseEntity.notFound().build());
}
}
