# Development environment compatibility report

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: newer-writer (dev-env-receipt 0.1.0, schema 1.4)
- Rules: 12 (rules schema 1.0, sha256:e73a8baa61fa)
- Verdict: **potentially-incompatible**
- Summary: 0 incompatible, 1 potentially incompatible, 1 unknown, 10 compatible

| Classification | Section | Item | Change | Left | Right | Rule | Reasons |
|---|---|---|---|---|---|---|---|
| compatible | platform | os\_family | unchanged | linux | linux | os-family | left 'linux' and right 'linux' are allowed values of os\_family |
| compatible | platform | arch | unchanged | x86\_64 | x86\_64 | arch-64-bit | left 'x86\_64' and right 'x86\_64' are allowed values of arch |
| compatible | platform | arch | unchanged | x86\_64 | x86\_64 | same-arch | left and right arch are both 'x86\_64' |
| compatible | runtime | java\_version | unchanged | 21.0.5 | 21.0.5 | java-lts | left 21.0.5 and right 21.0.5 are within the range 17.x \|\| 21.x |
| compatible | runtime | java\_version | unchanged | 21.0.5 | 21.0.5 | java-same-major | left 21.0.5 and right 21.0.5 have the same major version |
| unknown | probe | docker | unchanged | timeout | timeout | docker-recent | left: docker could not be checked \(probe status timeout\); right: docker could not be checked \(probe status timeout\) |
| compatible | probe | git | unchanged | 2.47.1 | 2.47.1 | git-required | required git is available on both sides; left 2.47.1 and right 2.47.1 are within the range \>=2.30 |
| compatible | probe | node | changed | 20.11.1 | 20.19.2 | node-range | required node is available on both sides; left 20.11.1 and right 20.19.2 are within the range \>=20.11 \<21 |
| potentially-incompatible | probe | node | changed | 20.11.1 | 20.19.2 | node-same-minor | left 20.11.1 and right 20.19.2 differ in the minor version |
| compatible | probe | python3 | unchanged | 3.12.3 | 3.12.3 | python-3.12 | left 3.12.3 and right 3.12.3 are within the range 3.12 |
| compatible | file | build.gradle.kts | unchanged | sha256:a5989a16ac36 | sha256:a5989a16ac36 | build-script | build.gradle.kts has the same content apart from line endings on both sides |
| compatible | file | package-lock.json | unchanged | sha256:dee00f3d7418 | sha256:dee00f3d7418 | lockfile-required | required package-lock.json is available on both sides; package-lock.json has the same content on both sides |

## Rules

- arch-64-bit: Native dependencies ship 64-bit binaries only.
- node-range: package.json engines: \>=20.11 \<21
- os-family: CI and developer machines run Linux or macOS.
- same-arch: Different architectures can produce different native build outputs.

## Notes

- The snapshots use different schema versions \(1.0 and 1.4\).
- Paths, probe executables and java\_home are not compared.
- Differences that no rule covers are unknown \(rule builtin:no-matching-rule\); only a failed rule makes a finding incompatible or potentially incompatible.
