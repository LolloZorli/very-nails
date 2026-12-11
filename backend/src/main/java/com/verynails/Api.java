package com.verynails;

import com.verynails.Catalog.Item;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.*;

@RestController @RequestMapping("/api")
public class Api {
  public record Reg(String name, String phone, String email, String password) {}
  public record Login(String identifier, String phone, String password) {}
  public record PasswordForgot(String email) {}
  public record PasswordReset(String token, String password) {}
  public record PasswordChange(String currentPassword, String newPassword) {}
  public record Edit(String start, Integer minutes) {}
  public record Book(String serviceId, Map<String, Integer> extras, String start) {}
  public record UserView(Long id, String name, String phone, String email, String role, int stamps, int goal, int freeUsed, int totalVisits, boolean freeEligible) {}
  public record BookingView(Long id, String service, String extras, String start, String end, int minutes, int price, boolean free, String status, String customer, String phone) {}
  public record CustomerProfileView(UserView customer, String notes, List<BookingView> bookings) {}

  private static final ZoneId ROME = ZoneId.of("Europe/Rome");
  private final UserRepo users; private final BookingRepo bookings; private final ClosedDateRepo closedDates; private final PasswordResetTokenRepo resetTokens; private final Security sec; private final JdbcTemplate jdbc; private final Notifier notifier; private final AuthRateLimiter rateLimiter;
  @org.springframework.beans.factory.annotation.Value("${app.store.name}") private String storeName;
  @org.springframework.beans.factory.annotation.Value("${app.store.address}") private String storeAddress;
  @org.springframework.beans.factory.annotation.Value("${app.store.phone}") private String storePhone;
  @org.springframework.beans.factory.annotation.Value("${app.store.email}") private String storeEmail;
  @org.springframework.beans.factory.annotation.Value("${app.store.cancellation}") private String cancellationPolicy;
  @org.springframework.beans.factory.annotation.Value("${app.store.privacy}") private String privacyUrl;
  @org.springframework.beans.factory.annotation.Value("${app.frontend.url}") private String frontendUrl;
  private final BCryptPasswordEncoder enc = new BCryptPasswordEncoder();
  private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();

  public Api(UserRepo users, BookingRepo bookings, ClosedDateRepo closedDates, PasswordResetTokenRepo resetTokens, Security sec, JdbcTemplate jdbc, Notifier notifier, AuthRateLimiter rateLimiter) {
    this.users = users; this.bookings = bookings; this.closedDates = closedDates; this.resetTokens = resetTokens; this.sec = sec; this.jdbc = jdbc; this.notifier = notifier; this.rateLimiter = rateLimiter;
  }

  private static ResponseStatusException err(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
  private static String phone(String p) { return p == null ? "" : p.replaceAll("[^0-9+]", ""); }
  private static void admin(AppUser u) { if (!"ADMIN".equals(u.role)) throw err(FORBIDDEN, "Solo per il negozio"); }
  private boolean freeEligible(AppUser u) {
    return u.stamps >= Catalog.GOAL && !bookings.existsByUserIdAndFreeAndStatusIn(u.id, true, List.of("PENDING", "BOOKED"));
  }

  private UserView view(AppUser u) { return new UserView(u.id, u.name, u.phone, u.email, u.role, u.stamps, Catalog.GOAL, u.freeUsed, u.totalVisits, freeEligible(u)); }

  private void lockBookingWrites() {
    jdbc.queryForList("select 1 from (select pg_advisory_xact_lock(42)) t");
  }

  private static LocalDate parseDate(String value) {
    try { return LocalDate.parse(value); }
    catch (RuntimeException e) { throw err(BAD_REQUEST, "Data non valida"); }
  }

  private BookingView view(Booking b) {
    AppUser c = users.findById(b.userId).orElse(null);
    Item s = Catalog.find(Catalog.SERVICES, b.serviceId);
    String ex = Arrays.stream(b.extras.split(",")).filter(x -> !x.isBlank()).map(x -> {
      String[] p = x.split(":"); Item i = Catalog.find(Catalog.EXTRAS, p[0]);
      return (i == null ? p[0] : i.name()) + (p[1].equals("1") ? "" : " ×" + p[1]);
    }).collect(Collectors.joining(", "));
    return new BookingView(b.id, s == null ? b.serviceId : s.name(), ex, b.startAt.atZone(ROME).toOffsetDateTime().toString(), b.startAt.plusMinutes(b.minutes).atZone(ROME).toOffsetDateTime().toString(), b.minutes, b.price, b.free, b.status,
      c == null ? "" : c.name, c == null ? "" : c.phone);
  }

  // ---------- accesso ----------
  @PostMapping("/auth/register")
  public Map<String, Object> register(@RequestBody Reg r) {
    rateLimiter.check("register", r == null ? "" : (r.phone() == null ? r.email() : phone(r.phone())), 5, Duration.ofHours(1), "Troppi tentativi di registrazione. Riprova tra un'ora.");
    if (r == null) throw err(BAD_REQUEST, "Inserisci i dati per creare l'account");
    String ph = phone(r.phone());
    if (r.name() == null || r.name().isBlank() || ph.length() < 6 || r.password() == null || r.password().length() < 10 || r.email() == null || !r.email().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
      throw err(BAD_REQUEST, "Inserisci nome, telefono, un'email valida e una password di almeno 10 caratteri");
    if (users.findByPhone(ph).isPresent()) throw err(CONFLICT, "Questo numero è già registrato: accedi");
    if (users.findByEmailIgnoreCase(r.email().trim()).isPresent()) throw err(CONFLICT, "Questa email è già registrata");
    AppUser u = new AppUser(); u.name = r.name().trim(); u.phone = ph; u.email = r.email().trim().toLowerCase(); u.passwordHash = enc.encode(r.password());
    users.save(u);
    return Map.of("token", sec.token(u), "user", view(u));
  }

  @PostMapping("/auth/login")
  public Map<String, Object> login(@RequestBody Login r) {
    if (r == null) throw err(BAD_REQUEST, "Inserisci telefono o email e password");
    String rawIdentifier = r.identifier() == null ? r.phone() : r.identifier();
    String identifier = rawIdentifier == null ? "" : rawIdentifier.trim();
    rateLimiter.check("login", identifier.contains("@") ? identifier : phone(identifier), 10, Duration.ofMinutes(15), "Troppi tentativi. Riprova tra 15 minuti.");
    AppUser u = identifier.contains("@")
      ? users.findByEmailIgnoreCase(identifier).orElse(null)
      : users.findByPhone(phone(identifier)).orElse(null);
    if (u == null || r.password() == null || !enc.matches(r.password(), u.passwordHash)) throw err(UNAUTHORIZED, "Telefono o password errati");
    return Map.of("token", sec.token(u), "user", view(u));
  }

  @PostMapping("/auth/password/forgot") @Transactional
  public Map<String, Boolean> forgotPassword(@RequestBody PasswordForgot request) {
    String email = request == null || request.email() == null ? "" : request.email().trim().toLowerCase();
    rateLimiter.check("password-forgot", email, 3, Duration.ofMinutes(30), "Troppe richieste. Riprova tra 30 minuti.");
    LocalDateTime now = LocalDateTime.now(ROME);
    resetTokens.deleteByExpiresAtBefore(now);
    users.findByEmailIgnoreCase(email).ifPresent(u -> {
      resetTokens.deleteByUserId(u.id);
      byte[] raw = new byte[32]; RANDOM.nextBytes(raw);
      String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
      PasswordResetToken saved = new PasswordResetToken(); saved.tokenHash = tokenHash(token); saved.userId = u.id; saved.expiresAt = now.plusMinutes(30);
      resetTokens.save(saved);
      notifier.passwordReset(u.email, u.name, frontendUrl + "/?reset=" + token);
    });
    // Same response whether or not an account exists, to avoid email enumeration.
    return Map.of("ok", true);
  }

  @PostMapping("/auth/password/reset") @Transactional
  public Map<String, Boolean> resetPassword(@RequestBody PasswordReset request) {
    rateLimiter.check("password-reset", request == null ? "" : request.token(), 8, Duration.ofHours(1), "Troppi tentativi. Richiedi un nuovo link di recupero.");
    if (request == null || request.password() == null || request.password().length() < 10)
      throw err(BAD_REQUEST, "La password deve avere almeno 10 caratteri");
    if (request.token() == null || request.token().isBlank()) throw err(BAD_REQUEST, "Link di recupero non valido o scaduto");
    PasswordResetToken token = resetTokens.findByTokenHashAndExpiresAtAfter(tokenHash(request.token()), LocalDateTime.now(ROME))
      .orElseThrow(() -> err(BAD_REQUEST, "Link di recupero non valido o scaduto"));
    AppUser user = users.findById(token.userId).orElseThrow(() -> err(BAD_REQUEST, "Link di recupero non valido o scaduto"));
    user.passwordHash = enc.encode(request.password()); user.authVersion++; users.save(user);
    resetTokens.deleteByUserId(user.id);
    return Map.of("ok", true);
  }

  private static String tokenHash(String token) {
    try { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
    catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }

  @GetMapping("/catalog")
  public Map<String, Object> catalog() { return Map.of("services", Catalog.SERVICES, "extras", Catalog.EXTRAS, "goal", Catalog.GOAL); }

  @GetMapping("/me")
  public UserView me(@RequestAttribute("user") AppUser u) { return view(u); }

  @PutMapping("/me/password")
  public Map<String, Object> changePassword(@RequestAttribute("user") AppUser u, @RequestBody PasswordChange p) {
    if (p == null) throw err(BAD_REQUEST, "Inserisci la password attuale e quella nuova");
    if (p.currentPassword() == null || !enc.matches(p.currentPassword(), u.passwordHash)) throw err(UNAUTHORIZED, "La password attuale non è corretta");
    if (p.newPassword() == null || p.newPassword().length() < 10) throw err(BAD_REQUEST, "La nuova password deve avere almeno 10 caratteri");
    u.passwordHash = enc.encode(p.newPassword()); u.authVersion++; users.save(u);
    return Map.of("ok", true, "token", sec.token(u));
  }

  @PutMapping("/me/email")
  public UserView changeEmail(@RequestAttribute("user") AppUser u, @RequestBody Map<String, String> body) {
    if (body == null) throw err(BAD_REQUEST, "Inserisci un indirizzo email valido");
    String email = body.getOrDefault("email", "").trim().toLowerCase();
    if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw err(BAD_REQUEST, "Inserisci un indirizzo email valido");
    if (users.findByEmailIgnoreCase(email).filter(other -> !other.id.equals(u.id)).isPresent()) throw err(CONFLICT, "Questa email è già associata a un account");
    u.email = email; return view(users.save(u));
  }

  @GetMapping("/store")
  public Map<String, String> store() {
    return Map.of("name", storeName, "address", storeAddress, "phone", storePhone, "email", storeEmail, "cancellation", cancellationPolicy, "privacy", privacyUrl);
  }

  // ---------- prenotazioni ----------
  private static boolean active(Booking b) { return b.status.equals("BOOKED") || b.status.equals("PENDING"); }

  private List<String> freeSlots(LocalDate d, int minutes) {
    return freeSlots(d, minutes, null);
  }

  private List<String> freeSlots(LocalDate d, int minutes, Long ignoreBookingId) {
    List<String> out = new ArrayList<>();
    if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY || minutes <= 0 || closedDates.existsById(d)) return out;
    var busy = bookings.findByStartAtBetweenOrderByStartAt(d.atStartOfDay(), d.plusDays(1).atStartOfDay()).stream()
      .filter(b -> !Objects.equals(b.id, ignoreBookingId))
      .filter(Api::active).toList();
    LocalDateTime now = LocalDateTime.now(ROME);
    for (int m = Catalog.OPEN; m <= Catalog.LAST_START; m += Catalog.STEP) {
      if (!Catalog.withinOpeningHours(m, minutes)) continue;
      LocalDateTime s = d.atStartOfDay().plusMinutes(m), e = s.plusMinutes(Catalog.blocked(minutes));
      if (s.isBefore(now)) continue;
      if (busy.stream().noneMatch(b -> b.startAt.isBefore(e) && b.endAt.isAfter(s))) out.add(s.toLocalTime().toString());
    }
    return out;
  }

  @GetMapping("/slots")
  public List<String> slots(@RequestParam String date, @RequestParam int minutes) {
    if (minutes < 5 || minutes > 480) throw err(BAD_REQUEST, "La durata deve essere tra 5 e 480 minuti");
    return freeSlots(parseDate(date), minutes);
  }

  @PostMapping("/bookings") @Transactional
  public BookingView create(@RequestAttribute("user") AppUser u, @RequestBody Book b) {
    if (b == null || b.serviceId() == null || b.start() == null) throw err(BAD_REQUEST, "Seleziona un servizio e un orario");
    lockBookingWrites(); // evita doppie prenotazioni concorrenti
    Item s = Catalog.find(Catalog.SERVICES, b.serviceId());
    if (s == null) throw err(BAD_REQUEST, "Servizio non valido");
    int min = s.minutes(), price = s.price();
    StringBuilder ex = new StringBuilder();
    if (b.extras() != null) for (var e : b.extras().entrySet()) {
      Item x = Catalog.find(Catalog.EXTRAS, e.getKey());
      if (x != null && x.price() == 0 && e.getValue() != null && e.getValue() > 0 && x.note().toLowerCase().contains("prezzo da definire"))
        throw err(BAD_REQUEST, "Questo extra non è prenotabile online finché non viene definito il prezzo");
      int q = (x == null || e.getValue() == null) ? 0 : Math.min(e.getValue(), x.maxQty());
      if (q <= 0) continue;
      min += x.minutes() * q; price += x.price() * q; ex.append(x.id()).append(':').append(q).append(',');
    }
    min = Math.min(min, Catalog.cap(s));
    LocalDateTime start;
    try { start = LocalDateTime.parse(b.start()); } catch (Exception e) { throw err(BAD_REQUEST, "Data non valida"); }
    if (!freeSlots(start.toLocalDate(), min).contains(start.toLocalTime().toString()))
      throw err(CONFLICT, "Quell'orario non è più disponibile, sceglierne un altro");
    boolean free = freeEligible(u);
    if (free) price -= s.price();
    Booking k = new Booking();
    k.userId = u.id; k.serviceId = s.id(); k.extras = ex.toString(); k.startAt = start; k.minutes = min; k.endAt = start.plusMinutes(Catalog.blocked(min)); k.price = price; k.free = free;
    Booking saved = bookings.save(k);
    notifier.booking(u.email, u.name, s.name() + " · " + start.atZone(ROME).toOffsetDateTime() + " · " + price + " €");
    return view(saved);
  }

  @GetMapping("/bookings/mine")
  public List<BookingView> mine(@RequestAttribute("user") AppUser u) {
    return bookings.findByUserIdOrderByStartAtDesc(u.id).stream().map(this::view).toList();
  }

  @DeleteMapping("/bookings/{id}") @Transactional
  public Map<String, Boolean> cancel(@RequestAttribute("user") AppUser u, @PathVariable Long id) {
    lockBookingWrites();
    Booking k = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!k.userId.equals(u.id) && !"ADMIN".equals(u.role)) throw err(FORBIDDEN, "Non consentito");
    if (!active(k)) throw err(CONFLICT, "Prenotazione già chiusa");
    k.status = "CANCELLED";
    users.findById(k.userId).ifPresent(c -> notifier.update(c.email, c.name, "Prenotazione annullata", k.serviceId + " · " + k.startAt.atZone(ROME).toOffsetDateTime()));
    return Map.of("ok", true);
  }

  // ---------- area negozio ----------
  @GetMapping("/admin/agenda")
  public List<BookingView> agenda(@RequestAttribute("user") AppUser a, @RequestParam String date) {
    admin(a); LocalDate d = parseDate(date);
    return bookings.findByStartAtBetweenOrderByStartAt(d.atStartOfDay(), d.plusDays(1).atStartOfDay()).stream().map(this::view).toList();
  }

  @GetMapping("/admin/customers")
  public List<UserView> customers(@RequestAttribute("user") AppUser a, @RequestParam(defaultValue = "") String q) {
    admin(a);
    String term = q == null ? "" : q.trim().substring(0, Math.min(q.trim().length(), 100));
    return users.searchClients(term, org.springframework.data.domain.PageRequest.of(0, 100)).stream().map(this::view).toList();
  }

  @GetMapping("/admin/customers/{id}")
  public CustomerProfileView customer(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a);
    AppUser customer = users.findById(id).filter(u -> "CLIENT".equals(u.role)).orElseThrow(() -> err(NOT_FOUND, "Cliente non trovato"));
    List<BookingView> history = bookings.findByUserIdOrderByStartAtDesc(customer.id).stream().map(this::view).toList();
    return new CustomerProfileView(view(customer), customer.adminNotes == null ? "" : customer.adminNotes, history);
  }

  @PutMapping("/admin/customers/{id}/notes")
  public Map<String, Boolean> updateCustomerNotes(@RequestAttribute("user") AppUser a, @PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
    admin(a);
    AppUser customer = users.findById(id).filter(u -> "CLIENT".equals(u.role)).orElseThrow(() -> err(NOT_FOUND, "Cliente non trovato"));
    String notes = body == null ? "" : body.getOrDefault("notes", "");
    if (notes.length() > 4000) throw err(BAD_REQUEST, "Le note non possono superare 4000 caratteri");
    customer.adminNotes = notes.trim(); users.save(customer);
    return Map.of("ok", true);
  }

  @GetMapping("/admin/pending")
  public List<BookingView> pending(@RequestAttribute("user") AppUser a) {
    admin(a);
    return bookings.findByStatusOrderByStartAt("PENDING").stream().map(this::view).toList();
  }

  @GetMapping("/admin/closures")
  public List<Map<String, String>> closures(@RequestAttribute("user") AppUser a) {
    admin(a); return closedDates.findAll().stream().sorted(Comparator.comparing(c -> c.date)).map(c -> Map.of("date", c.date.toString(), "note", c.note)).toList();
  }

  @PutMapping("/admin/closures/{date}")
  public Map<String, Boolean> closeDate(@RequestAttribute("user") AppUser a, @PathVariable String date, @RequestBody(required = false) Map<String, String> body) {
    admin(a); LocalDate d = parseDate(date); ClosedDate c = new ClosedDate(); c.date = d;
    c.note = body == null || body.getOrDefault("note", "").isBlank() ? "Chiusura" : body.get("note").trim(); closedDates.save(c); return Map.of("ok", true);
  }

  @DeleteMapping("/admin/closures/{date}")
  public Map<String, Boolean> reopenDate(@RequestAttribute("user") AppUser a, @PathVariable String date) {
    admin(a); closedDates.deleteById(parseDate(date)); return Map.of("ok", true);
  }

  /** Conferma una richiesta (o sposta/ridimensiona una prenotazione): orario e durata si possono cambiare. */
  @PostMapping("/admin/bookings/{id}/confirm") @Transactional
  public Map<String, Boolean> confirm(@RequestAttribute("user") AppUser a, @PathVariable Long id, @RequestBody(required = false) Edit e) {
    admin(a);
    lockBookingWrites();
    Booking k = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!active(k)) throw err(CONFLICT, "Prenotazione già chiusa");
    LocalDateTime start = k.startAt; int min = k.minutes;
    try {
      if (e != null && e.start() != null && !e.start().isBlank()) start = LocalDateTime.parse(e.start());
    } catch (Exception ex) { throw err(BAD_REQUEST, "Data non valida"); }
    if (e != null && e.minutes() != null) {
      if (e.minutes() < 5 || e.minutes() > 480) throw err(BAD_REQUEST, "La durata deve essere tra 5 e 480 minuti");
      min = e.minutes();
    }
    final LocalDateTime fs = start;
    if (!freeSlots(fs.toLocalDate(), min, k.id).contains(fs.toLocalTime().toString()))
      throw err(CONFLICT, "Orario non disponibile: verifica orari di apertura, chiusure e sovrapposizioni");
    final LocalDateTime fe = start.plusMinutes(Catalog.blocked(min));
    k.startAt = fs; k.minutes = min; k.endAt = fe; k.status = "BOOKED";
    final int fmin = min;
    users.findById(k.userId).ifPresent(c -> notifier.update(c.email, c.name, "Prenotazione confermata", k.serviceId + " · " + fs.atZone(ROME).toOffsetDateTime() + " · " + fmin + " min"));
    return Map.of("ok", true);
  }

  /** Trattamento eseguito: aggiunge il timbro (o consuma il gratis). */
  @PostMapping("/admin/bookings/{id}/done") @Transactional
  public Map<String, Boolean> done(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a);
    lockBookingWrites();
    Booking k = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!k.status.equals("BOOKED")) throw err(CONFLICT, "Prenotazione già chiusa");
    AppUser c = users.findById(k.userId).orElseThrow();
    if (k.free) { c.stamps = 0; c.freeUsed++; } else c.stamps = Math.min(c.stamps + 1, Catalog.GOAL);
    c.totalVisits++; k.status = "DONE";
    return Map.of("ok", true);
  }

  @PostMapping("/admin/bookings/{id}/noshow") @Transactional
  public Map<String, Boolean> noshow(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a);
    lockBookingWrites();
    Booking k = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!k.status.equals("BOOKED")) throw err(CONFLICT, "Puoi segnare come non presentata solo una prenotazione confermata");
    k.status = "NOSHOW";
    return Map.of("ok", true);
  }
}
