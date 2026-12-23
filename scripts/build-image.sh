#!/usr/bin/env bash
# Build the multi-instance WireMock image (Dockerfile.multi).
#
# Usage:
#   scripts/build-image.sh [VERSION] [--push]
#
# Examples:
#   scripts/build-image.sh                                        # VERSION=3.13.1-multi.1, build only
#   scripts/build-image.sh 3.13.1-multi.2 --push                  # build + push
#   REGISTRY=ghcr.io/yourname ./scripts/build-image.sh --push     # custom registry
#   IMAGE=localhost/wiremock-gui-multi:dev ./scripts/build-image.sh
#
# Env overrides:
#   IMAGE       full image reference (default derived from REGISTRY below)
#   REGISTRY    default: ghcr.io/heromantor; set to empty string for a local-only tag
#   BASE_IMAGE  default: wiremock/wiremock:3.13.1-1 (public Docker Hub)
#
# Requires: JDK 11+ (gradle), docker (logged in to the target registry for --push
# and for pulling the base image during build).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ -z "${JAVA_HOME:-}" ] && ! command -v java >/dev/null 2>&1; then
  echo "ERROR: neither JAVA_HOME nor java on PATH is set." >&2
  echo "Gradle 8.6 needs a JDK 11..17/21 (not newer). Example:" >&2
  echo "  JAVA_HOME=/path/to/jdk17 scripts/build-image.sh" >&2
  exit 1
fi

VERSION="3.13.1-multi.1"
PUSH=false
for arg in "$@"; do
  case "$arg" in
    --push) PUSH=true ;;
    -h|--help) grep '^#' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) VERSION="$arg" ;;
  esac
done

REGISTRY="${REGISTRY:-ghcr.io/heromantor}"
BASE_IMAGE="${BASE_IMAGE:-wiremock/wiremock:3.13.1-1}"
if [ -n "${IMAGE:-}" ]; then
  IMAGE="$IMAGE"
elif [ -n "$REGISTRY" ]; then
  IMAGE="${REGISTRY}/wiremock-gui-multi:${VERSION}"
else
  IMAGE="wiremock-gui-multi:${VERSION}"
fi
JAR="build/libs/wiremock-standalone-${VERSION}.jar"

echo "==> version    : ${VERSION}"
echo "==> base image : ${BASE_IMAGE}"
echo "==> image      : ${IMAGE}"

if [ ! -f "$JAR" ] || [ "${SKIP_GRADLE:-0}" = "1" ]; then
  echo "==> gradlew shadowJar -PprojVersion=${VERSION}"
  ./gradlew shadowJar -PprojVersion="${VERSION}" --console=plain
else
  echo "==> jar already exists, skipping gradle (${JAR}); set SKIP_GRADLE=0 to force"
fi

echo "==> docker build"
docker build \
  --build-arg BASE_IMAGE="${BASE_IMAGE}" \
  --build-arg WIREMOCK_VERSION="${VERSION}" \
  -f Dockerfile.multi -t "${IMAGE}" "$ROOT"

if [ "$PUSH" = true ]; then
  echo "==> docker push"
  docker push "${IMAGE}"
fi

echo "==> done: ${IMAGE}"
