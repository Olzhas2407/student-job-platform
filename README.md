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

Run `mvn verify` and `mvn spring-boot:run`. Flyway applies the untouched V1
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

The existing recruiter and manager classroom users remain in the dev profile
only. In production configure a strong random `CSS_JWT_SECRET` and real
database credentials. Public registration is intended for local classroom use;
for internet deployment add email verification, request throttling, TLS, and a
production staff provisioning process.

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
