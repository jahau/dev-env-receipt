# Compatibility rules

`dev-env-receipt compat LEFT.json RIGHT.json --rules RULES.json` builds a compatibility report on
top of `diff`. The diff supplies the differences between the two snapshots; the rules you write
decide which of them matter. Every finding is one of:

| Classification | Meaning |
|---|---|
| `compatible` | A rule covers the item and all of its checks passed on both sides. |
| `potentially-incompatible` | A check failed in a rule whose `severity` is `potentially-incompatible`. |
| `incompatible` | A check failed in a rule whose `severity` is `incompatible`. |
| `unknown` | No rule covers the difference, or a rule could not be checked (probe timed out, file not recorded, version not numeric, ...). |

The tool never decides on its own that a difference matters. A difference without a rule is
`unknown` and is reported by the built-in rule `builtin:no-matching-rule`; only a failed rule
that you wrote makes a finding `incompatible` or `potentially-incompatible`. Each finding names
the rule that produced it and lists its reasons.

## File format

Rules are JSON (no new dependency is needed to read them). The schema is
[`schemas/compat-rules-v1.schema.json`](../schemas/compat-rules-v1.schema.json), also printed by
`dev-env-receipt schema compat-rules`. A complete example is
[`examples/compat-rules.json`](../examples/compat-rules.json).

```json
{
  "schema_version": "1.0",
  "rules": [
    { "id": "os-supported", "section": "platform", "key": "os_family", "severity": "incompatible",
      "allowed": ["linux", "macos"], "description": "We build on Linux and macOS only." },
    { "id": "node-20", "section": "probe", "key": "node", "severity": "incompatible",
      "required": true, "versions": "20.x" },
    { "id": "python-same-minor", "section": "probe", "key": "python3", "severity": "potentially-incompatible",
      "match": "minor" },
    { "id": "lockfile-identical", "section": "file", "key": "package-lock.json", "severity": "incompatible",
      "required": true, "match": "exact" }
  ]
}
```

Each rule has:

| Property | Required | Meaning |
|---|---|---|
| `id` | yes | 1–64 characters `a-z 0-9 . _ -`, unique. Appears in every finding the rule produces. |
| `section`, `key` | yes | The item, using the same names as `diff`: see the table below. |
| `severity` | yes | `incompatible` or `potentially-incompatible`: the classification when a check fails. |
| `description` | no | Up to 200 characters, shown in the report. |
| `required`, `allowed`, `versions`, `match` | at least one | The checks, below. |

| `section` | `key` | Checks |
|---|---|---|
| `platform` | `os_family`, `os_name`, `arch` | `allowed`, `match: exact` |
| `platform` | `os_version` | `allowed`, `versions`, `match: exact\|major\|minor` |
| `runtime` | `java_vendor` | `allowed`, `match: exact` |
| `runtime` | `java_version` | `allowed`, `versions`, `match: exact\|major\|minor` |
| `probe` | a probe id (`node`, `git`, ...) | `required`, `versions`, `match: exact\|major\|minor` |
| `file` | a project-relative path (`package-lock.json`) | `required`, `match: exact\|ignore-line-endings` |

A rule with a check that does not apply to its section, an unknown property (a misspelt
`requried`, for example), an invalid range or a duplicate id is rejected with exit code 2, so a
typo cannot silently weaken a rule.

### Checks

All checks are applied to **both** snapshots; a report is symmetric.

- **`required: true`** (tools and files): the probe must be `found` / the file `present` on both
  sides. `not-found` or `missing` fails. `timeout`, `error`, `unparsed`, `skipped`, or an item the
  snapshot did not record at all, is `unknown`.
- **`allowed: [...]`** (platform and runtime): the value must be one of the listed strings on both
  sides. Platform values are normalised by `snapshot` (`os_family` is `linux`, `macos`, `windows`
  or `other`; `arch` is `x86_64`, `aarch64`, `x86`, ...).
- **`versions: "RANGE"`**: the version on both sides must be in the range (syntax below).
- **`match`**: how left and right must agree. `exact` compares the values as recorded; `major` and
  `minor` compare the first one or two numeric components; for files, `exact` compares SHA-256
  and `ignore-line-endings` compares the hash after CRLF-to-LF conversion.

Absence is only judged by `required`. If a rule without `required: true` targets a tool that is
`not-found` on one side, the finding is `unknown` with the reason "the rule does not mark it
required". If `required: true` is set, the other checks skip the absent side instead of repeating
the failure.

A rule that only checks presence (`required` and nothing else) does not classify a change of
version; that change is still reported as `unknown` by `builtin:no-matching-rule`.

### Version ranges

A range is one or more alternatives separated by `||`; an alternative is a space-separated list of
comparators that must all hold.

| Comparator | Matches |
|---|---|
| `>=20.11`, `>20`, `<=3.12`, `<21` | numeric comparison; missing components count as 0 (`<21` excludes 21.0.0) |
| `20`, `20.x`, `20.*`, `=20` | every version whose leading components are the given ones (20.0.0, 20.11.1, but not 21.0.0) |

Examples: `>=20.11 <21`, `17.x || 21.x`, `3.12`, `>=2.30`. Versions are compared by their leading
numeric components only: `21.0.5+11` is 21.0.5, `6.8.0-synthetic` is 6.8.0. Pre-release and build
suffixes are ignored, and a value with no leading number is `unknown`. Caret (`^`) and tilde (`~`)
ranges are not supported; write them out (`^20.1` is `>=20.1 <21`).

## Reading the report

```console
$ dev-env-receipt compat examples/machine-a.json examples/machine-b.json --rules examples/compat-rules.json
# Development environment compatibility report

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: machine-b (dev-env-receipt 0.1.0, schema 1.0)
- Rules: 10 (rules schema 1.0, sha256:a7b5d4544f3d)
- Verdict: **incompatible**
- Summary: 2 incompatible, 1 potentially incompatible, 10 unknown, 6 compatible
...
| incompatible | probe | node | changed | 20.11.1 | 22.3.0 | node-20 | right: node 22.3.0 is outside the range 20.x |
| potentially-incompatible | probe | python3 | changed | 3.12.3 | 3.13.0 | python-same-minor | left 3.12.3 and right 3.13.0 differ in the minor version |
| unknown | probe | npm | changed | 10.2.4 | 10.8.1 | builtin:no-matching-rule | No rule covers probe 'npm'; ... |
```

Full outputs: [examples/compat.md](../examples/compat.md), [examples/compat.json](../examples/compat.json).

- `verdict` is the most severe classification (`incompatible` > `potentially-incompatible` >
  `unknown` > `compatible`), or `compatible` when there are no findings.
- Every rule produces exactly one finding, also when the item is unchanged (`change: unchanged`),
  so a rule that both snapshots violate is still reported.
- Every difference from `diff` that no rule covers produces one `unknown` finding.
- `rules.sha256_lf` identifies the exact rules file used.
- Findings are sorted by section (`platform`, `runtime`, `probe`, `file`), key and rule id; the
  same inputs always give the same bytes.

## Exit codes and `--fail-on`

Without `--fail-on`, `compat` exits 0 whatever it finds. With `--fail-on LEVEL` it exits 1 when
any finding is at least as severe as `LEVEL`:

| `--fail-on` | Fails on |
|---|---|
| `incompatible` | `incompatible` |
| `potentially-incompatible` | `potentially-incompatible`, `incompatible` |
| `unknown` | `unknown`, `potentially-incompatible`, `incompatible` |

`--fail-on unknown` is strict: it also fails when a rule could not be checked (for example a
probe timed out), or on any difference you have not written a rule for. Exit code 2 means a
malformed snapshot or rules file or a usage error; 3 an I/O error.

## CI examples

Commit a reference receipt and the rules next to the project, then compare the CI machine to it.
The snapshot must be taken in the project directory so that project files are hashed.

### GitHub Actions

```yaml
  env-compat:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4   # pin to a commit SHA in real workflows
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "21"
      - uses: actions/setup-node@v4
        with:
          node-version-file: .nvmrc
      - name: Install dev-env-receipt
        run: |
          git clone --depth 1 https://github.com/jahau/dev-env-receipt.git "$RUNNER_TEMP/der"
          (cd "$RUNNER_TEMP/der" && ./gradlew installDist --no-daemon -q)
          echo "$RUNNER_TEMP/der/build/install/dev-env-receipt/bin" >> "$GITHUB_PATH"
      - name: Snapshot this runner
        run: dev-env-receipt snapshot --label ci --file package-lock.json --output "$RUNNER_TEMP/ci.json"
      - name: Compatibility report
        run: |
          dev-env-receipt compat env/reference.json "$RUNNER_TEMP/ci.json" \
            --rules env/compat-rules.json --fail-on incompatible --output "$RUNNER_TEMP/compat.md"
      - name: Job summary
        if: always()
        run: cat "$RUNNER_TEMP/compat.md" >> "$GITHUB_STEP_SUMMARY" || true
```

`--file package-lock.json` records the file as `missing` when it is absent, so a
`required: true` rule fails rather than being `unknown` ("not recorded in the snapshot").

### GitLab CI

```yaml
env-compat:
  image: eclipse-temurin:21
  script:
    - dev-env-receipt snapshot --label ci --output ci.json
    - dev-env-receipt compat env/reference.json ci.json --rules env/compat-rules.json --format json --output compat.json --fail-on incompatible
  artifacts:
    when: always
    paths: [compat.json]
```

### Any shell

```sh
dev-env-receipt snapshot --label ci --output current.json
dev-env-receipt compat env/reference.json current.json --rules env/compat-rules.json --fail-on potentially-incompatible
case $? in 0) echo "compatible";; 1) echo "see the report above"; exit 1;; *) exit 2;; esac
```

## Privacy

The report contains the values the diff already shows (platform, versions, file hash prefixes,
file names, labels) and never paths: `java_home`, probe executables and the project root are not
compared. In addition, every string from a snapshot or rules file is passed through fixed
redaction patterns before it is written: home directories (`/home/NAME`, `/Users/NAME`,
`C:\Users\NAME`, `~NAME`), other absolute paths, `user:password@` in URLs, e-mail addresses,
`NAME=value` pairs whose name looks like a secret (`token`, `password`, `api_key`, ...), and
well-known token formats. The report counts redacted values in `privacy.redacted_values`. Labels
are free text: a label such as `alice-laptop` cannot be recognised as a user name, so choose
neutral labels. See [privacy.md](privacy.md).
