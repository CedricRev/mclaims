#!/usr/bin/env bash
# Usage: smoke.sh <platform> <server-jar> <plugin-jar> <work-dir>
# Starts a headless server with MClaims, runs its commands from the console, stops it,
# and fails if the plugin does not enable, a command does not answer, or any exception is logged.
set -euo pipefail

platform="$1"
server_jar="$(realpath "$2")"
plugin_jar="$(realpath "$3")"
work="$4"
java_bin="${JAVA_BIN:-java}"
startup_timeout="${STARTUP_TIMEOUT:-600}"
# Optional regex of log lines to skip in the exception check (empty = strict).
ignore_pattern="${IGNORE_PATTERN:-}"

rm -rf "$work"
mkdir -p "$work/plugins"
cp "$plugin_jar" "$work/plugins/"
cd "$work"

echo "eula=true" > eula.txt
cat > server.properties <<'PROPS'
online-mode=false
server-port=25599
generate-structures=false
spawn-protection=0
view-distance=2
simulation-distance=2
PROPS

mkfifo console.in
log="console.log"
"$java_bin" -Xms1G -Xmx2G -jar "$server_jar" --nogui < console.in > "$log" 2>&1 &
server_pid=$!
exec 3> console.in

send() {
  echo ">>> $1"
  echo "$1" >&3
}

wait_for() {
  local pattern="$1" timeout="$2"
  for _ in $(seq 1 "$timeout"); do
    if grep -qE "$pattern" "$log"; then
      return 0
    fi
    if ! kill -0 "$server_pid" 2>/dev/null; then
      echo "Server exited while waiting for: $pattern"
      return 1
    fi
    sleep 1
  done
  echo "Timed out waiting for: $pattern"
  return 1
}

failed=0
fail() {
  echo "FAIL [$platform]: $1"
  failed=1
}

if wait_for 'Done \([0-9.,]+s\)!' "$startup_timeout"; then
  grep -q 'MClaims is disabled' "$log" && fail "plugin disabled itself"

  send "mclaims list"
  send "mclaims migrate"
  send "mclaims reload"
  sleep 5
  # Console colors (ANSI and legacy codes) can split a message, so checks run on a plain copy.
  plain="console.plain"
  sed -E 's/\x1b\[[0-9;]*m//g; s/\xc2?\xa7[0-9a-fk-orx]//g' "$log" > "$plain"
  grep -qE 'Enabling MClaims' "$plain" || fail "MClaims did not enable"
  grep -qE 'Loaded [0-9]+ claims' "$plain" || fail "claims did not load"
  grep -q 'can only be used in-game' "$plain" || fail "/mclaims list did not answer the console"
  grep -q 'Storage backend: sqlite' "$plain" || fail "/mclaims migrate did not answer"
  grep -q 'configuration reloaded' "$plain" || fail "/mclaims reload did not answer"
  [ -f "plugins/MClaims/mclaims.db" ] || fail "mclaims.db was not created"

  send "stop"
else
  fail "server did not finish starting"
fi

exec 3>&-
for _ in $(seq 1 120); do
  kill -0 "$server_pid" 2>/dev/null || break
  sleep 1
done
if kill -0 "$server_pid" 2>/dev/null; then
  fail "server did not stop"
  kill -9 "$server_pid" || true
fi

exceptions="$(grep -nE 'Exception|Caused by:|^\s+at [a-zA-Z_$.]+\(' "$log" || true)"
if [ -n "$ignore_pattern" ] && [ -n "$exceptions" ]; then
  exceptions="$(grep -vE "$ignore_pattern" <<< "$exceptions" || true)"
fi
if [ -n "$exceptions" ]; then
  echo "$exceptions"
  fail "exception found in log"
fi

echo "----- MClaims lines [$platform] -----"
grep -E 'MClaims' "$log" || true

if [ "$failed" -ne 0 ]; then
  echo "----- tail of log -----"
  tail -n 80 "$log"
  exit 1
fi
echo "PASS [$platform]"
