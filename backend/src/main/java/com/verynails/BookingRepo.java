package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface BookingRepo extends JpaRepository<Booking, Long> {
  List<Booking> findByUserIdOrderByStartAtDesc(Long userId);
  List<Booking> findByStartAtBetweenOrderByStartAt(LocalDateTime from, LocalDateTime to);
  List<Booking> findByStatusOrderByStartAt(String status);
  boolean existsByUserIdAndFreeAndStatusIn(Long userId, boolean free, Collection<String> statuses);
}
