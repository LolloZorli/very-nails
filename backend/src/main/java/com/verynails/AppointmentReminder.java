package com.verynails;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Sends one email reminder approximately 24 hours before each confirmed appointment. */
@Component
public class AppointmentReminder {
  private static final ZoneId ROME = ZoneId.of("Europe/Rome");
  private final BookingRepo bookings;
  private final UserRepo users;
  private final Notifier notifier;

  public AppointmentReminder(BookingRepo bookings, UserRepo users, Notifier notifier) {
    this.bookings = bookings; this.users = users; this.notifier = notifier;
  }

  @Scheduled(fixedDelayString = "${app.reminders.interval-ms:900000}", initialDelayString = "${app.reminders.initial-delay-ms:60000}")
  public void sendDueReminders() {
    LocalDateTime now = LocalDateTime.now(ROME);
    var due = bookings.findByStatusAndStartAtBetweenAndReminderSentAtIsNullOrderByStartAt("BOOKED", now.plusHours(23), now.plusHours(24));
    for (Booking booking : due) {
      if (bookings.claimReminder(booking.id, now, now.minus(Duration.ofMinutes(15))) == 0) continue;
      try {
        AppUser customer = users.findById(booking.userId).orElse(null);
        if (customer == null || customer.email == null || customer.email.isBlank()) {
          bookings.releaseReminder(booking.id);
          continue;
        }
        String details = booking.startAt.atZone(ROME).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM 'alle' HH:mm", java.util.Locale.ITALIAN));
        if (notifier.reminder(customer.email, customer.name, details)) bookings.markReminderSent(booking.id, LocalDateTime.now(ROME));
        else bookings.releaseReminder(booking.id);
      } catch (RuntimeException e) {
        bookings.releaseReminder(booking.id);
        System.err.println("Promemoria appuntamento non inviato (" + e.getClass().getSimpleName() + ").");
      }
    }
  }
}
