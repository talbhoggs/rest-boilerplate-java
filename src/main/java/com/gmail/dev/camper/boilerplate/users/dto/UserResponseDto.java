package com.gmail.dev.camper.boilerplate.users.dto;

import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class UserResponseDto {
  private final long id;
  private final String username;
  private final String email;
  private final Set<String> roles;
}
