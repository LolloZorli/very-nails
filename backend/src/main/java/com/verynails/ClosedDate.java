package com.verynails;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity @Table(name = "closed_dates")
public class ClosedDate {
  @Id public LocalDate date;
  public String note = "Chiusura";
}
