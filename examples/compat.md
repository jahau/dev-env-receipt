# Development environment compatibility report

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: machine-b (dev-env-receipt 0.1.0, schema 1.0)
- Rules: 10 (rules schema 1.0, sha256:a7b5d4544f3d)
- Verdict: **incompatible**
- Summary: 2 incompatible, 1 potentially incompatible, 10 unknown, 6 compatible

| Classification | Section | Item | Change | Left | Right | Rule | Reasons |
|---|---|---|---|---|---|---|---|
| compatible | platform | os\_family | changed | linux | macos | os-supported | left 'linux' and right 'macos' are allowed values of os\_family |
| unknown | platform | os\_name | changed | Linux | Mac OS X | builtin:no-matching-rule | No rule covers platform 'os\_name'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | platform | os\_version | changed | 6.8.0-synthetic | 15.1 | builtin:no-matching-rule | No rule covers platform 'os\_version'; a difference without a rule is not classified as compatible or incompatible. |
| compatible | platform | arch | changed | x86\_64 | aarch64 | arch-supported | left 'x86\_64' and right 'aarch64' are allowed values of arch |
| unknown | runtime | java\_vendor | changed | Eclipse Adoptium | Azul Systems, Inc. | builtin:no-matching-rule | No rule covers runtime 'java\_vendor'; a difference without a rule is not classified as compatible or incompatible. |
| compatible | runtime | java\_version | changed | 21.0.5 | 21.0.6 | java-17-or-later | left 21.0.5 and right 21.0.6 are within the range \>=17 |
| compatible | runtime | java\_version | changed | 21.0.5 | 21.0.6 | java-same-major | left 21.0.5 and right 21.0.6 have the same major version |
| unknown | probe | docker | changed | timeout | 27.3.1 | docker-24-or-later | left: docker could not be checked \(probe status timeout\) |
| compatible | probe | git | unchanged | 2.47.1 | 2.47.1 | git-required | required git is available on both sides; left 2.47.1 and right 2.47.1 are within the range \>=2.30 |
| unknown | probe | go | changed | error | 1.23.4 | builtin:no-matching-rule | No rule covers probe 'go'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | gradle | changed | not-found | 9.9.3 | builtin:no-matching-rule | No rule covers probe 'gradle'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | java | changed | 21.0.5 | 21.0.6 | builtin:no-matching-rule | No rule covers probe 'java'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | javac | changed | 21.0.5 | 21.0.6 | builtin:no-matching-rule | No rule covers probe 'javac'; a difference without a rule is not classified as compatible or incompatible. |
| incompatible | probe | node | changed | 20.11.1 | 22.3.0 | node-20 | right: node 22.3.0 is outside the range 20.x |
| unknown | probe | npm | changed | 10.2.4 | 10.8.1 | builtin:no-matching-rule | No rule covers probe 'npm'; a difference without a rule is not classified as compatible or incompatible. |
| potentially-incompatible | probe | python3 | changed | 3.12.3 | 3.13.0 | python-same-minor | left 3.12.3 and right 3.13.0 differ in the minor version |
| unknown | file | .nvmrc | changed | sha256:a5f676ab77b9 | sha256:8533c6636348 | builtin:no-matching-rule | No rule covers file '.nvmrc'; a difference without a rule is not classified as compatible or incompatible. |
| compatible | file | build.gradle.kts | line-endings-only | sha256:a5989a16ac36 | sha256:23afd3f30128 | build-script-same | build.gradle.kts has the same content apart from line endings on both sides |
| incompatible | file | package-lock.json | changed | sha256:dee00f3d7418 | sha256:d13c516095f6 | lockfile-identical | package-lock.json differs in content between left and right |

## Rules

- node-20: The frontend toolchain is pinned to Node.js 20 LTS \(.nvmrc\).
- os-supported: The demo project is built on Linux and macOS only.

## Notes

- Paths, probe executables and java\_home are not compared.
- Differences that no rule covers are unknown \(rule builtin:no-matching-rule\); only a failed rule makes a finding incompatible or potentially incompatible.
