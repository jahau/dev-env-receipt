# Dependency and licence review

Reviewed for v0.1.0 on 2026-11-28. dev-env-receipt is MIT-licensed. All dependency versions are
locked in `gradle.lockfile`.

## Runtime (bundled in the distribution)

| Library | Version | Licence |
|---|---|---|
| org.jetbrains.kotlin:kotlin-stdlib | 2.4.21 | Apache-2.0 |
| org.jetbrains:annotations | 13.0 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-serialization-core-jvm | 1.13.0 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-serialization-json-jvm | 1.13.0 | Apache-2.0 |

Apache-2.0 permits redistribution with attribution; the distribution includes
[`THIRD-PARTY-NOTICES.md`](../THIRD-PARTY-NOTICES.md) and `LICENSE`. None of these libraries ship a
`NOTICE` file that would need to be reproduced.

## Test only (not distributed)

| Library | Version | Licence |
|---|---|---|
| org.jetbrains.kotlin:kotlin-test, kotlin-test-junit5 | 2.4.21 | Apache-2.0 |
| org.junit.jupiter:junit-jupiter-api, -engine; org.junit.platform:junit-platform-commons, -engine, -launcher | 5.10.1 / 1.10.1 | EPL-2.0 |
| org.opentest4j:opentest4j | 1.3.0 | Apache-2.0 |
| org.apiguardian:apiguardian-api | 1.1.2 | Apache-2.0 |

JUnit is EPL-2.0. It is used only to run tests and is not distributed, so it places no
obligations on dev-env-receipt or its users.

## Build tooling

| Tool | Version | Licence |
|---|---|---|
| Gradle (wrapper, `gradle/wrapper/gradle-wrapper.jar`) | 9.9.3 | Apache-2.0 |
| Kotlin Gradle plugin and compiler (`kotlin-compiler-embeddable` and related build-tools artefacts) | 2.4.21 | Apache-2.0 |
| kotlinx-serialization compiler plugin | 2.4.21 | Apache-2.0 |

The wrapper verifies the Gradle distribution against
`distributionSha256Sum` in `gradle/wrapper/gradle-wrapper.properties`, and CI validates the
wrapper jar (`gradle/actions/setup-gradle`).

## GitHub Actions

`actions/checkout`, `actions/setup-java` (MIT) and `gradle/actions` (MIT), pinned to commit SHAs
and updated by Dependabot.

## Re-checking

```console
./gradlew dependencies --configuration runtimeClasspath
./gradlew dependencies --configuration testRuntimeClasspath
```

Update this page, `THIRD-PARTY-NOTICES.md` and `gradle.lockfile`
(`./gradlew dependencies --write-locks`) whenever dependencies change.
