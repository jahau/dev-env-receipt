import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    application
}

group = "io.github.jahau"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    testImplementation(kotlin("test"))
}

dependencyLocking {
    lockAllConfigurations()
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

application {
    mainClass.set("devenvreceipt.MainKt")
    applicationName = "dev-env-receipt"
}

distributions {
    main {
        contents {
            from("LICENSE", "README.md", "THIRD-PARTY-NOTICES.md")
        }
    }
}

val toolVersion = version.toString()

tasks.processResources {
    inputs.property("version", toolVersion)
    filesMatching("dev-env-receipt.properties") {
        expand("version" to toolVersion)
    }
    from("schemas") {
        into("schemas")
    }
}

tasks.test {
    useJUnitPlatform()
    // Tests must not depend on the developer's machine: no real probes run except the JVM itself.
    systemProperty("devenvreceipt.repoRoot", rootDir.absolutePath)
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
