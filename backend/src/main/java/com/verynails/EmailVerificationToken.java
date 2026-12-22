package com.verynails;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity @Table(name = "email_verification_tokens")
public class EmailVerificationToken {
  @Id @Column(length = 64) public String tokenHash;
  public Long userId;
  public LocalDateTime expiresAt;
}
