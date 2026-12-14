# Medicine Availability Finder

A web platform for Sri Lanka that helps people find which pharmacies currently have a specific medicine, so they can avoid unnecessary trips and delays in getting treatment. Pharmacies keep their own availability up to date.

> **Status:** Early stage. The backend has the database schema, error handling and the public search endpoint; the other endpoints are not built yet. The frontend has the public pages (search, pharmacy details, reports) built against a planned API contract and runs on fictional sample data in development. Pharmacy staff and administrator screens wait for sign-in.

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
  web/    React frontend
```

## Running the backend

Requirements: JDK 21, and a running Docker engine for the integration tests.

```powershell
cd apps/api
.\mvnw.cmd verify
```

To run the application, set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` and `APP_CORS_ALLOWED_ORIGIN` (see `apps/api/.env.example`), then run `.\mvnw.cmd spring-boot:run`. The health check is at `/actuator/health`.

## Running the frontend

Requirements: Node.js 22.22 or later.

```powershell
cd apps/web
npm install
npm run dev:sample
```

This serves the app at `http://localhost:5173` with fictional sample data, because the API endpoints do not exist yet. The other scripts (`lint`, `typecheck`, `test`, `build`) are listed in `apps/web/package.json`.

## License

Released under the [MIT License](LICENSE).
