# Development environment compatibility report

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: build-agent-win (dev-env-receipt 0.1.0, schema 1.0)
- Rules: 12 (rules schema 1.0, sha256:e73a8baa61fa)
- Verdict: **incompatible**
- Summary: 2 incompatible, 2 potentially incompatible, 4 unknown, 7 compatible

| Classification | Section | Item | Change | Left | Right | Rule | Reasons |
|---|---|---|---|---|---|---|---|
| incompatible | platform | os\_family | changed | linux | windows | os-family | right: os\_family 'windows' is not one of the allowed values \[linux, macos\] |
| unknown | platform | os\_name | changed | Linux | Windows 11 | builtin:no-matching-rule | No rule covers platform 'os\_name'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | platform | os\_version | changed | 6.8.0-synthetic | 10.0 | builtin:no-matching-rule | No rule covers platform 'os\_version'; a difference without a rule is not classified as compatible or incompatible. |
| incompatible | platform | arch | changed | x86\_64 | x86 | arch-64-bit | right: arch 'x86' is not one of the allowed values \[x86\_64, aarch64\] |
| potentially-incompatible | platform | arch | changed | x86\_64 | x86 | same-arch | left arch 'x86\_64' and right 'x86' are not the same |
| unknown | runtime | java\_vendor | changed | Eclipse Adoptium | Microsoft | builtin:no-matching-rule | No rule covers runtime 'java\_vendor'; a difference without a rule is not classified as compatible or incompatible. |
| compatible | runtime | java\_version | unchanged | 21.0.5 | 21.0.5 | java-lts | left 21.0.5 and right 21.0.5 are within the range 17.x \|\| 21.x |
| compatible | runtime | java\_version | unchanged | 21.0.5 | 21.0.5 | java-same-major | left 21.0.5 and right 21.0.5 have the same major version |
| unknown | probe | docker | changed | timeout | not-found | docker-recent | left: docker could not be checked \(probe status timeout\); right: docker is not-found and the rule does not mark it required, so its absence is not classified |
| compatible | probe | git | unchanged | 2.47.1 | 2.47.1 | git-required | required git is available on both sides; left 2.47.1 and right 2.47.1 are within the range \>=2.30 |
| compatible | probe | node | changed | 20.11.1 | 20.18.0 | node-range | required node is available on both sides; left 20.11.1 and right 20.18.0 are within the range \>=20.11 \<21 |
| potentially-incompatible | probe | node | changed | 20.11.1 | 20.18.0 | node-same-minor | left 20.11.1 and right 20.18.0 differ in the minor version |
| compatible | probe | python3 | changed | 3.12.3 | 3.12.1 | python-3.12 | left 3.12.3 and right 3.12.1 are within the range 3.12 |
| compatible | file | build.gradle.kts | unchanged | sha256:a5989a16ac36 | sha256:a5989a16ac36 | build-script | build.gradle.kts has the same content apart from line endings on both sides |
| compatible | file | package-lock.json | unchanged | sha256:dee00f3d7418 | sha256:dee00f3d7418 | lockfile-required | required package-lock.json is available on both sides; package-lock.json has the same content on both sides |

## Rules

- arch-64-bit: Native dependencies ship 64-bit binaries only.
- node-range: package.json engines: \>=20.11 \<21
- os-family: CI and developer machines run Linux or macOS.
- same-arch: Different architectures can produce different native build outputs.

## Notes

- Paths, probe executables and java\_home are not compared.
- Differences that no rule covers are unknown \(rule builtin:no-matching-rule\); only a failed rule makes a finding incompatible or potentially incompatible.
