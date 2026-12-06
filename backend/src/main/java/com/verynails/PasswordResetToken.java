package com.verynails;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity @Table(name = "password_reset_tokens")
public class PasswordResetToken {
  @Id @Column(length = 64) public String tokenHash;
  public Long userId;
  public LocalDateTime expiresAt;
}
