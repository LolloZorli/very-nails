package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

public interface RescheduleRequestRepo extends JpaRepository<RescheduleRequest, Long> {
  List<RescheduleRequest> findByStatusOrderByCreatedAtAsc(String status);
  Optional<RescheduleRequest> findFirstByBookingIdAndStatusOrderByCreatedAtDesc(Long bookingId, String status);
  boolean existsByBookingIdAndStatus(Long bookingId, String status);
  void deleteByUserId(Long userId);
  @Modifying @Transactional
  @Query("update RescheduleRequest r set r.status = 'CANCELLED', r.reviewedAt = CURRENT_TIMESTAMP where r.bookingId = :bookingId and r.status = 'PENDING'")
  int cancelPendingForBooking(@Param("bookingId") Long bookingId);
}
