package com.verynails;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootApplication @EnableScheduling
public class Application {
  public static void main(String[] args) { SpringApplication.run(Application.class, args); }

  /** Crea/aggiorna l'account di Veronica (ADMIN) dalle variabili ADMIN_PHONE e ADMIN_PASSWORD. */
  @Bean CommandLineRunner admin(UserRepo users) {
    return x -> {
      String ph = System.getenv("ADMIN_PHONE"), pw = System.getenv("ADMIN_PASSWORD"), email = System.getenv("ADMIN_EMAIL");
      String passwordVersion = System.getenv().getOrDefault("ADMIN_PASSWORD_VERSION", "").trim();
      if (passwordVersion.length() > 128) throw new IllegalStateException("ADMIN_PASSWORD_VERSION deve contenere al massimo 128 caratteri");
      if (ph == null || pw == null) return;
      String p = ph.replaceAll("[^0-9+]", "");
      if (p.length() < 6 || pw.length() < 10) throw new IllegalStateException("ADMIN_PHONE deve avere almeno 6 cifre e ADMIN_PASSWORD almeno 10 caratteri");
      AppUser u = users.findByPhone(p).orElseGet(AppUser::new);
      boolean initializePassword = u.id == null || u.passwordHash == null || !"ADMIN".equals(u.role);
      boolean rotatePassword = !passwordVersion.isBlank() && !passwordVersion.equals(u.adminPasswordVersion);
      if (u.name == null) u.name = "Veronica";
      BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
      if (initializePassword || rotatePassword) {
        u.passwordHash = encoder.encode(pw);
        u.authVersion++;
        if (!passwordVersion.isBlank()) u.adminPasswordVersion = passwordVersion;
      }
      u.phone = p; u.role = "ADMIN";
      if ((initializePassword || rotatePassword) && email != null && !email.isBlank()) {
        String normalized = email.trim().toLowerCase();
        users.findByEmailIgnoreCase(normalized).filter(other -> !other.id.equals(u.id)).ifPresent(other -> {
          throw new IllegalStateException("ADMIN_EMAIL è già associata a un altro account");
        });
        u.email = normalized;
      }
      users.save(u);
    };
  }
}
