package com.verynails;

import java.util.List;

/** Listino, durate e orari. Per cambiare prezzi o orari basta modificare questo file. */
public final class Catalog {
  public record Item(String id, String group, String name, String note, int price, int minutes, int maxQty) {}

  public static final int GOAL = 5;                 // dopo 5 trattamenti il successivo è gratis
  // Appuntamenti feriali su orari fissi: 9, 11, 14, 16 e 18.
  public static final int OPEN = 9 * 60, LUNCH_START = 13 * 60, LUNCH_END = 14 * 60, CLOSE = 20 * 60, LAST_START = 18 * 60, STEP = 30;
  public static final List<Integer> APPOINTMENT_STARTS = List.of(9 * 60, 11 * 60, 14 * 60, 16 * 60, 18 * 60);

  public static final List<Item> SERVICES = List.of(
    new Item("ric-sm", "Ricostruzione", "Ricostruzione S/M", "Lunghezza da 1 a 4", 35, 90, 1),
    new Item("ric-l", "Ricostruzione", "Ricostruzione L", "Lunghezza da 4 a 5", 40, 90, 1),
    new Item("ric-xl", "Ricostruzione", "Ricostruzione XL", "Lunghezza da 5 in poi", 50, 90, 1),
    new Item("rit-sm", "Ritocco mensile", "Ritocco S/M", "Lunghezza da 1 a 4", 30, 70, 1),
    new Item("rit-l", "Ritocco mensile", "Ritocco L", "Lunghezza da 4 a 5", 35, 70, 1),
    new Item("rit-xl", "Ritocco mensile", "Ritocco XL", "Lunghezza da 5 in poi", 45, 70, 1),
    new Item("semi", "Altri servizi", "Semipermanente rinforzato", "", 20, 60, 1),
    new Item("mani", "Altri servizi", "Manicure", "", 5, 30, 1),
    new Item("smont", "Altri servizi", "Smontaggio + manicure", "", 10, 45, 1));

  public static final List<Item> EXTRAS = List.of(
    new Item("french", "Extra", "French", "", 5, 10, 1),
    new Item("bb-sup", "Extra", "Babyboomer in superficie", "", 5, 5, 1),
    new Item("bb-str", "Extra", "Babyboomer in struttura", "", 7, 5, 1),
    new Item("deco", "Extra", "Decorazioni su tutte le unghie", "Da 5 a 10 € in base alla complessità", 5, 30, 1),
    new Item("d3d", "Extra", "Decorazione 3D (fiore)", "2 € l'una", 2, 10, 10),
    new Item("swa", "Extra", "Swarovski", "Omaggio", 0, 5, 10));

  public static Item find(List<Item> list, String id) {
    return list.stream().filter(i -> i.id().equals(id)).findFirst().orElse(null);
  }
  /** Durata massima: la ricostruzione non supera mai 2 ore, il ritocco 1h20. */
  public static int cap(Item s) { return s.id().startsWith("ric") ? 120 : s.id().startsWith("rit") ? 80 : 999; }

  /** Durata riservata arrotondata allo slot operativo di 30 minuti. */
  public static int blocked(int minutes) { return (minutes + STEP - 1) / STEP * STEP; }

  /** Validità della griglia oraria storica, mantenuta per compatibilità con i dati già usati. */
  public static boolean withinOpeningHours(int startMinute, int minutes) {
    if (minutes <= 0) return false;
    int endMinute = startMinute + blocked(minutes);
    boolean morning = startMinute >= OPEN && startMinute < LUNCH_START && endMinute <= LUNCH_START;
    boolean afternoon = startMinute >= LUNCH_END && startMinute < 18 * 60 && endMinute <= 18 * 60;
    return morning || afternoon;
  }

  /** Regole correnti: partenze fisse e fine entro le 13:00 o le 20:00. */
  public static boolean withinAppointmentHours(int startMinute, int minutes) {
    if (minutes <= 0 || !APPOINTMENT_STARTS.contains(startMinute)) return false;
    int endMinute = startMinute + blocked(minutes);
    boolean morning = startMinute < LUNCH_START && endMinute <= LUNCH_START;
    boolean afternoon = startMinute >= LUNCH_END && endMinute <= CLOSE;
    return morning || afternoon;
  }

  private Catalog() {}
}
