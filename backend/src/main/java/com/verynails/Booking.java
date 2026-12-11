package com.verynails;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name = "bookings")
public class Booking {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  public Long userId;
  public String serviceId;
  public String extras = "";          // es. "french:1,d3d:3,"
  public LocalDateTime startAt, endAt;   // endAt = fine arrotondata ai 30' (occupa l'agenda)
  public int minutes;                    // durata reale
  public int price;
  public boolean free;                // il servizio base è gratis (fidelity)
  public String status = "PENDING";   // PENDING (da confermare), BOOKED, DONE, CANCELLED, NOSHOW
  public LocalDateTime reminderClaimedAt;
  public LocalDateTime reminderSentAt;
}
