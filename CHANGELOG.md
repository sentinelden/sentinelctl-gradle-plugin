# Changelog

## [Unreleased]

### Added

- The `com.sentinelden.sentinelctl` plugin: a `sentinelctl { }` block and a
  `sentinelctlAudit` task that audits the release bundle or APK with
  sentinelctl, writes SARIF, a CycloneDX SBOM, JSON and Markdown reports, and
  fails the build on findings at a threshold, a policy or a missing protection.
  Report names and exit codes match the GitHub Action `sentinelden/sentinelctl-action`.
