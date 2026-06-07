# Running IssueFlow

## Prerequisites
- JDK 21 (`java -version` should report 21). The project uses Spring Boot 3.4.2 and is built with the Maven Wrapper, so a separate Maven install is not required.
- Docker (for the bundled PostgreSQL via `compose.yml`). If you'd rather run Postgres yourself, just make sure it's reachable at the URL/credentials in `src/main/resources/application.yaml` (`jdbc:postgresql://localhost:5432/issueflow`, user/password `issueflow`/`issueflow`, db `issueflow`).

Verify your toolchain:
```
./mvnw -v
```

## 1. Start the database
From the project root (`issueflow-java/`):
```
docker compose up -d
```
This starts a PostgreSQL container exposing port `5432` with the credentials referenced above. Hibernate creates/updates the schema automatically (`spring.jpa.hibernate.ddl-auto: update`), so no manual migration step is needed.

## 2. Build
```
./mvnw clean package
```
This compiles the project, runs the test suite (see below for running it on its own), and produces `target/issueflow-0.0.1-SNAPSHOT.jar`.

To skip tests during packaging:
```
./mvnw clean package -DskipTests
```

## 3. Run the application
Either run it directly with the Spring Boot Maven plugin:
```
./mvnw spring-boot:run
```
or run the packaged jar:
```
java -jar target/issueflow-0.0.1-SNAPSHOT.jar
```
The API is then available at `http://localhost:8080`.

### First-time use — bootstrap admin account
Per the spec, *every* endpoint sits behind JWT auth (only `POST /auth/login` is public) — including `POST /users`. That's a chicken-and-egg problem on a brand-new database: nothing can create the first user without already being authenticated. To resolve it, the app seeds a single bootstrap ADMIN account on startup **only when the `users` table is empty**:

```
username: admin
password: admin123
```

(See `AdminBootstrapSeeder` — it logs these credentials at startup too.) Log in with them to obtain a JWT, then use that token to register real users, create projects/tickets, etc.:
```
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"admin\",\"password\":\"admin123\"}"

curl -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <accessToken from login>" \
  -d "{\"username\":\"jdoe\",\"email\":\"jdoe@example.com\",\"fullName\":\"Jane Doe\",\"role\":\"DEVELOPER\",\"password\":\"secret123\"}"
```
Use the returned `accessToken` as a `Bearer` token (`Authorization: Bearer <token>`) on all other endpoints — every route except `POST /auth/login` requires authentication (see `README.md` for the full API contract). These are intentionally simple, well-known bootstrap credentials suitable for a take-home assignment, not a production deployment.

## 4. Explore the API

### Interactive API docs (Swagger UI)
The application serves a live, browsable OpenAPI console generated directly from the controllers:

http://localhost:8080/swagger-ui/index.html

Click **Authorize**, paste a JWT obtained from `POST /auth/login` (no `Bearer ` prefix needed — Swagger adds it), and every protected endpoint becomes directly callable from the browser — no curl/Postman required to explore the contract. The raw OpenAPI document is at `http://localhost:8080/v3/api-docs`.

### Postman collection
A ready-to-run collection that walks the full golden path (register → login → project → ticket → auto-assignment → dependency → comment + `@mention` → attachment → CSV export/import → soft-delete/restore → audit log) is committed at [`postman/IssueFlow.postman_collection.json`](postman/IssueFlow.postman_collection.json).

1. Import it into Postman (File → Import → select the file).
2. Run **Auth → Login** first — its test script captures the returned token into the collection's `{{accessToken}}` variable, which every other request reuses automatically via the collection-level Bearer auth.
3. Run any request individually, or run a folder/the whole collection through the Collection Runner. IDs returned by `Create project` / `Create ticket` / `Add a comment` / `Upload attachment` are likewise captured into collection variables (`projectId`, `ticketId`, `commentId`, `attachmentId`, …) so downstream requests resolve them without manual edits.

## 5. Run the tests
The test suite uses an in-memory H2 database (configured in `src/test/resources/application.yaml`) so it does not require the Postgres container to be running.
```
./mvnw test
```
This runs both the unit tests (Mockito-based service/component tests) and the integration tests (`@SpringBootTest` + `MockMvc`, including the JWT auth flow and an optimistic-locking concurrency test).

## Configuration reference
Key settings live in `src/main/resources/application.yaml` under the `issueflow.*` prefix:
- `issueflow.jwt.secret` / `issueflow.jwt.expiration-seconds` — JWT signing key and access-token lifetime. Override the secret via an environment-specific profile or env var for any real deployment.
- `issueflow.escalation.interval-ms` — how often the auto-escalation scheduler runs.
- `issueflow.attachments.storage-dir` / `max-size-bytes` / `allowed-content-types` — local-disk attachment storage location, size limit, and allowed MIME types.

## Stopping
```
docker compose down
```
