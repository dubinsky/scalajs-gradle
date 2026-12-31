package org.podval.tools.node

import org.gradle.api.logging.{Logger, Logging}
import org.gradle.process.ExecSpec
import org.podval.tools.build.Runner
import org.podval.tools.util.Files
import scala.jdk.CollectionConverters.{MapHasAsScala, SeqHasAsJava}
import java.io.File
import java.nio.file.Files as JFiles

object NodeProject:
  private val logger: Logger = Logging.getLogger(getClass)

  // Development installs run first. The production install then moves a spec that is also in `modules`
  // into dependencies. One npm command cannot save into both sections.
  def installCommands(modules: List[String], devModules: List[String]): List[List[String]] =
    val dev: List[List[String]] =
      if devModules.isEmpty then Nil else List(npmInstall(save = "dev", devModules))
    val prod: List[List[String]] =
      if modules.nonEmpty || devModules.isEmpty then List(npmInstall(save = "prod", modules)) else Nil
    dev ++ prod

  private def npmInstall(save: String, modules: List[String]): List[String] =
    List("install", s"--save-$save", "--save-exact", "--include=dev") ++ modules

  // Windows processes often inherit "Path" rather than "PATH"; updating the existing key avoids duplicates.
  def pathKey(environment: Map[String, ?]): String =
    environment.keys.find(_.equalsIgnoreCase("PATH")).getOrElse("PATH")

  def prependNodeBinToPath(
    environment: Map[String, String],
    nodeBin: File,
    hostEnvironment: Map[String, String]
  ): Map[String, String] =
    val userPath: Option[(String, String)] = pathEntry(environment)
    val hostPath: Option[(String, String)] = pathEntry(hostEnvironment)
    val key: String = userPath.orElse(hostPath).map(_._1).getOrElse(pathKey(environment ++ hostEnvironment))
    val current: Option[String] = userPath.orElse(hostPath).map(_._2).filter(_.nonEmpty)
    val prefix: String = nodeBin.getAbsolutePath
    val updated: String = current.fold(prefix)(cur => s"$prefix${File.pathSeparator}$cur")
    environment + (key -> updated)

  private def pathEntry(environment: Map[String, String]): Option[(String, String)] =
    environment.collectFirst:
      case (key, value) if key.equalsIgnoreCase("PATH") => (key, value)

final class NodeProject(
  val node: Node,
  root: File,
  runner: Runner
):
  override def toString: String = s"Node project in $root with $node"
  private def nodeModules: File = File(root, "node_modules")
  private def nodePathEnvironmentVariable: (String, String) = "NODE_PATH" -> nodeModules.getAbsolutePath
  def nodeEnv: Seq[(String, String)] = Seq(nodePathEnvironmentVariable)

  def setUp(installModules: List[String], devModules: List[String], stampFile: File): Unit =
    val packageJson: File = File(root, "package.json")
    if installIsCurrent(installModules, devModules, packageJson, stampFile) then
      NodeProject.logger.lifecycle(s"npm install skipped for $this")
    else
      // A failed install must not keep a stamp that matches the recreated directory.
      JFiles.deleteIfExists(stampFile.toPath)
      val isSetUp: Boolean = packageJson.exists

      // Initialize Node project
      if !isSetUp then
        NodeProject.logger.lifecycle(s"Setting up $this")
        npm(List("init", "private"), log = !isSetUp)

      // Install Node modules
      installRequested(installModules, devModules, log = !isSetUp)
      writeStamp(installModules, devModules, packageJson, stampFile)

  private def installRequested(installModules: List[String], devModules: List[String], log: Boolean): Unit =
    nodeModules.mkdirs()
    NodeProject.installCommands(installModules, devModules).foreach(arguments => npm(arguments, log = log))

  private def installIsCurrent(
    installModules: List[String],
    devModules: List[String],
    packageJson: File,
    stampFile: File
  ): Boolean =
    packageJson.isFile &&
      nodeModules.isDirectory &&
      stampFile.isFile &&
      NodeSetupStamp.matches(
        existingLines = Files.read(stampFile),
        desiredLines = stampLines(installModules, devModules, packageJson),
        packageJsonExists = true,
        nodeModulesExists = true
      )

  private def writeStamp(
    installModules: List[String],
    devModules: List[String],
    packageJson: File,
    stampFile: File
  ): Unit =
    if packageJson.isFile then Files.write(stampFile, stampLines(installModules, devModules, packageJson))

  private def stampLines(
    installModules: List[String],
    devModules: List[String],
    packageJson: File
  ): Seq[String] =
    val packageLock: File = File(root, "package-lock.json")
    val packageLockSha256: Option[String] =
      Option.when(packageLock.isFile)(NodeSetupStamp.sha256(Files.readBytes(packageLock)))
    NodeSetupStamp.lines(
      nodeVersion = node.version.toString,
      modules = installModules,
      devModules = devModules,
      packageJsonSha256 = NodeSetupStamp.sha256(Files.readBytes(packageJson)),
      packageLockSha256 = packageLockSha256
    )

  def node(arguments: List[String], log: Boolean): Unit = run(
    command = node.node,
    cwd = Some(root),
    arguments,
    log
  )

  def npm(arguments: List[String], log: Boolean): Unit = run(
    command = node.npm,
    // in local mode, npm puts packages into node_modules under the current working directory
    cwd = Some(root),
    arguments,
    log
  )

  private def run(
    command: File,
    cwd: Option[File],
    arguments: List[String],
    log: Boolean
  ): Unit = runner.exec(log, (execSpec: ExecSpec) =>
    execSpec.setCommandLine((List(command.getAbsolutePath) ++ arguments).asJava)
    execSpec.environment(nodePathEnvironmentVariable._1, nodePathEnvironmentVariable._2)
    val existingEnv: Map[String, String] = execSpec.getEnvironment.asScala.toMap.map((key, value) => key -> value.toString)
    val updatedEnv: Map[String, String] = NodeProject.prependNodeBinToPath(existingEnv, node.bin, existingEnv)
    val key: String = NodeProject.pathKey(updatedEnv)
    execSpec.environment(key, updatedEnv(key))
    cwd.foreach(execSpec.setWorkingDir)
  )
