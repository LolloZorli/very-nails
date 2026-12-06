package com.verynails;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Email notifications are optional until SMTP is configured. */
@Component
public class Notifier {
  private final ObjectProvider<JavaMailSender> sender;
  private final String from, adminEmail, storeName;

  public Notifier(ObjectProvider<JavaMailSender> sender,
      @Value("${app.mail.from:}") String from,
      @Value("${app.admin.email:}") String adminEmail,
      @Value("${app.store.name}") String storeName) {
    this.sender = sender; this.from = from; this.adminEmail = adminEmail; this.storeName = storeName;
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
    try {
      JavaMailSender mail = sender.getIfAvailable();
      if (mail == null) return;
      SimpleMailMessage msg = new SimpleMailMessage(); msg.setFrom(from); msg.setTo(to); msg.setSubject(subject); msg.setText(body);
      mail.send(msg);
    } catch (Exception e) {
      System.err.println("Invio email non riuscito: " + e.getMessage());
    }
  }
}
