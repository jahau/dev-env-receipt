# Changelog

All notable changes are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/). Snapshot and diff JSON have their own schema versions;
see [docs/schema-compatibility.md](docs/schema-compatibility.md).

## [Unreleased]

## [0.1.0] - 2026-11-28

### Added

- `snapshot`: OS family, name, version and normalised architecture; Java runtime version and
  vendor; versions from 17 allowlisted probes (`cargo`, `docker`, `dotnet`, `git`, `go`, `gradle`,
  `java`, `javac`, `kotlinc`, `mvn`, `node`, `npm`, `php`, `python`, `python3`, `ruby`, `rustc`)
  with explicit `found`, `not-found`, `timeout`, `error` and `unparsed` statuses; SHA-256 and
  line-ending-normalised hashes of default and `--file` project files.
- `diff`: compares two snapshots, with `added`, `removed`, `changed` and `line-endings-only`
  changes, as Markdown or JSON, and `--fail-on-changes`.
- JSON snapshot schema 1.0 and diff schema 1.0 (`schemas/`, `dev-env-receipt schema`), strict
  validation of input snapshots, and Markdown reports.
- Privacy defaults: local paths redacted unless `--include-paths`; environment-variable values
  and raw probe output never stored.
- Safe output: `--output` refuses to overwrite without `--force` and writes atomically.
- Tests with mocked probes, real-process timeout and output-cap tests, malformed-input tests,
  schema validation and frozen schema hashes; a synthetic two-machine demo; CI on Linux, Windows
  and macOS with Java 17 and 21.

[Unreleased]: https://github.com/jahau/dev-env-receipt/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/jahau/dev-env-receipt/releases/tag/v0.1.0
