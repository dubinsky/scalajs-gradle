package org.podval.tools.scalajs

import org.podval.tools.build.{Output, Runner, TestEnvironment}
import org.podval.tools.node.NodeProject
import org.podval.tools.nonjvm.{NonJvmTestEnvironment, Run}
import org.scalajs.jsenv.{Input, JSEnv, JSRun, RunConfig}
import org.scalajs.jsenv.jsdomnodejs.JSDOMNodeJSEnv
import org.scalajs.jsenv.nodejs.NodeJSEnv
import org.scalajs.linker.interface.Report
import org.scalajs.testing.adapter.TestAdapter
import java.io.{File, InputStream}
import java.nio.file.Path
import scala.concurrent.Await
import scala.concurrent.duration.Duration
import scala.jdk.CollectionConverters.MapHasAsScala

final class ScalaJSRun(
  val jsEnvKind: JSEnvKind,
  nodeProject: NodeProject,
  jsDirectory: File,
  reportBinFile: File,
  moduleKind: ModuleKind,
  useWebAssembly: Boolean,
  environment: Map[String, String] = Map.empty,
  nodeArgs: List[String] = List.empty,
  output: Output
) extends ScalaJSBuild(output) with Run[ScalaJSBackend.type]:
  override def run(runner: Runner): Unit =
    val (_: Report.Module, modulePath: Path, input: Input) = linkedModule

    runner.run(modulePath.toString, log = true):
      /* #4560 Explicitly redirect out/err to System.out/System.err, instead
       * of relying on `inheritOut` and `inheritErr`, so that streams
       * installed with `System.setOut` and `System.setErr` are always taken
       * into account. sbt installs such alternative outputs when it runs in
       * server mode.
       */
      val jsRun: JSRun = jsEnv.start(
        input = Seq(input),
        config = RunConfig()
          .withInheritOut(false)
          .withInheritErr(false)
          .withOnOutputStream((out: Option[InputStream], err: Option[InputStream]) => runner.start(out, err))
          .withLogger(backendLogger)
      )
      try Await.result(awaitable = jsRun.future, atMost = Duration.Inf)
      finally jsRun.close()

  override def testEnvironment(isScala3: Boolean): TestEnvironment[ScalaJSBackend.type] =
    val (_: Report.Module, modulePath: Path, input: Input) = linkedModule

    NonJvmTestEnvironment[ScalaJSBackend.type, TestAdapter](
      backend = ScalaJSBackend,
      testAdapter = TestAdapter(
        jsEnv = jsEnv,
        input = Seq(input),
        config = TestAdapter.Config().withLogger(backendLogger)
      ),
      loadFrameworksFromTestAdapter = _.loadFrameworks(_),
      closeTestAdapter = _.close(),
      sourceMapper = ClosureCompilerSourceMapper
        .sourceMapFile(modulePath.toFile)
        .map(ClosureCompilerSourceMapper(_)),
      isScala3 = isScala3
    )

  private lazy val linkedModule: (Report.Module, Path, Input) = ScalaJSLink.module(
    jsEnvKind = jsEnvKind,
    moduleKind = moduleKind,
    reportBinFile = reportBinFile,
    jsDirectory = jsDirectory,
    abort = abort
  )

  private def nodeLaunch: (String, Map[String, String], List[String]) =
    val executable: String = nodeProject.node.node.getAbsolutePath
    val hostEnvironment: Map[String, String] = System.getenv.asScala.toMap
    val env: Map[String, String] = NodeProject.prependNodeBinToPath(
      nodeProject.nodeEnv.toMap ++ environment,
      nodeProject.node.bin,
      hostEnvironment
    )
    // see https://www.scala-js.org/doc/project/webassembly.html
    val wasmArgs: List[String] = if !useWebAssembly then List.empty else List(
      "--experimental-wasm-exnref",           // always required
      "--experimental-wasm-jspi",             // for JSPI, used by async/await
      "--experimental-wasm-imported-strings", // for JS string builtins
    )
    (executable, env, wasmArgs ++ nodeArgs)

  private def jsEnv: JSEnv =
    val (executable, env, args) = nodeLaunch

    jsEnvKind match
      case JSEnvKind.NodeJS =>
        val config: NodeJSEnv.Config = NodeJSEnv.Config()
          .withExecutable(executable)
          .withEnv(env)
          .withArgs(args)
        debug(
          s"""jsEnv=NodeJSEnv(
             |  executable=${config.executable},
             |  env=${config.env},
             |  args=${config.args},
             |  sourceMap=${config.sourceMap}
             |)
             |""".stripMargin
        )
        NodeJSEnv(config)

      case JSEnvKind.JSDOMNodeJS =>
        val config: JSDOMNodeJSEnv.Config = JSDOMNodeJSEnv.Config()
          .withExecutable(executable)
          .withEnv(env)
          .withArgs(args)
        debug(
          s"""jsEnv=JSDOMNodeJSEnv(
             |  executable=${config.executable},
             |  env=${config.env},
             |  args=${config.args}
             |)
             |""".stripMargin
        )
        JSDOMNodeJSEnv(config)
