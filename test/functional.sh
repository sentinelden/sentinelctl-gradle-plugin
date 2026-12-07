#!/bin/bash
# Functional tests: real Gradle builds that apply the plugin from this checkout
# and run sentinelctlAudit against a stand-in sentinelctl. Works offline.
#   test/functional.sh                 the stand-in only
#   test/functional.sh --real <apk>    also the installed sentinelctl on a real APK
set -uo pipefail
here="$(cd "$(dirname "$0")/.." && pwd)"
# Physical path: Gradle reports /private/var/... where mktemp says /var/...
work="$(cd "$(mktemp -d)" && pwd -P)"
trap 'rm -rf "$work"' EXIT
passed=0
failed=0

check() { # description, exit status of the check
    if [ "$2" -eq 0 ]; then passed=$((passed + 1)); echo "ok    $1"
    else failed=$((failed + 1)); echo "FAIL  $1"; fi
}

fake="$work/fake-sentinelctl"
cat > "$fake" <<'SH'
#!/bin/bash
printf '%s|' "$@" >> "$FAKE_LOG"; echo >> "$FAKE_LOG"
cmd="$1"; shift
case "$cmd" in
  audit)
    while [ $# -gt 0 ]; do
      if [ "$1" = "--json" ]; then printf '{"findingCount": 3}' > "$2"; fi
      shift
    done
    echo "audit summary"; exit "${FAKE_AUDIT_EXIT:-0}" ;;
  protections) echo "gate: protections"; exit "${FAKE_PROTECTIONS_EXIT:-0}" ;;
esac
exit 64
SH
chmod +x "$fake"

# project <name> <lines for the sentinelctl block>: a one-project build that
# applies the plugin from this checkout.
project() {
    local dir="$work/$1"
    mkdir -p "$dir"
    printf 'pluginManagement { includeBuild("%s") }\nrootProject.name = "%s"\n' "$here" "$1" > "$dir/settings.gradle.kts"
    printf 'plugins { id("com.sentinelden.sentinelctl") }\nsentinelctl {\n    executable.set("%s")\n%s\n}\n' "$fake" "$2" > "$dir/build.gradle.kts"
    echo "$dir"
}

# gradle <dir> <args...>: runs the build, keeps its output in <dir>/out.txt.
gradle() {
    local dir="$1"; shift
    FAKE_LOG="$dir/calls.log" "$here/gradlew" -p "$dir" --offline "$@" > "$dir/out.txt" 2>&1
}

d=$(project clean 'binary.set(file("app.apk"))'); : > "$d/app.apk"
gradle "$d" sentinelctlAudit; check "a clean audit passes" $?
grep -q "^audit|$d/app.apk|--min|high|--sarif|$d/build/sentinel-reports/sentinel-report.sarif|--sbom|" "$d/calls.log"
check "the audit gets the threshold and the Action's report names" $?

d=$(project gates 'binary.set(file("app.apk"))
    requireProtections.set(listOf("anti-debug", "runtime-guard"))'); : > "$d/app.apk"
FAKE_AUDIT_EXIT=2 gradle "$d" sentinelctlAudit; test $? -ne 0; check "findings at the threshold fail the build" $?
grep -q "sentinelctl gate failed: findings at high or above" "$d/out.txt"; check "the failure names the gate" $?
grep -q "^protections|$d/app.apk|--require|anti-debug,runtime-guard|" "$d/calls.log"; check "the protections gate still runs after a failed audit" $?
test -s "$d/build/sentinel-reports/sentinel-protections.txt"; check "the protections report is written" $?

d=$(project reportonly 'binary.set(file("app.apk"))
    failOnGate.set(false)'); : > "$d/app.apk"
FAKE_AUDIT_EXIT=2 gradle "$d" sentinelctlAudit; check "failOnGate false reports without failing" $?
grep -q "sentinelctl gate failed" "$d/out.txt"; check "the warning is still printed" $?

d=$(project badinput 'binary.set(file("app.apk"))
    failOnGate.set(false)'); : > "$d/app.apk"
FAKE_AUDIT_EXIT=1 gradle "$d" sentinelctlAudit; test $? -ne 0; check "an exit that is not a gate stops the build even when reporting only" $?

d=$(project options 'binary.set(file("app.apk"))
    severityThreshold.set("medium")
    policy.set("strict")
    baseline.set(file("base.json"))
    baselineKey.set("KEY")
    rulePacks.from("rules.sentinelpack.json")
    rulePackKeys.set(listOf("K1"))
    notes.set(file("notes.json"))'); : > "$d/app.apk"; : > "$d/base.json"; : > "$d/rules.sentinelpack.json"; : > "$d/notes.json"
gradle "$d" sentinelctlAudit; check "every option is accepted" $?
grep -q "|--min|medium|.*|--policy|strict|--baseline|$d/base.json|--baseline-key|KEY|--rules|$d/rules.sentinelpack.json|--rules-key|K1|--notes|$d/notes.json|$" "$d/calls.log"
check "every option reaches the command" $?

d=$(project discover ''); mkdir -p "$d/build/outputs/bundle/release"; : > "$d/build/outputs/bundle/release/app-release.aab"
gradle "$d" sentinelctlAudit; check "the release bundle is found when binary is unset" $?
grep -q "^audit|$d/build/outputs/bundle/release/app-release.aab|" "$d/calls.log"; check "the found bundle is what gets audited" $?

d=$(project nothingbuilt '')
gradle "$d" sentinelctlAudit; test $? -ne 0; check "nothing built fails" $?
grep -q "bundleRelease sentinelctlAudit" "$d/out.txt"; check "and says how to build it" $?

d=$(project badvalue 'binary.set(file("app.apk"))
    severityThreshold.set("urgent")'); : > "$d/app.apk"
gradle "$d" sentinelctlAudit; test $? -ne 0; check "an unknown severity fails" $?
test ! -e "$d/calls.log"; check "before sentinelctl runs" $?

d=$(project noexecutable 'binary.set(file("app.apk"))
    executable.set("/nonexistent/sentinelctl")'); : > "$d/app.apk"
gradle "$d" sentinelctlAudit; test $? -ne 0; check "a missing sentinelctl fails" $?
grep -q "brew install sentinelden/tap/sentinelctl" "$d/out.txt"; check "and says how to install it" $?

d=$(project configcache 'binary.set(file("app.apk"))'); : > "$d/app.apk"
gradle "$d" sentinelctlAudit --configuration-cache && gradle "$d" sentinelctlAudit --configuration-cache
check "works with the configuration cache, stored and reused" $?
grep -q "Reusing configuration cache" "$d/out.txt"; check "the second run reused it" $?
test "$(grep -c '^audit|' "$d/calls.log")" -eq 2; check "and the audit ran both times" $?

if [ "${1:-}" = "--real" ]; then
    apk="$2"
    d=$(project real "binary.set(file(\"$apk\"))
    requireProtections.set(listOf(\"anti-debug\"))
    failOnGate.set(false)")
    sed -i.bak "s#executable.set(\"$fake\")#executable.set(\"$(command -v sentinelctl)\")#" "$d/build.gradle.kts"
    gradle "$d" sentinelctlAudit; check "the installed sentinelctl audits a real APK" $?
    for f in sentinel-report.sarif sentinel-sbom.cyclonedx.json sentinel-report.json sentinel-report.md sentinel-protections.txt; do
        test -s "$d/build/sentinel-reports/$f"; check "real run wrote $f" $?
    done
    grep -o '"findingCount" *: *[0-9]*' "$d/build/sentinel-reports/sentinel-report.json"
fi

echo "$passed passed, $failed failed"
test "$failed" -eq 0
