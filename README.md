# dev-env-receipt

[![CI](https://github.com/jahau/dev-env-receipt/actions/workflows/ci.yml/badge.svg)](https://github.com/jahau/dev-env-receipt/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/jahau/dev-env-receipt)](https://github.com/jahau/dev-env-receipt/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

A Kotlin/JVM command-line tool that captures a **receipt** of a development environment (OS,
architecture, versions of an allowlist of SDKs and tools, and hashes of selected project files)
and compares two receipts. Use it to answer "why does it build on my machine and not on yours?"
without sharing screenshots of terminals or whole environment dumps.

- `snapshot` writes a versioned JSON (or Markdown) manifest of this machine.
- `diff` compares two manifests and lists what changed, as Markdown or JSON.
- `compat` builds a compatibility report on top of `diff`: configurable rules classify each
  difference as compatible, potentially incompatible, incompatible or unknown.

It is built to be safe to run and reasonably safe to share:

- **Allowlisted probes only.** Each probe runs a fixed executable from `PATH` with fixed version
  arguments (`git --version`, `node --version`, …), never through a shell, in an empty temporary
  directory, with a timeout. Only a version number is kept from the output.
- **Never runs the project.** No project scripts, wrappers (`./gradlew`, `npm run`) or package
  managers are executed, and nothing is installed.
- **No environment-variable values.** `PATH` is used to find executables and is never recorded;
  no other variables are read.
- **Local paths are redacted by default.** Executable locations, `java.home` and the project path
  appear only with `--include-paths` (and then with your home directory shown as `~`).
- **Deterministic.** Same machine, same project: the same bytes. Entries are sorted, there are
  no timestamps.

A receipt still describes your machine (OS version, installed tool versions, file hashes).
**Review it before sharing.** See [docs/privacy.md](docs/privacy.md).

## Prerequisites

- Java 17 or later to run it (the tool runs on the JVM; the `java` that runs it does not need to
  be the one on `PATH`).
- Building from source uses the included Gradle wrapper, which downloads Gradle 9.9.3 and
  verifies its SHA-256 checksum. No other installation is needed.

## Installation

Not published to Maven Central or any package registry. Build it from source:

```console
git clone https://github.com/jahau/dev-env-receipt.git
cd dev-env-receipt
./gradlew installDist          # Windows: gradlew.bat installDist
build/install/dev-env-receipt/bin/dev-env-receipt --version
```

`./gradlew distZip` builds `build/distributions/dev-env-receipt-0.2.0.zip` (launcher scripts for
Unix and Windows, the jar, its runtime libraries, `LICENSE` and `THIRD-PARTY-NOTICES.md`). Unpack
it anywhere and put its `bin/` directory on `PATH`.

## Usage

```text
dev-env-receipt snapshot [options]          Capture this machine's environment manifest
dev-env-receipt diff LEFT.json RIGHT.json   Compare two snapshots
dev-env-receipt compat LEFT.json RIGHT.json Classify the differences with compatibility rules
dev-env-receipt probes                      List the allowlisted version probes
dev-env-receipt schema NAME                 Print a JSON Schema (snapshot, diff, compat, compat-rules)
dev-env-receipt --help | --version
```

| `snapshot` option | Meaning |
|---|---|
| `--project DIR` | Project directory whose files are hashed (default: current directory) |
| `--file PATH` | Also hash `PATH`, relative to the project (repeatable; listed as `missing` if absent) |
| `--no-default-files` | Hash only files given with `--file` |
| `--probe ID` | Run only this probe (repeatable) |
| `--no-probes` | Run no probes |
| `--timeout-ms N` | Per-probe timeout, 100–60000 (default 5000) |
| `--label TEXT` | A name for the machine, up to 64 characters |
| `--include-paths` | Record executable, Java and project paths (home shown as `~`) |
| `--format json\|markdown` | Default `json` |

| `diff` option | Meaning |
|---|---|
| `--format markdown\|json` | Default `markdown` |
| `--fail-on-changes` | Exit 1 when the snapshots differ |

| `compat` option | Meaning |
|---|---|
| `--rules FILE` | Compatibility rules (JSON); without it every difference is `unknown` |
| `--format markdown\|json` | Default `markdown` |
| `--fail-on LEVEL` | Exit 1 when a finding is at least `LEVEL`: `incompatible`, `potentially-incompatible` or `unknown` |

All three accept `--output FILE`, which refuses to replace an existing file unless `--force`
is given, and writes through a temporary file and a rename.

Exit codes: `0` success, `1` differences found with `--fail-on-changes` or findings at the
`--fail-on` level, `2` usage error or malformed snapshot or rules file, `3` I/O error.

### Compatibility report

`diff` says *what* differs; `compat` says whether it matters, according to rules you write. It
runs the same comparison as `diff` and classifies each difference with the rules in a JSON file:

```json
{
  "schema_version": "1.0",
  "rules": [
    { "id": "os-supported", "section": "platform", "key": "os_family", "severity": "incompatible", "allowed": ["linux", "macos"] },
    { "id": "node-20", "section": "probe", "key": "node", "severity": "incompatible", "required": true, "versions": "20.x" },
    { "id": "python-same-minor", "section": "probe", "key": "python3", "severity": "potentially-incompatible", "match": "minor" },
    { "id": "lockfile-identical", "section": "file", "key": "package-lock.json", "severity": "incompatible", "match": "exact" }
  ]
}
```

Rules cover OS family and version, architecture, Java runtime, tool versions (ranges such as
`>=20.11 <21 || 22.x`, same major/minor version), required tools and required or identical
project files (lock files, build files). A difference that no rule covers is `unknown`, never
`incompatible`; every finding names its rule (or `builtin:no-matching-rule`) and its reasons.

```console
$ dev-env-receipt compat examples/machine-a.json examples/machine-b.json --rules examples/compat-rules.json
...
- Verdict: **incompatible**
- Summary: 2 incompatible, 1 potentially incompatible, 10 unknown, 6 compatible

| Classification | Section | Item | Change | Left | Right | Rule | Reasons |
|---|---|---|---|---|---|---|---|
| compatible | platform | os\_family | changed | linux | macos | os-supported | left 'linux' and right 'macos' are allowed values of os\_family |
...
| incompatible | probe | node | changed | 20.11.1 | 22.3.0 | node-20 | right: node 22.3.0 is outside the range 20.x |
| potentially-incompatible | probe | python3 | changed | 3.12.3 | 3.13.0 | python-same-minor | left 3.12.3 and right 3.13.0 differ in the minor version |
...
```

In CI, compare the runner with a committed reference receipt and fail on incompatibilities:

```console
dev-env-receipt snapshot --label ci --output ci.json
dev-env-receipt compat env/reference.json ci.json --rules env/compat-rules.json --fail-on incompatible
```

The report redacts home directories, other absolute paths, URL credentials, e-mail addresses and
secret-looking values from everything it prints. Rule reference, version-range syntax and CI
examples: [docs/compatibility-rules.md](docs/compatibility-rules.md). Full outputs:
[compat.md](examples/compat.md), [compat.json](examples/compat.json).

### Probes

`dev-env-receipt probes` lists them: `cargo`, `docker`, `dotnet`, `git`, `go`, `gradle`, `java`,
`javac`, `kotlinc`, `mvn`, `node`, `npm`, `php`, `python`, `python3`, `ruby`, `rustc`. Each result
has a status:

| Status | Meaning |
|---|---|
| `found` | the tool ran and printed a version number |
| `not-found` | no such executable in an absolute `PATH` directory |
| `timeout` | no answer within `--timeout-ms`; the process tree was killed |
| `error` | it could not start, or exited with an error and no version |
| `unparsed` | it ran but printed no recognisable version |

On Windows only `NAME.exe` is run. Tools that ship only `.cmd`/`.bat` launchers (often `npm`,
`gradle`, `mvn`) are reported as `not-found`, because running them would mean running a script
through `cmd.exe`.

### Project files

By default these files are hashed when they exist at the project root: version files
(`.nvmrc`, `.node-version`, `.python-version`, `.ruby-version`, `.java-version`, `.sdkmanrc`,
`.tool-versions`, `global.json`, `rust-toolchain.toml`), build files (`build.gradle(.kts)`,
`settings.gradle(.kts)`, `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`,
`pom.xml`, `Cargo.toml`, `go.mod`, `pyproject.toml`, `package.json`, `composer.json`, `Gemfile`,
`Directory.Packages.props`, `requirements.txt`) and lock files (`package-lock.json`, `yarn.lock`,
`pnpm-lock.yaml`, `Cargo.lock`, `go.sum`, `poetry.lock`, `uv.lock`, `Pipfile.lock`,
`composer.lock`, `Gemfile.lock`).

Each file gets `sha256` of its bytes and `sha256_lf` after CRLF-to-LF conversion, so `diff` can
report `line-endings-only` when two checkouts differ only by line endings. Files are read, never
parsed or executed. Symbolic links are not followed, paths outside the project are rejected, and
files over 10 MiB are skipped.

## Demo: two machines

[examples/](examples) holds a synthetic two-machine demo. "machine-a" (Linux, x86_64) and
"machine-b" (macOS, aarch64) are simulated with mocked probes, and each hashes its own checkout of
a small demo project ([demo-project-a](examples/demo-project-a), [demo-project-b](examples/demo-project-b)):

```console
$ dev-env-receipt diff examples/machine-a.json examples/machine-b.json
# Development environment diff

- Left: machine-a (dev-env-receipt 0.2.0, schema 1.0)
- Right: machine-b (dev-env-receipt 0.2.0, schema 1.0)
- Summary: 17 changed, 0 added, 0 removed, 10 unchanged

| Section | Item | Change | Left | Right |
|---|---|---|---|---|
| platform | os\_family | changed | linux | macos |
...
| probe | docker | changed | timeout | 27.3.1 |
| probe | gradle | changed | not-found | 9.9.3 |
| probe | node | changed | 20.11.1 | 22.3.0 |
...
| file | .nvmrc | changed | sha256:a5f676ab77b9 | sha256:8533c6636348 |
| file | build.gradle.kts | line-endings-only | sha256:a5989a16ac36 | sha256:23afd3f30128 |
| file | package-lock.json | changed | sha256:dee00f3d7418 | sha256:d13c516095f6 |
```

Full outputs: [machine-a.json](examples/machine-a.json), [machine-b.json](examples/machine-b.json),
[machine-a.md](examples/machine-a.md), [diff.md](examples/diff.md), [diff.json](examples/diff.json).
They are regenerated by [scripts/update-examples.sh](scripts/update-examples.sh), and the test
suite fails if they drift.

A typical real use:

```console
# on each machine, in the project checkout
dev-env-receipt snapshot --label alice-laptop --output receipt-alice.json
# review the file, share it, then on either machine
dev-env-receipt diff receipt-alice.json receipt-bob.json
```

## JSON schemas and compatibility

Snapshots validate against [schemas/snapshot-v1.schema.json](schemas/snapshot-v1.schema.json),
diff reports against [schemas/diff-v1.schema.json](schemas/diff-v1.schema.json), compatibility
reports against [schemas/compat-v1.schema.json](schemas/compat-v1.schema.json) and rules files
against [schemas/compat-rules-v1.schema.json](schemas/compat-rules-v1.schema.json); all are
bundled (`dev-env-receipt schema NAME`). Each document has its own `schema_version` (all `1.0`
today). `diff` and `compat` read any `1.x` snapshot, including those written by v0.1.0, ignore
unknown properties from newer 1.x writers and reject other major versions. See
[docs/schema-compatibility.md](docs/schema-compatibility.md).

## Limitations

- Only the allowlisted probes exist; anything else needs a code change.
- A probe reports the tool found first on `PATH`. Version managers that resolve versions per
  directory (asdf, mise, nvm shims) may report their global default, because probes deliberately
  run in an empty temporary directory rather than in the project.
- Docker reports the client version only; no daemon is contacted.
- Hashes show *whether* a file differs, not *how*.
- Path redaction covers what the tool records; OS version strings and labels are kept as given
  in snapshots and `diff` output. `compat` reports redact by pattern, which cannot recognise a
  user name used as a plain label (`alice-laptop`).
- Compatibility rules target one item each; there are no wildcard rules, so every tool or file
  that matters needs its own rule. Version comparisons use the leading numeric components only.

## Development

```console
./gradlew build              # compile (warnings are errors) and run all tests
sh scripts/update-examples.sh
```

Dependencies are locked in `gradle.lockfile`; after changing them run
`./gradlew dependencies --write-locks` and update [docs/license-review.md](docs/license-review.md).

## License

[MIT](LICENSE). Bundled libraries: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
