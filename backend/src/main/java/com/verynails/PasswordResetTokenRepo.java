package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.Optional;

public interface PasswordResetTokenRepo extends JpaRepository<PasswordResetToken, String> {
  Optional<PasswordResetToken> findByTokenHashAndExpiresAtAfter(String tokenHash, LocalDateTime now);
  void deleteByUserId(Long userId);
  void deleteByExpiresAtBefore(LocalDateTime now);
}
