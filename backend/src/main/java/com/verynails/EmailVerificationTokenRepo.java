package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.Optional;

public interface EmailVerificationTokenRepo extends JpaRepository<EmailVerificationToken, String> {
  Optional<EmailVerificationToken> findByTokenHashAndExpiresAtAfter(String tokenHash, LocalDateTime now);
  void deleteByUserId(Long userId);
  void deleteByExpiresAtBefore(LocalDateTime now);
}
