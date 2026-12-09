package devenvreceipt

import java.io.PrintStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Duration

/** Everything the CLI touches outside its arguments, so tests can replace it. */
class Context(
    val out: PrintStream,
    val err: PrintStream,
    val workingDirectory: Path,
    val resolver: ExecutableResolver,
    val runner: ProbeRunner,
    val platform: PlatformSource,
    val home: String?,
)

/**
 * Exit codes: 0 ok, 1 differences with --fail-on-changes or findings at the --fail-on level, 2 usage
 * error or malformed input, 3 I/O error.
 */
object Cli {
    const val OK = 0
    const val CHANGES = 1
    const val USAGE = 2
    const val IO = 3

    val version: String by lazy {
        Cli::class.java.getResourceAsStream("/dev-env-receipt.properties")?.use { stream ->
            java.util.Properties().apply { load(stream) }.getProperty("version")
        } ?: "0.0.0"
    }

    val usage = """
        |Usage:
        |  dev-env-receipt snapshot [options]          Capture this machine's environment manifest
        |  dev-env-receipt diff LEFT.json RIGHT.json   Compare two snapshots
        |  dev-env-receipt compat LEFT.json RIGHT.json [--rules RULES.json]
        |                                              Classify the differences with compatibility rules
        |  dev-env-receipt probes                      List the allowlisted version probes
        |  dev-env-receipt schema NAME                 Print a JSON Schema: snapshot, diff, compat, compat-rules
        |  dev-env-receipt --help | --version
        |
        |snapshot options:
        |  --project DIR        Project directory for file hashes (default: current directory)
        |  --file PATH          Also hash PATH, relative to the project (repeatable)
        |  --no-default-files   Hash only the files given with --file
        |  --probe ID           Run only this probe (repeatable; see 'probes')
        |  --no-probes          Run no probes
        |  --timeout-ms N       Per-probe timeout, 100 to 60000 (default: 5000)
        |  --label TEXT         A name for this machine, up to 64 characters
        |  --include-paths      Record executable and Java paths (home shown as ~); default: redacted
        |  --format json|markdown   (default: json)
        |
        |diff options:
        |  --format markdown|json   (default: markdown)
        |  --fail-on-changes    Exit 1 when the snapshots differ
        |
        |compat options:
        |  --rules FILE         Compatibility rules (JSON); without it every difference is unknown
        |  --format markdown|json   (default: markdown)
        |  --fail-on LEVEL      Exit 1 when a finding is at least LEVEL: incompatible,
        |                       potentially-incompatible or unknown
        |
        |Common options:
        |  --output FILE        Write to FILE instead of standard output
        |  --force              Allow --output to replace an existing file
        |
        |Probes run allowlisted executables from PATH with fixed version arguments, in an empty
        |temporary directory, with a timeout. Project scripts and wrappers are never run, nothing is
        |installed, and environment-variable values are never captured.
        |""".trimMargin()

    class UsageException(message: String) : Exception(message)

    fun run(args: List<String>, ctx: Context): Int = try {
        dispatch(args, ctx)
    } catch (e: UsageException) {
        ctx.err.print("error: ${e.message}\nRun 'dev-env-receipt --help' for usage.\n")
        USAGE
    } catch (e: Codec.MalformedInputException) {
        ctx.err.print("error: ${e.message}\n")
        USAGE
    } catch (e: ProjectFileCollector.InvalidPathException) {
        ctx.err.print("error: ${e.message}\n")
        USAGE
    } catch (e: OutputExistsException) {
        ctx.err.print("error: ${e.message}\n")
        USAGE
    } catch (e: java.io.IOException) {
        ctx.err.print("error: ${e.javaClass.simpleName}: ${Codec.clip(e.message.orEmpty(), 200)}\n")
        IO
    }

    private fun dispatch(args: List<String>, ctx: Context): Int {
        if (args.isEmpty()) throw UsageException("missing command")
        return when (args[0]) {
            "-h", "--help", "help" -> { ctx.out.print(usage); OK }
            "--version" -> { ctx.out.print("dev-env-receipt $version\n"); OK }
            "snapshot" -> snapshot(Options.parse(args.drop(1), SNAPSHOT_FLAGS, SNAPSHOT_VALUES), ctx)
            "diff" -> diff(Options.parse(args.drop(1), DIFF_FLAGS, DIFF_VALUES), ctx)
            "compat" -> compat(Options.parse(args.drop(1), COMPAT_FLAGS, COMPAT_VALUES), ctx)
            "probes" -> {
                if (args.size > 1) throw UsageException("probes takes no arguments")
                val sb = StringBuilder()
                for (p in Probes.ALL) sb.append("%-8s %-36s %s\n".format(java.util.Locale.ROOT, p.id, (listOf(p.executable) + p.args).joinToString(" "), p.description))
                ctx.out.print(sb)
                OK
            }
            "schema" -> {
                val which = args.getOrNull(1) ?: throw UsageException("schema needs one of ${SCHEMAS.keys.joinToString()}")
                if (args.size > 2 || which !in SCHEMAS) throw UsageException("schema needs one of ${SCHEMAS.keys.joinToString()}")
                ctx.out.print(resource("/schemas/${SCHEMAS.getValue(which)}"))
                OK
            }
            else -> throw UsageException("unknown command '${Codec.clip(args[0])}'")
        }
    }

    private val SNAPSHOT_FLAGS = setOf("--no-default-files", "--no-probes", "--include-paths", "--force")
    private val SNAPSHOT_VALUES = setOf("--project", "--file", "--probe", "--timeout-ms", "--label", "--format", "--output")
    private val DIFF_FLAGS = setOf("--fail-on-changes", "--force")
    private val DIFF_VALUES = setOf("--format", "--output")
    private val COMPAT_FLAGS = setOf("--force")
    private val COMPAT_VALUES = setOf("--rules", "--format", "--fail-on", "--output")
    private val SCHEMAS = linkedMapOf(
        "snapshot" to "snapshot-v1.schema.json",
        "diff" to "diff-v1.schema.json",
        "compat" to "compat-v1.schema.json",
        "compat-rules" to "compat-rules-v1.schema.json",
    )

    private fun snapshot(o: Options, ctx: Context): Int {
        if (o.positional.isNotEmpty()) throw UsageException("snapshot takes no positional arguments")
        val format = o.single("--format") ?: "json"
        if (format !in setOf("json", "markdown")) throw UsageException("unknown format '${Codec.clip(format)}' (expected json or markdown)")
        val timeout = o.single("--timeout-ms")?.let { raw ->
            raw.toLongOrNull()?.takeIf { it in 100..60_000 } ?: throw UsageException("--timeout-ms must be an integer from 100 to 60000")
        } ?: 5000L
        val label = o.single("--label")?.also {
            if (it.isEmpty() || it.length > 64 || it.any { c -> c.code < 32 || c.code == 127 }) {
                throw UsageException("--label must be 1 to 64 characters without control characters")
            }
        }
        if (o.has("--no-probes") && o.all("--probe").isNotEmpty()) throw UsageException("--probe and --no-probes cannot be combined")
        val specs = when {
            o.has("--no-probes") -> emptyList()
            o.all("--probe").isEmpty() -> Probes.ALL
            else -> o.all("--probe").distinct().map { id ->
                Probes.BY_ID[id] ?: throw UsageException("unknown probe '${Codec.clip(id)}'; run 'dev-env-receipt probes'")
            }
        }
        val project = ctx.workingDirectory.resolve(o.single("--project") ?: ".").normalize()
        if (!Files.isDirectory(project)) throw UsageException("project directory '${Codec.clip(o.single("--project") ?: ".")}' does not exist")
        val output = o.single("--output")?.let { ctx.workingDirectory.resolve(it) }
        checkOutput(output, o.has("--force"))

        val paths = PathRedactor(o.has("--include-paths"), ctx.home)
        val snapshot = Snapshot(
            schemaVersion = SNAPSHOT_SCHEMA_VERSION,
            tool = ToolInfo("dev-env-receipt", version),
            label = label,
            platform = ctx.platform.platform(),
            runtime = ctx.platform.runtime(paths),
            probes = Probes.runAll(specs, ctx.resolver, ctx.runner, Duration.ofMillis(timeout), paths),
            projectFiles = ProjectFiles(
                paths.show(project.toAbsolutePath()),
                ProjectFileCollector.collect(project, o.all("--file"), includeDefaults = !o.has("--no-default-files")),
            ),
            privacy = Privacy(pathsRedacted = paths.redacted),
        )
        val text = if (format == "json") Codec.encode(snapshot) else Markdown.snapshot(snapshot)
        emit(text, output, o.has("--force"), ctx)
        return OK
    }

    private fun diff(o: Options, ctx: Context): Int {
        if (o.positional.size != 2) throw UsageException("diff needs exactly two snapshot files")
        val format = o.single("--format") ?: "markdown"
        if (format !in setOf("json", "markdown")) throw UsageException("unknown format '${Codec.clip(format)}' (expected markdown or json)")
        val output = o.single("--output")?.let { ctx.workingDirectory.resolve(it) }
        checkOutput(output, o.has("--force"))
        val left = Codec.readSnapshot(ctx.workingDirectory.resolve(o.positional[0]))
        val right = Codec.readSnapshot(ctx.workingDirectory.resolve(o.positional[1]))
        val report = Differ.diff(left, right, version)
        emit(if (format == "json") Codec.encode(report) else Markdown.diff(report), output, o.has("--force"), ctx)
        val differs = report.summary.added + report.summary.removed + report.summary.changed > 0
        return if (differs && o.has("--fail-on-changes")) CHANGES else OK
    }

    private fun compat(o: Options, ctx: Context): Int {
        if (o.positional.size != 2) throw UsageException("compat needs exactly two snapshot files")
        val format = o.single("--format") ?: "markdown"
        if (format !in setOf("json", "markdown")) throw UsageException("unknown format '${Codec.clip(format)}' (expected markdown or json)")
        val failOn = o.single("--fail-on")?.also {
            if (it !in FAIL_ON_LEVELS) throw UsageException("--fail-on must be one of ${FAIL_ON_LEVELS.joinToString()}")
        }
        val output = o.single("--output")?.let { ctx.workingDirectory.resolve(it) }
        checkOutput(output, o.has("--force"))
        val rules = o.single("--rules")?.let { Codec.readRules(ctx.workingDirectory.resolve(it)) }
        val left = Codec.readSnapshot(ctx.workingDirectory.resolve(o.positional[0]))
        val right = Codec.readSnapshot(ctx.workingDirectory.resolve(o.positional[1]))
        val report = Compatibility.report(left, right, rules, version)
        emit(if (format == "json") Codec.encode(report) else Markdown.compat(report), output, o.has("--force"), ctx)
        return if (failOn != null && Compatibility.fails(report, failOn)) CHANGES else OK
    }

    private val FAIL_ON_LEVELS = listOf(Finding.INCOMPATIBLE, Finding.POTENTIALLY_INCOMPATIBLE, Finding.UNKNOWN)

    class OutputExistsException(message: String) : Exception(message)

    private fun checkOutput(output: Path?, force: Boolean) {
        if (output != null && !force && Files.exists(output, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw OutputExistsException("'${Codec.clip(output.fileName.toString())}' already exists; use --force to replace it")
        }
        if (output != null && Files.isDirectory(output)) throw UsageException("--output is a directory")
    }

    /**
     * Writes via a temporary file in the same directory and an atomic rename, so a failed run never
     * leaves a half-written report and a symlink at the target is replaced rather than followed.
     */
    private fun emit(text: String, output: Path?, force: Boolean, ctx: Context) {
        if (output == null) {
            ctx.out.print(text)
            return
        }
        val dir = output.toAbsolutePath().parent ?: throw UsageException("invalid --output path")
        val tmp = Files.createTempFile(dir, ".dev-env-receipt-", ".tmp")
        try {
            Files.write(tmp, text.toByteArray(Charsets.UTF_8))
            if (force) {
                Files.move(tmp, output, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } else {
                try {
                    // A plain move fails if the target appeared since the check above.
                    Files.move(tmp, output)
                } catch (_: FileAlreadyExistsException) {
                    throw OutputExistsException("'${Codec.clip(output.fileName.toString())}' already exists; use --force to replace it")
                }
            }
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    fun resource(name: String): String =
        Cli::class.java.getResourceAsStream(name)?.use { it.readBytes().toString(Charsets.UTF_8).replace("\r\n", "\n") }
            ?: error("missing resource $name")

    /** Minimal option parser: `--opt value`, `--opt=value`, flags, and positional arguments. */
    class Options private constructor(
        private val values: Map<String, List<String>>,
        private val flags: Set<String>,
        val positional: List<String>,
    ) {
        fun has(flag: String) = flag in flags
        fun all(name: String) = values[name].orEmpty()
        fun single(name: String): String? {
            val v = values[name].orEmpty()
            if (v.size > 1 && name !in REPEATABLE) throw UsageException("$name given more than once")
            return v.lastOrNull()
        }

        companion object {
            private val REPEATABLE = setOf("--file", "--probe")

            fun parse(args: List<String>, flagNames: Set<String>, valueNames: Set<String>): Options {
                val values = linkedMapOf<String, MutableList<String>>()
                val flags = mutableSetOf<String>()
                val positional = mutableListOf<String>()
                var i = 0
                while (i < args.size) {
                    val arg = args[i]
                    val (name, inline) = if (arg.startsWith("--") && '=' in arg) arg.substringBefore('=') to arg.substringAfter('=') else arg to null
                    when {
                        name in flagNames -> {
                            if (inline != null) throw UsageException("$name takes no value")
                            flags += name
                        }
                        name in valueNames -> {
                            val value = inline ?: args.getOrNull(++i) ?: throw UsageException("$name needs a value")
                            values.getOrPut(name) { mutableListOf() } += value
                        }
                        arg == "--" -> {
                            positional += args.drop(i + 1)
                            i = args.size
                        }
                        arg.startsWith("-") && arg != "-" -> throw UsageException("unknown option '${Codec.clip(arg)}'")
                        else -> positional += arg
                    }
                    i++
                }
                for ((name, v) in values) if (v.size > 1 && name !in REPEATABLE) throw UsageException("$name given more than once")
                return Options(values, flags, positional)
            }
        }
    }
}
