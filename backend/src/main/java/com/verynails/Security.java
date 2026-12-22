package com.verynails;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

/** Token firmato (HMAC) valido 12 ore + controllo di accesso sulle API. */
@Component
public class Security implements HandlerInterceptor, WebMvcConfigurer {
  private final SecretKeySpec key;
  private final UserRepo users;
  private final String frontendOrigin;

  public Security(@Value("${app.secret}") String secret, @Value("${app.frontend.url}") String frontendUrl, UserRepo users) {
    if (secret == null || secret.length() < 32) throw new IllegalStateException("APP_SECRET deve contenere almeno 32 caratteri casuali");
    if (frontendUrl == null || frontendUrl.isBlank()) throw new IllegalStateException("FRONTEND_URL deve indicare l'origine del frontend");
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    this.users = users;
    this.frontendOrigin = frontendUrl.replaceAll("/+$", "");
  }

  private String sig(String p) {
    try { Mac m = Mac.getInstance("HmacSHA256"); m.init(key); return HexFormat.of().formatHex(m.doFinal(p.getBytes(StandardCharsets.UTF_8))); }
    catch (Exception e) { throw new IllegalStateException(e); }
  }

  public String token(AppUser user) {
    String p = user.id + "." + (System.currentTimeMillis() + 12L * 60 * 60 * 1000) + "." + user.authVersion;
    return p + "." + sig(p);
  }

  @Override
  public boolean preHandle(HttpServletRequest rq, HttpServletResponse rs, Object h) throws Exception {
    if (CorsUtils.isPreFlightRequest(rq)) return true;
    try {
      String[] p = Optional.ofNullable(rq.getHeader("Authorization")).orElse("").replace("Bearer ", "").split("\\.");
      if (p.length == 3 || p.length == 4) {
        String payload = p.length == 4 ? p[0] + "." + p[1] + "." + p[2] : p[0] + "." + p[1];
        int tokenVersion = p.length == 4 ? Integer.parseInt(p[2]) : 0;
        String signature = p[p.length - 1];
        if (MessageDigest.isEqual(sig(payload).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8)) && Long.parseLong(p[1]) > System.currentTimeMillis()) {
          var u = users.findById(Long.parseLong(p[0]));
          if (u.isPresent() && u.get().authVersion == tokenVersion) {
            AppUser user = u.get();
            rq.setAttribute("user", user);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
              user, null, java.util.List.of(new SimpleGrantedAuthority("ROLE_" + user.role))));
            return true;
          }
        }
      }
    } catch (NumberFormatException ignored) {}
    rs.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    rs.setContentType("application/json");
    rs.setCharacterEncoding(StandardCharsets.UTF_8.name());
    rs.getWriter().write("{\"message\":\"Accesso scaduto, effettua di nuovo il login\"}");
    return false;
  }

  @Override
  public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
    SecurityContextHolder.clearContext();
  }

  @Override
  public void addInterceptors(InterceptorRegistry r) {
    r.addInterceptor(new HandlerInterceptor() {
      @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
        response.setHeader("Cache-Control", "no-store");
        return true;
      }
    }).addPathPatterns("/api/**");
    r.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/auth/**", "/api/catalog", "/api/store");
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/api/**")
      .allowedOrigins(frontendOrigin)
      .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
      .allowedHeaders("Authorization", "Content-Type")
      .maxAge(3600);
  }
}
