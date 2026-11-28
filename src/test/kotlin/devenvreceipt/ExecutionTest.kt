package devenvreceipt

import org.junit.jupiter.api.Assumptions.assumeFalse
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExecutionTest {
    private val java: Path = Path.of(System.getProperty("java.home"), "bin", if (isWindows) "java.exe" else "java")
    private val testClasses: String = Path.of(SleepMain::class.java.protectionDomain.codeSource.location.toURI()).toString()

    @Test
    fun `runs a real executable and captures its output`() {
        val outcome = ProcessProbeRunner().run(java, listOf("-version"), Duration.ofSeconds(30))
        assertIs<ProbeOutcome.Completed>(outcome)
        assertEquals(0, outcome.exitCode)
        assertTrue(Probes.parseVersion(Probes.BY_ID.getValue("java"), outcome.output) != null, outcome.output)
    }

    @Test
    fun `kills a probe that exceeds its timeout`() {
        val started = System.nanoTime()
        val outcome = ProcessProbeRunner().run(java, listOf("-cp", testClasses, "devenvreceipt.SleepMain"), Duration.ofMillis(500))
        assertIs<ProbeOutcome.TimedOut>(outcome)
        assertTrue(Duration.ofNanos(System.nanoTime() - started) < Duration.ofSeconds(20))
    }

    @Test
    fun `caps captured output and runs in an empty temporary directory`() {
        val outcome = ProcessProbeRunner().run(java, listOf("-cp", testClasses, "devenvreceipt.FloodMain"), Duration.ofSeconds(30))
        assertIs<ProbeOutcome.Completed>(outcome)
        assertTrue(outcome.output.length <= ProbeRunner.MAX_OUTPUT_BYTES)
        assertTrue("v9.9.9" !in outcome.output, "output beyond the cap must be dropped")
    }

    @Test
    fun `working directory is a fresh temporary directory, not the project`() {
        val outcome = ProcessProbeRunner().run(java, listOf("-XshowSettings:properties", "-version"), Duration.ofSeconds(30))
        assertIs<ProbeOutcome.Completed>(outcome)
        val userDir = outcome.output.lineSequence().first { it.trim().startsWith("user.dir = ") }.substringAfter("= ").trim()
        assertTrue("dev-env-receipt-probe" in userDir, userDir)
        assertTrue(!Files.exists(Path.of(userDir)), "the temporary directory is removed afterwards")
    }

    @Test
    fun `a missing executable fails to start`() {
        val outcome = ProcessProbeRunner().run(Path.of("does", "not", "exist"), emptyList(), Duration.ofSeconds(5))
        assertIs<ProbeOutcome.FailedToStart>(outcome)
    }

    @Test
    fun `resolver uses absolute PATH entries only`() = withTempDir { tmp ->
        val bin = Files.createDirectories(tmp.resolve("bin"))
        val tool = bin.writeBytes(if (isWindows) "tool.exe" else "tool", byteArrayOf(1))
        if (!isWindows) Files.setPosixFilePermissions(tool, Files.getPosixFilePermissions(tool) + PosixFilePermission.OWNER_EXECUTE)
        val sep = File.pathSeparator
        assertEquals(tool, PathExecutableResolver("relative${sep}${bin}", isWindows).resolve("tool"))
        assertNull(PathExecutableResolver(".${sep}relative", isWindows).resolve("tool"))
        assertNull(PathExecutableResolver(null, isWindows).resolve("tool"))
        assertNull(PathExecutableResolver(bin.toString(), isWindows).resolve("missing"))
    }

    @Test
    fun `resolver on Windows ignores cmd and bat launchers`() = withTempDir { tmp ->
        tmp.write("npm.cmd", "@echo off")
        tmp.write("gradle.bat", "@echo off")
        assertNull(PathExecutableResolver(tmp.toString(), windows = true).resolve("npm"))
        assertNull(PathExecutableResolver(tmp.toString(), windows = true).resolve("gradle"))
        val exe = tmp.write("node.exe", "MZ")
        assertEquals(exe, PathExecutableResolver(tmp.toString(), windows = true).resolve("node"))
    }

    @Test
    fun `resolver skips non-executable files on POSIX`() = withTempDir { tmp ->
        assumeFalse(isWindows)
        val file = tmp.write("tool", "#!/bin/sh")
        Files.setPosixFilePermissions(file, setOf(PosixFilePermission.OWNER_READ))
        assertNull(PathExecutableResolver(tmp.toString(), windows = false).resolve("tool"))
    }
}
