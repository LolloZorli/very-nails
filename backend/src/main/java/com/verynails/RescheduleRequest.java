package com.verynails;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name = "reschedule_requests")
public class RescheduleRequest {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  public Long bookingId;
  public Long userId;
  public LocalDateTime requestedStartAt;
  public String status = "PENDING";
  public LocalDateTime createdAt = LocalDateTime.now();
  public LocalDateTime reviewedAt;
}
