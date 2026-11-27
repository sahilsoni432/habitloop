#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
AWS_REGION="${AWS_REGION:-${AWS_DEFAULT_REGION:-$(aws configure get region)}}"

if [[ -z "$AWS_REGION" ]]; then
  echo "Set AWS_REGION or configure a default AWS region." >&2
  exit 1
fi

AWS_ACCOUNT_ID="$(aws sts get-caller-identity --query Account --output text)"
REGISTRY="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"
TAG="$(git -C "$ROOT_DIR" rev-parse --short HEAD)"

aws ecr get-login-password --region "$AWS_REGION" |
  docker login --username AWS --password-stdin "$REGISTRY"

build_and_push() {
  local repository="$1"
  local context="$2"
  local dockerfile="$3"
  shift 3

  local image="${REGISTRY}/${repository}:${TAG}"

  local error_message
  if error_message="$(aws ecr describe-images \
    --region "$AWS_REGION" \
    --repository-name "$repository" \
    --image-ids "imageTag=${TAG}" \
    --output json 2>&1 >/dev/null)"; then
    echo "Skipping ${repository}:${TAG}; the immutable tag already exists."
    return
  elif [[ "$error_message" != *ImageNotFoundException* ]]; then
    echo "$error_message" >&2
    return 1
  fi

  docker build "$@" --file "$ROOT_DIR/$dockerfile" --tag "$image" "$ROOT_DIR/$context"
  docker push "$image"
}

for service in user activity challenge integration analytics recommendation; do
  build_and_push "${service}-service" "." "Dockerfile" \
    --build-arg "MODULE=services/${service}-service"
done

build_and_push "web" "frontend" "frontend/Dockerfile"
build_and_push "gateway" "gateway" "gateway/Dockerfile"

echo "Pushed images with tag: ${TAG}"
