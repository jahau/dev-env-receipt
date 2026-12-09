# Privacy boundaries

A receipt is meant to be shared with a colleague or attached to an issue, so the tool collects as
little as it can and labels what it collects. Still, **review a receipt before sharing it**.

## What a snapshot contains

| Data | Source | Notes |
|---|---|---|
| OS family, name, version, architecture | JVM system properties `os.name`, `os.version`, `os.arch` | printable ASCII, at most 128 characters each |
| Java runtime version and vendor | `java.version`, `java.vendor` | the JVM running the tool |
| Tool versions | allowlisted probes | only the version number matched by a fixed pattern |
| Probe status details | the tool | fixed messages only: `exit code N`, `no answer within N ms`, `could not start: <exception type>` |
| Project file names, sizes and SHA-256 hashes | the default list and `--file` | file contents are never stored |
| Label | `--label` | whatever you type, up to 64 characters |

## What it never contains

- **Environment-variable values.** `PATH` is read to locate allowlisted executables and is never
  written anywhere; no other variable is read.
- **Raw probe output.** Output is held in memory (at most 64 KiB per probe), searched for a version
  number and discarded. Warnings such as `Picked up JAVA_TOOL_OPTIONS: …` never reach the receipt.
- **User name, host name, network details, timestamps.**
- **Local paths, unless you ask.** Without `--include-paths`, `runtime.java_home`,
  `probes[].executable` and `project_files.root` are `null` and `privacy.paths_redacted` is
  `true`. With `--include-paths`, they are absolute paths with your home directory replaced by
  `~`.
- **File contents.** Only hashes. Note that the hash of a short, guessable file (such as `.nvmrc`)
  effectively reveals its content; that is intended for version files. Do not add secret files
  with `--file`.

## Execution boundaries

- Probes are an allowlist compiled into the tool; there is no option to run another command.
- Executables are looked up only in **absolute** `PATH` directories, so `.` or an empty `PATH`
  entry cannot make the tool run something from the project directory.
- On Windows only `.exe` files are run; `.cmd`/`.bat` launchers would execute through `cmd.exe`.
- Each probe runs directly (no shell), with standard input closed, in a new empty temporary
  directory (removed afterwards), with a per-probe timeout after which the process tree is killed.
- No project scripts, build wrappers, package managers or version-manager hooks are executed by
  the tool, and nothing is installed or downloaded. (A tool found on `PATH` may itself be a shim
  from a version manager; the tool runs it like any other executable.)
- No network access by the tool itself. Docker is asked for its client version only.

## Compatibility reports (`compat`)

A compatibility report contains what the diff shows (platform values, versions, file names and
hash prefixes, labels) plus rule ids, rule descriptions and reasons. Paths (`java_home`, probe
executables, project root) are never compared or printed, even for snapshots taken with
`--include-paths`. Every string taken from a snapshot or rules file also passes through fixed
redaction patterns before it is written:

- home directories (`/home/NAME`, `/Users/NAME`, `C:\Users\NAME`, `~NAME`, `/root`) become
  `<redacted:home>`, and other absolute and UNC paths `<redacted:path>`;
- `user:password@` in URLs becomes `<redacted:credentials>@`, e-mail addresses `<redacted:email>`;
- `NAME=value` or `NAME: value` pairs whose name contains `password`, `secret`, `token`, `api_key`,
  `access_key`, `private_key`, `credential` or `auth`, bearer tokens, PEM private keys and
  well-known token formats (GitHub, GitLab, Slack, AWS access key ids, npm) become
  `<redacted:secret>`.

The patterns do not depend on the machine running the tool, so reports stay deterministic.
`privacy.redacted_values` counts the distinct values changed. Redaction is a second line of
defence: it cannot recognise a user name used as a plain label (`alice-laptop`), so keep labels
neutral. Rules files are read as untrusted input with the same size and encoding limits as
snapshots, and unknown properties in them are rejected.

## Reading snapshots (`diff`)

Snapshot files are treated as untrusted input: at most 5 MiB, strict UTF-8 and JSON (no comments,
trailing commas or special numbers), a supported `schema_version`, known status values, unique
ids and paths, and well-formed hashes. Values printed in Markdown are escaped so a crafted
snapshot cannot inject Markdown or HTML, and values in error messages are shortened and stripped
of control characters.
