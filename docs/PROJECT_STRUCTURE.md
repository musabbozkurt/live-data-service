# Live Data Service — Project Structure & Architecture

## Project Overview

**live-data-service** is a **Spring Boot 4** / **Java 26** service that processes live events (email queue, Kafka/JMS
messages, Redis, Wikipedia live edits) and exposes REST, GraphQL and gRPC APIs with full observability.

- **Build tool**: Maven (`./mvnw`)
- **Framework**: Spring Boot 4.2, Spring Data (JPA, Redis, Elasticsearch), Spring GraphQL, Spring Kafka, Artemis (JMS)
- **Runtime port**: 8080 (gRPC: 9091)
- **Package**: `com.mb.livedataservice`
- **Default database**: in-memory H2 (PostgreSQL mode), schema managed by Flyway

---

## Source Code Structure

```
live-data-service/
├── pom.xml                         # Dependencies and build config
├── Dockerfile                      # Multi-stage build (Maven cache + jlink runtime)
├── docker-compose.yml              # App + all infrastructure services
├── docs/
│   ├── PROJECT_STRUCTURE.md        # This file
│   ├── kafka/                      # Kafka upgrade scripts and notes
│   ├── scripts/                    # Compose image update checkers
│   └── unit_test_service.postman_collection.json
└── src/
    ├── main/
    │   ├── java/com/mb/livedataservice/
    │   │   ├── LiveDataServiceApplication.java
    │   │   ├── api/                # REST layer
    │   │   │   ├── controller/     # REST + GraphQL controllers
    │   │   │   ├── filter/         # Query filter objects
    │   │   │   ├── request/        # Request DTOs
    │   │   │   └── response/       # Response DTOs
    │   │   ├── client/             # Outbound HTTP clients
    │   │   │   ├── jsonplaceholder/    # JSONPlaceholder (RestClient + declarative)
    │   │   │   └── wiki/               # Wikipedia live-edits stream
    │   │   ├── config/             # Spring configuration
    │   │   │   └── redis/          # Redis / Redisson / cache setup
    │   │   ├── data/
    │   │   │   ├── model/          # JPA entities (+ elastic/, redis/)
    │   │   │   ├── repository/     # Spring Data repositories
    │   │   │   └── filter/         # Persistence-level filters
    │   │   ├── enums/
    │   │   ├── exception/          # Error codes + @RestControllerAdvice
    │   │   ├── mapper/             # MapStruct mappers
    │   │   ├── queue/              # Producers / consumers (Kafka, JMS, Redis)
    │   │   ├── service/            # Business logic (+ impl/, grpc/)
    │   │   └── util/
    │   ├── proto/hello.proto       # gRPC contract
    │   └── resources/
    │       ├── application.yml
    │       ├── db/migration/       # Flyway migrations
    │       ├── graphql/schema.graphqls
    │       ├── static/             # Live Edits page (index.html, styles.css)
    │       ├── prometheus/         # Prometheus scrape config
    │       ├── logstash/           # Logstash pipeline config
    │       └── messages*.properties
    └── test/
        ├── java/com/mb/livedataservice/
        │   ├── api/controller/, service/, mapper/, util/   # Unit tests
        │   └── integration_tests/                          # Integration tests (see below)
        └── resources/              # Test application.yml, logback-test.xml
```

---

## Core Features

### 1. REST APIs (`api/controller/`)

| Area            | Base path                                     |
|-----------------|-----------------------------------------------|
| Tutorials       | `/api`                                        |
| Coffee / Orders | `/api/coffee`, `/api/orders`                  |
| Email events    | `/api/v1/email`, `/api/v1/email/templates`    |
| Cars (Elastic)  | `/cars`                                       |
| Todos / Posts   | `/api/todos`, `/api/posts` (JSONPlaceholder)  |
| HttpBin         | `/httpbin`                                    |
| Redis routing   | `/api/redis-routings`                         |
| Play Integrity  | `/validations/play-integrity`                 |
| gRPC bridge     | `/grpc`                                       |
| GraphQL docs    | `/api/graphql` (schema, info, examples)       |
| **Wikipedia**   | `GET /edits?wiki=enwiki` (Server-Sent Events) |

### 2. Wikipedia Live Edits (`client/wiki/`, `service/WikipediaService`, `static/`)

Real-time edit feed from the public Wikimedia `recentchange` stream.

```
index.html ──EventSource──▶ WikipediaController (/edits)
                                   │
                                   ▼
                            WikipediaService        filters by wiki, writes JSON events
                                   │
                                   ▼
                          WikipediaClientService    parses NDJSON lines → WikipediaEdit
                                   │
                                   ▼
                  WikipediaClient (@HttpExchange)   GET /recentchange
```

- `WikipediaClient` is a **declarative HTTP interface**; its base URL, `User-Agent` and `Accept` headers are configured
  in `config/SpringBoot4RestClientConfig` (`wikipedia` group).
- The `wikipedia` group uses `JdkClientHttpRequestFactory` so closing the endless stream returns immediately.
- Blank keep-alive lines in the stream are skipped.
- `WikipediaController` only delegates; the blocking streaming loop lives in `WikipediaService`.
- The UI (`static/index.html`) is served at `/index.html` (`/` redirects to Swagger UI).

### 3. HTTP Clients (`client/`, `config/`)

- Declarative `@HttpExchange` interfaces registered with `@ImportHttpServices` groups (`jsonplaceholder`, `wikipedia`).
- Per-group base URL and headers are set in `SpringBoot4RestClientConfig`.
- `HttpBinRestClientConfig` and `DeclarativeHttpInterfaceConfig` configure the other clients.

### 4. Messaging (`queue/`)

- **Kafka** producers/consumers with dead-letter publishing (`config/KafkaConfig`).
- **JMS (Artemis)** listeners for orders and email events.
- **Redis** key-expiry events and cache-backed routing.

### 5. Data & Search

- **JPA + Flyway** (H2 by default, PostgreSQL supported) with Envers auditing and Querydsl.
- **Redis** (Jedis/Redisson) with multi-cluster routing (`config/redis/`).
- **Elasticsearch** for the `Car` documents.
- **GraphQL** (`graphql/schema.graphqls`) for authors and books.
- **gRPC** server (`proto/hello.proto`, `service/grpc/`).

### 6. Observability

- **Actuator**, **Micrometer**, **OpenTelemetry** → Grafana LGTM (Loki, Tempo, Mimir), Prometheus, Logstash/Kibana.
- TraceId/SpanId are added to every log line via MDC (AOT-compatible, see `TracingMdcAotConfig`).

### 7. Error Handling

- `exception/RestResponseExceptionHandler` converts `BaseException` / `LiveDataErrorCode` into `ErrorResponse`.
- Messages are localized via `messages.properties` and `messages_tr.properties`.

---

## Testing

All commands run from the project root. Docker is required for Testcontainers-based tests.

```bash
./mvnw clean verify                                      # everything
./mvnw test -Dtest=WikipediaControllerIntegrationTest    # a single class
```

| Location                                   | Purpose                                                        |
|--------------------------------------------|----------------------------------------------------------------|
| `api/controller`, `service`, `mapper`      | Fast unit tests                                                |
| `integration_tests/api/controller`         | Controller tests with real Spring context (and Testcontainers) |
| `integration_tests/client`, `.../service`  | **Wikipedia** tests that call the **real** Wikimedia stream    |
| `integration_tests/ui/LiveEditsPageUITest` | **Playwright** (Chromium) tests for `static/index.html`        |
| `integration_tests/kafka`, `jms`, `queue`  | Messaging tests against containers                             |
| `integration_tests/repository`             | Repository / AOT validation tests                              |

Notes:

- The Wikipedia and UI tests **abort (are skipped)** when the stream or the browser is unavailable, e.g. offline.
- Playwright downloads Chromium automatically on the first UI test run (cached in `~/Library/Caches/ms-playwright` on
  macOS).

---

## Docker Infrastructure (`docker-compose.yml`)

| Service                                         | Port(s)                     | Purpose                                |
|-------------------------------------------------|-----------------------------|----------------------------------------|
| live-data-service (`start_application` profile) | 8080                        | The application                        |
| postgres                                        | 5432                        | Relational data                        |
| mongodb                                         | 27017                       | Document data                          |
| redis                                           | 6378 / 6379 / 6380          | Three Redis instances (clusters x/y/z) |
| redis-insight                                   | 5540                        | Redis UI                               |
| broker (Kafka)                                  | 9092                        | Messaging                              |
| kafka-ui                                        | 9999                        | Kafka UI                               |
| activemq                                        | 8161 / 61616                | JMS broker + console                   |
| elasticsearch                                   | 9200                        | Search                                 |
| kibana                                          | 5601                        | Elastic UI                             |
| logstash                                        | 5000 / 9600                 | Log pipeline                           |
| prometheus                                      | 9090                        | Metrics                                |
| grafana-lgtm                                    | 3001 (UI), 4317/4318 (OTLP) | Logs, traces, metrics                  |
| mailpit                                         | 1025 (SMTP) / 8025 (UI)     | Local email testing                    |

---

## Running the Application

```bash
# Full stack in Docker (app + infrastructure)
docker compose --profile start_application up -d --build

# Infrastructure only, then run the app locally
docker compose up -d
./mvnw spring-boot:run
```

Useful URLs: Swagger `http://localhost:8080/swagger-ui/index.html`, Live Edits `http://localhost:8080/index.html`,
GraphiQL `http://localhost:8080/graphiql?path=/graphql`, Actuator `http://localhost:8080/actuator`,
H2 console `http://localhost:8080/h2-console`.

---

## Key Configuration Files

| File                                         | Purpose                                        |
|----------------------------------------------|------------------------------------------------|
| `src/main/resources/application.yml`         | Ports, datasource, Redis, Kafka, mail, OTel    |
| `config/SpringBoot4RestClientConfig.java`    | Declarative HTTP client groups (URLs, headers) |
| `src/main/resources/db/migration/`           | Flyway SQL migrations                          |
| `src/main/resources/graphql/schema.graphqls` | GraphQL schema                                 |
| `src/main/proto/hello.proto`                 | gRPC contract                                  |
| `version-rules.xml`                          | Maven versions-plugin rules                    |
| `docker-compose.yml` / `Dockerfile`          | Infrastructure and image build                 |
