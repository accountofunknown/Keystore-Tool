#!/usr/bin/env bash
# Generates keystores with the engine, then proves other tools can read and use them.
# Needs: JDKs under /usr/lib/jvm, apksigner, openssl. Usage: scripts/verify-compat.sh
set -uo pipefail
cd "$(dirname "$0")/.."
BC=/usr/share/java/bcprov.jar:/usr/share/java/bcpkix.jar:/usr/share/java/bcutil.jar
CP=build/main:build/tools:$BC
FAIL=0
ok()  { echo "  PASS  $*"; }
bad() { echo "  FAIL  $*"; FAIL=1; }

gen() { # $1=outdir ; env vars set by caller
  rm -rf "$1"; java -cp "$CP" spc.keystore.tool.tools.Cli "$1" >/dev/null || { bad "generation failed"; return 1; }
}

python3 - <<'PY'
import zipfile
z=zipfile.ZipFile("test.jar","w"); z.writestr("hello.txt","hello"); z.close()
PY
# Minimal valid APK (real binary manifest) so apksigner can verify it.
AJ="$(find / -name android.jar -path '*platform*' 2>/dev/null | head -1)"
aapt package -f -M fixture/AndroidManifest.xml -I "$AJ" -F test.apk || { echo "could not build fixture APK"; exit 2; }

run_case() { # label alias password-or-empty keysize
  local label="$1"; export KEY_ALIAS="$2" INPUT_PASSWORD="$3" KEY_SIZE="$4"
  export COMMON_NAME="Shashank Poojari, LLC" ORGANIZATION="SPC" COUNTRY=in ORG_UNIT=Apps LOCALITY=Mumbai STATE=Maharashtra VALIDITY_DAYS=""
  local out="out_$label"; echo "=== CASE $label (alias=$KEY_ALIAS key=$KEY_SIZE typed-password='${INPUT_PASSWORD:+yes}') ==="
  gen "$out" || return
  export PW; PW="$(cat "$out/KEYSTORE_PASSWORD.txt")"
  local want; want="$(sed -n 's/.*SHA256: //p' "$out/certificate_info.txt")"

  for jh in /usr/lib/jvm/java-{8,11,17,21}-openjdk-amd64; do
    local v; v="$(basename "$jh" | cut -d- -f2)"
    local got; got="$("$jh/bin/keytool" -list -v -keystore "$out/release.p12" -storetype PKCS12 -storepass:env PW 2>&1 | sed -n 's/.*SHA256: //p' | head -1)"
    [[ "$got" == "$want" ]] && ok "keytool JDK $v lists key, SHA-256 matches engine" || bad "keytool JDK $v (got '$got')"
  done

  for jh in /usr/lib/jvm/java-{17,21}-openjdk-amd64; do
    local v; v="$(basename "$jh" | cut -d- -f2)"; cp test.jar "j$v.jar"
    if "$jh/bin/jarsigner" -keystore "$out/release.p12" -storetype PKCS12 -storepass:env PW -sigalg SHA256withRSA -digestalg SHA-256 "j$v.jar" "$KEY_ALIAS" >/dev/null 2>&1 \
       && "$jh/bin/jarsigner" -verify "j$v.jar" 2>&1 | grep -q "jar verified"; then ok "jarsigner JDK $v signed + verified jar (alias given as '$KEY_ALIAS')"; else bad "jarsigner JDK $v"; fi
  done

  cp test.apk "a_$label.apk"
  if apksigner sign --ks "$out/release.p12" --ks-key-alias "$KEY_ALIAS" --ks-pass env:PW --min-sdk-version 24 "a_$label.apk" >/dev/null 2>&1; then
    local pc; pc="$(apksigner verify --verbose --print-certs --min-sdk-version 24 "a_$label.apk" 2>&1)"
    echo "$pc" | grep -q "Verifies" && ok "apksigner signed + verified (v2: $(echo "$pc" | sed -n 's/.*v2 scheme.*: //p' | head -1), v3: $(echo "$pc" | sed -n 's/.*v3 scheme.*: //p' | head -1))" || bad "apksigner verify: $pc"
    local sg; sg="$(echo "$pc" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1 | tr 'a-f' 'A-F' | sed 's/../&:/g; s/:$//')"
    [[ "$sg" == "$want" ]] && ok "apksigner signer cert SHA-256 == engine SHA-256" || bad "apksigner cert digest mismatch ($sg)"
  else bad "apksigner sign failed"; fi

  openssl pkcs12 -in "$out/release.p12" -passin env:PW -nokeys -noout >/dev/null 2>&1 && ok "openssl pkcs12 reads it" || bad "openssl pkcs12"
  openssl pkcs12 -in "$out/release.p12" -passin env:PW -nocerts -nodes 2>/dev/null | openssl rsa -check -noout 2>&1 | grep -q "RSA key ok" && ok "openssl: private key valid (rsa -check)" || bad "openssl rsa -check"
}

run_case auto   MyRelease ""                 2048
run_case typed  app-Key_2 'P@ss w0rd #1 !'   3072
run_case big    release   ""                 4096
echo; [[ $FAIL -eq 0 ]] && echo "ALL CHECKS PASSED" || echo "SOME CHECKS FAILED"
exit $FAIL
