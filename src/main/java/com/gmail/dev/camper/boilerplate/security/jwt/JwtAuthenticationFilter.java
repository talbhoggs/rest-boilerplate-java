package com.gmail.dev.camper.boilerplate.security.jwt;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Not a Spring bean on purpose: it is created in SecurityConfig so it only runs in the security
 * chain.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final JwtUtils jwtUtils;

  public JwtAuthenticationFilter(JwtUtils jwtUtils) {
    this.jwtUtils = jwtUtils;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    getBearerToken(request).map(jwtUtils::parseIfValid).ifPresent(this::authenticateUser);
    filterChain.doFilter(request, response);
  }

  private void authenticateUser(Claims claims) {
    List<?> roles = claims.get("roles", List.class);
    List<GrantedAuthority> authorities =
        roles == null
            ? List.of()
            : roles.stream()
                .map(r -> (GrantedAuthority) new SimpleGrantedAuthority(String.valueOf(r)))
                .toList();

    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities));
  }

  private Optional<String> getBearerToken(HttpServletRequest request) {
    return Optional.ofNullable(request.getHeader("Authorization"))
        .filter(header -> header.regionMatches(true, 0, "Bearer ", 0, 7))
        .map(header -> header.substring(7).trim());
  }
}
