#!/usr/bin/env bash
set -euo pipefail

bus_name="habitloop-bus"
attributes_file="$(mktemp)"
trap 'rm -f "$attributes_file"' EXIT

declare -A queue_policy_rule_arns=()

if ! awslocal events describe-event-bus --name "$bus_name" >/dev/null 2>&1; then
  awslocal events create-event-bus --name "$bus_name" >/dev/null
fi

ensure_queue() {
  local queue_name="$1"
  local dlq_name="${queue_name}-dlq"
  local dlq_url
  local dlq_arn

  awslocal sqs create-queue --queue-name "$dlq_name" >/dev/null
  dlq_url="$(awslocal sqs get-queue-url --queue-name "$dlq_name" --query QueueUrl --output text)"
  dlq_arn="$(awslocal sqs get-queue-attributes --queue-url "$dlq_url" --attribute-names QueueArn --query Attributes.QueueArn --output text)"
  python3 -c 'import json, sys; print(json.dumps({"RedrivePolicy": json.dumps({"deadLetterTargetArn": sys.argv[1], "maxReceiveCount": "5"})}))' \
    "$dlq_arn" > "$attributes_file"
  awslocal sqs create-queue \
    --queue-name "$queue_name" \
    --attributes "file://$attributes_file" >/dev/null
}

for queue_name in normalizer-events activity-log-requests analytics-events; do
  ensure_queue "$queue_name"
done

add_queue_policy_statement() {
  local queue_name="$1"
  local rule_arn="$2"

  if [ -z "${queue_policy_rule_arns[$queue_name]+x}" ]; then
    queue_policy_rule_arns["$queue_name"]="$rule_arn"
  else
    queue_policy_rule_arns["$queue_name"]+=$'\n'"$rule_arn"
  fi
}

create_route() {
  local rule_name="$1"
  local source="$2"
  local detail_types="$3"
  local queue_name="$4"
  local queue_url
  local queue_arn
  local event_pattern
  local rule_arn

  queue_url="$(awslocal sqs get-queue-url --queue-name "$queue_name" --query QueueUrl --output text)"
  queue_arn="$(awslocal sqs get-queue-attributes --queue-url "$queue_url" --attribute-names QueueArn --query Attributes.QueueArn --output text)"
  event_pattern="$(printf '{"source":["%s"],"detail-type":[%s]}' "$source" "$detail_types")"
  rule_arn="$(awslocal events put-rule \
    --name "$rule_name" \
    --event-bus-name "$bus_name" \
    --event-pattern "$event_pattern" \
    --state ENABLED \
    --query RuleArn \
    --output text)"
  awslocal events put-targets \
    --event-bus-name "$bus_name" \
    --rule "$rule_name" \
    --targets "Id=${rule_name}-queue,Arn=${queue_arn}" >/dev/null
  add_queue_policy_statement "$queue_name" "$rule_arn"
}

create_route "device-events-to-normalizer" "habitloop.integration" '"DeviceEventReceived"' "normalizer-events"
create_route "activity-requests-to-activity" "habitloop.event-normalizer" '"ActivityLogRequested"' "activity-log-requests"
create_route "activity-logged-to-analytics" "habitloop.activity" '"ActivityLogged"' "analytics-events"
create_route "challenge-changes-to-analytics" "habitloop.challenge" '"ChallengeJoined","ChallengeLeft"' "analytics-events"

for queue_name in "${!queue_policy_rule_arns[@]}"; do
  queue_url="$(awslocal sqs get-queue-url --queue-name "$queue_name" --query QueueUrl --output text)"
  queue_arn="$(awslocal sqs get-queue-attributes --queue-url "$queue_url" --attribute-names QueueArn --query Attributes.QueueArn --output text)"
  python3 - "$queue_arn" "${queue_policy_rule_arns[$queue_name]}" > "$attributes_file" <<'PY'
import json
import re
import sys

queue_arn = sys.argv[1]
rule_arns = sys.argv[2].splitlines()
policy = {
    "Version": "2012-10-17",
    "Statement": [
        {
            "Sid": "Allow" + re.sub(r"[^A-Za-z0-9]", "", rule_arn.rsplit("/", 1)[-1]),
            "Effect": "Allow",
            "Principal": {"Service": "events.amazonaws.com"},
            "Action": "sqs:SendMessage",
            "Resource": queue_arn,
            "Condition": {"ArnEquals": {"aws:SourceArn": rule_arn}},
        }
        for rule_arn in rule_arns
    ],
}
print(json.dumps({"Policy": json.dumps(policy)}))
PY
  awslocal sqs set-queue-attributes \
    --queue-url "$queue_url" \
    --attributes "file://$attributes_file" >/dev/null
done

if ! awslocal dynamodb describe-table --table-name habitloop-analytics >/dev/null 2>&1; then
  awslocal dynamodb create-table \
    --table-name habitloop-analytics \
    --attribute-definitions AttributeName=PK,AttributeType=S AttributeName=SK,AttributeType=S \
    --key-schema AttributeName=PK,KeyType=HASH AttributeName=SK,KeyType=RANGE \
    --billing-mode PAY_PER_REQUEST >/dev/null
fi
awslocal dynamodb wait table-exists --table-name habitloop-analytics

ttl_status="$(awslocal dynamodb describe-time-to-live \
  --table-name habitloop-analytics \
  --query TimeToLiveDescription.TimeToLiveStatus \
  --output text)"
if [ "$ttl_status" != "ENABLED" ] && [ "$ttl_status" != "ENABLING" ] && [ "$ttl_status" != "DISABLING" ]; then
  awslocal dynamodb update-time-to-live \
    --table-name habitloop-analytics \
    --time-to-live-specification Enabled=true,AttributeName=expiresAt >/dev/null
fi
