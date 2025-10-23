package com.pfe.gestionstages.controller;

import com.pfe.gestionstages.model.FcmToken;
import com.pfe.gestionstages.model.User;
import com.pfe.gestionstages.repository.FcmTokenRepository;
import com.pfe.gestionstages.repository.UserRepository;
import lombok.RequiredArgsConstructor;

import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication; // ✅ bon import
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class FcmTokenController {

  private static final Logger log = LoggerFactory.getLogger(FcmTokenController.class);

  private final FcmTokenRepository fcmTokenRepository;
  private final UserRepository userRepository;

@PostMapping("/{userId}/fcm-token")
@PreAuthorize("hasAnyRole('ETUDIANT','ADMIN')")
public ResponseEntity<?> saveToken(
    @PathVariable Long userId,
    @RequestBody Map<String, String> body,
    Authentication auth) {

  if (auth == null || !(auth.getPrincipal() instanceof User current)) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Non authentifié");
  }
  String token = body.get("token");
  if (token == null || token.isBlank()) {
    return ResponseEntity.badRequest().body("Token manquant");
  }
  boolean isAdmin = "ADMIN".equals(current.getRole().name());
  if (!isAdmin && !current.getId().equals(userId)) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Non autorisé");
  }

  User user = userRepository.findById(userId)
      .orElse(null);
  if (user == null) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Utilisateur introuvable");
  }

  // 🔎 1) si ce user a déjà un enregistrement → update
  var byUser = fcmTokenRepository.findByUser(user);
  if (byUser.isPresent()) {
    byUser.get().setToken(token);
    fcmTokenRepository.save(byUser.get());
    return ResponseEntity.ok("OK");
  }

  // 🔎 2) si ce token existe pour un autre user → ré-assigner
  var byToken = fcmTokenRepository.findByToken(token); // ➜ ajoute ce finder dans ton repo
  if (byToken.isPresent()) {
    var entity = byToken.get();
    entity.setUser(user);
    fcmTokenRepository.save(entity);
    return ResponseEntity.ok("OK");
  }

  // 🆕 3) sinon créer
  fcmTokenRepository.save(new FcmToken(null, token, user));
  return ResponseEntity.ok("OK");
}
}