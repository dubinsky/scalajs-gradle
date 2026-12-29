package org.podval.tools.scalanative

import org.gradle.process.ExecSpec
import org.podval.tools.build.{Output, Runner, TestEnvironment}
import org.podval.tools.nonjvm.{NonJvmTestEnvironment, Run}
import java.io.File
import scala.jdk.CollectionConverters.{MapHasAsJava, SeqHasAsJava}
import scala.scalanative.testinterface.adapter.TestAdapter

final class ScalaNativeRun(
  binaryTestFile: File,
  args: Seq[String] = Seq.empty,
  environment: Map[String, String] = Map.empty,
  workingDir: Option[File] = None,
  output: Output
) extends ScalaNativeBuild(output) with Run[ScalaNativeBackend.type]:
  override def run(runner: Runner): Unit = runner.exec(log = true, (execSpec: ExecSpec) =>
    execSpec.setCommandLine((binaryTestFile.getAbsolutePath +: args).asJava)
    if environment.nonEmpty then execSpec.environment(environment.asJava)
    workingDir.foreach(execSpec.setWorkingDir)
  )

  override def testEnvironment(isScala3: Boolean): TestEnvironment[ScalaNativeBackend.type] =
    NonJvmTestEnvironment[ScalaNativeBackend.type, TestAdapter](
      backend = ScalaNativeBackend,
      testAdapter = TestAdapter(TestAdapter
        .Config()
        .withLogger(backendLogger)
        .withBinaryFile(binaryTestFile)
      ),
      loadFrameworksFromTestAdapter = _.loadFrameworks(_),
      closeTestAdapter = _.close(),
      sourceMapper = None,
      isScala3 = isScala3
    )
