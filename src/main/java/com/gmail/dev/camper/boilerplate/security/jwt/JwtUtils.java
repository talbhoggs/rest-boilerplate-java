package com.gmail.dev.camper.boilerplate.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;

@Component
public class JwtUtils {

  private final SecretKey key;
  private final long expirationMs;

  public JwtUtils(JwtProperties properties) {
    this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secret()));
    this.expirationMs = properties.expirationMs();
  }

  public String generateToken(User user) {
    Map<String, Object> claims = new HashMap<>();
    claims.put(
        "roles",
        user.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .collect(Collectors.toList()));
    return Jwts.builder()
        .subject(user.getUsername())
        .claims(claims)
        .expiration(new Date(System.currentTimeMillis() + expirationMs))
        .signWith(key)
        .compact();
  }

  public Claims getClaims(String token) {
    return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
  }

  /** Returns the claims if the token is valid and not expired, otherwise null. */
  public Claims parseIfValid(String token) {
    try {
      Claims claims = getClaims(token);
      return claims.getExpiration().after(new Date()) ? claims : null;
    } catch (Exception ex) {
      return null;
    }
  }
}
