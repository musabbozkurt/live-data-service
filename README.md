<!-- TABLE OF CONTENTS -->
<details open="open">
  <summary><h2 style="display: inline-block">Table of Contents</h2></summary>
  <ol>
    <li><a href="#Summary">Summary</a></li>
    <li><a href="#Prerequisites">Prerequisites and Installation</a></li>
    <li><a href="#How_To_Run_And_Test_Application">How To Run And Test Application</a></li>
    <li><a href="#Tech_Stack">Tech Stack</a></li>
    <li><a href="#Wikipedia_Live_Edits">Wikipedia Live Edits</a></li>
    <li><a href="#Redis">Redis Commands</a></li>
    <li><a href="#Google_Play_Integrity_API">Google Play Integrity API</a></li>
    <li><a href="#References">References</a></li>
  </ol>
</details>

-------

### Summary

#### live-data-service is providing CRUD operations to process live events

- See [Project Structure & Architecture](docs/PROJECT_STRUCTURE.md) for the package layout and how the pieces fit.

-------

### Prerequisites

- `Docker` needs to be installed
- Clone or checkout the project from version control system (`git`) and follow below steps
- **For local development only** (not needed for Docker-based workflows):
    - `Java 26+` needs to be installed `export JAVA_HOME=$(/usr/libexec/java_home -v 26)`
    - `Maven` needs to be installed (or use the included Maven wrapper `./mvnw`)
    - Install any Java IDE (`Eclipse`, `STS`, `Intellij` etc..)

-------

### How_To_Run_And_Test_Application

- The Dockerfile uses a **multi-stage build** with **Maven cache mounts** and a **jlink custom runtime**, so you do
  **not** need to build the JAR locally first. Docker handles the full build (compile + package) inside the container.
- Tests are skipped during the Docker build because **Testcontainers** requires a Docker daemon which is not available
  inside `docker build`. Run tests on the host before building.
- The `start_application` profile builds the app image and starts it together with all infrastructure services (Redis,
  Kafka, Elasticsearch, ActiveMQ, Mailpit, Zipkin, Jaeger, etc.). Services with healthchecks (Elasticsearch, Kafka) must
  be healthy before the app starts.
- `Docker` -> `Preferences` -> `Resources` -> `File sharing` -> click add button and select `prometheus` folder under
  the `/src/main/resources` or just add `/etc/prometheus` path -> `Apply & Restart`
    - ![img.png](img.png)

```bash
cd live-data-service

# Run tests on the host (requires Docker for Testcontainers)
mvn clean verify

# Build and start the application together with all infrastructure services
docker compose --profile start_application up -d --build

# Start only infrastructure services (Redis, Kafka, Elasticsearch, etc.)
docker compose up -d

# For local development without Docker (requires infrastructure services running via docker compose up -d)
./mvnw spring-boot:run   # or: mvn spring-boot:run
```

-------

### Tech_Stack

- `Java 26`
- `Spring Boot 4`
- `H2 Database` (Default values are provided below)
    - `Default H2 Database Url`: http://localhost:8080/h2-console
    - `username`: `sa`
    - `password`: `sa`
    - `url`: `jdbc:h2:mem:mb_test;DB_CLOSE_DELAY=-1`
- `Swagger`: http://localhost:8080/swagger-ui/index.html
- `Flyway` for database migration
- Centralize exception handling by `ControllerAdvice`
- `Mapstruct` to map different type of objects to each other
- `Micrometer` dependencies were added to track the logs easily
- `OpenTelemetry` with `Grafana LGTM` stack for distributed tracing, metrics, and log correlation
    - TraceId and SpanId are propagated to all log statements (including Hibernate SQL queries) via MDC
    - AOT-compatible tracing configuration ensures context propagation works with Spring Boot AOT and virtual threads
- `Testcontainers` dependencies were added for integration tests
- `docker-compose.yml` contains `Grafana LGTM` (Loki, Grafana, Tempo, Mimir) for unified observability, `Prometheus` for
  metrics scraping, `Kafka` for event-driven architecture, `Redis` for caching, `Elasticsearch`, `Kibana`, and
  `Logstash` for search, analytics engine and logs,
  `PostgreSQL` and `MongoDB` for data storage.
    - Kafka and its UI are included for message streaming, while the Elastic Stack (Elasticsearch, Logstash, Kibana) is
      set up for log management and visualization.
    - All services are connected through `bridge` networks, ensuring communication between containers.
    - `Actuator`: http://localhost:8080/actuator
    - `Kafka UI`: http://localhost:9999/
    - `RedisInsight`: http://localhost:5540/
        - `Redis Host`: `redis`
        - `Redis Port`: `6379`
    - `activemq-artemis Web Console`: http://localhost:8161
    - `Grafana LGTM` (OpenTelemetry collector + Grafana UI)
        - Login Credentials
            - Url: http://localhost:3001/
            - Email or username: `admin`
            - Password: `admin`
        - Preconfigured datasources: Loki (logs), Tempo (traces), Mimir (metrics)
        - OTLP endpoints: `http://localhost:4318` (HTTP), `http://localhost:4317` (gRPC)
    - `Prometheus`
        - `Actuator`: http://localhost:8080/actuator/prometheus
        - `Prometheus`: http://localhost:9090/graph
        - `Docker internal url`: http://host.docker.internal:9090
    - `Elasticsearch`: http://localhost:9200/
    - `Kibana`: http://localhost:5601/app/home#/
        - Connect Spring Boot to `Elasticsearch` `(TESTED FOR SPRING BOOT 4)`
        - Run Spring Boot project
        - Open http://localhost:5601/app/home#/ --> `Discover` --> `Create data view` -> `Name should be Index name` -->
          `Save date view to Kibana`
            - ![img.png](src/main/resources/logstash/img.png)
    - `Database credentials`
        - `PostgreSQL`
            - `url`: `jdbc:postgresql://localhost:5432/localdb`
            - `username`: `test`
            - `password`: `test`
        - `MongoDB`
            - `url`: `mongodb://localhost:27017/testdb?authSource=admin`
            - `username`: `root`
            - `password`: `example`
    - GraphQL endpoint: http://localhost:8080/graphiql?path=/graphql
        - GraphQL API Documentation in Swagger UI:
            - **Swagger UI**: http://localhost:8080/swagger-ui/index.html - Select `graphql-api` from the dropdown
            - **GET /api/graphql/schema** - Returns the GraphQL schema (SDL)
            - **GET /api/graphql/info** - Provides API documentation with available queries and mutations
            - **GET /api/graphql/examples/queries** - Example query payloads
            - **GET /api/graphql/examples/mutations** - Example mutation payloads
    - gRPC API Documentation in Swagger UI:
        - **Swagger UI**: http://localhost:8080/swagger-ui/index.html - Select `live-data-service` from the dropdown
    - Mailpit UI: http://localhost:8025/
        - `username`: `admin`
        - `password`: `admin`
        - Mailpit is a local SMTP server for testing email sending functionality without actually sending emails to real
          addresses. It captures and displays emails sent by the application, allowing developers to verify email
          content and functionality during development.

- Test via `Postman` (OPTIONAL):
    1. Import [Postman Collection](docs%2Funit_test_service.postman_collection.json)
    2. Right-click the imported Postman Collection and click _**Run Collection**_ section.
    3. On the right panel choose _**Functional**_ or _**Performance**_ section, edit _**Run configuration**_ and click _
       **run**_ to test the application.

-------

### Wikipedia_Live_Edits

- Live page: http://localhost:8080/index.html (shows the real Wikimedia `recentchange` stream)
- SSE endpoint: `GET /edits?wiki=enwiki` (`WikipediaController` -> `WikipediaService` -> `WikipediaClientService` ->
  declarative `WikipediaClient`)
- Base URL and headers of the client are configured in `SpringBoot4RestClientConfig`
- Tests call the **real** stream and **Playwright** (Chromium) drives the page; they are skipped when offline:
  `./mvnw test -Dtest='Wikipedia*IntegrationTest,LiveEditsPageUITest'`

-------

### Docker Compose image versions

- Check pinned image tags in `docker-compose.yml`:
    - Linux / macOS / Git Bash: `./docs/scripts/check-compose-image-updates.sh`
    - Windows: `.\docs\scripts\check-compose-image-updates.cmd`
    - Preview upgrades: `./docs/scripts/check-compose-image-updates.sh --dry-run`
    - Apply OUTDATED bumps: `./docs/scripts/check-compose-image-updates.sh --apply`
- CI runs the read-only check on every pipeline; automated Maven + Compose upgrades run via
  `.github/workflows/dependency-update.yml`.

-------

### Redis

- The following command returns all matched data by `'keyPattern:*'` pattern
    - `redis-cli --scan --pattern 'keyPattern:*'`

- The following command deletes all matched data by `'keyPattern:*'` pattern
    - `redis-cli KEYS 'keyPattern:*' | xargs redis-cli DEL`

- The following command finds `TYPE` in redis with `KEY`
    - `TYPE key` -> `TYPE xxx:hashedIdOrSomethingElse`

- The following commands search by `TYPE`
    - for `"string" TYPE`: `get key`
    - for `"hash" TYPE`: `hgetall key`
    - for `"list" TYPE`: `lrange key 0 -1`
    - for `"set" TYPE`: `smembers key`
    - for `"zset" TYPE`: `zrange key 0 -1 withScores`

-------

### Google_Play_Integrity_API

- [Setup Firebase](https://firebase.google.com/docs/admin/setup) or Just follow the following steps
  to [Initialize the SDK, Create and Download Firebase Credentials JSON File](https://firebase.google.com/docs/admin/setup#initialize-sdk)
    - After JSON file is downloaded, copy the content of downloaded file and replace `play-integrity-credentials.json`
      content with that copied text
    - Replace `application-name` value in application.yml file with `project_id` variable that is in
      `play-integrity-credentials.json`
    - [HELPFUL LINK BUT IT SHOULD NOT BE NEEDED](https://stackoverflow.com/a/40799378)

-------

### References

- [Metrics Made Easy Via Spring Actuator, Docker, Prometheus, and Grafana](https://www.youtube.com/watch?v=Utv7MWgNTvI)
- https://prometheus.io/docs/prometheus/latest/installation/#volumes-bind-mount
- [Spring Boot Rest Controller Unit Test with @WebMvcTest](https://www.bezkoder.com/spring-boot-webmvctest/)
- [Redis Commands](https://auth0.com/blog/introduction-to-redis-install-cli-commands-and-data-types/)
- [🚀 Set Up Redis with RedisInsight Using Docker for Local Development](https://medium.com/@mahmud.ibrahim021/set-up-redis-with-redisinsight-using-docker-for-local-development-64b0c2aad4a7)
- [Google Play Integrity API](https://developer.android.com/google/play/integrity)
- [A Guide to Querydsl with JPA](https://www.baeldung.com/querydsl-with-jpa-tutorial)
- [Ahead of Time Optimizations](https://docs.spring.io/spring-framework/reference/core/aot.html)
    - [Master Spring Data AOT in IntelliJ IDEA](https://blog.jetbrains.com/idea/2025/11/spring-data-aot/)
    - [Spring Data AOT Repositories: Better Performance AND Developer Experience](https://www.youtube.com/watch?v=s_kmDbitE8s)
    - [Spring Data AOT Coffee Shop Demo](https://github.com/danvega/spring-data-aot)
- [Spring GRPC](https://docs.spring.io/spring-grpc/reference/getting-started.html)
- [OpenTelemetry Logback Appender](https://opentelemetry.io/docs/languages/java/instrumentation/#log-appenders)
- [Spring Boot Observability](https://docs.spring.io/spring-boot/reference/actuator/observability.html)
