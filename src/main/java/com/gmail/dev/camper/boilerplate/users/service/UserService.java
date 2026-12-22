package com.gmail.dev.camper.boilerplate.users.service;

import com.gmail.dev.camper.boilerplate.users.dto.UserDto;
import com.gmail.dev.camper.boilerplate.users.dto.UserResponseDto;

public interface UserService {

  UserResponseDto register(UserDto user);
}
