#!/usr/bin/env bash
set -euo pipefail

if [[ "$#" -ne 1 || -z "$1" ]]; then
  echo "Usage: $0 <tag>" >&2
  exit 2
fi

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
AWS_REGION="${AWS_REGION:-${AWS_DEFAULT_REGION:-$(aws configure get region)}}"

if [[ -z "$AWS_REGION" ]]; then
  echo "Set AWS_REGION or configure a default AWS region." >&2
  exit 1
fi

AWS_ACCOUNT_ID="$(aws sts get-caller-identity --query Account --output text)"
REGISTRY="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"
IMAGE="${REGISTRY}/web:$1"
TERRAFORM_DIR="$ROOT_DIR/infra/terraform/envs/dev"
BUCKET_NAME="$(terraform -chdir="$TERRAFORM_DIR" output -raw frontend_bucket_name)"

if [[ -z "$BUCKET_NAME" ]]; then
  echo "Terraform output frontend_bucket_name is empty." >&2
  exit 1
fi

aws ecr get-login-password --region "$AWS_REGION" |
  docker login --username AWS --password-stdin "$REGISTRY"
docker pull "$IMAGE"

TEMP_DIR="$(mktemp -d)"
CONTAINER_ID=""

cleanup() {
  if [[ -n "$CONTAINER_ID" ]]; then
    docker rm "$CONTAINER_ID" >/dev/null
  fi
  rm -rf -- "$TEMP_DIR"
}
trap cleanup EXIT

CONTAINER_ID="$(docker create "$IMAGE")"
DOCKER_CP_DEST="$TEMP_DIR"
if command -v cygpath >/dev/null 2>&1; then
  DOCKER_CP_DEST="$(cygpath -w "$TEMP_DIR")"
fi
MSYS_NO_PATHCONV=1 docker cp "${CONTAINER_ID}:/app/build/client/." "$DOCKER_CP_DEST/"
aws s3 sync "$TEMP_DIR/" "s3://${BUCKET_NAME}/" \
  --region "$AWS_REGION" \
  --cache-control "public, max-age=31536000, immutable"

echo "Uploaded frontend client assets from ${IMAGE} to s3://${BUCKET_NAME}/"
