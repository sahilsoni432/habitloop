#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${HABITLOOP_BASE_URL:-http://localhost:8080}"
BASE_URL="${BASE_URL%/}"
WEB_URL="${HABITLOOP_WEB_URL:-http://localhost:3000}"
WEB_URL="${WEB_URL%/}"
RUN_ID="$(date -u +%s)-$$"
TODAY="$(date -u +%F)"
UTC_HOUR="$(date -u +%H)"
PREFERRED_HOUR=$(((10#$UTC_HOUR + 12) % 24))
printf -v PREFERRED_TIME '%02d:00:00' "$PREFERRED_HOUR"
TOKEN=""
RESPONSE_BODY=""
BODY_FILE="$(mktemp)"
trap 'rm -f "$BODY_FILE"' EXIT

fail() {
    printf 'FAIL: %s\n' "$*" >&2
    if [[ -s "$BODY_FILE" ]]; then
        cat "$BODY_FILE" >&2
        printf '\n' >&2
    fi
    exit 1
}

for path in /healthz /onboarding; do
    status="$(curl --silent --show-error --output "$BODY_FILE" --write-out '%{http_code}' "$WEB_URL$path")" ||
        fail "GET $WEB_URL$path failed"
    [[ "$status" == "200" ]] || fail "GET $WEB_URL$path returned HTTP $status"
done

request() {
    local method="$1"
    local path="$2"
    local data="${3:-}"
    local idempotency_key="${4:-}"
    local -a curl_args
    local status

    curl_args=(--silent --show-error --request "$method" --output "$BODY_FILE" --write-out '%{http_code}')
    curl_args+=(-H "X-Correlation-Id: smoke-$RUN_ID")
    if [[ -n "$TOKEN" ]]; then
        curl_args+=(-H "Authorization: Bearer $TOKEN")
    fi
    if [[ -n "$data" ]]; then
        curl_args+=(-H "Content-Type: application/json" --data "$data")
    fi
    if [[ -n "$idempotency_key" ]]; then
        curl_args+=(-H "Idempotency-Key: $idempotency_key")
    fi

    if ! status="$(curl "${curl_args[@]}" "$BASE_URL$path")"; then
        return 1
    fi
    RESPONSE_BODY="$(cat "$BODY_FILE")"
    [[ "$status" =~ ^2[0-9][0-9]$ ]]
}

api() {
    local method="$1"
    local path="$2"
    local data="${3:-}"
    local idempotency_key="${4:-}"
    request "$method" "$path" "$data" "$idempotency_key" ||
        fail "$method $path returned an error"
}

json_string() {
    local json="$1"
    local key="$2"
    if [[ "$json" =~ \"$key\"[[:space:]]*:[[:space:]]*\"([^\"]*)\" ]]; then
        printf '%s' "${BASH_REMATCH[1]}"
        return 0
    fi
    return 1
}

device_log_count() {
    local count
    count="$(printf '%s' "$1" | grep -oE '"source"[[:space:]]*:[[:space:]]*"DEVICE"' | wc -l | tr -d '[:space:]')"
    printf '%s' "${count:-0}"
}

printf 'Signing up smoke-test user...\n'
api POST /api/auth/signup \
    "{\"tenantSlug\":\"smoke-$RUN_ID\",\"tenantName\":\"HabitLoop Smoke Test\",\"email\":\"smoke-$RUN_ID@example.com\",\"password\":\"Smoke-test-password-2026\",\"displayName\":\"Smoke Test\",\"timezone\":\"UTC\"}"
TOKEN="$(json_string "$RESPONSE_BODY" accessToken)" || fail "signup response did not contain accessToken"

printf 'Creating activity and logging DONE...\n'
api POST /api/activities \
    "{\"name\":\"Smoke walk $RUN_ID\",\"description\":\"Docker Compose smoke test\",\"frequency\":\"DAILY\",\"daysOfWeek\":[],\"preferredTime\":\"$PREFERRED_TIME\",\"timezone\":\"UTC\"}"
ACTIVITY_ID="$(json_string "$RESPONSE_BODY" id)" || fail "activity response did not contain id"
api POST "/api/activities/$ACTIVITY_ID/logs" \
    "{\"status\":\"DONE\",\"loggedFor\":\"$TODAY\",\"source\":\"UI\"}" \
    "smoke-ui-$RUN_ID"

printf 'Creating DEMO_WEARABLE connection and submitting three events...\n'
api POST /api/integrations/connections \
    "{\"provider\":\"DEMO_WEARABLE\",\"activityId\":\"$ACTIVITY_ID\"}"
CONNECTION_ID="$(json_string "$RESPONSE_BODY" id)" || fail "connection response did not contain id"
for event_number in 1 2 3; do
    api POST "/api/integrations/connections/$CONNECTION_ID/demo-event"
done

printf 'Waiting up to 60 seconds for three DEVICE logs...\n'
DEVICE_LOGS=0
for ((attempt = 0; attempt < 30; attempt++)); do
    if request GET "/api/activities/$ACTIVITY_ID/logs"; then
        DEVICE_LOGS="$(device_log_count "$RESPONSE_BODY")"
        if (( DEVICE_LOGS >= 3 )); then
            break
        fi
    fi
    sleep 2
done
(( DEVICE_LOGS >= 3 )) || fail "expected three DEVICE logs within 60 seconds, found $DEVICE_LOGS"

printf 'Waiting for analytics summary...\n'
ANALYTICS_READY=0
for ((attempt = 0; attempt < 30; attempt++)); do
    if request GET /api/analytics/summary &&
        [[ "$RESPONSE_BODY" =~ \"activityId\"[[:space:]]*:[[:space:]]*\"$ACTIVITY_ID\" ]] &&
        [[ "$RESPONSE_BODY" =~ \"done\"[[:space:]]*:[[:space:]]*[1-9][0-9]* ]]; then
        ANALYTICS_READY=1
        break
    fi
    sleep 2
done
(( ANALYTICS_READY == 1 )) || fail "analytics summary did not report a completed activity"

printf 'Creating challenge and checking its progress...\n'
api POST /api/challenges \
    "{\"name\":\"Smoke challenge $RUN_ID\",\"description\":\"Compose smoke test\",\"visibility\":\"PUBLIC\",\"startDate\":\"$TODAY\",\"endDate\":\"$TODAY\",\"activityId\":\"$ACTIVITY_ID\"}"
CHALLENGE_ID="$(json_string "$RESPONSE_BODY" id)" || fail "challenge response did not contain id"
PROGRESS_READY=0
for ((attempt = 0; attempt < 30; attempt++)); do
    if request GET "/api/analytics/challenges/$CHALLENGE_ID/progress" &&
        [[ "$RESPONSE_BODY" == *"$CHALLENGE_ID"* ]] &&
        [[ "$RESPONSE_BODY" == *'"doneDays"'* ]]; then
        PROGRESS_READY=1
        break
    fi
    sleep 2
done
(( PROGRESS_READY == 1 )) || fail "challenge progress was not available"

printf 'Refreshing recommendations...\n'
api POST /api/recommendations/refresh
RECOMMENDATION_ID="$(json_string "$RESPONSE_BODY" id)" ||
    fail "recommendations refresh returned no recommendation"
RECOMMENDATION_TYPE="$(json_string "$RESPONSE_BODY" type)" ||
    fail "recommendations response did not contain a type"
[[ "$RECOMMENDATION_TYPE" == "TIMING" ]] ||
    fail "expected a TIMING recommendation, received $RECOMMENDATION_TYPE"

api GET "/api/activities/$ACTIVITY_ID"
OLD_TIME="$(json_string "$RESPONSE_BODY" preferredTime)" || fail "activity response did not contain preferredTime"

printf 'Accepting %s recommendation %s...\n' "$RECOMMENDATION_TYPE" "$RECOMMENDATION_ID"
api POST "/api/recommendations/$RECOMMENDATION_ID/accept"
api GET "/api/activities/$ACTIVITY_ID"
NEW_TIME="$(json_string "$RESPONSE_BODY" preferredTime)" || fail "updated activity response did not contain preferredTime"
[[ "$OLD_TIME" != "$NEW_TIME" ]] ||
    fail "accepting the timing recommendation did not change preferredTime"

api GET /api/recommendations
LISTED_RECOMMENDATION_ID="$(json_string "$RESPONSE_BODY" id)" ||
    fail "recommendations list did not contain the accepted recommendation"
LISTED_STATUS="$(json_string "$RESPONSE_BODY" status)" ||
    fail "recommendations list did not contain a status"
[[ "$LISTED_RECOMMENDATION_ID" == "$RECOMMENDATION_ID" && "$LISTED_STATUS" == "ACCEPTED" ]] ||
    fail "recommendations list did not show the accepted recommendation"
printf 'Accepted TIMING recommendation %s; preferredTime %s -> %s\n' \
    "$RECOMMENDATION_ID" "$OLD_TIME" "$NEW_TIME"

printf 'PASS: HabitLoop Docker Compose smoke test completed.\n'
