
## Rating 2

### REST API
- POST and GET application endpoints.
- HTTP 201, 400, 404 and 409.
- Standard ApiError response.
- OpenAPI and Swagger documentation.

### Security
- JWT authentication with HS256.
- BCrypt password hashing.
- STUDENT, RECRUITER and MANAGER roles.
- HTTP 401 and 403.
- Student ownership validation.
- Production staff credentials from environment variables.

### Frontend
- Separate role-based portals.
- Vacancy management.
- Student questionnaires.
- Application status tracking.

### Database
- PostgreSQL and JPA.
- Flyway V1, V2 and V3.
- Unique constraints and transactional operations.

### Integration
- Required HR eligibility check.
- RestClient with a two-second timeout.
- HTTP 503 and 422 handling.
- Correlation ID propagation.
- Idempotent submission and no automatic POST retry.
- Local HR test fixture.

### Configuration
- Development and production profiles.
- Environment-based production configuration.
- Actuator health and info only.

### Delivery
- Multi-stage Docker image.
- Java 21 JRE runtime.
- Non-root container user.
- GitHub Actions CI and CD.
- PostgreSQL 16 in CI and production.
- Render production deployment.
- Successful CI/CD run #8, commit 95ef90b.

### Testing
- 47 tests passed in the verified local portal build.
- Latest merged CI/CD workflow completed successfully.

### Public application
https://student-jobs-mfq6.onrender.com/

### Known limitations
- Free-tier cold starts.
- External production HR endpoint not configured.

### Freeze
Bug fixes, configuration corrections and documentation only
until the final defense.

### Maven architecture

- Introduced a parent Maven POM.
- Separated the project into domain and app modules.
- Domain module contains pure Java business logic.
- Domain dependency tree contains no Spring dependencies.
- Domain tests: 8/8 passed.
- Application tests: 39/39 passed.
- Total: 47/47 tests passed.
- Updated Dockerfile for multi-module builds.
- Docker image built successfully.
- Local production container verified.
- Business logic and database schema remain unchanged.
- No new features, endpoints, roles or database tables.

