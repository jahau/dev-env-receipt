# Changelog

All notable changes are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/). Snapshot, diff, compatibility report and rules JSON
have their own schema versions; see [docs/schema-compatibility.md](docs/schema-compatibility.md).

## [Unreleased]

### Security

- The demo projects in `examples/` refer to patched versions of Vite (8.4.5 and 8.4.6).

## [0.2.1] - 2026-12-10

### Changed

- Kotlin 2.4.21 -> 2.5.0 (bundled kotlin-stdlib 2.5.0).

## [0.2.0] - 2026-12-10

### Added

- `compat`: a compatibility report built on top of `diff`. Configurable JSON rules (`--rules`)
  check OS family, OS version, architecture, Java runtime, tool versions (`required`, version
  ranges such as `>=20.11 <21 || 22.x`, same major/minor version) and project files (`required`,
  identical content or identical apart from line endings). Findings are `compatible`,
  `potentially-incompatible`, `incompatible` or `unknown`; a difference without a matching rule is
  always `unknown` (`builtin:no-matching-rule`), and each finding names its rule and reasons.
  Markdown or JSON output, `--fail-on incompatible|potentially-incompatible|unknown`.
- Compatibility report schema 1.0 (`schemas/compat-v1.schema.json`) and rules schema 1.0
  (`schemas/compat-rules-v1.schema.json`); `dev-env-receipt schema compat|compat-rules`.
- Redaction in compatibility reports of home directories, absolute paths, URL credentials, e-mail
  addresses, secret-looking `NAME=value` pairs and well-known token formats, with a count in
  `privacy.redacted_values`.
- `docs/compatibility-rules.md` (rule reference and CI examples), `examples/compat-rules.json`,
  `examples/compat.md`, `examples/compat.json`, and test fixtures in `src/test/fixtures/compat/`
  covering version ranges, missing tools, platform differences, malformed receipts and rules,
  v0.1.0 receipts and newer 1.x receipts.
- Snapshot schema 1.0, diff schema 1.0 and the output of `snapshot` and `diff` are unchanged;
  receipts written by v0.1.0 are read as before.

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

[Unreleased]: https://github.com/jahau/dev-env-receipt/compare/v0.2.1...HEAD
[0.2.1]: https://github.com/jahau/dev-env-receipt/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/jahau/dev-env-receipt/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/jahau/dev-env-receipt/releases/tag/v0.1.0
