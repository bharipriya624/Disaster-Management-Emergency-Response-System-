---
name: disaster-management-pr-review
description: >-
  Reviews Pull Requests for the Disaster Management & Emergency Response System
  across Java 25, Spring Boot 4.0.11, PostgreSQL/JPA, JWT RBAC,
  EmergencyRuleEngine invariants, SOLID adapters, and the Vite/React frontend.
  Use when reviewing PRs, diffs, or feature branches before merging into main.
---

# Disaster Management PR Review Checklist

Target repository: `D:\disaster-management-system`. Inspect `backend/pom.xml`, `backend/database/schema.sql`, `backend/src/main/resources/application.properties`, `backend/src/test/resources/application.properties`, and `frontend/package.json` when validating exact schema, dependency, or config changes.

## 1. Review Workflow

1. **Inspect diff & commit hygiene** against `origin/main` from `D:\disaster-management-system`:
   ```powershell
   git fetch origin
   git log --oneline origin/main..HEAD
   git diff --stat origin/main...HEAD
   git diff origin/main...HEAD
   ```
   - [ ] Commits follow Conventional Commits (`feat:`, `fix:`, `chore:`, `docs:`, `test:`, `refactor:`).
   - [ ] Zero leaked secrets or ignored build/runtime artifacts in diff or `git status -s` (`.m2/`, `target/`, `backend/target/`, `frontend/node_modules/`, `frontend/dist/`, `frontend/dist-ssr/`, `.env`, `.env.*`, `*.log`, real API keys, or hardcoded production `JWT_SECRET`/`DB_PASSWORD`).
2. **Run disk-safe `D:\` build and test checks** (never write caches to `C:`):
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
   $env:MAVEN_USER_HOME = 'D:\disaster-management-system\.m2'
   $env:npm_config_cache = 'D:\.npm-cache'

   Set-Location D:\disaster-management-system\backend
   .\mvnw.cmd clean test

   # When frontend/ files changed:
   Set-Location D:\disaster-management-system\frontend
   npm.cmd run build
   ```
3. **Validate review checks**:
   - [ ] Backend `.\mvnw.cmd clean test` passes with `0` failures, errors, or skipped tests.
   - [ ] Frontend `npm.cmd run build` (`tsc && vite build`, plus lint/test scripts if added) exits `0` when `frontend/` changed.
   - [ ] New/changed endpoints, rules, and edge cases include unit or `@SpringBootTest` + `MockMvc` test coverage.

## 2. Architecture, Security & SOLID Checklist

### Layered Architecture & DTOs
- [ ] Strict `controller -> dto -> service -> repository -> entity` separation under `com.relief.disaster`; controllers remain thin and delegate transactions/rules to services.
- [ ] All API request/response payloads use Java `record` DTOs (`dto.*`), never raw `@Entity` classes.
- [ ] Request DTOs enforce Bean Validation (`@NotBlank`, `@NotNull`, `@Positive`, `@Min`/`@Max`, `@Size`); primitive `int` fields are never used where omitted JSON defaults (`0`) would bypass validation.
- [ ] `GlobalExceptionHandler` maps domain/MVC/DB errors (`ResourceNotFoundException` 404, `DuplicateResourceException` 409, `BusinessRuleException` 400, `MethodArgumentNotValidException` 400, `MethodArgumentTypeMismatchException`, `DataIntegrityViolationException`) into `ApiErrorResponse` without leaking `ex.getMessage()` on HTTP `500`.

### Spring Security, JWT & 5-Role RBAC
- [ ] `SecurityConfig` preserves `SessionCreationPolicy.STATELESS` and `@EnableMethodSecurity`.
- [ ] Every controller endpoint declares explicit `@PreAuthorize` coverage across the 5 `Role` values (`AUTHORITY`, `RESCUE_LEAD`, `RESOURCE_MANAGER`, `COORDINATOR`, `CITIZEN`), or has an explicit justified public/all-authenticated contract.
- [ ] Public `POST /api/auth/register` (`AuthController` / `AuthService`) cannot mint privileged roles (`AUTHORITY`, `RESCUE_LEAD`, `RESOURCE_MANAGER`, `COORDINATOR`) without authorization.
- [ ] Resource-by-ID endpoints (e.g., `GET /api/distress-requests/{id}`, `GET /api/shelters/{id}`, `GET /api/disasters/{id}`) prevent IDOR via role or ownership checks.
- [ ] `JwtService` rejects weak `<32`-byte secrets rather than hashing with unsalted SHA-256; `JwtAuthenticationFilter` does not silently mask DB/infrastructure failures as `401`; `SecurityConfig` 401/403 handlers escape/serialize `request.getRequestURI()` safely; `/actuator/info` and Swagger exposure match security requirements.

### SOLID Adapters & Frontend Readiness
- [ ] `IAIService`: `RoutingAiService` (`@Primary`) delegates across `@Qualifier("geminiAdapter")`, `@Qualifier("groqAdapter")`, `@Qualifier("heuristicAiService")`; `getProviderName()` accurately reflects the provider that executes, and `AiPromptSupport.parseForecastJson` clamps strings to `CyclonePrediction` column limits (`60`/`120`/`1000`/`2000`).
- [ ] `IWeatherDataService`: `MeteorologicalApiService` cleanly isolates OpenWeatherMap mapping from fallback simulation and handles calm `0.0` wind / missing metrics properly.
- [ ] `INotificationService`: `NotificationDispatcher` routes across `ConsoleNotificationService`, `EmailNotificationService` (uses `Bcc`/per-recipient send instead of exposing all addresses in `To:`), and `WhatsAppNotificationService` (does not claim `delivered=true` for link-only generation).
- [ ] External `RestClient` clients (`GeminiAdapter`, `GroqAdapter`, `MeteorologicalApiService`) set connect/read timeouts and never leak `?key=` or `?appid=` query secrets in `WARN` logs (`ex.getMessage()`).
- [ ] Frontend (`frontend/`): `tsconfig.json` enables `"jsx": "react-jsx"` and `"DOM.Iterable"` for React; `vite.config.ts` / `VITE_API_BASE_URL` aligns with `CORS_ALLOWED_ORIGINS`; UI handles `ApiErrorResponse`, JWT auth, 401/403 states, and 5-role RBAC guards.

## 3. Disaster Domain & Transactional Integrity Checklist

- [ ] **M1 Auth (`AuthController`, `AuthService`)**: Email normalized lowercase, password bounded for BCrypt (`<=72` bytes), duplicate email throws `DuplicateResourceException` (409), audit logged.
- [ ] **M2 Disasters & Rule 3 (`DisasterController`, `DisasterIncidentService`, `EmergencyRuleEngine.validateNoDuplicateIncident`)**: Rejects active (`not RESOLVED/CLOSED`) duplicate `DisasterType` + overlapping location within `duplicateIncidentWindowHours` (`6`h) with `409`; verify `locationsOverlap` avoids substring false positives (e.g., `"Ward 1"` vs `"Ward 14"`) and word-order misses, and guards against concurrent duplicate inserts.
- [ ] **M3 Distress & Rule 2 (`DistressRequestController`, `DistressRequestService`, `applyCriticalIncidentRule`, `shouldFlagImmediateDistress`)**: Flags `CRITICAL` urgency or linked/overlapping `CRITICAL` `ACTIVE` incidents (never `RESOLVED`/`CLOSED` incidents) and notifies `AUTHORITY`/`RESCUE_LEAD`.
- [ ] **M4 Cyclone AI & Rule 1 (`CyclonePredictionController`, `CyclonePredictionService`, `applyCycloneEarlyWarningRule`)**: Triggers `CYCLONE_EARLY_WARNING` to `"ALL"` when `cycloneProbabilityPercent >= 75` (`app.rules.cyclone-warning-threshold-percent`), produces shelter/food/water/medical demand estimates, and properly manages active forecast state without skewing `AnalyticsService`.
- [ ] **M5 Rescue (`RescueController`, `RescueService`)**:
  - [ ] `dispatchTeam` guards `RescueTeam` (`AVAILABLE`) and `DistressRequest` (not `DISPATCHED`/`IN_PROGRESS`/`RESOLVED`) with pessimistic locking (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) or `@Version` to prevent double-dispatch races.
  - [ ] `updateMissionStatus` enforces `ASSIGNED -> EN_ROUTE -> IN_PROGRESS -> COMPLETED` (`validateTransition`), sets `completedAt`, marks distress `RESOLVED`, restores team `AVAILABLE`, and blocks unsafe `DEPLOYED -> AVAILABLE` status overrides while missions are active.
- [ ] **M6 Resources & Rule 4 (`ResourceController`, `ResourceService`, `ReliefResourceRepository`)**:
  - [ ] `restockResource` and `allocateResource` acquire `findByIdForUpdate` (`PESSIMISTIC_WRITE`).
  - [ ] `validateResourceAllocation` rejects `<= 0` or `> availableStock`; `evaluateLowStockAndNotify` sends one-time `LOW_STOCK_WARNING` (`lowStockAlertSent`) below `20.0%` (consistent with `ResourceResponse.stockPercent` rounding), resets cleanly on restock `>= 20.0%`, preserves stock baseline intent, and prevents `int` overflow (`Math.addExact` / `@Max`).
- [ ] **M7 Shelters, Evacuees & Rule 5 (`ShelterController`, `ShelterService`, `ShelterRepository`)**:
  - [ ] `registerEvacuee` (and `updateShelterStatus`) acquires `findByIdForUpdate` (`PESSIMISTIC_WRITE`).
  - [ ] `validateShelterCheckIn` blocks `CLOSED`, `FULL`, and `currentOccupancy >= maxCapacity` (100%); `evaluateShelterCapacityAfterCheckIn` flips `PRE_OPENED -> OPEN`, sets `ShelterStatus.FULL` at 100%, deduplicates `>= 85.0%` alerts (no alert storm per check-in), and decrements occupancy on discharge/checkout if supported.
- [ ] **M8 Notifications (`NotificationController`, `NotificationDispatcher`, `NotificationRecord`)**: Notification `title` (`<= 200`) and `message` (`<= 2000`) are safely clamped/bounded before save so long incident/cyclone/shelter titles never roll back parent transactions; `whatsappUrl` (`<= 2000`) avoids splitting `%XX` URL encodings.
- [ ] **M9 Analytics (`AnalyticsController`, `AnalyticsService`)**: Division-by-zero guards on empty shelters/resources/missions and accurate status filters.
- [ ] **M10 Audit Logs (`AuditLogController`, `AuditLogService`)**: Mutating flows record `actorEmail`, `actorRole`, `action`, `entityType`, `entityId`, and clamped `details` (`<= 2000`).

## 4. Spring Data JPA & PostgreSQL Checklist

- [ ] `backend/database/schema.sql` matches all `@Entity` tables, columns, lengths, `CHECK` constraints (`available_stock >= 0`, `current_occupancy >= 0 AND current_occupancy <= max_capacity`, `age BETWEEN 0 AND 120`, `member_count >= 1`, `max_capacity >= 1`, `initial_stock >= 1`), `UNIQUE` constraints, and indexes on foreign keys and filter/sort columns (`created_at`, `status`, `severity`, `target_role`, `shelter_id`, `rescue_team_id`, `entity_type`).
- [ ] `spring.jpa.open-in-view=false` is honored across main and test configs (no lazy-load reliance outside `@Transactional`).
- [ ] List/read paths avoid N+1 queries on `@ManyToOne(fetch = FetchType.LAZY)` fields (use `@EntityGraph` or `JOIN FETCH`), avoid full-table `findAll()` aggregation in `AnalyticsService`, and use `Pageable` on unbounded collections.
- [ ] Database transactions and `PESSIMISTIC_WRITE` row locks never wrap external HTTP (`RestClient`) or synchronous SMTP (`JavaMailSender`) I/O (use `AFTER_COMMIT` events for external notifications).
- [ ] Spring Boot `4.0.11` / Java `25` rules: Jackson 3 uses `tools.jackson.databind.*`, integration tests use `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`, DTOs use Java `record`s (no Lombok), and production defaults do not rely on `DB_PASSWORD=postgres`, `SEED_DEMO_DATA=true`, or fallback `JWT_SECRET`.

## 5. Required PR Review Output Format

Return every review using this structure:

```markdown
### Summary
- Branch / Diff Scope: `<source-branch> -> <target-branch>` (`<files changed>`)
- Verification Run (`D:\` caches): `.\mvnw.cmd clean test` (`<pass/fail, counts>`), `npm.cmd run build` (`<pass/fail/N/A>`)
- Overview: <1-3 concise sentences summarizing purpose and risk level>

### Blockers
- **[Severity: Critical|High]** `<title>` — [`<path>:<line>`](file:///<abs-path>#L<line>)
  - Issue: <concrete defect, race, security hole, or invariant breach>
  - Required Fix: <specific actionable remediation>

### Suggestions
- **[Severity: Medium|Low]** `<title>` — [`<path>:<line>`](file:///<abs-path>#L<line>)
  - Note: <non-blocking improvement, cleanup, or missing test case>

### Checklist
- [x] Workflow, Git Hygiene & `D:\` Tests/Build
- [ ] Architecture, Security & SOLID
- [ ] Disaster Domain & Transactional Integrity (Rules 1–5)
- [ ] Spring Data JPA & PostgreSQL

### Verdict
`Approve` | `Approve with Minor Comments` | `Request Changes`
```
