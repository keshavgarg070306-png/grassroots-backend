# Grassroots Radar Backend

Grassroots Radar is a sports recruitment platform designed to help scouts find and track promising grassroots athletes. The backend is built using Spring Boot, providing RESTful APIs for user authentication, athlete profile management, search, and video reel discovery.

## Technology Stack

- **Framework**: Spring Boot 3.2.5 (Java 22)
- **Database**: PostgreSQL (Production) / H2 (Local Development & Testing)
- **Security**: Spring Security (JWT-based Stateless Authentication)
- **Media Storage**: Cloudinary Integration
- **Build Tool**: Maven

---

## Prerequisites

To run this project locally, ensure you have the following installed:
- **Java JDK 22**
- **Apache Maven 3.9+**
- **Docker & Docker Compose** (for running PostgreSQL database container)

---

## Configuration & Environment Variables

The application reads its configuration from system environment variables. For local development, copy the `.env.example` file to `.env` and fill in the values:

```bash
cp .env.example .env
```

### Environment Variables Glossary

| Variable | Description | Example / Default |
|---|---|---|
| `DB_URL` | Local database connection string | `jdbc:postgresql://localhost:5432/grassroots_db` |
| `DB_USERNAME` | Database username | `grassroots_user` |
| `DB_PASSWORD` | Database password | `grassroots_pass` |
| `DB_HOST` | Database host (used in production profile) | `localhost` |
| `DB_PORT` | Database port (used in production profile) | `5432` |
| `DB_NAME` | Database name (used in production profile) | `grassroots_db` |
| `JWT_SECRET` | Base64-encoded signing key for JWT tokens | *See .env.example* |
| `JWT_EXPIRATION` | Expiration time of JWT tokens in milliseconds | `86400000` (24 hours) |
| `CLOUDINARY_URL` | Cloudinary API access credentials | `cloudinary://key:secret@cloud_name` |

---

## How to Run Locally

### Option 1: Running without Docker (Using In-Memory H2 DB)

By default, the application runs on the `default` profile, which uses an in-memory H2 database. This is the easiest way to start up without local Postgres setup:

1. **Verify your `.env` exists** (the application loads `.env` automatically via `dotenv-java` at startup).
2. **Run the Spring Boot application**:
   ```bash
   mvn spring-boot:run
   ```
3. The server will start on port `8080`.
4. Swagger UI will be accessible at: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
5. H2 Database Console will be accessible at: [http://localhost:8080/h2-console](http://localhost:8080/h2-console) (JDBC URL: `jdbc:h2:mem:grassroots_db`, Username: `sa`, Password: *empty*).

### Option 2: Running with Docker (Using PostgreSQL)

To simulate the production environment with a real PostgreSQL database:

1. **Spin up the Postgres container**:
   ```bash
   docker-compose up -d
   ```
2. **Build and run the application in production mode**:
   ```bash
   # Package the jar file
   mvn clean package -DskipTests
   
   # Run the Docker image containing the production configuration
   docker build -t grassroots-backend .
   docker run -p 8080:8080 --env-file .env grassroots-backend
   ```
   *Alternatively, run it using production profile properties locally*:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=prod
   ```

---

## How to Run the Test Suite

The test suite runs entirely with an in-memory H2 database, requiring no external databases or running containers.

### Execute Tests
To compile the code, execute all tests, and check status, run:
```bash
mvn clean test
```

### Coverage Report
The project uses JaCoCo to measure and generate code coverage reports. After running the tests, the HTML report will be generated at:
`target/site/jacoco/index.html`

Open this file in your browser to inspect coverage details class-by-class.
