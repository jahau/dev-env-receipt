# Schema compatibility

dev-env-receipt writes two JSON documents, each with its own `schema_version`:

| Document | Schema file | Current version |
|---|---|---|
| Snapshot (`snapshot`) | [`schemas/snapshot-v1.schema.json`](../schemas/snapshot-v1.schema.json) | `1.0` |
| Diff report (`diff --format json`) | [`schemas/diff-v1.schema.json`](../schemas/diff-v1.schema.json) | `1.0` |

Both are bundled in the jar and printed by `dev-env-receipt schema snapshot|diff`. The tool
version (`tool.version`) is independent of the schema versions.

## Rules

- **Minor versions (`1.x`)** may add optional properties and new probes (new probe ids are data,
  not schema). They never remove or rename a property or change its type or meaning.
- **Readers accept any `1.x`.** `diff` ignores properties it does not know, so a 0.1.0 `diff` can
  compare snapshots written by a later 1.x writer. A snapshot with another major version is
  rejected with exit code 2.
- **Breaking changes** get a new schema file (`snapshot-v2.schema.json`) and major version; the v1
  files stay unchanged in the repository.
- The test `published schemas are frozen` pins the SHA-256 of both schema files, so a schema
  change cannot slip in unnoticed: it must come with a version bump and an update of this page and
  the changelog.

## Stability of values

- Arrays are sorted: `probes` by `id`, `project_files.files` by `path`; diff `changes` by section
  (`platform`, `runtime`, `probe`, `file`) and then key.
- Status values are closed sets: probes `found`, `not-found`, `timeout`, `error`, `unparsed`;
  files `present`, `missing`, `skipped` (with `reason` `symlink`, `not-a-file`, `too-large` or
  `unreadable`); diff changes `added`, `removed`, `changed`, `line-endings-only`.
- `platform.arch` is normalised (`amd64` → `x86_64`, `arm64` → `aarch64`) so the same hardware
  compares equal across JVMs.
- Output is UTF-8 with LF newlines and a final newline.
