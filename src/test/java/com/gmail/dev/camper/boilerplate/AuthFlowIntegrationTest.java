package com.gmail.dev.camper.boilerplate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class AuthFlowIntegrationTest extends AbstractIntegrationTest {

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;

  private static String unique() {
    return "u" + UUID.randomUUID().toString().substring(0, 8);
  }

  private String register(String username, String password, String email) throws Exception {
    return String.format(
        "{\"username\":\"%s\",\"password\":\"%s\",\"email\":\"%s\"}", username, password, email);
  }

  private String loginToken(String username, String password) throws Exception {
    String body =
        mvc.perform(
                post("/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        String.format(
                            "{\"username\":\"%s\",\"password\":\"%s\"}", username, password)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return mapper.readTree(body).path("data").path("accessToken").asText();
  }

  @Test
  void registerLoginAndCallProtectedEndpoint() throws Exception {
    String user = unique();
    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(register(user, "secret12", user + "@example.com")))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.data.username").value(user))
        .andExpect(jsonPath("$.data.roles[0]").value("ROLE_USER"))
        .andExpect(content().string(not(containsString("secret12"))))
        .andExpect(jsonPath("$.data.password").doesNotExist());

    String token = loginToken(user, "secret12");

    mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.username").value(user))
        .andExpect(jsonPath("$.data.roles", hasItem("ROLE_USER")));
  }

  @Test
  void clientCannotChooseRolesOnRegister() throws Exception {
    String user = unique();
    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"username\":\""
                        + user
                        + "\",\"password\":\"secret12\",\"email\":\""
                        + user
                        + "@example.com\",\"roles\":[\"ROLE_ADMIN\"]}"))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.data.roles", not(hasItem("ROLE_ADMIN"))));
  }

  @Test
  void twentyCharacterPasswordCanLogIn() throws Exception {
    String user = unique();
    String password = "a".repeat(20);
    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(register(user, password, user + "@example.com")))
        .andExpect(status().isAccepted());
    loginToken(user, password);
  }

  @Test
  void duplicateUsernameAndEmailReturn409() throws Exception {
    String user = unique();
    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(register(user, "secret12", user + "@example.com")))
        .andExpect(status().isAccepted());

    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(register(user, "secret12", "other-" + user + "@example.com")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.messages.errorMessage").value("Username already taken"));

    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(register(unique(), "secret12", user + "@example.com")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.messages.errorMessage").value("Email already registered"));
  }

  @Test
  void validationErrorReturns400WithFieldMessages() throws Exception {
    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"a\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.messages.username").exists())
        .andExpect(jsonPath("$.messages.email").exists());
  }

  @Test
  void wrongPasswordReturns401() throws Exception {
    String user = unique();
    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(register(user, "secret12", user + "@example.com")))
        .andExpect(status().isAccepted());

    mvc.perform(
            post("/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + user + "\",\"password\":\"wrongpw\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void protectedEndpointRejectsMissingOrBadToken() throws Exception {
    mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/me").header("Authorization", "Bearer nonsense"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void removedBackdoorIsNotReachable() throws Exception {
    mvc.perform(post("/api/user").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void springErrorsKeepTheirStatusCodes() throws Exception {
    String user = unique();
    mvc.perform(
            post("/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(register(user, "secret12", user + "@example.com")))
        .andExpect(status().isAccepted());
    String auth = "Bearer " + loginToken(user, "secret12");

    mvc.perform(get("/nope").header("Authorization", auth)).andExpect(status().isNotFound());
    mvc.perform(delete("/login").header("Authorization", auth))
        .andExpect(status().isMethodNotAllowed());
    mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content("{bad"))
        .andExpect(status().isBadRequest());
  }
}
