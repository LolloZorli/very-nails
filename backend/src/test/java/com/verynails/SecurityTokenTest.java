package com.verynails;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityTokenTest {
  @Test
  void passwordChangeInvalidatesPreviouslyIssuedTokens() throws Exception {
    UserRepo users = mock(UserRepo.class);
    AppUser user = new AppUser(); user.id = 42L;
    when(users.findById(42L)).thenReturn(Optional.of(user));
    Security security = new Security("s".repeat(32), "https://frontend.example", users);
    String token = security.token(user);

    MockHttpServletRequest validRequest = request(token);
    MockHttpServletResponse validResponse = new MockHttpServletResponse();
    assertTrue(security.preHandle(validRequest, validResponse, new Object()));

    user.authVersion++;
    MockHttpServletRequest expiredRequest = request(token);
    MockHttpServletResponse expiredResponse = new MockHttpServletResponse();
    assertFalse(security.preHandle(expiredRequest, expiredResponse, new Object()));
    assertEquals(401, expiredResponse.getStatus());
    assertTrue(expiredResponse.getContentAsString().contains("Accesso scaduto"));
  }

  private static MockHttpServletRequest request(String token) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + token);
    return request;
  }
}
