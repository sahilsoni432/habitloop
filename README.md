# HabitLoop

HabitLoop is a multi-tenant habit and community-challenge platform with wearable and partner integrations.

## Repository

The shared Java foundation lives in `libs/common`. Service, frontend, infrastructure, and documentation areas are scaffolded for later milestones.

## Build

Requirements: Java 21 and Maven 3.9 or later.

```shell
mvn -q verify
```

## Local stack

Requirements: Docker Compose, Bash, and curl.

```shell
cp .env.example .env
# Replace the example JWT secret and database password in .env.
docker compose up -d --build
bash scripts/smoke.sh
```

Open the frontend at `http://localhost:3000`. The gateway is available at
`http://localhost:8080`. Swagger UI is published on ports 8081–8086, and the
local AWS services are available on port 4566.
