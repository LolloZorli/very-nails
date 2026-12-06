package com.verynails;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class SecurityCorsTest {
  @Test
  void allowsOnlyTheConfiguredFrontendOriginAndBearerHeaders() {
    Security security = new Security("s".repeat(32), "https://frontend.example/", mock(UserRepo.class));
    TestCorsRegistry registry = new TestCorsRegistry();

    security.addCorsMappings(registry);

    CorsConfiguration cors = registry.configurations().get("/api/**");
    assertNotNull(cors);
    assertEquals("https://frontend.example", cors.checkOrigin("https://frontend.example"));
    assertNull(cors.checkOrigin("https://other.example"));
    assertTrue(cors.getAllowedHeaders().contains("Authorization"));
  }

  @Test
  void requiresAFrontendOriginForCorsAndPasswordResetLinks() {
    assertThrows(
      IllegalStateException.class,
      () -> new Security("s".repeat(32), " ", mock(UserRepo.class)));
  }

  @Test
  void allowsCorsPreflightWithoutAnAuthorizationToken() throws Exception {
    Security security = new Security("s".repeat(32), "https://frontend.example", mock(UserRepo.class));
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setMethod("OPTIONS");
    request.addHeader("Origin", "https://frontend.example");
    request.addHeader("Access-Control-Request-Method", "POST");
    MockHttpServletResponse response = new MockHttpServletResponse();

    assertTrue(security.preHandle(request, response, new Object()));
  }

  private static class TestCorsRegistry extends CorsRegistry {
    Map<String, CorsConfiguration> configurations() {
      return getCorsConfigurations();
    }
  }
}
