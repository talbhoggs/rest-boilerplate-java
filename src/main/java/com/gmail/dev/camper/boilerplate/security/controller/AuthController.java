package com.gmail.dev.camper.boilerplate.security.controller;

import com.gmail.dev.camper.boilerplate.common.response.HttpResponse;
import com.gmail.dev.camper.boilerplate.security.jwt.JwtUtils;
import com.gmail.dev.camper.boilerplate.users.dto.LoginDto;
import com.gmail.dev.camper.boilerplate.users.dto.UserDto;
import com.gmail.dev.camper.boilerplate.users.dto.UserResponseDto;
import com.gmail.dev.camper.boilerplate.users.service.UserService;
import jakarta.validation.Valid;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
@Slf4j
public class AuthController {

  private final AuthenticationManager authenticationManager;
  private final UserService userService;
  private final JwtUtils jwtUtils;

  @PostMapping("/login")
  public ResponseEntity<HttpResponse> login(@Valid @RequestBody LoginDto user) {

    log.info("Login attempt for {}", user.getUsername());

    UsernamePasswordAuthenticationToken token =
        new UsernamePasswordAuthenticationToken(user.getUsername(), user.getPassword());

    Authentication authentication = authenticationManager.authenticate(token);
    SecurityContextHolder.getContext().setAuthentication(authentication);

    String jwt =
        jwtUtils.generateToken(
            (org.springframework.security.core.userdetails.User) authentication.getPrincipal());
    Map<String, String> jwtMap = new HashMap<>();
    jwtMap.put("accessToken", jwt);
    HttpResponse respose =
        new HttpResponse(new Date(), HttpStatus.OK.value(), "Login successful", jwtMap);
    return ResponseEntity.ok(respose);
  }

  @GetMapping("/api/me")
  public ResponseEntity<HttpResponse> me(Authentication authentication) {
    Map<String, Object> me = new HashMap<>();
    me.put("username", authentication.getName());
    me.put(
        "roles",
        authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList());
    return ResponseEntity.ok(new HttpResponse(new Date(), HttpStatus.OK.value(), "OK", me));
  }

  @PostMapping("/register")
  public ResponseEntity<HttpResponse> register(@Valid @RequestBody UserDto userDto) {
    UserResponseDto created = userService.register(userDto);
    return ResponseEntity.accepted()
        .body(
            new HttpResponse(
                new Date(),
                HttpStatus.ACCEPTED.value(),
                "Registration completed successfully",
                created));
  }
}
