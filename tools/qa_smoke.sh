#!/usr/bin/env bash
#
# Eco Android QA smoke runner.
#
# Builds the debug APK plus the instrumentation APK, installs the app without
# wiping data, grants the runtime permissions the suite needs, makes sure the
# LFM2.5-1.2B model is in the app sandbox, then runs the full
# connectedDebugAndroidTest suite. Always captures logcat, a screenshot,
# dumpsys meminfo and the JUnit XML/HTML reports under qa-artifacts/<stamp>/.
#
# The script exits non-zero when a test fails (or when a FATAL/ANR involving
# the app is found in the captured logcat).
#
# Usage:
#   tools/qa_smoke.sh
#   QA_MODEL_FILE=/path/to/LFM2.5-1.2B-Instruct-Q4_0.gguf tools/qa_smoke.sh
#   QA_OUT_DIR=/tmp/eco-qa tools/qa_smoke.sh
#
# It never runs `adb uninstall` or `pm clear`. Model sources, in order:
#   1. QA_MODEL_FILE (local file)
#   2. <repo>/models/LFM2.5-1.2B-Instruct-Q4_0.gguf
#   3. /data/local/tmp/LFM2.5-1.2B-Instruct-Q4_0.gguf on the device
#
set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
ANDROID_DIR="$REPO_ROOT/android"

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
ADB="$ANDROID_HOME/platform-tools/adb"

PACKAGE="com.juanvillota.eco.debug"
APK="$ANDROID_DIR/app/build/outputs/apk/debug/app-debug.apk"
MODEL_NAME="LFM2.5-1.2B-Instruct-Q4_0.gguf"
MODEL_BYTES=695751488
MODEL_DEVICE_CACHE="/data/local/tmp/$MODEL_NAME"

STAMP="$(date +%Y%m%d-%H%M%S)"
OUT_DIR="${QA_OUT_DIR:-$REPO_ROOT/qa-artifacts/$STAMP}"
mkdir -p "$OUT_DIR"
LOG_FILE="$OUT_DIR/qa_smoke.log"
exec > >(tee -a "$LOG_FILE") 2>&1

log() { printf '[qa] %s\n' "$*"; }
warn() { printf '[qa][warn] %s\n' "$*" >&2; }
die() { printf '[qa][error] %s\n' "$*" >&2; exit 1; }

log "artefactos: $OUT_DIR"

[ -x "$ADB" ] || die "adb no existe en $ADB"
"$ADB" get-state >/dev/null 2>&1 || die "no hay dispositivo adb conectado"
SDK="$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')"
ABI="$("$ADB" shell getprop ro.product.cpu.abi | tr -d '\r')"
MODEL="$("$ADB" shell getprop ro.product.model | tr -d '\r')"
log "dispositivo: $MODEL SDK=$SDK ABI=$ABI"

log "compilando APK debug y APK de instrumentación"
( cd "$ANDROID_DIR" && ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --console=plain ) \
    || die "la compilación falló"
[ -f "$APK" ] || die "no se generó $APK"
APK_BYTES="$(stat -c %s "$APK")"
log "APK: $APK ($APK_BYTES bytes)"

log "instalando $PACKAGE sin borrar datos"
"$ADB" install -r "$APK" >/dev/null || die "adb install -r falló"

log "concediendo permisos"
for permission in android.permission.CAMERA android.permission.RECORD_AUDIO; do
    "$ADB" shell pm grant "$PACKAGE" "$permission" || warn "no se pudo conceder $permission"
done
if [ "$SDK" -ge 33 ]; then
    "$ADB" shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS \
        || warn "no se pudo conceder POST_NOTIFICATIONS"
fi
"$ADB" shell appops set "$PACKAGE" SCHEDULE_EXACT_ALARM allow \
    || warn "no se pudo habilitar SCHEDULE_EXACT_ALARM"

model_size_on_device() {
    "$ADB" shell run-as "$PACKAGE" stat -c %s "files/models/$MODEL_NAME" 2>/dev/null | tr -d '\r'
}

copy_model_into_app() {
    local source="$1"
    local owner
    if [ "$source" != "device:$MODEL_DEVICE_CACHE" ]; then
        log "subiendo modelo a $MODEL_DEVICE_CACHE"
        "$ADB" push "${source#device:}" "$MODEL_DEVICE_CACHE" >/dev/null \
            || die "no se pudo hacer adb push del modelo"
    fi

    "$ADB" shell run-as "$PACKAGE" mkdir -p files/models \
        || warn "run-as no pudo crear files/models"
    if "$ADB" shell "run-as $PACKAGE cp '$MODEL_DEVICE_CACHE' 'files/models/$MODEL_NAME'" 2>/dev/null; then
        log "modelo copiado con run-as"
        return 0
    fi

    log "run-as no pudo copiar; reintentando con adb root"
    "$ADB" root >/dev/null 2>&1 || true
    "$ADB" wait-for-device
    "$ADB" shell "mkdir -p /data/data/$PACKAGE/files/models" || return 1
    "$ADB" shell "cp '$MODEL_DEVICE_CACHE' '/data/data/$PACKAGE/files/models/$MODEL_NAME'" || return 1
    owner="$("$ADB" shell stat -c %u:%g "/data/data/$PACKAGE" | tr -d '\r')"
    "$ADB" shell "chown -R '$owner' '/data/data/$PACKAGE/files'" || return 1
    log "modelo copiado con root (owner=$owner)"
}

ensure_model() {
    local size source=""
    size="$(model_size_on_device)"
    if [ "$size" = "$MODEL_BYTES" ]; then
        log "modelo 1.2B ya está en la app ($size bytes)"
        return 0
    fi

    if [ -n "${QA_MODEL_FILE:-}" ] && [ -f "$QA_MODEL_FILE" ]; then
        source="$QA_MODEL_FILE"
    elif [ -f "$REPO_ROOT/models/$MODEL_NAME" ]; then
        source="$REPO_ROOT/models/$MODEL_NAME"
    else
        local cached
        cached="$("$ADB" shell stat -c %s "$MODEL_DEVICE_CACHE" 2>/dev/null | tr -d '\r')"
        if [ "$cached" = "$MODEL_BYTES" ]; then
            source="device:$MODEL_DEVICE_CACHE"
        fi
    fi

    [ -n "$source" ] || die \
        "falta $MODEL_NAME. Exporta QA_MODEL_FILE, colócalo en models/ o en $MODEL_DEVICE_CACHE"

    copy_model_into_app "$source" || die "no se pudo instalar el modelo en la app"
    size="$(model_size_on_device)"
    [ "$size" = "$MODEL_BYTES" ] \
        || die "el modelo quedó con tamaño $size (esperado $MODEL_BYTES)"
    log "modelo listo ($size bytes)"
}

ensure_model

log "limpiando logcat y ejecutando la suite instrumentada"
"$ADB" logcat -c || true

# Sample the app process while the suite runs, so the peak PSS with the 1.2B
# model loaded is captured even though the process dies afterwards.
MEMINFO_SAMPLES="$OUT_DIR/meminfo-samples.txt"
STOP_FILE="$OUT_DIR/.sampler-stop"
: > "$MEMINFO_SAMPLES"
rm -f "$STOP_FILE"
(
    while [ ! -f "$STOP_FILE" ]; do
        pid="$("$ADB" shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r')"
        if [ -n "$pid" ]; then
            {
                printf '=== %s pid=%s ===\n' "$(date +%H:%M:%S)" "$pid"
                "$ADB" shell dumpsys meminfo "$pid"
            } >> "$MEMINFO_SAMPLES" 2>/dev/null
        fi
        sleep 2
    done
) &
SAMPLER_PID=$!

set +e
(
    cd "$ANDROID_DIR" &&
    ./gradlew :app:connectedDebugAndroidTest --console=plain \
        -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
) | tee "$OUT_DIR/gradle-connected.log"
TEST_STATUS=${PIPESTATUS[0]}
touch "$STOP_FILE"
wait "$SAMPLER_PID" 2>/dev/null
rm -f "$STOP_FILE"
set -e

log "capturando evidencia (logcat, screenshot, meminfo, reportes)"
"$ADB" logcat -d -v threadtime > "$OUT_DIR/logcat.txt" 2>&1 || true
"$ADB" exec-out screencap -p > "$OUT_DIR/screenshot.png" 2>/dev/null || true
"$ADB" shell dumpsys meminfo "$PACKAGE" > "$OUT_DIR/meminfo.txt" 2>&1 || true
if [ -s "$MEMINFO_SAMPLES" ]; then
    grep -E "TOTAL PSS|TOTAL RSS|Native Heap|Java Heap" "$MEMINFO_SAMPLES" | tail -8 \
        > "$OUT_DIR/meminfo-peak.txt" 2>/dev/null || true
fi
"$ADB" shell dumpsys package "$PACKAGE" > "$OUT_DIR/package.txt" 2>&1 || true

RESULTS_DIR="$ANDROID_DIR/app/build/outputs/androidTest-results/connected/debug"
REPORTS_DIR="$ANDROID_DIR/app/build/reports/androidTests/connected/debug"
[ -d "$RESULTS_DIR" ] && cp -r "$RESULTS_DIR" "$OUT_DIR/androidTest-results" 2>/dev/null || true
[ -d "$REPORTS_DIR" ] && cp -r "$REPORTS_DIR" "$OUT_DIR/androidTest-reports" 2>/dev/null || true

FATALS="$(grep -cE 'FATAL EXCEPTION|ANR in' "$OUT_DIR/logcat.txt" 2>/dev/null || true)"
FATALS="${FATALS:-0}"
TESTS="$(grep -hoE 'tests="[0-9]+"' "$OUT_DIR"/androidTest-results/*.xml 2>/dev/null | head -1 | grep -oE '[0-9]+' || true)"
TESTS="${TESTS:-?}"
FAILURES="$(grep -hoE 'failures="[0-9]+"' "$OUT_DIR"/androidTest-results/*.xml 2>/dev/null | awk -F'"' '{s+=$2} END {print s+0}')"
SKIPPED="$(grep -hoE 'skipped="[0-9]+"' "$OUT_DIR"/androidTest-results/*.xml 2>/dev/null | awk -F'"' '{s+=$2} END {print s+0}')"

if ! "$ADB" shell pm path "$PACKAGE" >/dev/null 2>&1; then
    warn "la app quedó desinstalada; reinstalando y restaurando el modelo"
    "$ADB" install -r "$APK" >/dev/null 2>&1 || true
    ensure_model || true
fi

log "resumen"
log "  tests=$TESTS failures=$FAILURES skipped=$SKIPPED fatal_lines=$FATALS"
log "  exit connectedDebugAndroidTest=$TEST_STATUS"
log "  resultados: $OUT_DIR"

if [ "$TEST_STATUS" -ne 0 ]; then
    warn "la suite instrumentada falló (exit $TEST_STATUS)"
    exit "$TEST_STATUS"
fi
if [ "$FATALS" -gt 0 ]; then
    warn "se encontraron FATAL EXCEPTION/ANR en logcat; revisa $OUT_DIR/logcat.txt"
    exit 2
fi
log "QA smoke OK"
exit 0
