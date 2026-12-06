package com.verynails;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/** Restituisce al frontend i messaggi applicativi senza esporre dettagli interni. */
@RestControllerAdvice
public class ApiErrorHandler {
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, String>> handle(ResponseStatusException error) {
    String message = error.getReason() == null ? "Operazione non riuscita" : error.getReason();
    return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", message));
  }
}
