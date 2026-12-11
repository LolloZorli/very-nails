package com.verynails;

import com.fasterxml.jackson.databind.ObjectMapper;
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
  private final String from, adminEmail, storeName, brevoApiKey;
  private final ObjectMapper objectMapper;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  public Notifier(ObjectProvider<JavaMailSender> sender,
      @Value("${app.mail.from:}") String from,
      @Value("${app.admin.email:}") String adminEmail,
      @Value("${app.store.name}") String storeName,
      @Value("${app.mail.brevo-api-key:}") String brevoApiKey,
      ObjectMapper objectMapper) {
    this.sender = sender; this.from = from; this.adminEmail = adminEmail; this.storeName = storeName;
    this.brevoApiKey = brevoApiKey; this.objectMapper = objectMapper;
  }

  public void booking(String customerEmail, String customer, String details) {
    send(adminEmail, "Nuova richiesta di prenotazione", customer + " ha inviato una richiesta.\n" + details);
    send(customerEmail, "Richiesta ricevuta – " + storeName, "Ciao " + customer + ",\nabbiamo ricevuto la tua richiesta. Ti avviseremo quando sarà confermata.\n\n" + details);
  }

  public void update(String customerEmail, String customer, String subject, String details) {
    send(customerEmail, subject + " – " + storeName, "Ciao " + customer + ",\n" + details);
  }

  public void passwordReset(String email, String customer, String link) {
    send(email, "Reimposta la password – " + storeName,
      "Ciao " + customer + ",\nper scegliere una nuova password apri questo link entro 30 minuti:\n\n" + link + "\n\nSe non hai richiesto la modifica, ignora questa email.");
  }

  private void send(String to, String subject, String body) {
    if (to == null || to.isBlank() || from.isBlank()) return;
    if (!brevoApiKey.isBlank()) {
      sendWithBrevoApi(to, subject, body);
      return;
    }
    try {
      JavaMailSender mail = sender.getIfAvailable();
      if (mail == null) return;
      SimpleMailMessage msg = new SimpleMailMessage(); msg.setFrom(from); msg.setTo(to); msg.setSubject(subject); msg.setText(body);
      mail.send(msg);
    } catch (RuntimeException e) {
      System.err.println("Invio email SMTP non riuscito (" + e.getClass().getSimpleName() + ").");
    }
  }

  private void sendWithBrevoApi(String to, String subject, String body) {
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
      if (response.statusCode() < 200 || response.statusCode() >= 300)
        System.err.println("Invio email Brevo API non riuscito (HTTP " + response.statusCode() + ").");
    } catch (IOException e) {
      System.err.println("Invio email Brevo API non riuscito (errore di rete o serializzazione).");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      System.err.println("Invio email Brevo API interrotto.");
    }
  }
}
