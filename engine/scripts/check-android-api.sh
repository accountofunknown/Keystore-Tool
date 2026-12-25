#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Shashank Poojari
# SPDX-License-Identifier: GPL-3.0-or-later
# Fails if any engine class references an API newer than Android API 24 (these compile fine on a desktop JDK
# and then crash on old phones). Scans the bytecode of build/main, which holds only Android-bound code.
set -euo pipefail
cd "$(dirname "$0")/.."
BAD='java/util/Base64|java/time/|java/util/HexFormat|java/nio/file/|java/lang/Record|java/util/concurrent/Flow|java/util/(List|Set|Map)\.of|java/util/Map\.entry|java/lang/String\.(repeat|isBlank|strip|lines|formatted)|java/io/InputStream\.(readAllBytes|transferTo|readNBytes)|java/util/Objects\.(requireNonNullElse|checkIndex)'
fail=0
while IFS= read -r f; do
  hits="$(javap -c -p -constants "$f" 2>/dev/null | grep -E "(Method|InterfaceMethod|class|Field) .*($BAD)" || true)"
  if [[ -n "$hits" ]]; then echo "API>24 reference in $f:"; echo "$hits"; fail=1; fi
done < <(find build/main -name '*.class')
[[ $fail -eq 0 ]] && echo "Android API 24 guard: OK ($(find build/main -name '*.class' | wc -l) classes scanned)" || exit 1
