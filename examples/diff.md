# Development environment diff

- Left: machine-a (dev-env-receipt 0.1.0, schema 1.0)
- Right: machine-b (dev-env-receipt 0.1.0, schema 1.0)
- Summary: 17 changed, 0 added, 0 removed, 10 unchanged

| Section | Item | Change | Left | Right |
|---|---|---|---|---|
| platform | os\_family | changed | linux | macos |
| platform | os\_name | changed | Linux | Mac OS X |
| platform | os\_version | changed | 6.8.0-synthetic | 15.1 |
| platform | arch | changed | x86\_64 | aarch64 |
| runtime | java\_vendor | changed | Eclipse Adoptium | Azul Systems, Inc. |
| runtime | java\_version | changed | 21.0.5 | 21.0.6 |
| probe | docker | changed | timeout | 27.3.1 |
| probe | go | changed | error | 1.23.4 |
| probe | gradle | changed | not-found | 9.9.3 |
| probe | java | changed | 21.0.5 | 21.0.6 |
| probe | javac | changed | 21.0.5 | 21.0.6 |
| probe | node | changed | 20.11.1 | 22.3.0 |
| probe | npm | changed | 10.2.4 | 10.8.1 |
| probe | python3 | changed | 3.12.3 | 3.13.0 |
| file | .nvmrc | changed | sha256:a5f676ab77b9 | sha256:8533c6636348 |
| file | build.gradle.kts | line-endings-only | sha256:a5989a16ac36 | sha256:23afd3f30128 |
| file | package-lock.json | changed | sha256:dee00f3d7418 | sha256:d13c516095f6 |

## Notes

- Paths, probe executables and java\_home are not compared.
