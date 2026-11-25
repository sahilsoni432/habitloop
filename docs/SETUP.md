# Local setup

## Prerequisites

- Docker Desktop with the WSL 2 backend on Windows.
- Allocate at least 6 GB of memory to Docker. Set this in Docker Desktop settings, or add/update `[wsl2]` with `memory=6GB` in `%UserProfile%\.wslconfig` (merge with any existing settings).
- Git Bash on Windows, or Bash and curl in another supported terminal. The smoke script is Bash.
- Java 21 and Maven to run the backend build and tests.
- Node.js 24 or newer and npm to run the frontend tests.
- Git to clone the repository.

Docker Desktop must be running. From the repository root, copy the example environment file and replace the example values. Compose requires `HABITLOOP_JWT_SECRET` (at least 32 bytes), `DB_USER`, and `DB_PASSWORD`:

```bash
cp .env.example .env
```

## Start the local stack

Run these commands from the repository root in Git Bash:

```bash
docker compose up -d --build --wait
```

The first image build can take about 10-15 minutes. When the command completes, open <http://localhost:3000>. The web UI calls APIs through the nginx gateway at port `8080`.

Run the end-to-end smoke test from the repository root:

```bash
bash scripts/smoke.sh
```

The script exercises signup, activity logging, demo wearable ingestion, analytics, a challenge, and accepting a timing recommendation.

### Swagger UI

Each Spring service publishes Swagger UI on its host-mapped port:

| Service | Swagger UI |
| --- | --- |
| user-service | <http://localhost:8081/swagger-ui/index.html> |
| activity-service | <http://localhost:8082/swagger-ui/index.html> |
| challenge-service | <http://localhost:8083/swagger-ui/index.html> |
| integration-service | <http://localhost:8084/swagger-ui/index.html> |
| analytics-service | <http://localhost:8085/swagger-ui/index.html> |
| recommendation-service | <http://localhost:8086/swagger-ui/index.html> |

These are local service endpoints; API requests from the web app use the gateway.

## Run tests

Run Maven verification from the repository root. Integration tests use Testcontainers and therefore need Docker available:

```bash
mvn verify
```

Install frontend dependencies and run the frontend test suite from `frontend/`:

```bash
cd frontend
npm ci
npm test
```

## Troubleshooting

### A port is already in use

Compose publishes host ports `3000`, `4566`, and `8080`-`8086`. Stop the process using the conflicting host port, then retry `docker compose up -d --build --wait`.

### LocalStack initialization has not completed

Compose waits for LocalStack's initialization health check. Inspect its log and status:

```bash
docker compose ps
docker compose logs localstack
```

Initialization creates the `habitloop-bus`, the normalizer/activity/analytics queues and their DLQs, and the `habitloop-analytics` DynamoDB table. If initialization failed, resolve the logged error and restart LocalStack:

```bash
docker compose restart localstack
```

### Bash reports a `^M` or `bash\r` error

Run shell scripts from Git Bash (or another Bash shell). `.gitattributes` configures `*.sh` files to use LF line endings. If a local copy has CRLF endings, convert the affected script in Git Bash before running it:

```bash
sed -i 's/\r$//' scripts/smoke.sh
```

For a LocalStack initialization script error, apply the same conversion to `infra/local/localstack/init-aws.sh`.

### Reset local data

The following removes the Compose volumes, including the local PostgreSQL data. It is destructive; use it only when you want a clean local environment:

```bash
docker compose down -v
docker compose up -d --build --wait
```
