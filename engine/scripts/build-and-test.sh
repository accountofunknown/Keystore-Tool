#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Shashank Poojari
# SPDX-License-Identifier: GPL-3.0-or-later
# Compile the engine and run the unit tests (desktop JVM, Ubuntu packages).
set -euo pipefail
cd "$(dirname "$0")/.."
BC=/usr/share/java/bcprov.jar:/usr/share/java/bcpkix.jar:/usr/share/java/bcutil.jar
rm -rf build && mkdir -p build/main build/test build/tools
javac -d build/main -cp "$BC" src/main/java/spc/keystore/tool/engine/*.java
javac -d build/tools -cp "build/main:$BC" src/tools/java/spc/keystore/tool/tools/*.java
javac -d build/test -cp "build/main:$BC:/usr/share/java/junit-jupiter-api.jar:/usr/share/java/junit-jupiter-params.jar" src/test/java/spc/keystore/tool/engine/*.java
scripts/check-android-api.sh
java -jar /usr/share/java/junit-platform-console-standalone.jar \
  -cp "build/main:build/test:$BC" --scan-classpath build/test --details=summary --disable-banner
