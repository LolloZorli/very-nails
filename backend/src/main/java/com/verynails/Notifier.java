package com.verynails;

import tools.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Email notifications are optional until SMTP is configured. */
@Component
public class Notifier {
  private final ObjectProvider<JavaMailSender> sender;
  private final UserRepo users;
  private final String from, adminEmail, storeName, brevoApiKey;
  private final JsonMapper objectMapper;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  public Notifier(ObjectProvider<JavaMailSender> sender,
      UserRepo users,
      @Value("${app.mail.from:}") String from,
      @Value("${app.admin.email:}") String adminEmail,
      @Value("${app.store.name}") String storeName,
      @Value("${app.mail.brevo-api-key:}") String brevoApiKey,
      JsonMapper objectMapper) {
    this.sender = sender; this.users = users; this.from = from; this.adminEmail = adminEmail; this.storeName = storeName;
    this.brevoApiKey = brevoApiKey; this.objectMapper = objectMapper;
  }

  public void booking(String customerEmail, String customer, String details) {
    String adminRecipient = users.findFirstByRoleOrderByIdAsc("ADMIN")
      .map(user -> user.email).filter(email -> email != null && !email.isBlank()).orElse(adminEmail);
    send(adminRecipient, "Nuova richiesta di prenotazione", customer + " ha inviato una richiesta.\n" + details);
    send(customerEmail, "Richiesta ricevuta – " + storeName, "Ciao " + customer + ",\nabbiamo ricevuto la tua richiesta. Ti avviseremo quando sarà confermata.\n\n" + details);
  }

  public void update(String customerEmail, String customer, String subject, String details) {
    send(customerEmail, subject + " – " + storeName, "Ciao " + customer + ",\n" + details);
  }

  public void passwordReset(String email, String customer, String link) {
    send(email, "Reimposta la password – " + storeName,
      "Ciao " + customer + ",\nper scegliere una nuova password apri questo link entro 30 minuti:\n\n" + link + "\n\nSe non hai richiesto la modifica, ignora questa email.");
  }

  public boolean verifyEmail(String email, String customer, String link) {
    return send(email, "Conferma la tua email – " + storeName,
      "Ciao " + customer + ",\nper verificare il tuo indirizzo email apri questo link entro 24 ore:\n\n" + link + "\n\nSe non hai creato un account, ignora questa email.");
  }

  public boolean reminder(String email, String customer, String appointment) {
    return send(email, "Promemoria appuntamento – " + storeName,
      "Ciao " + customer + ",\nti ricordiamo il tuo appuntamento di domani, " + appointment + ".\n\nA presto!\n" + storeName);
  }

  public void rescheduleRequested(String customerEmail, String customer, String current, String requested) {
    String adminRecipient = users.findFirstByRoleOrderByIdAsc("ADMIN")
      .map(user -> user.email).filter(email -> email != null && !email.isBlank()).orElse(adminEmail);
    String details = customer + " ha proposto di spostare un appuntamento.\nAttuale: " + current + "\nProposta: " + requested;
    send(adminRecipient, "Richiesta di spostamento appuntamento", details);
    send(customerEmail, "Richiesta di spostamento ricevuta – " + storeName,
      "Ciao " + customer + ",\nabbiamo ricevuto la tua proposta per un nuovo orario. L’appuntamento resta quello attuale finché il negozio non conferma.\n\n" + details);
  }

  public void rescheduleDecision(String customerEmail, String customer, boolean accepted, String appointment) {
    String title = accepted ? "Nuovo orario confermato" : "Proposta di spostamento non accettata";
    String message = accepted
      ? "Ciao " + customer + ",\nil tuo appuntamento è stato spostato. Nuovo orario: " + appointment
      : "Ciao " + customer + ",\nnon è stato possibile confermare l’orario proposto. L’appuntamento resta al suo orario attuale. Se vuoi, puoi inviare una nuova proposta.";
    send(customerEmail, title + " – " + storeName, message);
  }

  private boolean send(String to, String subject, String body) {
    if (to == null || to.isBlank() || from.isBlank()) return false;
    if (!brevoApiKey.isBlank()) {
      return sendWithBrevoApi(to, subject, body);
    }
    try {
      JavaMailSender mail = sender.getIfAvailable();
      if (mail == null) return false;
      SimpleMailMessage msg = new SimpleMailMessage(); msg.setFrom(from); msg.setTo(to); msg.setSubject(subject); msg.setText(body);
      mail.send(msg);
      return true;
    } catch (RuntimeException e) {
      System.err.println("Invio email SMTP non riuscito (" + e.getClass().getSimpleName() + ").");
      return false;
    }
  }

  private boolean sendWithBrevoApi(String to, String subject, String body) {
    try {
      Map<String, Object> payload = Map.of(
        "sender", Map.of("name", storeName, "email", from),
        "to", List.of(Map.of("email", to)),
        "subject", subject,
        "textContent", body
      );
      HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.brevo.com/v3/smtp/email"))
        .timeout(Duration.ofSeconds(10))
        .header("api-key", brevoApiKey)
        .header("accept", "application/json")
        .header("content-type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
        .build();
      HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        System.err.println("Invio email Brevo API non riuscito (HTTP " + response.statusCode() + ").");
        return false;
      }
      return true;
    } catch (IOException e) {
      System.err.println("Invio email Brevo API non riuscito (errore di rete o serializzazione).");
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      System.err.println("Invio email Brevo API interrotto.");
      return false;
    }
  }
}
