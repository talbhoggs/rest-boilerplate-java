# Running the project locally

By the end you will have MySQL running in Docker, the app on `http://localhost:8080`, and a working register → login → protected-call sequence.

## Prerequisites

| Tool | Version | Check |
|---|---|---|
| Java (JDK) | **17** (the `pom.xml` targets 17) | `java -version` |
| Docker + Docker Compose | any recent | `docker --version` |
| Maven | not needed, use the bundled `./mvnw` | |
| `curl` | any | |

Port **3306** (MySQL) and **8080** (the app) must be free.

## Step 1: Select Java 17

The default JDK on your machine may be newer than 17. Check:

```bash
java -version
```

If it isn't 17, switch with SDKMAN. [setup.sh](../setup.sh) does this, but it pins `17.0.18-amzn`, which you may not have installed. Run `sdk list java` to see what's available, then:

```bash
sdk install java 17.0.18-amzn     # or any 17.x you prefer
source setup.sh                   # or: sdk use java <your-17-version>
java -version                     # confirm it prints 17
```

`sdk use` only affects the current terminal, so run the app from the same terminal.

## Step 2: Maven local repository (optional)

[.mvn/maven.config](../.mvn/maven.config) is no longer committed, because it held a path specific to one machine. By default Maven uses `~/.m2/repository` and you can skip this step.

To use a custom location, copy the template and set your own path:

```bash
cp .mvn/maven.config.example .mvn/maven.config
```

The file is git-ignored. If you had the old committed file, it keeps working on your machine, but git no longer tracks it.

## Step 3: Set secrets and start MySQL

Secrets are not stored in the code. Create a `.env` file from the template (`.env` is git-ignored):

```bash
cp .env.example .env
```

Edit `.env` and set:

- `DB_PASSWORD`: the MySQL root password. Choose one now, and keep it the same from here on.
- `JWT_SECRET`: a real key. Generate one with `openssl rand -base64 32` and paste the output after `JWT_SECRET=`. Leave `change-me` in place and the app will not start.

**Important: Docker Compose and Spring Boot read secrets differently.**

- Docker Compose reads `.env` automatically.
- Spring Boot does **not** read `.env`. It only sees variables exported in the shell you start the app from.

So, in the terminal you will run the app from, load `.env` into the shell:

```bash
set -a; source .env; set +a
```

Do this in every new terminal before Step 4. Variables set in another terminal are not visible here, and `source .env` replaces any old value of the same name in this one.

Then start MySQL:

```bash
docker compose up -d     # or `docker-compose up -d` if the plugin isn't installed
```

MySQL reads `DB_PASSWORD` only when it creates an empty data directory. If you change `DB_PASSWORD` after the first start, the database keeps the old password and every login fails with `Access denied`. Reset the data directory to fix that (see "Stopping and resetting").

This starts MySQL 8.4 with database `$DB_NAME` (default `myapp`), root password from `$DB_PASSWORD`, and port 3306. Data is stored in `docker/mysql/lib/`, which is git-ignored.

Wait until it is healthy:

```bash
docker compose ps          # STATUS should say "healthy"
```

Quick connection test:

```bash
docker exec -it docker-mysql mysql -uroot -p"$DB_PASSWORD" -e "SHOW DATABASES;"
```

You should see your database name (default `myapp`) in the list.

## Step 4: Start the app

Check that the variables are set in this terminal. The `echo` should print your password, and the app will not start without `JWT_SECRET`:

```bash
echo "$DB_PASSWORD"
echo "$JWT_SECRET" | head -c 8; echo
```

If either is empty, run `set -a; source .env; set +a` again (Step 3).

```bash
./mvnw spring-boot:run
```

What happens on startup:

1. **Flyway** runs [V1__init.sql](../src/main/resources/db/migration/V1__init.sql). It creates `user`, `role` and `user_roles`, and seeds `ROLE_ADMIN` and `ROLE_USER`.
2. Spring Boot starts with the `dev` profile, which logs at DEBUG level, so expect very noisy console output.

The app is ready when you see a line like `Started BoilerplateApplication in ... seconds`.

Configuration (all in [application.properties](../src/main/resources/application.properties)):

| Setting | Value |
|---|---|
| Database URL | `jdbc:mysql://$DB_HOST:$DB_PORT/$DB_NAME` (defaults `localhost`, `3306`, `myapp`) |
| DB user / password | `$DB_USERNAME` (default `root`) / `$DB_PASSWORD` |
| JWT secret | `$JWT_SECRET`, expiry 15 minutes |
| Active profile | `$SPRING_PROFILES_ACTIVE` (default `dev`) |
| Server port | 8080 (Spring default, not set explicitly) |

## Step 5: Try it

### 5a. Confirm the lock works (expect 401)

```bash
curl -i http://localhost:8080/api/me
```

Expected: `401` with a JSON `ErrorResponse`.

### 5b. Register a user

```bash
curl -i -X POST http://localhost:8080/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"secret12","email":"alice@example.com"}'
```

Expected: `202 Accepted` with `data` containing `id`, `username`, `email` and `roles` (`ROLE_USER`). The password is no longer returned.

Constraints: username 3–20 characters, password 3–20 characters, and a valid email.

### 5c. Log in and capture the token

```bash
curl -s -X POST http://localhost:8080/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"secret12"}'
```

Expected: `200` with `{"data":{"accessToken":"eyJ..."}}`. Save it:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"secret12"}' | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
echo $TOKEN
```

The token expires after **15 minutes**, so log in again if you get a 401 later.

### 5d. Call a protected endpoint

```bash
curl -i http://localhost:8080/api/me -H "Authorization: Bearer $TOKEN"
```

Expected: `200` with your username and roles.

### 5e. Check the error paths

| Test | Command | Expected |
|---|---|---|
| Validation error | `curl -i -X POST localhost:8080/register -H "Content-Type: application/json" -d '{"username":"a"}'` | 400 with per-field messages |
| Duplicate username | Run 5b again | 409 "Username already taken" |
| Wrong password | Log in with a bad password | 401 |
| Bad token | `curl -i localhost:8080/api/me -H "Authorization: Bearer nonsense"` | 401 |
| Unknown URL | `curl -i -H "Authorization: Bearer $TOKEN" localhost:8080/nope` | 404 |
| Wrong method | `curl -i -X DELETE localhost:8080/login -H "Authorization: Bearer $TOKEN"` | 405 |
| Malformed JSON | `curl -i -X POST localhost:8080/login -H "Content-Type: application/json" -d '{bad'` | 400 |
| Removed endpoint | `curl -i -X POST localhost:8080/api/user -H "Content-Type: application/json" -d '{}'` | 401 |

Rerun this table after each change to catch regressions.

## Inspecting the database

```bash
docker exec -it docker-mysql mysql -uroot -p"$DB_PASSWORD" myapp \
  -e "SELECT id, username, email, LEFT(password, 7) AS hash_prefix FROM user; SELECT * FROM role; SELECT * FROM user_roles;"
```

The password hash should start with `$2a$`, which means BCrypt.

## Stopping and resetting

```bash
# Stop the app: Ctrl+C in its terminal

docker compose stop                 # stop MySQL, keep data
docker compose down                 # remove the container, keep data
```

To wipe the database and start clean (this deletes all data):

```bash
docker compose down
rm -rf docker/mysql/lib docker/mysql/log
docker compose up -d
```

## Rotating the JWT key

Do this if the key has been exposed (for example, it was once committed to git), or on a regular schedule. The app has one key, so a rotation logs everyone out. Tokens last 15 minutes, so this is barely noticeable.

1. Generate a new key: `openssl rand -base64 32`
2. Store it privately. Locally, paste it after `JWT_SECRET=` in `.env`. On a deployed host, set it in that host's secret store or environment settings. Never put it in the code.
3. Restart the app with the new value. Locally:
   ```bash
   set -a; source .env; set +a
   ./mvnw spring-boot:run
   ```
   If the app runs on more than one server, update all of them and restart them together. Servers with different keys reject each other's tokens.
4. Check it worked: a token issued before the rotation should now return `401` from `/api/me`, and a fresh login should return a token that returns `200`.
5. Check other places that might still use the old key: projects copied from this one, and any deployed copy started before the key was moved out of the code.

You don't need to rewrite git history. Once a key has been public, replacing it is the real fix.

## Running the tests

```bash
./mvnw test
./mvnw spotless:check     # formatting check (also runs in the verify phase)
```

Formatting is checked, not applied, so the build never rewrites your files. Run `./mvnw spotless:apply` yourself when you want to format.

Tests start their own throwaway MySQL with Testcontainers, so you only need Docker running. They do not use the `docker-compose` database or your `DB_PASSWORD` and `JWT_SECRET` values.

With Colima (as on this machine), Testcontainers may not find the Docker socket. If it fails to connect, set:

```bash
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
export TESTCONTAINERS_RYUK_DISABLED=true
```

## Troubleshooting

| Symptom | Likely cause and fix |
|---|---|
| `release version 17 not supported` or other compile errors | Wrong JDK. Redo Step 1. |
| `Communications link failure` or `Connection refused` | MySQL isn't running or isn't healthy yet. Check `docker compose ps`. |
| `Access denied for user 'root'@'172.19.0.1'` (or `localhost`) when starting the app | The app is using a different `DB_PASSWORD` from the one MySQL was created with. In the app's terminal, run `echo "$DB_PASSWORD"` and compare it with `grep '^DB_PASSWORD=' .env`. If they differ, run `set -a; source .env; set +a` and restart. If it's still denied, the database was created with an older password: reset it (see "Stopping and resetting"). |
| `Access denied for user 'root'` from `docker exec` | Same cause as above. Check `DB_PASSWORD` in that terminal, or reset the data directory if the password changed. |
| `Could not resolve placeholder 'DB_PASSWORD'` or `'JWT_SECRET'` | The variable isn't set in the terminal you started the app from. Run `set -a; source .env; set +a`. Spring Boot does not read `.env` on its own. |
| App fails to start with a key or Base64 error, or `JWT_SECRET` is `change-me` | `JWT_SECRET` is still the placeholder. Generate a real one with `openssl rand -base64 32` and put it in `.env`. |
| `yaml: while parsing a block mapping` from `docker-compose` | Indentation error in [docker-compose.yml](../docker-compose.yml). List items under `volumes:` must line up. |
| `Port 3306 is already in use` | A local MySQL is running. Stop it, or change the port mapping in [docker-compose.yml](../docker-compose.yml) and the URL in `application.properties`. |
| `Port 8080 was already in use` | Stop the other process, or run with `--server.port=8081`. |
| Maven can't find or write the repository | The path in `.mvn/maven.config` doesn't exist on your machine. See Step 2. |
| Flyway `Found non-empty schema` or `Validate failed` | The database has tables Flyway didn't create. Reset the database. |
| `spotless:check` fails in `verify` | Run `./mvnw spotless:apply` to format the code, then review the diff. |
| `401` on `/api/me` with a token | The token expired (15 minutes) or the header is not exactly `Authorization: Bearer <token>`. |
