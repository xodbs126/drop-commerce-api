#!/usr/bin/env bash
# 측정용 앱 실행 (Git Bash, 프로젝트 폴더에서): ./perf/run-app.sh
# - 지금 커밋으로 만든 jar를 perf 프로필 · 힙 2GB 고정으로 띄운다
# - 커밋 안 한 변경이 있으면 멈춘다 (어떤 코드로 쟀는지 커밋으로 남기기 위해)
# - 회차마다 이 스크립트로 새로 띄우고, 끝나면 Ctrl+C
set -euo pipefail
cd "$(dirname "$0")/.."

# 1. 작업 트리 확인 (추적 중인 파일만. plan.md · .env 같은 추적 안 하는 파일은 무시)
if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
    echo "커밋 안 한 변경이 있어서 멈춤. 커밋하거나 되돌린 뒤 다시 실행할 것" >&2
    git status --short --untracked-files=no >&2
    exit 1
fi

COMMIT=$(git rev-parse --short HEAD)
JAR="build/perf/app-${COMMIT}.jar"

# 2. 이 커밋의 jar가 없을 때만 빌드 (있으면 그대로 써서 회차마다 빌드하지 않음)
if [ ! -f "$JAR" ]; then
    echo "jar 빌드: ${COMMIT}"
    ./gradlew --no-daemon -q bootJar
    mkdir -p build/perf
    cp build/libs/drop-commerce-api-*-SNAPSHOT.jar "$JAR"
fi

# 3. DB 측정 조건 확인 (값을 바꾸지는 않고 출력만)
docker exec drop-commerce-mariadb-1 sh -c \
    'mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" -N -e "SELECT CONCAT(\"db: \", VERSION(), \" buffer_pool=\", @@innodb_buffer_pool_size DIV 1048576, \"MB flush=\", @@innodb_flush_method)"'

# 4. 실행
RUN_AT=$(date +%Y%m%d-%H%M%S)
JVM_OPTS=(
    -Xms2g -Xmx2g
    "-Xlog:gc:file=build/perf/gc-${COMMIT}-${RUN_AT}.log"
)
echo "commit=${COMMIT} jar=${JAR} jvm=${JVM_OPTS[*]} profile=perf"
java -version 2>&1 | head -1
exec java "${JVM_OPTS[@]}" -jar "$JAR" --spring.profiles.active=perf
