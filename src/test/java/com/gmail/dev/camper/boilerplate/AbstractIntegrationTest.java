package com.gmail.dev.camper.boilerplate;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Starts one throwaway MySQL container shared by all integration tests. */
@SpringBootTest
@Testcontainers
public abstract class AbstractIntegrationTest {

  static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4.8");

  static {
    MYSQL.start();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
    registry.add("spring.datasource.username", MYSQL::getUsername);
    registry.add("spring.datasource.password", MYSQL::getPassword);
    registry.add("app.jwt.secret", () -> "p71KY78zu/IsOh7dq+XkSGmPuFacAmiH6KTUcDZ0DKA=");
  }
}
