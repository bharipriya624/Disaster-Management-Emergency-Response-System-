---
name: disaster-management-dev
description: >-
  Guides Windows disk-safe builds, PostgreSQL setup, Spring Boot 4.0.11 / Java 25
  conventions, and verification checks for the Disaster Management & Emergency
  Response System. Activate when developing, testing, running, or reviewing the
  backend, database schema, or frontend in this repository.
---

# Disaster Management Dev Workflow

Repository root: `D:\disaster-management-system` (`backend/` Spring Boot API on port `8080`, `frontend/` Vite SPA on port `5173`). Inspect `backend/pom.xml`, `backend/database/schema.sql`, `backend/src/main/resources/application.properties`, and `backend/src/test/resources/application.properties` when full property or DDL details are needed.

## 1. Disk-Safe Windows Environment (`D:\`)

`backend/.mvn/maven.config` pins `-Dmaven.repo.local=D:/disaster-management-system/.m2/repository`, **but** `backend/mvnw.cmd` still writes Maven Wrapper distributions to `$HOME/.m2/wrapper/dists` (`C:`) unless `MAVEN_USER_HOME` is set. Likewise, `npm.cmd` defaults its cache to `%LOCALAPPDATA%\npm-cache` (`C:`). Always set `D:\` caches and call `npm.cmd`/`npx.cmd` (avoids PowerShell `.ps1` execution-policy errors).

### PowerShell

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
$env:MAVEN_USER_HOME = 'D:\disaster-management-system\.m2'
$env:npm_config_cache = 'D:\.npm-cache'
```

### Command Prompt (`cmd.exe`)

```cmd
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot
set MAVEN_USER_HOME=D:\disaster-management-system\.m2
set npm_config_cache=D:\.npm-cache
```

Keep `npm_config_cache` outside the repo (`D:\.npm-cache`) because `.m2/` is in `.gitignore` while `.npm-cache/` is not.

### Validate Environment

```powershell
& "$env:JAVA_HOME\bin\java.exe" -version   # Expect OpenJDK 25.0.5.x
npm.cmd config get cache                    # Expect D:\.npm-cache
```

## 2. Database, Run/Test, Swagger/Actuator & Seeded Accounts

### PostgreSQL (`disaster_db`)

- Ensure PostgreSQL 19 is running on `localhost:5432` and create the database:
  ```sql
  CREATE DATABASE disaster_db;
  ```
- Hibernate runs with `spring.jpa.hibernate.ddl-auto=update` and `spring.jpa.open-in-view=false`; `backend/database/schema.sql` holds the 12-table DDL reference.
- Defaults in `backend/src/main/resources/application.properties` (override via env vars):
  - DB: `DB_URL` (`jdbc:postgresql://localhost:5432/disaster_db`), `DB_USERNAME` (`postgres`), `DB_PASSWORD` (`postgres`)
  - Auth/CORS: `JWT_SECRET`, `JWT_EXPIRATION_MS` (`86400000`), `CORS_ALLOWED_ORIGINS` (`http://localhost:5173,http://localhost:3000`)
  - Rules: `CYCLONE_WARNING_THRESHOLD` (`75`), `DUPLICATE_INCIDENT_WINDOW_HOURS` (`6`)
  - AI/Weather: `AI_PROVIDER` (`auto` | `gemini` | `groq` | `heuristic`), `GEMINI_API_KEY`, `GEMINI_MODEL` (`gemini-2.0-flash`), `GROQ_API_KEY`, `GROQ_MODEL` (`llama-3.3-70b-versatile`), `OPENWEATHER_API_KEY`
  - Seeding: `SEED_DEMO_DATA` (`true`)

### Run & Test Commands

- **Backend tests** (uses `backend/src/test/resources/application.properties`: H2 `MODE=PostgreSQL`, `ddl-auto=create-drop`, `app.ai.provider=heuristic`, `app.seed.enabled=false`):
  ```powershell
  Set-Location D:\disaster-management-system\backend
  .\mvnw.cmd test        # or .\mvnw.cmd clean test
  ```
  (`cmd.exe`: `mvnw.cmd test` / `mvnw.cmd clean test`)
- **Backend server** (port `8080`):
  ```powershell
  Set-Location D:\disaster-management-system\backend
  .\mvnw.cmd spring-boot:run
  ```
- **Frontend** (`D:\disaster-management-system\frontend`; Vite `^8.4.5` + TypeScript `~7.1.2` in `frontend/package.json`):
  ```powershell
  Set-Location D:\disaster-management-system\frontend
  npm.cmd install
  npm.cmd run dev        # Vite dev server on http://localhost:5173
  npm.cmd run build      # Runs tsc && vite build
  ```

### Swagger & Actuator Checks

With the backend running on `8080` (`SecurityConfig` permits `/actuator/health`, `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`; `/actuator/info` requires a JWT):

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8080/v3/api-docs | Select-Object openapi, info
# Swagger UI in browser: http://localhost:8080/swagger-ui.html (bearerAuth JWT scheme)
```

### `DemoDataSeeder` Accounts

When `SEED_DEMO_DATA=true` and `app_users` is empty, `com.relief.disaster.config.DemoDataSeeder` seeds 2 `RescueTeam`s, 5 `ReliefResource`s, 3 `Shelter`s, and 5 users—all with password `Password123`:

| Role (`Role` enum) | Email |
| :--- | :--- |
| `AUTHORITY` | `authority@relief.org` |
| `RESCUE_LEAD` | `rescue@relief.org` |
| `RESOURCE_MANAGER` | `resource@relief.org` |
| `COORDINATOR` | `coordinator@relief.org` |
| `CITIZEN` | `citizen@relief.org` |

## 3. Spring Boot 4.0.11 / Java 25 Conventions

- **Stack**: `spring-boot-starter-parent` `4.0.11`, Java `25`, `springdoc-openapi-starter-webmvc-ui` `3.0.3`, `jjwt-*` `0.12.7`, PostgreSQL runtime driver, H2 test driver (`backend/pom.xml`).
- **Jackson 3**: Import `tools.jackson.databind.*` (e.g., `tools.jackson.databind.JsonNode`, `tools.jackson.databind.json.JsonMapper`)—not `com.fasterxml.jackson.databind.*`.
- **MockMvc test slice**: Import `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc` on `@SpringBootTest` integration tests.
- **Java `record`s (no Lombok)**: Lombok is absent from `backend/pom.xml`. Use Java `record`s for DTOs (`dto.*.*Dtos`, `OperationalAnalyticsResponse`, `AuditLogResponse`, `ApiErrorResponse`) and value snapshots (`CycloneAnalysisInput`, `CycloneForecastResult`, `OperationalContextSnapshot`, `WeatherSnapshot`); keep JPA `@Entity` classes with explicit getters/setters.
- **Layered packages (`com.relief.disaster`)**: `config`, `controller`, `dto`, `entity` (`entity.enums`), `exception` (`GlobalExceptionHandler`), `repository`, `security` (`SecurityConfig`, `JwtService`, `JwtAuthenticationFilter`, `CustomUserDetailsService`, `AppUserPrincipal`, `SecurityUtils`), and `service` (`ai`, `weather`, `notification`, `rules`, `audit`).
- **SOLID abstractions**:
  - `IAIService`: `RoutingAiService` (`@Primary`) selects `@Qualifier("geminiAdapter")`, `@Qualifier("groqAdapter")`, or `@Qualifier("heuristicAiService")` via `app.ai.provider` with fallback to heuristic.
  - `IWeatherDataService`: `MeteorologicalApiService` fetches optional OpenWeatherMap telemetry or falls back to manual/default metrics.
  - `INotificationService`: `NotificationDispatcher` routes across `ConsoleNotificationService`, `EmailNotificationService`, and `WhatsAppNotificationService`.
- **`EmergencyRuleEngine` (`service/rules/EmergencyRuleEngine.java`)**:
  1. **Cyclone early warning**: `applyCycloneEarlyWarningRule` broadcasts `CYCLONE_EARLY_WARNING` to `"ALL"` when `cycloneProbabilityPercent >= 75` (`app.rules.cyclone-warning-threshold-percent`).
  2. **Critical distress flagging**: `applyCriticalIncidentRule` flags matching pending `DistressRequest`s (`sameIncident` or `locationsOverlap`) and alerts `AUTHORITY` + `RESCUE_LEAD`; `shouldFlagImmediateDistress` flags `CRITICAL` urgency or linked/overlapping `CRITICAL` `ACTIVE` incidents.
  3. **Duplicate incident guard**: `validateNoDuplicateIncident` rejects same `DisasterType` + overlapping location (`locationsOverlap`, excluding `RESOLVED`/`CLOSED`) within `6`h (`app.rules.duplicate-incident-window-hours`) via `DuplicateResourceException` (`409`).
  4. **Resource `< 20%` low-stock**: `validateResourceAllocation` rejects `<= 0` or `> availableStock`; `evaluateLowStockAndNotify` sends one-time `LOW_STOCK_WARNING` (`lowStockAlertSent`) to `RESOURCE_MANAGER` + `AUTHORITY` below `20.0%` (reset on restock `>= 20.0%`).
  5. **Shelter `85%` / `100%` capacity**: `validateShelterCheckIn` blocks `CLOSED` or `currentOccupancy >= maxCapacity`; `evaluateShelterCapacityAfterCheckIn` sets `ShelterStatus.FULL` at `100%` and alerts `COORDINATOR` + `AUTHORITY` at `>= 85.0%` and `100%`.
- **Pessimistic write locks**: Keep `@Lock(LockModeType.PESSIMISTIC_WRITE)` on `ReliefResourceRepository.findByIdForUpdate` (`ResourceService.restockResource`, `allocateResource`) and `ShelterRepository.findByIdForUpdate` (`ShelterService.registerEvacuee`).

## 4. Git Feature-Branch & Verification Checklist

- **Branching**: Never commit directly to `main`; work on `feature/<scope>` branches (e.g., `feature/backend-implementation`, `feature/frontend-implementation`).
- **Pre-commit verification**:
  1. Confirm `JAVA_HOME`, `MAVEN_USER_HOME`, and `npm_config_cache` point to `D:\` / JDK 25 and no artifacts leaked into `C:\Users\<user>\.m2` or `AppData\Local\npm-cache`.
  2. From `backend/`, run `.\mvnw.cmd test` (or `.\mvnw.cmd clean test`) and verify `BUILD SUCCESS` with `0` failures/errors/skips.
  3. When frontend work is present, run `npm.cmd run build` from `frontend/` and verify clean exit (`0`).
  4. When running the app locally, verify `GET /actuator/health` (`UP`) and `GET /v3/api-docs`.
  5. From `D:\disaster-management-system`, run `git status -s` and `git diff --stat` to confirm `.m2/`, `backend/target/`, `frontend/node_modules/`, `frontend/dist/`, `.env`, and `*.log` remain untracked/ignored and only intended files are staged.
