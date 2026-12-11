package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepo extends JpaRepository<AppUser, Long> {
  Optional<AppUser> findByPhone(String phone);
  Optional<AppUser> findByEmailIgnoreCase(String email);
  Optional<AppUser> findFirstByRoleOrderByIdAsc(String role);
  List<AppUser> findByRoleOrderByNameAsc(String role);
  @Query("select u from AppUser u where u.role = 'CLIENT' and (:term = '' or lower(u.name) like lower(concat('%', :term, '%')) or lower(u.phone) like lower(concat('%', :term, '%')) or lower(u.email) like lower(concat('%', :term, '%'))) order by u.name")
  List<AppUser> searchClients(@Param("term") String term, Pageable page);
}
