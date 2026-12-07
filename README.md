# sentinelctl Gradle plugin

> Audit your Android build in Gradle with `sentinelctl`, the free SentinelDen
> Studio CLI. The build fails on findings at your threshold, a failing policy
> or a missing protection. The app is never uploaded.

[![CI](https://github.com/sentinelden/sentinelctl-gradle-plugin/actions/workflows/ci.yml/badge.svg)](https://github.com/sentinelden/sentinelctl-gradle-plugin/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

## Getting started

In the app module's `build.gradle.kts`:

```kotlin
plugins {
    id("com.android.application")
    id("com.sentinelden.sentinelctl") version "0.1.0"
}
```

The plugin runs `sentinelctl`, so install that too. On macOS:

```bash
brew install sentinelden/tap/sentinelctl
```

On Linux, download `sentinelctl-amd64` or `sentinelctl-arm64` and its `.sha256`
from the [releases of sentinelctl-action](https://github.com/sentinelden/sentinelctl-action/releases),
check it with `sha256sum -c`, and put it on `PATH` or set `sentinelctl.executable`.

Then build and audit:

```bash
./gradlew bundleRelease sentinelctlAudit
```

## Configure

```kotlin
sentinelctl {
    severityThreshold.set("high")
    policy.set("strict")
    requireProtections.set(listOf("anti-debug", "runtime-guard"))
}
```

| Setting | Default | Notes |
|---|---|---|
| `binary` | the variant's newest `.aab`, else its newest `.apk` | Set it for product flavors, whose APKs sit in `apk/<flavor>/<buildType>/` |
| `variant` | `release` | Which build output to look for when `binary` is unset |
| `severityThreshold` | `high` | Fail at this severity or above: `critical`, `high`, `medium`, `low`, `info` |
| `policy` | none | `standard` (no criticals), `strict` (no critical or high, no broken crypto) or a policy JSON file |
| `baseline`, `baselineKey` | none | Gate only on findings new since a baseline, and require the baseline to be signed by this key |
| `rulePacks`, `rulePackKeys` | none | Rule packs exported from Studio, and the keys they must be signed with. With a key set, any other pack is refused |
| `notes` | none | Notes exported from Studio's Research workbench. Each note becomes a finding that says whether its evidence still holds |
| `requireProtections` | none | `jailbreak-detection`, `anti-debug`, `hook-detection`, `tamper-detection`, `certificate-pinning`, `attestation`, `runtime-guard` |
| `failOnGate` | `true` | Set `false` to report without failing the build |
| `executable` | `sentinelctl` | The executable to run |
| `outputDir` | `build/sentinel-reports` | Where the reports are written |

## Reports

The reports have the same names as the GitHub Action's and the fastlane
plugin's: `sentinel-report.sarif`, `sentinel-sbom.cyclonedx.json`,
`sentinel-report.json` and `sentinel-report.md`, plus `sentinel-protections.txt`
when that gate runs.

## When the build fails

- **A gate failed** (exit code 2): findings at or above the threshold, a policy
  or a missing protection. Every gate runs before the build fails, and the
  reports are written either way. Set `failOnGate.set(false)` to report only.
- **sentinelctl could not run** (any other exit code), for example a missing
  app or a rule pack that fails verification. This fails the build even with
  `failOnGate` off.

`sentinelctlAudit` is never "up to date": a security gate runs every time it is
asked for. In the same invocation as a `bundle…` or `assemble…` task it runs
after them. It works with the configuration cache.

## Privacy

The audit runs on your machine or runner. The app is never uploaded, and the
plugin itself makes no network calls.

## Development

```bash
./gradlew build
test/functional.sh                       # real Gradle builds, a stand-in sentinelctl, offline
test/functional.sh --real path/to/app.apk  # also the installed sentinelctl on a real APK
```

Tested with Gradle 9.3.1. The plugin needs JDK 17 or later. Publishing to the
Gradle Plugin Portal adds the `com.gradle.plugin-publish` plugin and the
portal's keys.

## License

The plugin is MIT licensed. `sentinelctl` is free and ships under its own
license.
