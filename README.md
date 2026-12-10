# Medicine Availability Finder

A web platform for Sri Lanka that helps people find which pharmacies currently have a specific medicine, so they can avoid unnecessary trips and delays in getting treatment. Pharmacies keep their own availability up to date.

> **Status:** Early stage. The backend project is set up. The frontend has not been started yet.

## Technology Stack

| Area            | Technology                |
| --------------- | ------------------------- |
| Frontend        | React, TypeScript         |
| Backend         | Java 21, Spring Boot      |
| Data access     | Spring Data JPA, Flyway   |
| Database        | PostgreSQL                |
| Identity / Auth | Choreo Identity           |
| CI/CD           | GitHub Actions            |

Choreo Identity is used for development and evaluation. Its free trial lasts 30 days, so a live deployment needs a paid plan or an arrangement with the vendor.

## Repository Structure

```text
apps/
  api/    Spring Boot backend
  web/    React frontend (not started)
```

## Running the backend

Requirements: JDK 21, and a running Docker engine for the integration tests.

```powershell
cd apps/api
.\mvnw.cmd verify
```

To run the application, set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` (see `apps/api/.env.example`), then run `.\mvnw.cmd spring-boot:run`. The health check is at `/actuator/health`.

## License

Released under the [MIT License](LICENSE).
