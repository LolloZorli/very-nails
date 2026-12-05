package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepo extends JpaRepository<AppUser, Long> {
  Optional<AppUser> findByPhone(String phone);
  Optional<AppUser> findByEmailIgnoreCase(String email);
}
