package com.verynails;

import com.verynails.Catalog.Item;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;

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
  public record EmailToken(String token) {}
  public record EmailAddress(String email) {}
  public record PasswordChange(String currentPassword, String newPassword) {}
  public record AccountDelete(String currentPassword) {}
  public record Edit(String start, Integer minutes) {}
  public record Book(String serviceId, Map<String, Integer> extras, String start) {}
  public record AdminBook(Long customerId, String serviceId, Map<String, Integer> extras, String start) {}
  public record Swap(Long firstId, Long secondId) {}
  public record Reschedule(String start) {}
  public record UserView(Long id, String name, String phone, String email, String role, int stamps, int goal, int freeUsed, int totalVisits, boolean freeEligible, boolean emailVerified) {}
  public record BookingView(Long id, String service, String extras, String start, String end, int minutes, int price, boolean free, String status, String customer, String phone, String rescheduleStatus, String requestedStart) {}
  public record CustomerProfileView(UserView customer, String notes, List<BookingView> bookings) {}
  public record RescheduleView(Long id, Long bookingId, String customer, String phone, String service, String currentStart, String requestedStart) {}
  public record ServiceReport(String service, long appointments, int revenue) {}
  public record ReportView(String from, String to, long total, long confirmed, long completed, long pending, long cancelled, long noShow, long free, int revenue, long averageTicket, List<ServiceReport> services) {}

  private static final ZoneId ROME = ZoneId.of("Europe/Rome");
  private final UserRepo users; private final BookingRepo bookings; private final ClosedDateRepo closedDates; private final PasswordResetTokenRepo resetTokens; private final EmailVerificationTokenRepo verificationTokens; private final RescheduleRequestRepo rescheduleRequests; private final Security sec; private final JdbcTemplate jdbc; private final Notifier notifier; private final AuthRateLimiter rateLimiter;
  @org.springframework.beans.factory.annotation.Value("${app.store.name}") private String storeName;
  @org.springframework.beans.factory.annotation.Value("${app.store.address}") private String storeAddress;
  @org.springframework.beans.factory.annotation.Value("${app.store.phone}") private String storePhone;
  @org.springframework.beans.factory.annotation.Value("${app.store.email}") private String storeEmail;
  @org.springframework.beans.factory.annotation.Value("${app.store.cancellation}") private String cancellationPolicy;
  @org.springframework.beans.factory.annotation.Value("${app.store.privacy}") private String privacyUrl;
  @org.springframework.beans.factory.annotation.Value("${app.frontend.url}") private String frontendUrl;
  private final BCryptPasswordEncoder enc = new BCryptPasswordEncoder();
  private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();

  public Api(UserRepo users, BookingRepo bookings, ClosedDateRepo closedDates, PasswordResetTokenRepo resetTokens, EmailVerificationTokenRepo verificationTokens, RescheduleRequestRepo rescheduleRequests, Security sec, JdbcTemplate jdbc, Notifier notifier, AuthRateLimiter rateLimiter) {
    this.users = users; this.bookings = bookings; this.closedDates = closedDates; this.resetTokens = resetTokens; this.verificationTokens = verificationTokens; this.rescheduleRequests = rescheduleRequests; this.sec = sec; this.jdbc = jdbc; this.notifier = notifier; this.rateLimiter = rateLimiter;
  }

  private static ResponseStatusException err(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
  private static String phone(String p) { return p == null ? "" : p.replaceAll("[^0-9+]", ""); }
  private static void admin(AppUser u) { if (!"ADMIN".equals(u.role)) throw err(FORBIDDEN, "Solo per il negozio"); }
  private void limitByClientIp(HttpServletRequest request, String action, int maximum, Duration window, String message) {
    String ip = request.getHeader("CF-Connecting-IP");
    if (ip == null || !ip.matches("[0-9a-fA-F:.]{3,45}")) ip = request.getHeader("True-Client-IP");
    if (ip == null || !ip.matches("[0-9a-fA-F:.]{3,45}")) {
      String forwarded = request.getHeader("X-Forwarded-For");
      if (forwarded != null && !forwarded.isBlank()) {
        String[] chain = forwarded.split(",");
        String candidate = chain[chain.length - 1].trim();
        if (candidate.matches("[0-9a-fA-F:.]{3,45}")) ip = candidate;
      }
    }
    if (ip == null || !ip.matches("[0-9a-fA-F:.]{3,45}")) ip = request.getRemoteAddr();
    rateLimiter.check(action + "-ip", ip, maximum, window, message);
  }
  private boolean freeEligible(AppUser u) {
    return u.stamps >= Catalog.GOAL && !bookings.existsByUserIdAndFreeAndStatusIn(u.id, true, List.of("PENDING", "BOOKED"));
  }

  private UserView view(AppUser u) { return new UserView(u.id, u.name, u.phone, u.email, u.role, u.stamps, Catalog.GOAL, u.freeUsed, u.totalVisits, freeEligible(u), u.emailVerified); }

  private void lockBookingWrites() {
    jdbc.queryForList("select 1 from (select pg_advisory_xact_lock(42)) t");
  }

  private static LocalDate parseDate(String value) {
    try { return LocalDate.parse(value); }
    catch (RuntimeException e) { throw err(BAD_REQUEST, "Data non valida"); }
  }

  private BookingView view(Booking b) {
    AppUser c = users.findById(b.userId).orElse(null);
    RescheduleRequest request = rescheduleRequests.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(b.id, "PENDING").orElse(null);
    Item s = Catalog.find(Catalog.SERVICES, b.serviceId);
    String ex = Arrays.stream(b.extras.split(",")).filter(x -> !x.isBlank()).map(x -> {
      String[] p = x.split(":"); Item i = Catalog.find(Catalog.EXTRAS, p[0]);
      return (i == null ? p[0] : i.name()) + (p[1].equals("1") ? "" : " ×" + p[1]);
    }).collect(Collectors.joining(", "));
    return new BookingView(b.id, s == null ? b.serviceId : s.name(), ex, b.startAt.atZone(ROME).toOffsetDateTime().toString(), b.startAt.plusMinutes(b.minutes).atZone(ROME).toOffsetDateTime().toString(), b.minutes, b.price, b.free, b.status,
      c == null ? "" : c.name, c == null ? "" : c.phone, request == null ? "NONE" : request.status,
      request == null ? "" : request.requestedStartAt.atZone(ROME).toOffsetDateTime().toString());
  }

  // ---------- accesso ----------
  @PostMapping("/auth/register") @Transactional
  public Map<String, Object> register(@RequestBody Reg r, HttpServletRequest request) {
    limitByClientIp(request, "register", 20, Duration.ofHours(1), "Troppe richieste da questa rete. Riprova tra un'ora.");
    rateLimiter.check("register", r == null ? "" : (r.phone() == null ? r.email() : phone(r.phone())), 5, Duration.ofHours(1), "Troppi tentativi di registrazione. Riprova tra un'ora.");
    if (r == null) throw err(BAD_REQUEST, "Inserisci i dati per creare l'account");
    String ph = phone(r.phone());
    if (r.name() == null || r.name().isBlank() || ph.length() < 6 || r.password() == null || r.password().length() < 10 || r.email() == null || !r.email().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
      throw err(BAD_REQUEST, "Inserisci nome, telefono, un'email valida e una password di almeno 10 caratteri");
    if (users.findByPhone(ph).isPresent()) throw err(CONFLICT, "Questo numero è già registrato: accedi");
    if (users.findByEmailIgnoreCase(r.email().trim()).isPresent()) throw err(CONFLICT, "Questa email è già registrata");
    AppUser u = new AppUser(); u.name = r.name().trim(); u.phone = ph; u.email = r.email().trim().toLowerCase(); u.passwordHash = enc.encode(r.password());
    u.emailVerified = false;
    users.save(u);
    boolean emailSent = sendEmailVerification(u);
    return Map.of("verificationRequired", true, "emailSent", emailSent);
  }

  @PostMapping("/auth/login")
  public Map<String, Object> login(@RequestBody Login r, HttpServletRequest request) {
    limitByClientIp(request, "login", 60, Duration.ofMinutes(15), "Troppi tentativi da questa rete. Riprova tra 15 minuti.");
    if (r == null) throw err(BAD_REQUEST, "Inserisci telefono o email e password");
    String rawIdentifier = r.identifier() == null ? r.phone() : r.identifier();
    String identifier = rawIdentifier == null ? "" : rawIdentifier.trim();
    rateLimiter.check("login", identifier.contains("@") ? identifier : phone(identifier), 10, Duration.ofMinutes(15), "Troppi tentativi. Riprova tra 15 minuti.");
    AppUser u = identifier.contains("@")
      ? users.findByEmailIgnoreCase(identifier).orElse(null)
      : users.findByPhone(phone(identifier)).orElse(null);
    if (u == null || r.password() == null || !enc.matches(r.password(), u.passwordHash)) throw err(UNAUTHORIZED, "Telefono o password errati");
    if (!u.emailVerified) throw err(UNAUTHORIZED, "Verifica l’email dal link che ti abbiamo inviato prima di accedere");
    return Map.of("token", sec.token(u), "user", view(u));
  }

  @PostMapping("/auth/email/verify") @Transactional
  public Map<String, Boolean> verifyEmail(@RequestBody EmailToken request, HttpServletRequest httpRequest) {
    limitByClientIp(httpRequest, "email-verify", 60, Duration.ofHours(1), "Troppi tentativi da questa rete. Riprova più tardi.");
    rateLimiter.check("email-verify", request == null ? "" : request.token(), 10, Duration.ofHours(1), "Troppi tentativi. Richiedi un nuovo link.");
    if (request == null || request.token() == null || request.token().isBlank()) throw err(BAD_REQUEST, "Link di verifica non valido o scaduto");
    LocalDateTime now = LocalDateTime.now(ROME);
    verificationTokens.deleteByExpiresAtBefore(now);
    EmailVerificationToken token = verificationTokens.findByTokenHashAndExpiresAtAfter(tokenHash(request.token()), now)
      .orElseThrow(() -> err(BAD_REQUEST, "Link di verifica non valido o scaduto"));
    AppUser user = users.findById(token.userId).orElseThrow(() -> err(BAD_REQUEST, "Link di verifica non valido o scaduto"));
    user.emailVerified = true;
    users.save(user);
    verificationTokens.deleteByUserId(user.id);
    return Map.of("ok", true);
  }

  @PostMapping("/auth/email/resend") @Transactional
  public Map<String, Boolean> resendEmailVerification(@RequestBody EmailAddress request, HttpServletRequest httpRequest) {
    limitByClientIp(httpRequest, "email-resend", 10, Duration.ofMinutes(30), "Troppe richieste da questa rete. Riprova tra 30 minuti.");
    String email = request == null || request.email() == null ? "" : request.email().trim().toLowerCase();
    rateLimiter.check("email-resend", email, 3, Duration.ofMinutes(30), "Troppe richieste. Riprova tra 30 minuti.");
    users.findByEmailIgnoreCase(email).filter(user -> !user.emailVerified).ifPresent(this::sendEmailVerification);
    return Map.of("ok", true);
  }

  private boolean sendEmailVerification(AppUser user) {
    verificationTokens.deleteByUserId(user.id);
    byte[] raw = new byte[32]; RANDOM.nextBytes(raw);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    EmailVerificationToken saved = new EmailVerificationToken();
    saved.tokenHash = tokenHash(token); saved.userId = user.id; saved.expiresAt = LocalDateTime.now(ROME).plusHours(24);
    verificationTokens.save(saved);
    return notifier.verifyEmail(user.email, user.name, frontendUrl + "/?verify=" + token);
  }

  @PreAuthorize("isAuthenticated()") @PostMapping("/session/logout")
  public Map<String, Boolean> logout(@RequestAttribute("user") AppUser u) {
    u.authVersion++;
    users.save(u);
    return Map.of("ok", true);
  }

  @PostMapping("/auth/password/forgot") @Transactional
  public Map<String, Boolean> forgotPassword(@RequestBody PasswordForgot request, HttpServletRequest httpRequest) {
    limitByClientIp(httpRequest, "password-forgot", 10, Duration.ofMinutes(30), "Troppe richieste da questa rete. Riprova tra 30 minuti.");
    String email = request == null || request.email() == null ? "" : request.email().trim().toLowerCase();
    rateLimiter.check("password-forgot", email, 3, Duration.ofMinutes(30), "Troppe richieste. Riprova tra 30 minuti.");
    LocalDateTime now = LocalDateTime.now(ROME);
    resetTokens.deleteByExpiresAtBefore(now);
    users.findByEmailIgnoreCase(email).filter(u -> u.emailVerified).ifPresent(u -> {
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
  public Map<String, Boolean> resetPassword(@RequestBody PasswordReset request, HttpServletRequest httpRequest) {
    limitByClientIp(httpRequest, "password-reset", 40, Duration.ofHours(1), "Troppi tentativi da questa rete. Richiedi un nuovo link più tardi.");
    rateLimiter.check("password-reset", request == null ? "" : request.token(), 8, Duration.ofHours(1), "Troppi tentativi. Richiedi un nuovo link di recupero.");
    if (request == null || request.password() == null || request.password().length() < 10)
      throw err(BAD_REQUEST, "La password deve avere almeno 10 caratteri");
    if (request.token() == null || request.token().isBlank()) throw err(BAD_REQUEST, "Link di recupero non valido o scaduto");
    PasswordResetToken token = resetTokens.findByTokenHashAndExpiresAtAfter(tokenHash(request.token()), LocalDateTime.now(ROME))
      .orElseThrow(() -> err(BAD_REQUEST, "Link di recupero non valido o scaduto"));
    AppUser user = users.findById(token.userId).orElseThrow(() -> err(BAD_REQUEST, "Link di recupero non valido o scaduto"));
    if (!user.emailVerified) throw err(BAD_REQUEST, "Verifica l’indirizzo email prima di reimpostare la password");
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

  @PreAuthorize("isAuthenticated()") @GetMapping("/me")
  public UserView me(@RequestAttribute("user") AppUser u) { return view(u); }

  @PreAuthorize("isAuthenticated()") @PutMapping("/me/password")
  public Map<String, Object> changePassword(@RequestAttribute("user") AppUser u, @RequestBody PasswordChange p) {
    if (p == null) throw err(BAD_REQUEST, "Inserisci la password attuale e quella nuova");
    if (p.currentPassword() == null || !enc.matches(p.currentPassword(), u.passwordHash)) throw err(UNAUTHORIZED, "La password attuale non è corretta");
    if (p.newPassword() == null || p.newPassword().length() < 10) throw err(BAD_REQUEST, "La nuova password deve avere almeno 10 caratteri");
    u.passwordHash = enc.encode(p.newPassword()); u.authVersion++; users.save(u);
    return Map.of("ok", true, "token", sec.token(u));
  }

  @PreAuthorize("isAuthenticated()") @PutMapping("/me/email")
  public UserView changeEmail(@RequestAttribute("user") AppUser u, @RequestBody Map<String, String> body) {
    if (body == null) throw err(BAD_REQUEST, "Inserisci un indirizzo email valido");
    String email = body.getOrDefault("email", "").trim().toLowerCase();
    if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw err(BAD_REQUEST, "Inserisci un indirizzo email valido");
    if (users.findByEmailIgnoreCase(email).filter(other -> !other.id.equals(u.id)).isPresent()) throw err(CONFLICT, "Questa email è già associata a un account");
    if (!email.equalsIgnoreCase(u.email)) {
      u.email = email; u.emailVerified = false;
      users.save(u);
      sendEmailVerification(u);
    }
    return view(users.save(u));
  }

  @PreAuthorize("isAuthenticated()") @GetMapping("/me/export") @Transactional(readOnly = true)
  public Map<String, Object> exportMyData(@RequestAttribute("user") AppUser u) {
    List<BookingView> history = bookings.findByUserIdOrderByStartAtDesc(u.id).stream().map(this::view).toList();
    return Map.of("createdAt", LocalDateTime.now(ROME).toString(), "profile", view(u), "bookings", history,
      "notesAssociatedWithProfile", u.adminNotes == null ? "" : u.adminNotes);
  }

  @PreAuthorize("isAuthenticated()") @DeleteMapping("/me") @Transactional
  public Map<String, Boolean> deleteMyAccount(@RequestAttribute("user") AppUser u, @RequestBody AccountDelete request) {
    if (!"CLIENT".equals(u.role)) throw err(FORBIDDEN, "Per cancellare l’account amministrativo contatta il supporto del negozio.");
    if (request == null || request.currentPassword() == null || !enc.matches(request.currentPassword(), u.passwordHash))
      throw err(UNAUTHORIZED, "La password non è corretta");
    if (bookings.existsByUserIdAndStatusInAndStartAtAfter(u.id, List.of("PENDING", "BOOKED"), LocalDateTime.now(ROME)))
      throw err(CONFLICT, "Prima annulla gli appuntamenti futuri in attesa o confermati, poi potrai cancellare l’account.");

    resetTokens.deleteByUserId(u.id);
    rescheduleRequests.deleteByUserId(u.id);
    rateLimiter.clear("login", u.phone);
    rateLimiter.clear("login", u.email);
    rateLimiter.clear("password-forgot", u.email);
    rateLimiter.clear("register", u.phone);
    users.delete(u);
    return Map.of("ok", true);
  }

  @GetMapping("/store")
  public Map<String, String> store() {
    return Map.of("name", storeName, "address", storeAddress, "phone", storePhone, "email", storeEmail, "cancellation", cancellationPolicy, "privacy", privacyUrl);
  }

  // ---------- prenotazioni ----------
  private static boolean active(Booking b) { return b.status.equals("BOOKED") || b.status.equals("PENDING"); }

  private List<String> freeSlots(LocalDate d, int minutes) {
    return freeSlots(d, minutes, (Long) null);
  }

  private List<String> freeSlots(LocalDate d, int minutes, Long ignoreBookingId) {
    return freeSlots(d, minutes, ignoreBookingId == null ? Set.of() : Set.of(ignoreBookingId));
  }

  private List<String> freeSlots(LocalDate d, int minutes, Set<Long> ignoreBookingIds) {
    List<String> out = new ArrayList<>();
    if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY || minutes <= 0 || closedDates.existsById(d)) return out;
    var busy = bookings.findByStartAtBetweenOrderByStartAt(d.atStartOfDay(), d.plusDays(1).atStartOfDay()).stream()
      .filter(b -> !ignoreBookingIds.contains(b.id))
      .filter(Api::active).toList();
    LocalDateTime now = LocalDateTime.now(ROME);
    for (int m : Catalog.APPOINTMENT_STARTS) {
      if (!Catalog.withinAppointmentHours(m, minutes)) continue;
      LocalDateTime s = d.atStartOfDay().plusMinutes(m), e = s.plusMinutes(Catalog.blocked(minutes));
      if (s.isBefore(now)) continue;
      if (busy.stream().noneMatch(b -> b.startAt.isBefore(e) && b.endAt.isAfter(s))) out.add(s.toLocalTime().toString());
    }
    return out;
  }

  @PreAuthorize("isAuthenticated()") @GetMapping("/slots")
  public List<String> slots(@RequestParam String date, @RequestParam int minutes) {
    if (minutes < 5 || minutes > 480) throw err(BAD_REQUEST, "La durata deve essere tra 5 e 480 minuti");
    return freeSlots(parseDate(date), minutes);
  }

  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/calendar")
  public List<BookingView> adminCalendar(@RequestAttribute("user") AppUser a, @RequestParam String from, @RequestParam String to) {
    admin(a);
    LocalDate first = parseDate(from), last = parseDate(to);
    if (last.isBefore(first) || last.isAfter(first.plusDays(42))) throw err(BAD_REQUEST, "Intervallo calendario non valido");
    return bookings.findByStartAtBetweenOrderByStartAt(first.atStartOfDay(), last.plusDays(1).atStartOfDay()).stream()
      .filter(Api::active).map(this::view).toList();
  }

  @PreAuthorize("hasRole('ADMIN')") @PostMapping("/admin/bookings") @Transactional
  public BookingView createForCustomer(@RequestAttribute("user") AppUser a, @RequestBody AdminBook b) {
    admin(a);
    if (b == null || b.customerId() == null || b.serviceId() == null || b.start() == null) throw err(BAD_REQUEST, "Seleziona cliente, trattamento e orario");
    lockBookingWrites();
    AppUser customer = users.findById(b.customerId()).filter(u -> "CLIENT".equals(u.role)).orElseThrow(() -> err(NOT_FOUND, "Cliente non trovato"));
    Item service = Catalog.find(Catalog.SERVICES, b.serviceId());
    if (service == null) throw err(BAD_REQUEST, "Trattamento non valido");
    int minutes = service.minutes(), price = service.price(), bonusMinutes = 0; StringBuilder extras = new StringBuilder();
    if (b.extras() != null) for (var entry : b.extras().entrySet()) {
      Item extra = Catalog.find(Catalog.EXTRAS, entry.getKey());
      int quantity = extra == null || entry.getValue() == null ? 0 : Math.max(0, Math.min(entry.getValue(), extra.maxQty()));
      if (quantity == 0) continue;
      minutes += extra.minutes() * quantity; if ("swa".equals(extra.id())) bonusMinutes += extra.minutes() * quantity; price += extra.price() * quantity;
      extras.append(extra.id()).append(':').append(quantity).append(',');
    }
    minutes = Math.min(minutes - bonusMinutes, Catalog.cap(service)) + bonusMinutes;
    LocalDateTime start;
    try { start = LocalDateTime.parse(b.start()); } catch (RuntimeException e) { throw err(BAD_REQUEST, "Data non valida"); }
    if (!freeSlots(start.toLocalDate(), minutes).contains(start.toLocalTime().toString())) throw err(CONFLICT, "Orario non disponibile: scegline un altro");
    boolean free = freeEligible(customer); if (free) price -= service.price();
    Booking booking = new Booking(); booking.userId = customer.id; booking.serviceId = service.id(); booking.extras = extras.toString();
    booking.startAt = start; booking.minutes = minutes; booking.endAt = start.plusMinutes(Catalog.blocked(minutes)); booking.price = price; booking.free = free; booking.status = "BOOKED";
    Booking saved = bookings.save(booking);
    notifier.update(customer.email, customer.name, "Appuntamento inserito dal negozio", service.name() + " · " + formatStart(start));
    return view(saved);
  }

  @PreAuthorize("hasRole('ADMIN')") @PostMapping("/admin/bookings/swap") @Transactional
  public Map<String, Boolean> swapAppointments(@RequestAttribute("user") AppUser a, @RequestBody Swap body) {
    admin(a);
    if (body == null || body.firstId() == null || body.secondId() == null || body.firstId().equals(body.secondId())) throw err(BAD_REQUEST, "Seleziona due appuntamenti diversi");
    lockBookingWrites();
    Booking first = bookings.findById(body.firstId()).orElseThrow(() -> err(NOT_FOUND, "Primo appuntamento non trovato"));
    Booking second = bookings.findById(body.secondId()).orElseThrow(() -> err(NOT_FOUND, "Secondo appuntamento non trovato"));
    if (Objects.equals(first.userId, second.userId)) throw err(BAD_REQUEST, "Scegli appuntamenti di due clienti diversi");
    LocalDateTime now = LocalDateTime.now(ROME);
    if (!"BOOKED".equals(first.status) || !"BOOKED".equals(second.status) || !first.startAt.isAfter(now) || !second.startAt.isAfter(now))
      throw err(CONFLICT, "Puoi scambiare solo due appuntamenti futuri confermati");
    Set<Long> ignored = Set.of(first.id, second.id);
    LocalDateTime firstNew = second.startAt, secondNew = first.startAt;
    if (!freeSlots(firstNew.toLocalDate(), first.minutes, ignored).contains(firstNew.toLocalTime().toString()) ||
        !freeSlots(secondNew.toLocalDate(), second.minutes, ignored).contains(secondNew.toLocalTime().toString()))
      throw err(CONFLICT, "Lo scambio non è compatibile con orari, chiusure o durata dei trattamenti");
    first.startAt = firstNew; first.endAt = firstNew.plusMinutes(Catalog.blocked(first.minutes)); first.reminderClaimedAt = null; first.reminderSentAt = null;
    second.startAt = secondNew; second.endAt = secondNew.plusMinutes(Catalog.blocked(second.minutes)); second.reminderClaimedAt = null; second.reminderSentAt = null;
    bookings.saveAll(List.of(first, second));
    users.findById(first.userId).ifPresent(c -> notifier.update(c.email, c.name, "Appuntamento spostato", formatStart(firstNew)));
    users.findById(second.userId).ifPresent(c -> notifier.update(c.email, c.name, "Appuntamento spostato", formatStart(secondNew)));
    return Map.of("ok", true);
  }

  @PreAuthorize("isAuthenticated()") @PostMapping("/bookings") @Transactional
  public BookingView create(@RequestAttribute("user") AppUser u, @RequestBody Book b) {
    if (b == null || b.serviceId() == null || b.start() == null) throw err(BAD_REQUEST, "Seleziona un servizio e un orario");
    lockBookingWrites(); // evita doppie prenotazioni concorrenti
    Item s = Catalog.find(Catalog.SERVICES, b.serviceId());
    if (s == null) throw err(BAD_REQUEST, "Servizio non valido");
    int min = s.minutes(), price = s.price(), bonusMinutes = 0;
    StringBuilder ex = new StringBuilder();
    if (b.extras() != null) for (var e : b.extras().entrySet()) {
      Item x = Catalog.find(Catalog.EXTRAS, e.getKey());
      int q = (x == null || e.getValue() == null) ? 0 : Math.min(e.getValue(), x.maxQty());
      if (q <= 0) continue;
      min += x.minutes() * q; if ("swa".equals(x.id())) bonusMinutes += x.minutes() * q; price += x.price() * q; ex.append(x.id()).append(':').append(q).append(',');
    }
    min = Math.min(min - bonusMinutes, Catalog.cap(s)) + bonusMinutes;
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

  @PreAuthorize("isAuthenticated()") @GetMapping("/bookings/mine")
  public List<BookingView> mine(@RequestAttribute("user") AppUser u) {
    return bookings.findByUserIdOrderByStartAtDesc(u.id).stream().map(this::view).toList();
  }

  @PreAuthorize("isAuthenticated()") @PostMapping("/bookings/{id}/reschedule") @Transactional
  public Map<String, Boolean> requestReschedule(@RequestAttribute("user") AppUser u, @PathVariable Long id, @RequestBody Reschedule body) {
    lockBookingWrites();
    Booking booking = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!booking.userId.equals(u.id)) throw err(FORBIDDEN, "Non consentito");
    if (!"BOOKED".equals(booking.status) || !booking.startAt.isAfter(LocalDateTime.now(ROME)))
      throw err(CONFLICT, "Puoi proporre uno spostamento solo per un appuntamento futuro confermato.");
    if (rescheduleRequests.existsByBookingIdAndStatus(id, "PENDING"))
      throw err(CONFLICT, "Hai già una proposta in attesa di risposta per questo appuntamento.");
    if (body == null || body.start() == null) throw err(BAD_REQUEST, "Scegli una nuova data e un nuovo orario");
    LocalDateTime requested;
    try { requested = LocalDateTime.parse(body.start()); }
    catch (RuntimeException e) { throw err(BAD_REQUEST, "Data non valida"); }
    if (!requested.isAfter(LocalDateTime.now(ROME)) || requested.equals(booking.startAt))
      throw err(BAD_REQUEST, "Scegli un orario futuro diverso da quello attuale");
    if (!freeSlots(requested.toLocalDate(), booking.minutes, booking.id).contains(requested.toLocalTime().toString()))
      throw err(CONFLICT, "L’orario proposto non è disponibile. Scegline un altro.");

    RescheduleRequest proposal = new RescheduleRequest();
    proposal.bookingId = booking.id; proposal.userId = u.id; proposal.requestedStartAt = requested;
    proposal.createdAt = LocalDateTime.now(ROME); proposal.status = "PENDING";
    rescheduleRequests.save(proposal);
    Item service = Catalog.find(Catalog.SERVICES, booking.serviceId);
    String serviceName = service == null ? booking.serviceId : service.name();
    notifier.rescheduleRequested(u.email, u.name, serviceName + " · " + formatStart(booking.startAt), formatStart(requested));
    return Map.of("ok", true);
  }

  @PreAuthorize("isAuthenticated()") @DeleteMapping("/bookings/{id}/reschedule") @Transactional
  public Map<String, Boolean> withdrawReschedule(@RequestAttribute("user") AppUser u, @PathVariable Long id) {
    Booking booking = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!booking.userId.equals(u.id)) throw err(FORBIDDEN, "Non consentito");
    int cancelled = rescheduleRequests.cancelPendingForBooking(id);
    if (cancelled == 0) throw err(CONFLICT, "Non c’è una proposta di spostamento in attesa.");
    return Map.of("ok", true);
  }

  private static String formatStart(LocalDateTime value) {
    return value.atZone(ROME).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM 'alle' HH:mm", Locale.ITALIAN));
  }

  @PreAuthorize("isAuthenticated()") @DeleteMapping("/bookings/{id}") @Transactional
  public Map<String, Boolean> cancel(@RequestAttribute("user") AppUser u, @PathVariable Long id) {
    lockBookingWrites();
    Booking k = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!k.userId.equals(u.id) && !"ADMIN".equals(u.role)) throw err(FORBIDDEN, "Non consentito");
    if (!active(k)) throw err(CONFLICT, "Prenotazione già chiusa");
    rescheduleRequests.cancelPendingForBooking(id);
    k.status = "CANCELLED";
    users.findById(k.userId).ifPresent(c -> notifier.update(c.email, c.name, "Prenotazione annullata", k.serviceId + " · " + k.startAt.atZone(ROME).toOffsetDateTime()));
    return Map.of("ok", true);
  }

  // ---------- area negozio ----------
  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/agenda")
  public List<BookingView> agenda(@RequestAttribute("user") AppUser a, @RequestParam String date) {
    admin(a); LocalDate d = parseDate(date);
    return bookings.findByStartAtBetweenOrderByStartAt(d.atStartOfDay(), d.plusDays(1).atStartOfDay()).stream().map(this::view).toList();
  }

  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/reschedules")
  public List<RescheduleView> pendingReschedules(@RequestAttribute("user") AppUser a) {
    admin(a);
    return rescheduleRequests.findByStatusOrderByCreatedAtAsc("PENDING").stream().map(request -> {
      Booking booking = bookings.findById(request.bookingId).orElse(null);
      AppUser customer = users.findById(request.userId).orElse(null);
      Item service = booking == null ? null : Catalog.find(Catalog.SERVICES, booking.serviceId);
      return new RescheduleView(request.id, request.bookingId, customer == null ? "" : customer.name, customer == null ? "" : customer.phone,
        booking == null ? "Appuntamento" : service == null ? booking.serviceId : service.name(),
        booking == null ? "" : booking.startAt.atZone(ROME).toOffsetDateTime().toString(), request.requestedStartAt.atZone(ROME).toOffsetDateTime().toString());
    }).toList();
  }

  @PreAuthorize("hasRole('ADMIN')") @PostMapping("/admin/reschedules/{id}/accept") @Transactional
  public Map<String, Boolean> acceptReschedule(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a); lockBookingWrites();
    RescheduleRequest request = rescheduleRequests.findById(id).orElseThrow(() -> err(NOT_FOUND, "Proposta non trovata"));
    if (!"PENDING".equals(request.status)) throw err(CONFLICT, "Questa proposta è già stata gestita.");
    Booking booking = bookings.findById(request.bookingId).orElseThrow(() -> err(NOT_FOUND, "Appuntamento non trovato"));
    if (!"BOOKED".equals(booking.status) || !booking.startAt.isAfter(LocalDateTime.now(ROME)))
      throw err(CONFLICT, "L’appuntamento non è più attivo. Rifiuta la proposta per chiuderla.");
    LocalDateTime requested = request.requestedStartAt;
    if (!requested.isAfter(LocalDateTime.now(ROME)) || !freeSlots(requested.toLocalDate(), booking.minutes, booking.id).contains(requested.toLocalTime().toString()))
      throw err(CONFLICT, "L’orario proposto non è più disponibile. Rifiuta la proposta o concorda un altro orario.");
    booking.startAt = requested; booking.endAt = requested.plusMinutes(Catalog.blocked(booking.minutes));
    booking.reminderClaimedAt = null; booking.reminderSentAt = null;
    request.status = "ACCEPTED"; request.reviewedAt = LocalDateTime.now(ROME);
    users.findById(booking.userId).ifPresent(customer -> notifier.rescheduleDecision(customer.email, customer.name, true, formatStart(requested)));
    return Map.of("ok", true);
  }

  @PreAuthorize("hasRole('ADMIN')") @PostMapping("/admin/reschedules/{id}/reject") @Transactional
  public Map<String, Boolean> rejectReschedule(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a);
    RescheduleRequest request = rescheduleRequests.findById(id).orElseThrow(() -> err(NOT_FOUND, "Proposta non trovata"));
    if (!"PENDING".equals(request.status)) throw err(CONFLICT, "Questa proposta è già stata gestita.");
    request.status = "REJECTED"; request.reviewedAt = LocalDateTime.now(ROME);
    users.findById(request.userId).ifPresent(customer -> notifier.rescheduleDecision(customer.email, customer.name, false, ""));
    return Map.of("ok", true);
  }

  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/customers")
  public List<UserView> customers(@RequestAttribute("user") AppUser a, @RequestParam(defaultValue = "") String q) {
    admin(a);
    String term = q == null ? "" : q.trim().substring(0, Math.min(q.trim().length(), 100));
    return users.searchClients(term, org.springframework.data.domain.PageRequest.of(0, 100)).stream().map(this::view).toList();
  }

  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/customers/{id}")
  public CustomerProfileView customer(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a);
    AppUser customer = users.findById(id).filter(u -> "CLIENT".equals(u.role)).orElseThrow(() -> err(NOT_FOUND, "Cliente non trovato"));
    List<BookingView> history = bookings.findByUserIdOrderByStartAtDesc(customer.id).stream().map(this::view).toList();
    return new CustomerProfileView(view(customer), customer.adminNotes == null ? "" : customer.adminNotes, history);
  }

  @PreAuthorize("hasRole('ADMIN')") @PutMapping("/admin/customers/{id}/notes")
  public Map<String, Boolean> updateCustomerNotes(@RequestAttribute("user") AppUser a, @PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
    admin(a);
    AppUser customer = users.findById(id).filter(u -> "CLIENT".equals(u.role)).orElseThrow(() -> err(NOT_FOUND, "Cliente non trovato"));
    String notes = body == null ? "" : body.getOrDefault("notes", "");
    if (notes.length() > 4000) throw err(BAD_REQUEST, "Le note non possono superare 4000 caratteri");
    customer.adminNotes = notes.trim(); users.save(customer);
    return Map.of("ok", true);
  }

  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/pending")
  public List<BookingView> pending(@RequestAttribute("user") AppUser a) {
    admin(a);
    return bookings.findByStatusOrderByStartAt("PENDING").stream().map(this::view).toList();
  }

  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/reports")
  public ReportView report(@RequestAttribute("user") AppUser a, @RequestParam String from, @RequestParam String to) {
    admin(a);
    LocalDate start = parseDate(from), end = parseDate(to);
    if (end.isBefore(start) || Duration.between(start.atStartOfDay(), end.atStartOfDay()).toDays() > 366)
      throw err(BAD_REQUEST, "Seleziona un intervallo valido, massimo 12 mesi.");
    LocalDateTime fromTime = start.atStartOfDay(), toTime = end.plusDays(1).atStartOfDay();
    Map<String, Object> row = jdbc.queryForMap("""
      select count(*) as total,
        count(*) filter (where status = 'BOOKED') as confirmed,
        count(*) filter (where status = 'DONE') as completed,
        count(*) filter (where status = 'PENDING') as pending,
        count(*) filter (where status = 'CANCELLED') as cancelled,
        count(*) filter (where status = 'NOSHOW') as no_show,
        count(*) filter (where status = 'DONE' and free = true) as free,
        coalesce(sum(case when status = 'DONE' then price else 0 end), 0) as revenue
      from bookings where start_at >= ? and start_at < ?
      """, fromTime, toTime);
    long completed = ((Number) row.get("completed")).longValue();
    int revenue = ((Number) row.get("revenue")).intValue();
    List<ServiceReport> byService = jdbc.query("""
      select service_id, count(*) as appointments,
        coalesce(sum(case when status = 'DONE' then price else 0 end), 0) as revenue
      from bookings where start_at >= ? and start_at < ?
      group by service_id order by appointments desc, service_id asc
      """, (rs, index) -> {
        String id = rs.getString("service_id");
        Item service = Catalog.find(Catalog.SERVICES, id);
        return new ServiceReport(service == null ? id : service.name(), rs.getLong("appointments"), rs.getBigDecimal("revenue").intValue());
      }, fromTime, toTime);
    return new ReportView(start.toString(), end.toString(), ((Number) row.get("total")).longValue(), ((Number) row.get("confirmed")).longValue(),
      completed, ((Number) row.get("pending")).longValue(), ((Number) row.get("cancelled")).longValue(), ((Number) row.get("no_show")).longValue(),
      ((Number) row.get("free")).longValue(), revenue, completed == 0 ? 0 : revenue / completed, byService);
  }

  @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin/closures")
  public List<Map<String, String>> closures(@RequestAttribute("user") AppUser a) {
    admin(a); return closedDates.findAll().stream().sorted(Comparator.comparing(c -> c.date)).map(c -> Map.of("date", c.date.toString(), "note", c.note)).toList();
  }

  @PreAuthorize("hasRole('ADMIN')") @PutMapping("/admin/closures/{date}")
  public Map<String, Boolean> closeDate(@RequestAttribute("user") AppUser a, @PathVariable String date, @RequestBody(required = false) Map<String, String> body) {
    admin(a); LocalDate d = parseDate(date); ClosedDate c = new ClosedDate(); c.date = d;
    c.note = body == null || body.getOrDefault("note", "").isBlank() ? "Chiusura" : body.get("note").trim(); closedDates.save(c); return Map.of("ok", true);
  }

  @PreAuthorize("hasRole('ADMIN')") @DeleteMapping("/admin/closures/{date}")
  public Map<String, Boolean> reopenDate(@RequestAttribute("user") AppUser a, @PathVariable String date) {
    admin(a); closedDates.deleteById(parseDate(date)); return Map.of("ok", true);
  }

  /** Conferma una richiesta (o sposta/ridimensiona una prenotazione): orario e durata si possono cambiare. */
  @PreAuthorize("hasRole('ADMIN')") @PostMapping("/admin/bookings/{id}/confirm") @Transactional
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
    rescheduleRequests.cancelPendingForBooking(k.id);
    k.startAt = fs; k.minutes = min; k.endAt = fe; k.status = "BOOKED";
    final int fmin = min;
    users.findById(k.userId).ifPresent(c -> notifier.update(c.email, c.name, "Prenotazione confermata", k.serviceId + " · " + fs.atZone(ROME).toOffsetDateTime() + " · " + fmin + " min"));
    return Map.of("ok", true);
  }

  /** Trattamento eseguito: aggiunge il timbro (o consuma il gratis). */
  @PreAuthorize("hasRole('ADMIN')") @PostMapping("/admin/bookings/{id}/done") @Transactional
  public Map<String, Boolean> done(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a);
    lockBookingWrites();
    Booking k = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!k.status.equals("BOOKED")) throw err(CONFLICT, "Prenotazione già chiusa");
    rescheduleRequests.cancelPendingForBooking(k.id);
    AppUser c = users.findById(k.userId).orElseThrow();
    if (k.free) { c.stamps = 0; c.freeUsed++; } else c.stamps = Math.min(c.stamps + 1, Catalog.GOAL);
    c.totalVisits++; k.status = "DONE";
    return Map.of("ok", true);
  }

  @PreAuthorize("hasRole('ADMIN')") @PostMapping("/admin/bookings/{id}/noshow") @Transactional
  public Map<String, Boolean> noshow(@RequestAttribute("user") AppUser a, @PathVariable Long id) {
    admin(a);
    lockBookingWrites();
    Booking k = bookings.findById(id).orElseThrow(() -> err(NOT_FOUND, "Prenotazione non trovata"));
    if (!k.status.equals("BOOKED")) throw err(CONFLICT, "Puoi segnare come non presentata solo una prenotazione confermata");
    rescheduleRequests.cancelPendingForBooking(k.id);
    k.status = "NOSHOW";
    return Map.of("ok", true);
  }
}
