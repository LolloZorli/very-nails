package com.verynails;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BookingTest {
  @Test
  void newCustomerBookingsWaitForAdminConfirmation() {
    assertEquals("PENDING", new Booking().status);
  }
}
