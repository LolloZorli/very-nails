package com.verynails;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;

/** PostgreSQL-backed limits survive restarts and work across backend instances. */
@Component
public class AuthRateLimiter {
  private static final ZoneId ROME = ZoneId.of("Europe/Rome");
  private final JdbcTemplate jdbc;
  private final TransactionTemplate independentTransaction;
  private final AtomicInteger cleanupCounter = new AtomicInteger();

  public AuthRateLimiter(JdbcTemplate jdbc, PlatformTransactionManager transactions) {
    this.jdbc = jdbc;
    this.independentTransaction = new TransactionTemplate(transactions);
    this.independentTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  public void check(String action, String identity, int maximum, Duration window, String message) {
    String normalized = identity == null ? "" : identity.trim().toLowerCase();
    String hash = hash(action + ":" + normalized);
    LocalDateTime now = LocalDateTime.now(ROME);
    int attempts = independentTransaction.execute(status -> jdbc.queryForObject("""
      INSERT INTO auth_rate_limits(bucket_hash, window_started_at, attempts)
      VALUES (?, ?, 1)
      ON CONFLICT (bucket_hash) DO UPDATE SET
        attempts = CASE WHEN auth_rate_limits.window_started_at <= ? THEN 1 ELSE auth_rate_limits.attempts + 1 END,
        window_started_at = CASE WHEN auth_rate_limits.window_started_at <= ? THEN EXCLUDED.window_started_at ELSE auth_rate_limits.window_started_at END
      RETURNING attempts
      """, Integer.class, hash, now, now.minus(window), now.minus(window)));
    if (cleanupCounter.incrementAndGet() % 100 == 0)
      jdbc.update("delete from auth_rate_limits where window_started_at < ?", now.minus(Duration.ofDays(2)));
    if (attempts > maximum) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, message);
  }

  public void clear(String action, String identity) {
    String normalized = identity == null ? "" : identity.trim().toLowerCase();
    jdbc.update("delete from auth_rate_limits where bucket_hash = ?", hash(action + ":" + normalized));
  }

  private static String hash(String value) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
    catch (Exception e) { throw new IllegalStateException("SHA-256 non disponibile", e); }
  }
}
