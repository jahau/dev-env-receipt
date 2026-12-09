# Development environment compatibility report

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: \<redacted:email\> (dev-env-receipt 0.1.0, schema 1.0)
- Rules: 12 (rules schema 1.0, sha256:e73a8baa61fa)
- Verdict: **incompatible**
- Summary: 2 incompatible, 3 potentially incompatible, 12 unknown, 5 compatible

| Classification | Section | Item | Change | Left | Right | Rule | Reasons |
|---|---|---|---|---|---|---|---|
| compatible | platform | os\_family | changed | linux | macos | os-family | left 'linux' and right 'macos' are allowed values of os\_family |
| unknown | platform | os\_name | changed | Linux | Mac OS X | builtin:no-matching-rule | No rule covers platform 'os\_name'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | platform | os\_version | changed | 6.8.0-synthetic | 15.1 API\_TOKEN=\<redacted:secret\> | builtin:no-matching-rule | No rule covers platform 'os\_version'; a difference without a rule is not classified as compatible or incompatible. |
| compatible | platform | arch | changed | x86\_64 | aarch64 | arch-64-bit | left 'x86\_64' and right 'aarch64' are allowed values of arch |
| potentially-incompatible | platform | arch | changed | x86\_64 | aarch64 | same-arch | left arch 'x86\_64' and right 'aarch64' are not the same |
| unknown | runtime | java\_vendor | changed | Eclipse Adoptium | Azul via https://\<redacted:credentials\>@repo.example.com/jdk | builtin:no-matching-rule | No rule covers runtime 'java\_vendor'; a difference without a rule is not classified as compatible or incompatible. |
| compatible | runtime | java\_version | changed | 21.0.5 | 21.0.6 | java-lts | left 21.0.5 and right 21.0.6 are within the range 17.x \|\| 21.x |
| compatible | runtime | java\_version | changed | 21.0.5 | 21.0.6 | java-same-major | left 21.0.5 and right 21.0.6 have the same major version |
| unknown | probe | docker | changed | timeout | 27.3.1 | docker-recent | left: docker could not be checked \(probe status timeout\) |
| compatible | probe | git | unchanged | 2.47.1 | 2.47.1 | git-required | required git is available on both sides; left 2.47.1 and right 2.47.1 are within the range \>=2.30 |
| unknown | probe | go | changed | error | 1.23.4 | builtin:no-matching-rule | No rule covers probe 'go'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | gradle | changed | not-found | 9.9.3 | builtin:no-matching-rule | No rule covers probe 'gradle'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | java | changed | 21.0.5 | 21.0.6 | builtin:no-matching-rule | No rule covers probe 'java'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | probe | javac | changed | 21.0.5 | 21.0.6 | builtin:no-matching-rule | No rule covers probe 'javac'; a difference without a rule is not classified as compatible or incompatible. |
| incompatible | probe | node | changed | 20.11.1 | 22.3.0 | node-range | right: node 22.3.0 is outside the range \>=20.11 \<21 |
| potentially-incompatible | probe | node | changed | 20.11.1 | 22.3.0 | node-same-minor | left 20.11.1 and right 22.3.0 differ in the minor version |
| unknown | probe | npm | changed | 10.2.4 | 10.8.1 | builtin:no-matching-rule | No rule covers probe 'npm'; a difference without a rule is not classified as compatible or incompatible. |
| potentially-incompatible | probe | python3 | changed | 3.12.3 | 3.13.0 | python-3.12 | right: python3 3.13.0 is outside the range 3.12 |
| unknown | file | .nvmrc | changed | sha256:a5f676ab77b9 | sha256:8533c6636348 | builtin:no-matching-rule | No rule covers file '.nvmrc'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | file | \<redacted:home\>/acme/build.gradle.kts | added | - | sha256:23afd3f30128 | builtin:no-matching-rule | No rule covers file '\<redacted:home\>/acme/build.gradle.kts'; a difference without a rule is not classified as compatible or incompatible. |
| unknown | file | build.gradle.kts | removed | sha256:a5989a16ac36 | - | build-script | right: build.gradle.kts could not be checked \(not recorded in the snapshot\) |
| incompatible | file | package-lock.json | changed | sha256:dee00f3d7418 | sha256:d13c516095f6 | lockfile-required | package-lock.json differs in content between left and right |

## Rules

- arch-64-bit: Native dependencies ship 64-bit binaries only.
- node-range: package.json engines: \>=20.11 \<21
- os-family: CI and developer machines run Linux or macOS.
- same-arch: Different architectures can produce different native build outputs.

## Notes

- Paths, probe executables and java\_home are not compared.
- Differences that no rule covers are unknown \(rule builtin:no-matching-rule\); only a failed rule makes a finding incompatible or potentially incompatible.
- 4 value(s) were redacted.
