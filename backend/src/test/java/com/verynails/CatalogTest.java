package com.verynails;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogTest {
  @Test
  void findsServicesAndExtrasById() {
    assertEquals("Ricostruzione S/M", Catalog.find(Catalog.SERVICES, "ric-sm").name());
    assertEquals("French", Catalog.find(Catalog.EXTRAS, "french").name());
    assertNull(Catalog.find(Catalog.SERVICES, "missing"));
  }

  @Test
  void capsReconstructionAndRetouchDurations() {
    assertEquals(120, Catalog.cap(Catalog.find(Catalog.SERVICES, "ric-sm")));
    assertEquals(80, Catalog.cap(Catalog.find(Catalog.SERVICES, "rit-sm")));
    assertEquals(999, Catalog.cap(Catalog.find(Catalog.SERVICES, "mani")));
  }

  @Test
  void roundsBlockedDurationUpToNextThirtyMinuteSlot() {
    assertEquals(30, Catalog.blocked(1));
    assertEquals(30, Catalog.blocked(30));
    assertEquals(60, Catalog.blocked(31));
  }

  @Test
  void keepsTheWholeAppointmentInsideOpeningHoursAndLunchBreak() {
    assertTrue(Catalog.withinOpeningHours(12 * 60 + 30, 30));
    assertFalse(Catalog.withinOpeningHours(12 * 60 + 30, 31));
    assertFalse(Catalog.withinOpeningHours(13 * 60, 30));
    assertTrue(Catalog.withinOpeningHours(17 * 60 + 30, 30));
    assertFalse(Catalog.withinOpeningHours(17 * 60 + 30, 31));
    assertFalse(Catalog.withinOpeningHours(18 * 60, 5));
  }
}
