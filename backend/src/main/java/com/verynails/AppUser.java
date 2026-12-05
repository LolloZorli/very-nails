package com.verynails;

import jakarta.persistence.*;

@Entity @Table(name = "users")
public class AppUser {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  public String name;
  @Column(unique = true) public String phone;
  @Column(unique = true) public String email;
  public String passwordHash;
  public String role = "CLIENT";
  public int stamps;      // timbri nel ciclo corrente
  public int freeUsed;    // trattamenti gratis già usati
  public int totalVisits;
}
