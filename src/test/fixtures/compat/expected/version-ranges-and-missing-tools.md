# Development environment compatibility report

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: machine-c (dev-env-receipt 0.1.0, schema 1.0)
- Rules: 12 (rules schema 1.0, sha256:e73a8baa61fa)
- Verdict: **incompatible**
- Summary: 3 incompatible, 2 potentially incompatible, 3 unknown, 6 compatible

| Classification | Section | Item | Change | Left | Right | Rule | Reasons |
|---|---|---|---|---|---|---|---|
| compatible | platform | os\_family | unchanged | linux | linux | os-family | left 'linux' and right 'linux' are allowed values of os\_family |
| compatible | platform | arch | unchanged | x86\_64 | x86\_64 | arch-64-bit | left 'x86\_64' and right 'x86\_64' are allowed values of arch |
| compatible | platform | arch | unchanged | x86\_64 | x86\_64 | same-arch | left and right arch are both 'x86\_64' |
| compatible | runtime | java\_version | changed | 21.0.5 | 17.0.13 | java-lts | left 21.0.5 and right 17.0.13 are within the range 17.x \|\| 21.x |
| potentially-incompatible | runtime | java\_version | changed | 21.0.5 | 17.0.13 | java-same-major | left 21.0.5 and right 17.0.13 differ in the major version |
| unknown | probe | docker | unchanged | timeout | timeout | docker-recent | left: docker could not be checked \(probe status timeout\); right: docker could not be checked \(probe status timeout\) |
| incompatible | probe | git | changed | 2.47.1 | not-found | git-required | right: required git is not-found |
| unknown | probe | java | changed | 21.0.5 | 17.0.13 | builtin:no-matching-rule | No rule covers probe 'java'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | javac | changed | 21.0.5 | 17.0.13 | builtin:no-matching-rule | No rule covers probe 'javac'; a difference without a rule is not classified as compatible or incompatible. |
| incompatible | probe | node | changed | 20.11.1 | 18.19.0 | node-range | right: node 18.19.0 is outside the range \>=20.11 \<21 |
| potentially-incompatible | probe | node | changed | 20.11.1 | 18.19.0 | node-same-minor | left 20.11.1 and right 18.19.0 differ in the minor version |
| compatible | probe | python3 | changed | 3.12.3 | 3.12.8 | python-3.12 | left 3.12.3 and right 3.12.8 are within the range 3.12 |
| compatible | file | build.gradle.kts | unchanged | sha256:a5989a16ac36 | sha256:a5989a16ac36 | build-script | build.gradle.kts has the same content apart from line endings on both sides |
| incompatible | file | package-lock.json | changed | sha256:dee00f3d7418 | missing | lockfile-required | right: required package-lock.json is missing |

## Rules

- arch-64-bit: Native dependencies ship 64-bit binaries only.
- node-range: package.json engines: \>=20.11 \<21
- os-family: CI and developer machines run Linux or macOS.
- same-arch: Different architectures can produce different native build outputs.

## Notes

- Paths, probe executables and java\_home are not compared.
- Differences that no rule covers are unknown \(rule builtin:no-matching-rule\); only a failed rule makes a finding incompatible or potentially incompatible.
