package devenvreceipt

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The synthetic two-machine demo. Machine A (Linux) and machine B (macOS) are simulated with
 * mocked platform properties and probe outputs (see Fakes.kt), and hash the two demo project
 * checkouts; compat.md and compat.json classify their differences with examples/compat-rules.json.
 * The committed files in examples/ must match; regenerate them with
 * `UPDATE_EXAMPLES=1 ./gradlew test --tests '*ExamplesTest*'` (scripts/update-examples.sh).
 */
class ExamplesTest {
    private val update = System.getenv("UPDATE_EXAMPLES") == "1"

    private fun check(name: String, actual: String) {
        val file = repoRoot.resolve("examples/$name")
        if (update) {
            Files.writeString(file, actual)
        }
        assertEquals(Files.readString(file).replace("\r\n", "\n"), actual, "examples/$name is stale; run scripts/update-examples.sh")
    }

    @Test
    fun `two-machine demo is current`() {
        val a = runCli(listOf("snapshot", "--project", "examples/demo-project-a", "--label", "machine-a"), LINUX_MACHINE)
        val b = runCli(listOf("snapshot", "--project", "examples/demo-project-b", "--label", "machine-b"), MAC_MACHINE)
        check("machine-a.json", a.out)
        check("machine-b.json", b.out)
        check("machine-a.md", runCli(listOf("snapshot", "--project", "examples/demo-project-a", "--label", "machine-a", "--format", "markdown"), LINUX_MACHINE).out)
        check("diff.md", runCli(listOf("diff", "examples/machine-a.json", "examples/machine-b.json")).out)
        check("diff.json", runCli(listOf("diff", "examples/machine-a.json", "examples/machine-b.json", "--format", "json")).out)
        val compat = listOf("compat", "examples/machine-a.json", "examples/machine-b.json", "--rules", "examples/compat-rules.json")
        check("compat.md", runCli(compat).out)
        check("compat.json", runCli(compat + listOf("--format", "json")).out)
    }
}
