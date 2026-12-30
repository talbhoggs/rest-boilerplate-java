# Boilerplate

Spring Boot 3.5 REST API with stateless JWT authentication, MySQL, Flyway migrations and Testcontainers-based tests.

- Java **17** (the project target; see `pom.xml`)
- Docker (for MySQL and the integration tests)

See [docs/RUN_LOCALLY.md](docs/RUN_LOCALLY.md) for the full local setup and walkthrough.

## Quick start

```bash
# 1. Java 17 (SDKMAN)
sdk install java 17.0.18-amzn     # any 17.x works
source setup.sh                   # switches the shell to the JDK pinned in setup.sh

# 2. Secrets (see .env.example)
export DB_USERNAME=root
export DB_PASSWORD=choose-a-password
export JWT_SECRET=$(openssl rand -base64 32)

# 3. Database and app
docker compose up -d
./mvnw spring-boot:run

# 4. Tests
./mvnw test
```

## Maven local repository (optional)

`.mvn/maven.config` is **not** committed, because it holds a machine-specific path. To use a custom local repository, copy the template and edit it:

```bash
cp .mvn/maven.config.example .mvn/maven.config
```

## IDE (VS Code)

Open the Command Palette and run **Java: Configure Java Runtime**. Add your Java 17 JDK so that Run Java uses the correct version.
