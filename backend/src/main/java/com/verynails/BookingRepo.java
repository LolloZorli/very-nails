package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface BookingRepo extends JpaRepository<Booking, Long> {
  List<Booking> findByUserIdOrderByStartAtDesc(Long userId);
  List<Booking> findByStartAtBetweenOrderByStartAt(LocalDateTime from, LocalDateTime to);
  List<Booking> findByStatusOrderByStartAt(String status);
  boolean existsByUserIdAndFreeAndStatusIn(Long userId, boolean free, Collection<String> statuses);
  boolean existsByUserIdAndStatusInAndStartAtAfter(Long userId, Collection<String> statuses, LocalDateTime after);
  List<Booking> findByStatusAndStartAtBetweenAndReminderSentAtIsNullOrderByStartAt(String status, LocalDateTime from, LocalDateTime to);
  @Modifying @Transactional
  @Query(value = "update bookings set reminder_claimed_at = :now where id = :id and status = 'BOOKED' and reminder_sent_at is null and (reminder_claimed_at is null or reminder_claimed_at < :stale)", nativeQuery = true)
  int claimReminder(@Param("id") Long id, @Param("now") LocalDateTime now, @Param("stale") LocalDateTime stale);
  @Modifying @Transactional
  @Query(value = "update bookings set reminder_sent_at = :now where id = :id and reminder_sent_at is null", nativeQuery = true)
  int markReminderSent(@Param("id") Long id, @Param("now") LocalDateTime now);
  @Modifying @Transactional
  @Query(value = "update bookings set reminder_claimed_at = null where id = :id and reminder_sent_at is null", nativeQuery = true)
  int releaseReminder(@Param("id") Long id);
}
