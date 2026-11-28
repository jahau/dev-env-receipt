package devenvreceipt

import java.io.PrintStream
import java.nio.file.Path
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val out = PrintStream(System.out, false, Charsets.UTF_8)
    val err = PrintStream(System.err, true, Charsets.UTF_8)
    val context = Context(
        out = out,
        err = err,
        workingDirectory = Path.of("").toAbsolutePath(),
        resolver = PathExecutableResolver.fromEnvironment(),
        runner = ProcessProbeRunner(),
        platform = PlatformSource.SYSTEM,
        home = System.getProperty("user.home"),
    )
    val code = Cli.run(args.toList(), context)
    out.flush()
    exitProcess(code)
}
