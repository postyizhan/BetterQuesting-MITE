#!/bin/bash
set -euo pipefail

cd "$(dirname "$0")/../.."
root="$(pwd -P)"
fixture=src/guiEvidence/QuestDatabase.json

fail() {
    echo "[bq-evidence] ERROR $*" >&2
    exit 1
}

worker() {
    local batch=$1 deadline=$2 server_java=$3 client_java=$4 port=$5
    local first_nodes="" second_nodes=""
    # macOS Bash can run the EXIT trap after the worker's local variables are out of scope.
    run_root="run/gui-evidence/$batch"
    server_pid=""
    client_pid=""
    local -a gradle=(./gradlew --offline --console=plain "-PbqEvidenceRun=$run_root" "-PbqEvidencePort=$port")
    exec > "$run_root/worker.log" 2>&1

    finish() {
        local result=$?
        trap - EXIT
        if [[ -n "$client_pid" ]]; then
            kill "$client_pid" 2>/dev/null || true
        fi
        if [[ -n "$server_pid" ]] && kill -0 "$server_pid" 2>/dev/null; then
            printf 'stop\n' >&3
            for i in 1 2 3 4 5; do
                kill -0 "$server_pid" 2>/dev/null || break
                sleep 1
            done
            kill "$server_pid" 2>/dev/null || true
        fi
        printf '%s\n' "$result" > "$run_root/status.tmp"
        mv "$run_root/status.tmp" "$run_root/status"
    }
    trap finish EXIT
    trap 'exit 130' INT TERM
    echo "[bq-evidence] platform=$(uname -sm) session=$(launchctl managername)"
    [[ "$(launchctl managername)" == Aqua ]] || fail "Aqua session required"

    mkdir -p "$run_root/server/world/betterquesting"
    cp "$fixture" "$run_root/server/world/betterquesting/QuestDatabase.json"
    shasum -a 256 "$fixture"
    cat > "$run_root/server/server.properties" <<EOF
server-ip=127.0.0.1
server-port=$port
online-mode=false
level-name=world
level-type=FLAT
level-seed=64196
generate-structures=false
view-distance=3
EOF
    mkfifo "$run_root/server-console"
    exec 3<> "$run_root/server-console"
    JAVA_HOME="$server_java" "${gradle[@]}" runServer <&3 > "$run_root/server.log" 2>&1 &
    server_pid=$!
    until grep -aqF 'Done (' "$run_root/server.log" && grep -aqF 'Loaded BetterQuesting QuestDatabase.json' "$run_root/server.log"; do
        if ! kill -0 "$server_pid" 2>/dev/null || (( $(date +%s) >= deadline )); then
            tail -40 "$run_root/server.log"
            fail "Dedicated server did not load the fixture and become ready"
        fi
        sleep 1
    done
    grep -aE 'Starting minecraft server version|Loaded BetterQuesting QuestDatabase.json|Done \(' "$run_root/server.log"

    launch_client() {
        local capture=$1 capture_root="$run_root/$1" username=$2
        mkdir -p "$capture_root/run"
        printf 'fullscreen:false\npauseOnLostFocus:false\nrenderDistance:2\nfancyGraphics:false\n' > "$capture_root/run/options.txt"
        JAVA_HOME="$client_java" "${gradle[@]}" "-PbqEvidenceCapture=$capture" "-Pusername=$username" \
            runClient > "$capture_root/client.log" 2>&1 &
        client_pid=$!
        while kill -0 "$client_pid" 2>/dev/null; do
            if (( $(date +%s) >= deadline )); then
                tail -40 "$capture_root/client.log"
                fail "$capture client timed out"
            fi
            sleep 1
        done
        if ! wait "$client_pid"; then
            tail -40 "$capture_root/client.log"
            fail "$capture client exited unsuccessfully"
        fi
        client_pid=""
        if ! grep -aF '[bq-evidence]' "$capture_root/client.log"; then
            tail -40 "$capture_root/client.log"
            fail "$capture client did not start the evidence mod"
        fi
    }

    verify_capture() {
        local capture_root="$run_root/$1" case_name=$2 expected=$3 nodes actual=0
        local screenshot="$capture_root/run/screenshots/quest-book-$case_name.png"
        local frame="$capture_root/run/gui-evidence-$case_name.properties"
        local pixels="$capture_root/pixels-$case_name.log"
        [[ -s "$screenshot" && -s "$frame" ]] || fail "$case_name did not capture its frame"
        nodes=$(sed -nE "s/^.*\\[bq-evidence\\] frame case=$case_name screen=[^ ]+ commands=[1-9][0-9]* nodes=([1-9][0-9]*) line=.*$/\\1/p" \
            "$capture_root/client.log")
        [[ "$nodes" =~ ^[1-9][0-9]*$ && "$nodes" == "$(sed -n 's/^nodes=//p' "$frame")" ]] \
            || fail "$case_name log did not report the frame's positive node count"
        case "$case_name" in
            first) first_nodes=$nodes ;;
            second) second_nodes=$nodes ;;
        esac
        cp "$screenshot" "run/screenshots/quest-book-$batch-$case_name.png"
        "$server_java/bin/java" -Djava.awt.headless=true src/guiEvidence/Verify.java \
            "$frame" "$screenshot" > "$pixels" 2>&1 || actual=$?
        cat "$pixels"
        echo "[bq-evidence] case=$case_name assertionExit=$actual expected=$expected"
        [[ "$actual" == "$expected" ]] || fail "$case_name pixel verdict"
    }

    mkdir -p run/screenshots
    launch_client first BqEvidence1
    verify_capture first first 0
    launch_client second BqEvidence2
    verify_capture second second 0
    verify_capture second no-nodes 12
    verify_capture second no-title 11
    [[ "$first_nodes" == "$second_nodes" ]] || fail "Node counts differ"
    echo "[bq-evidence] repeat=PASS firstNodes=$first_nodes secondNodes=$second_nodes"
    echo "[bq-evidence] RESULT PASS batch=$batch"
}

xml() {
    printf '%s' "$1" | sed -e 's/\&/\&amp;/g' -e 's/</\&lt;/g' -e 's/>/\&gt;/g'
}

if [[ "${1:-}" == --worker ]]; then
    shift
    worker "$@"
    exit
fi

[[ "$(uname -sm)" == "Darwin arm64" ]] || fail "Run on the MacBook with an Aqua session"
batch="$(date -u +%Y%m%dT%H%M%SZ)-$$"
out="$root/run/gui-evidence/$batch"
mkdir -p "$out"
start=$(date +%s)
deadline=$((start + 280))
server_java=$(/usr/libexec/java_home -v 17 -a arm64)
client_java=$(/usr/libexec/java_home -v 17 -a x86_64)
port="${BQ_EVIDENCE_PORT:-25576}"
[[ "$port" =~ ^[0-9]{1,5}$ ]] && (( 10#$port >= 1024 && 10#$port <= 65535 )) || fail "Invalid loopback port"
if lsof -nP -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1; then
    fail "Loopback port $port is in use"
fi
domain="gui/$(id -u)"
label="bq.gui-evidence.$batch"
cat > "$out/agent.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>Label</key><string>$label</string>
<key>RunAtLoad</key><true/>
<key>ProgramArguments</key><array>
<string>/bin/bash</string><string>$(xml "$root/src/guiEvidence/run.sh")</string>
<string>--worker</string><string>$batch</string><string>$deadline</string>
<string>$(xml "$server_java")</string><string>$(xml "$client_java")</string><string>$port</string>
</array>
</dict></plist>
EOF
trap 'launchctl bootout "$domain/$label" 2>/dev/null || true' EXIT
trap 'exit 130' INT TERM
launchctl bootstrap "$domain" "$out/agent.plist"
echo "[bq-evidence] batch=$batch logs=$out"
until [[ -f "$out/status" ]]; do
    if (( $(date +%s) >= deadline + 10 )); then
        cat "$out/worker.log"
        fail "Evidence batch timed out"
    fi
    sleep 1
done
cat "$out/worker.log"
echo "[bq-evidence] elapsedSeconds=$(($(date +%s) - start))"
exit "$(cat "$out/status")"
