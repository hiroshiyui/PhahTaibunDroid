#!/bin/sh
# Measures test coverage and lists the lines and branches no test reaches.
#   coverage.sh          :core and :tools:dictbuilder (JVM tests, seconds)
#   coverage.sh --app    :app, on the running emulator (minutes)
set -eu
here=$(cd "$(dirname "$0")" && pwd)
cd "$here/../../../.."

run() { ./gradlew --no-configuration-cache -I "$here/coverage.init.gradle" "$@"; }

if [ "${1:-}" = "--app" ]; then
    # Never a phone: Gradle uninstalls the app after the tests, and with it the user's data.
    ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
    case $ANDROID_SERIAL in
        emulator-*) export ANDROID_SERIAL ;;
        *) echo "$ANDROID_SERIAL is not an emulator" >&2; exit 1 ;;
    esac
    scripts/wait-for-device.sh -s "$ANDROID_SERIAL"
    # The report's own directory, so that an old report is never taken for a new one.
    rm -rf app/build/reports/coverage
    run :app:createDebugAndroidTestCoverageReport
    find app/build/reports/coverage -name report.xml -exec python3 "$here/coverage_summary.py" {} +
else
    run :core:test :core:jacocoTestReport :tools:dictbuilder:test :tools:dictbuilder:jacocoTestReport
    python3 "$here/coverage_summary.py" core/build/reports/jacoco/test/jacocoTestReport.xml \
        tools/dictbuilder/build/reports/jacoco/test/jacocoTestReport.xml
fi
