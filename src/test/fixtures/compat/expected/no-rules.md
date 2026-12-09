# Development environment compatibility report

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: machine-b (dev-env-receipt 0.1.0, schema 1.0)
- Rules: none given
- Verdict: **unknown**
- Summary: 0 incompatible, 0 potentially incompatible, 17 unknown, 0 compatible

| Classification | Section | Item | Change | Left | Right | Rule | Reasons |
|---|---|---|---|---|---|---|---|
| unknown | platform | os\_family | changed | linux | macos | builtin:no-matching-rule | No rule covers platform 'os\_family'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | platform | os\_name | changed | Linux | Mac OS X | builtin:no-matching-rule | No rule covers platform 'os\_name'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | platform | os\_version | changed | 6.8.0-synthetic | 15.1 | builtin:no-matching-rule | No rule covers platform 'os\_version'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | platform | arch | changed | x86\_64 | aarch64 | builtin:no-matching-rule | No rule covers platform 'arch'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | runtime | java\_vendor | changed | Eclipse Adoptium | Azul Systems, Inc. | builtin:no-matching-rule | No rule covers runtime 'java\_vendor'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | runtime | java\_version | changed | 21.0.5 | 21.0.6 | builtin:no-matching-rule | No rule covers runtime 'java\_version'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | docker | changed | timeout | 27.3.1 | builtin:no-matching-rule | No rule covers probe 'docker'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | go | changed | error | 1.23.4 | builtin:no-matching-rule | No rule covers probe 'go'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | gradle | changed | not-found | 9.9.3 | builtin:no-matching-rule | No rule covers probe 'gradle'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | java | changed | 21.0.5 | 21.0.6 | builtin:no-matching-rule | No rule covers probe 'java'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | javac | changed | 21.0.5 | 21.0.6 | builtin:no-matching-rule | No rule covers probe 'javac'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | node | changed | 20.11.1 | 22.3.0 | builtin:no-matching-rule | No rule covers probe 'node'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | npm | changed | 10.2.4 | 10.8.1 | builtin:no-matching-rule | No rule covers probe 'npm'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | python3 | changed | 3.12.3 | 3.13.0 | builtin:no-matching-rule | No rule covers probe 'python3'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | file | .nvmrc | changed | sha256:a5f676ab77b9 | sha256:8533c6636348 | builtin:no-matching-rule | No rule covers file '.nvmrc'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | file | build.gradle.kts | line-endings-only | sha256:a5989a16ac36 | sha256:23afd3f30128 | builtin:no-matching-rule | No rule covers file 'build.gradle.kts'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | file | package-lock.json | changed | sha256:dee00f3d7418 | sha256:d13c516095f6 | builtin:no-matching-rule | No rule covers file 'package-lock.json'; a difference without a rule is not classified as compatible or incompatible. |

## Notes

- Paths, probe executables and java\_home are not compared.
- No rules were given, so every difference is classified as unknown.
- Differences that no rule covers are unknown \(rule builtin:no-matching-rule\); only a failed rule makes a finding incompatible or potentially incompatible.
