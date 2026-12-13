# Product

We build a Student Jobs application tracking system.

# Core item

People track an Application from draft to approval.

# Status table

| From | To | Result |
|---|---|---|
| DRAFT | SUBMITTED | Allowed |
| SUBMITTED | APPROVED | Allowed |
| DRAFT | APPROVED | Forbidden |
| APPROVED | DRAFT | Forbidden |

# Forbidden - why

DRAFT → APPROVED is forbidden because an application must be submitted before it can be approved.

APPROVED → DRAFT is forbidden because an approved application cannot return to an editable draft state.

# Package diagram

dto             client           handler          config
(JSON later)   (HTTP later)    (HTTP week 9)      Application
ApplicationService
RuleConfig
\              \                /                 |
\              \              /           injects Rule
\              \            /                  |
domain
ApplicationId
ApplicationStatus
ApplicationPolicy
ApplicationRule
ApplicationTransitionRule
ApprovedApplicationCannotReturnToDraftRule

                    no Spring imports

## Lab 5 Security Rules

| Action                  | RECRUITER | MANAGER | No token |
|-------------------------|---|---|---|
| POST /api/v1/auth/login | allowed | allowed | allowed |
| Create application      | allowed | allowed | 401 |
| Read application        | allowed | allowed | 401 |
| Submit application      | 403 | allowed | 401 |
| GET /api/me             | allowed | allowed | 401 |
| GET /actuator/health    | allowed | allowed | allowed |
| Swagger / OpenAPI       | allowed | allowed | allowed |
| Anything else           | 403 | 403 | 401 |
## Student registration and PostgreSQL

Students may register with a full name, username, email and password, then log in
through the same JWT endpoint used in Lab 5. Usernames and emails are normalized
to lowercase and database constraints prevent duplicate accounts. Passwords are
stored as BCrypt hashes (never plaintext). Registration always creates a STUDENT
account; the caller cannot choose a staff role.

The development data now lives in a new database called `student_jobs`. The
old Lab 1–5 database `css` is not deleted or migrated. Create a separate
`student_jobs_test` database for integration tests. In pgAdmin, open Query Tool
on the **postgres** database as an administrative role and run these commands
**individually** (CREATE DATABASE cannot run inside a transaction):

```sql
CREATE DATABASE student_jobs OWNER css;
CREATE DATABASE student_jobs_test OWNER css;
```

The existing local classroom role `css` is reused. If you configured a different
PostgreSQL username or password, set `CSS_DB_USER` and `CSS_DB_PASSWORD` in the
terminal rather than editing secrets into the repository. The development
database URL defaults to `jdbc:postgresql://localhost:5432/student_jobs`; change
it with `CSS_DB_URL` if needed. Integration tests activate the `test` profile
and use `CSS_TEST_DB_URL` (defaults to the separate test database).
Do not point the test URL at a database with real data: the existing rollback
tests delete rows in the test schema.

Run `mvn verify` and `mvn install`, then `mvn -pl app spring-boot:run`. Flyway applies the untouched V1
migration and the new V2 migration. V2 creates `student_account` and adds
`job_application.student_id` as a nullable foreign key. Staff-created / legacy
applications can have no student owner. Hibernate still validates the schema.
Open http://localhost:8080/ to register and log in.

### API additions

| Method and path | Access | Success |
|---|---|---|
| POST /api/v1/auth/register | Public | 201 |
| POST /api/v1/auth/login | Public | 200 + JWT |
| GET /api/me | All three authenticated roles | 200 |
| POST /api/v1/applications | STUDENT, RECRUITER, MANAGER | 201 |
| GET /api/v1/applications/{id} | Student owner or staff | 200 |
| GET /api/v1/applications/mine | STUDENT only | 200 |
| POST /api/v1/applications/{id}/submit | MANAGER only | 200 |

Registration example:

```json
{
  "fullName": "Demo Student",
  "username": "demo_student",
  "email": "demo_student@example.com",
  "password": "example-password-123"
}
```

An invalid registration returns 400, duplicate username or email returns 409,
missing/invalid JWT returns 401, and a student attempting a manager-only action
returns 403. Reading another student's application returns 404. The server
derives ownership from the authenticated JWT, not a user-supplied owner ID.

Classroom staff credentials are available only in dev.
Production staff accounts use separate passwords supplied
through environment variables. Public registration is
intended for educational demonstration.

### Inspect persistence in pgAdmin

Open Query Tool for `student_jobs` and run:

```sql
SELECT id, username, email, full_name, role, created_at
FROM student_account ORDER BY created_at DESC;

SELECT a.title, a.status, s.username
FROM job_application a
LEFT JOIN student_account s ON s.id = a.student_id
ORDER BY a.created_at DESC;
```

The registration integration tests verify BCrypt persistence, real login/JWT,
duplicate handling, validation, role restrictions and student ownership. The
previous status, transaction and REST tests are kept.

## Downstream

Student Jobs keeps the existing manager-only `DRAFT → SUBMITTED` transition.
The required HR eligibility check is one `POST /eligibility-checks`, before changing
the status, with JSON containing only the existing business key.
**A timeout fails the action: the application remains DRAFT and the portal receives
503 DOWNSTREAM (downstream unavailable).** This is a required check, not a
notification sent after commit.

| Downstream outcome | Portal response | Database status |
|---|---|---|
| 2xx within timeout | 200 | SUBMITTED |
| Timeout, connection refused, 429 or 5xx | 503, DOWNSTREAM | DRAFT |
| Other 4xx (for example 400) | 422, DOWNSTREAM_REJECTED | DRAFT |
| Repeat after successful submission | 200, no downstream call | SUBMITTED |

The existing registration notification port remains plain Java (its legacy
implementation is still a no-op). The required check uses
`ApplicationEligibilityPort` in domain and `HrEligibilityClient` in client;
both downstream exceptions are plain Java RuntimeExceptions. The single
RestClient is constructed by Boot's observed builder from DownstreamProperties:
both connect and read timeouts use the configured Duration (dev: 2s).
The service locks the existing row during submission, checks idempotence before
the outbound call, and changes its status only on success.
There is **no read to retry** and no retry around the POST.
A failed attempt may be submitted again by the manager; a successful transition
does not call HR twice. The HR check is read-like in business meaning and must not
reserve resources or perform an irreversible action.

The socket tests use JDK HttpServer: one sleeps 1s with a 200ms client
(the 200ms value is test-only); others return 429/5xx and other 4xx. Integration
tests verify API 503/422, the unchanged database status, one POST, correlation
propagation and successful submission without a second outbound call.

### Observability

We ship **logs** and **metrics**. The correlation filter runs before security,
chooses one ID (client-supplied if clean, otherwise a UUID), echoes
`X-Correlation-Id`, sets MDC, and clears the ID in finally. Advice, security
handlers and the outbound request all use it. The log pattern includes
`correlationId=%X{correlationId:-}`; the downstream failure line has no personal
data or token. Boot's RestClient.Builder carries in-process Micrometer
observations. Only health and info are exposed; metrics, env and heapdump are 404.

### Local failure demonstration (optional test fixture)

Start the usual dev Spring Boot application, then in a second terminal run:

```powershell
python app/src/test/resources/mock_hr.py --mode success
```

This test-only mock is not a second product/service to deploy, and isn't part of
the runtime image. Register/create a DRAFT using the existing UI, log in as
manager and submit it. The mock returns 204; the portal returns 200 and the
application is SUBMITTED. Repeating the same submit returns 200 with no extra
POST. Stop the mock with Ctrl+C and start it with `--mode unavailable`,
`--mode rejected` or `--mode timeout`. Use a fresh DRAFT for each failure and
check that it stays DRAFT. The mock prints the incoming correlation ID but
not the payload. With no mock running, connection refused also produces 503.

## Delivery (Lab 6)

No new endpoint, role, or table was introduced in Lab 6. Existing registration,
the STUDENT role, and V2 migration were added and merged before this lab.
The existing migrations are unchanged.

### Docker on Windows PowerShell

Start PostgreSQL on your host (student_jobs exists from the earlier registration
upgrade) and Docker Desktop. Stop any local application using port 8080.

```powershell
docker build -t student-jobs:local .
```

Provide database credentials through environment variables at runtime. The
classroom user and password are configured on your own PostgreSQL instance.
Generate a temporary local JWT signing key instead of committing one:

```powershell
$env:CSS_DB_USER = "css"
$env:CSS_DB_PASSWORD = Read-Host "PostgreSQL password"
$env:CSS_JWT_SECRET = ([guid]::NewGuid().ToString("N")) + ([guid]::NewGuid().ToString("N"))
docker run --rm --name student-jobs -p 127.0.0.1:8080:8080 -e SPRING_PROFILES_ACTIVE=prod -e CSS_DB_URL=jdbc:postgresql://host.docker.internal:5432/student_jobs -e CSS_DB_USER -e CSS_DB_PASSWORD -e CSS_JWT_SECRET -e APP_DOWNSTREAM_BASEURL=http://host.docker.internal:9090 student-jobs:local
```

There is no database in the image. `host.docker.internal` resolves to the host;
localhost inside the container would point to the container itself. The prod
profile does not enable classroom staff accounts. The required HR call happens
only when submitting, so health does not depend on the mock being up.
The image contains a JRE and the application JAR; it runs as non-root user app.
The Docker build omits classroom dev YAML from the runtime jar. No real database
password or JWT secret is baked into the image.

In a separate terminal:

```powershell
curl.exe -i http://localhost:8080/actuator/health
curl.exe -i http://localhost:8080/actuator/env
curl.exe -i http://localhost:8080/actuator/metrics
curl.exe -i http://localhost:8080/actuator/heapdump
docker exec student-jobs whoami
```

Expected: health 200 with {"status":"UP"}; env, metrics and heapdump 404;
whoami prints app. Record the actual result before freezing.


### CI/CD and production deployment

GitHub Actions runs mvn -B -ntp verify on every push
and pull request using Temurin 21 and PostgreSQL 16.

The deploy job runs only after successful verification
and only on a push to the master branch.

Deployment is triggered through a Render Deploy Hook
stored in GitHub Actions Secrets as RENDER_DEPLOY_HOOK.
Automatic deployment on Render is disabled.

## Production

- Platform: Render
- Runtime: Docker
- Java: 21
- Spring Boot: 3.4.13
- Database: PostgreSQL 16
- Profile: prod
- Public application: https://student-jobs-mfq6.onrender.com/
- Health: https://student-jobs-mfq6.onrender.com/actuator/health
- Swagger: https://student-jobs-mfq6.onrender.com/swagger-ui/index.html
- First database migrations: 2026-12-13

GitHub Actions:
https://github.com/Olzhas2407/student-job-platform/actions

Successful CI/CD: workflow run #8, commit 95ef90b.

Production credentials are configured through environment
variables and are not committed to Git.

## Architecture

Student Jobs is a layered monolithic Spring Boot application
with one PostgreSQL database and an external HR integration.

Components:
- Domain: business rules, statuses and outbound ports.
- Handler: REST controllers and error handling.
- Config: application services and configuration.
- Persistence: PostgreSQL, JPA and JDBC.
- Security: JWT, BCrypt and role-based authorization.
- Client: external HR integration using RestClient.
- Frontend: HTML, CSS and JavaScript.

The vacancy component could become a separate service
in the future if independent scaling becomes necessary.

The project uses two Maven modules: domain and app.

## Role-based portals

| Role | Responsibilities |
|---|---|
| STUDENT | Browse vacancies, submit questionnaires, track own applications |
| RECRUITER | Publish and manage own vacancies |
| MANAGER | Review student applications and submit them to HR |

Flyway V3 introduces vacancies and student questionnaires.

## Production authentication

Development staff accounts use classroom credentials.

Production staff credentials are supplied through
CSS_MANAGER_PASSWORD and CSS_RECRUITER_PASSWORD.

Passwords are hashed using BCrypt. JWT signing secrets
and database credentials are supplied through environment
variables.

## HR integration limitation

The local HR mock is a test fixture, not a deployed service.

Successful submission and timeout scenarios can be
demonstrated locally using the mock.

Until an approved external HR endpoint is configured,
the production application returns HTTP 503 for unavailable
HR checks and preserves the original DRAFT status.

## Known limitations

- Free Render instances may have cold-start delays.
- Local and production databases contain separate data.
- Production HR integration requires an approved endpoint.
- Public registration is for educational demonstration.

## Feature freeze

The project is frozen before the final defense.
Only bug fixes, configuration corrections and
documentation updates are permitted.

## Maven multi-module architecture

The project consists of two Maven modules:

- domain: pure Java 21 business logic, policies, rules, ports and exceptions.
- app: Spring Boot, REST API, Security, PostgreSQL, Flyway and frontend.

The parent POM manages both modules.
The app module depends on domain, but domain does not depend on app.
The domain module has no Spring dependencies.

### Build and test

    mvn clean verify

### Verify domain independence

    mvn -pl domain clean test
    mvn -pl domain dependency:tree

### Run locally

    mvn install
    mvn -pl app spring-boot:run

### Test results

- Domain: 8 tests passed.
- App: 39 tests passed.
- Total: 47 tests passed.
- Failures: 0.
- Errors: 0.
- Skipped: 0.

### Docker

    docker build -t student-jobs:multimodule .

The multi-stage Dockerfile builds both Maven modules
and packages them into one executable Spring Boot JAR.

The deployment remains one Render web service
and one PostgreSQL database.

