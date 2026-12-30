package com.gmail.dev.camper.boilerplate.users.service.impl;

import com.gmail.dev.camper.boilerplate.exceptions.ConflictException;
import com.gmail.dev.camper.boilerplate.users.dto.UserDto;
import com.gmail.dev.camper.boilerplate.users.dto.UserResponseDto;
import com.gmail.dev.camper.boilerplate.users.entity.Role;
import com.gmail.dev.camper.boilerplate.users.entity.User;
import com.gmail.dev.camper.boilerplate.users.repository.RoleRepository;
import com.gmail.dev.camper.boilerplate.users.repository.UserRepository;
import com.gmail.dev.camper.boilerplate.users.service.UserService;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@AllArgsConstructor
public class UserServiceImpl implements UserService {

  private final UserRepository userRepository;

  private final PasswordEncoder passwordEncoder;

  private final RoleRepository roleRepository;

  @Override
  @Transactional
  public UserResponseDto register(UserDto userDto) {

    if (userRepository.existsByUsername(userDto.getUsername())) {
      throw new ConflictException("Username already taken");
    }
    if (userRepository.existsByEmail(userDto.getEmail())) {
      throw new ConflictException("Email already registered");
    }

    User newUser = new User();
    newUser.setEmail(userDto.getEmail());
    newUser.setPassword(passwordEncoder.encode(userDto.getPassword()));
    newUser.setUsername(userDto.getUsername());
    newUser.setRoles(getDefaultRoles());
    User saved = userRepository.save(newUser);

    return new UserResponseDto(
        saved.getId(),
        saved.getUsername(),
        saved.getEmail(),
        saved.getRoles().stream().map(Role::getName).collect(Collectors.toSet()));
  }

  private Set<Role> getDefaultRoles() {
    Role defaultRole =
        roleRepository
            .findByName("ROLE_USER")
            .orElseThrow(() -> new RuntimeException("Unable to add the default role."));
    return new HashSet<>(Set.of(defaultRole));
  }
}
