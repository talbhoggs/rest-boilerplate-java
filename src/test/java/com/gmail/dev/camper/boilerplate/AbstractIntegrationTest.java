package com.gmail.dev.camper.boilerplate;

import java.security.SecureRandom;
import java.util.Base64;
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

  /** A random key per test run, so no signing key is ever stored in the repository. */
  static final String TEST_JWT_SECRET = generateSecret();

  private static String generateSecret() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }

  static {
    MYSQL.start();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
    registry.add("spring.datasource.username", MYSQL::getUsername);
    registry.add("spring.datasource.password", MYSQL::getPassword);
    registry.add("app.jwt.secret", () -> TEST_JWT_SECRET);
  }
}
