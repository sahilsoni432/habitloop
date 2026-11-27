#!/usr/bin/env bash
set -euo pipefail

output_directory="docs/api"
mkdir -p "$output_directory"

services=(
  "user:8081"
  "activity:8082"
  "challenge:8083"
  "integration:8084"
  "analytics:8085"
  "recommendation:8086"
)

for service in "${services[@]}"; do
  name="${service%%:*}"
  port="${service##*:}"
  destination="$output_directory/$name.json"
  temporary_file="$(mktemp "${destination}.XXXXXX")"
  if ! curl --fail --silent --show-error "http://localhost:${port}/v3/api-docs" --output "$temporary_file"; then
    rm -f "$temporary_file"
    printf 'OpenAPI export failed for %s on port %s\n' "$name" "$port" >&2
    exit 1
  fi
  mv "$temporary_file" "$destination"
  printf 'Exported %s OpenAPI document to %s\n' "$name" "$destination"
done
