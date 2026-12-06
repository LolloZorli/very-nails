package com.verynails;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiErrorHandlerTest {
  @Test
  void returnsApplicationErrorMessagesInTheApiResponse() {
    var response = new ApiErrorHandler().handle(new ResponseStatusException(HttpStatus.CONFLICT, "Orario non disponibile"));

    assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    assertEquals(Map.of("message", "Orario non disponibile"), response.getBody());
  }
}
