# Disaster Management & Emergency Response System

Full-stack application built with **Java 25 (Spring Boot 4.0.11)**, **REST APIs**, **PostgreSQL**, and **React (Vite)**.

## Folder Structure

- `backend/` — Spring Boot REST API (`com.relief.disaster`)
- `frontend/` — React SPA (to be built next)
- `backend/database/schema.sql` — PostgreSQL DDL reference (Hibernate `ddl-auto=update` also auto-creates tables)

---

## Prerequisites on Windows

1. **JDK 25** (`JAVA_HOME` pointing to `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`)
2. **PostgreSQL 19** running on `localhost:5432` with database `disaster_db`:
   ```sql
   CREATE DATABASE disaster_db;
   ```
3. **Node.js (LTS)** for React frontend

> **Note on Maven Storage:** `backend/.mvn/maven.config` configures `-Dmaven.repo.local=D:/disaster-management-system/.m2/repository` so Maven dependencies stay on `D:` instead of filling `C:`.

---

## Running the Backend (`backend/`)

In Command Prompt (`cmd.exe`) or PowerShell:

```cmd
cd D:\disaster-management-system\backend
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot
set DB_PASSWORD=your_postgres_password
mvnw.cmd spring-boot:run
```

### Optional Environment Variables
- `DB_URL` (default: `jdbc:postgresql://localhost:5432/disaster_db`)
- `DB_USERNAME` (default: `postgres`)
- `DB_PASSWORD` (default: `postgres`)
- `JWT_SECRET` (override in production)
- `AI_PROVIDER` (`auto` | `gemini` | `groq` | `heuristic`, default: `auto`)
- `GEMINI_API_KEY` / `GROQ_API_KEY` (when omitted, falls back cleanly to the built-in `HeuristicCycloneAiService`)
- `OPENWEATHER_API_KEY` (optional live weather integration for `MeteorologicalApiService`)
- `SEED_DEMO_DATA` (default: `true` — seeds starter demo accounts, teams, resources, and shelters on an empty database)

### Default Seeded Demo Accounts (Password: `Password123`)
- **Authority:** `authority@relief.org`
- **Rescue Lead:** `rescue@relief.org`
- **Resource Manager:** `resource@relief.org`
- **Medical / Shelter Coordinator:** `coordinator@relief.org`
- **Affected Citizen:** `citizen@relief.org`

### API Documentation (Swagger UI)
Once running on port `8080`, open:
- `http://localhost:8080/swagger-ui.html`

### Running Tests
```cmd
cd D:\disaster-management-system\backend
mvnw.cmd test
```
