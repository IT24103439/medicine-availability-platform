# Medicine Availability Finder

A web platform for Sri Lanka that helps people find which pharmacies currently have a specific medicine, so they can avoid unnecessary trips and delays in getting treatment. Pharmacies keep their own availability up to date.

> **Status:** Early stage. The backend has the database schema and the public endpoints (search, pharmacy details and availability, report submission) with rate limiting; the backend validates sign-in tokens, and the frontend can sign people in (when configured), but a signed-in person can register a pharmacy and follow its approval, and administrators can approve, reject or suspend pharmacies through the API, and there are administrator screens for reviewing registrations, maintaining the medicine catalogue and localities, and reviewing reports. Rejected registrations can be corrected and resubmitted. Approved pharmacies can list their medicines and keep each status confirmed. The frontend has the public pages (search, pharmacy details, reports) and works against the real API, or against fictional sample data for review without a backend. Pharmacy staff and administrator screens wait for sign-in.

## Technology Stack

| Area            | Technology                |
| --------------- | ------------------------- |
| Frontend        | React, TypeScript         |
| Backend         | Java 21, Spring Boot      |
| Data access     | Spring Data JPA, Flyway   |
| Database        | PostgreSQL                |
| Identity / Auth | WSO2 Identity Server      |
| CI/CD           | GitHub Actions            |

Sign-in uses WSO2 Identity Server, the open-source product, run by the project. It is free software but needs its own always-on host, so where it runs in production is still to be decided.

## Repository Structure

```text
apps/
  api/    Spring Boot backend
  web/    React frontend
  e2e/    Browser tests that run the whole application locally
```

## Running the backend

Requirements: JDK 21, and a running Docker engine for the integration tests.

```powershell
cd apps/api
.\mvnw.cmd verify
```

To run the application, set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `APP_CORS_ALLOWED_ORIGIN` and the three token settings `APP_SECURITY_ISSUER`, `APP_SECURITY_AUDIENCE` and `APP_SECURITY_JWKS_URI` (see `apps/api/.env.example`), then run `.\mvnw.cmd spring-boot:run`. The health check is at `/actuator/health`.

## Running the frontend

Requirements: Node.js 22.22 or later.

```powershell
cd apps/web
npm install
npm run dev:sample
```

This serves the app at `http://localhost:5173` with fictional sample data and needs no backend. To use the real API instead, start the backend (see above), copy `apps/web/.env.example` to `apps/web/.env.local` and run `npm run dev`. The API only accepts requests from the origin set in `APP_CORS_ALLOWED_ORIGIN`, which must match the address of the frontend (`http://localhost:5173` by default). Sign-in stays hidden until `VITE_OIDC_AUTHORITY` and `VITE_OIDC_CLIENT_ID` are set in `.env.local`; register the app as a public single-page client at the identity provider with the redirect address `<frontend origin>/auth/callback`. The other scripts (`lint`, `typecheck`, `test`, `build`) are listed in `apps/web/package.json`.

## Running the end-to-end tests

The browser tests in `apps/e2e` start PostgreSQL (Docker), the API, a stand-in sign-in provider and the built frontend on spare local ports, run one journey from catalogue to report review, and stop everything again. They need Docker running, `JAVA_HOME` set to a Java 21 installation, and `npm ci` done in `apps/web`. They are not part of CI.

```
cd apps/e2e
npm ci
npm run install-browser
npm test
```

## License

Released under the [MIT License](LICENSE).
