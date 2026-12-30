package org.podval.tools.node

import org.gradle.api.provider.ProviderFactory
import org.gradle.process.ExecSpec
import org.podval.tools.build.{Installer, Version}
import org.podval.tools.util.{Files as PFiles, Strings}
import java.io.File
import java.nio.file.{Files, Path, Paths}

final case class NodePlatform(
  os: Os,
  classifier: Option[String],
  pathNode: Option[(File, File)]
):
  def distributionSupported: Boolean = os != Os.FreeBSD

// Describes Node distribution's packaging and structure.
object NodeInstaller extends Installer[Node]:
  // Set from the task at execution. The configuration cache does not restore configuration-time state.
  @volatile private var rememberedClassifier: Option[String] = None
  private var computedClassifier: Option[String] = None

  private def os: Os = Os.get

  private def isWindows: Boolean = os == Os.Windows

  // Read OS, architecture, and PATH once per project through ProviderFactory so the configuration
  // cache fingerprints them and downstream tasks do not fork `uname -m` repeatedly.
  def detectPlatform(providers: ProviderFactory): NodePlatform =
    val resolved: Os = Os.from(
      providers.systemProperty("os.name").getOrNull,
      providers.systemProperty("java.specification.vendor").getOrNull
    )
    val distributionSupported: Boolean = resolved != Os.FreeBSD
    val detectedClassifier: Option[String] =
      if !distributionSupported then None
      else
        val arch: String =
          if resolved.hasUname then
            providers.exec((spec: ExecSpec) =>
              spec.setCommandLine(java.util.List.of("uname", "-m"))
              ()
            ).getStandardOutput.getAsText.get.trim
          else providers.systemProperty("os.arch").getOrNull
        Some(classifierFor(resolved, arch))
    val path: String = Option(providers.environmentVariable("PATH").getOrNull).getOrElse("")
    val pathNode: Option[(File, File)] = nodeOnPath(path, windows = resolved == Os.Windows)
    NodePlatform(
      os = resolved,
      classifier = detectedClassifier,
      pathNode = pathNode
    )

  def rememberClassifier(value: String): Unit =
    rememberedClassifier = Some(value)

  def installationRootFor(gradleUserHomeDir: File, version: Version, classifier: Option[String]): File =
    val suffix: String = Strings.prefix("-", classifier)
    val dirName: String = s"$artifact-$version$suffix"
    val subDir: String = s"$artifact-v$version$suffix"
    PFiles.file(gradleUserHomeDir, cacheDirectory, dirName, subDir)

  private def nodeOnPath(path: String, windows: Boolean): Option[(File, File)] =
    for
      node <- PathLookup.find(PathLookup.nodeCommand(windows), path, windows = windows)
      npm <- PathLookup.find(PathLookup.npmCommand(windows), path, windows = windows)
    yield (node, npm)

  override def versionDefault: Version = Version("26.15.1")
  override def group: String = "org.nodejs"
  override def artifact: String = "node"
  override def backendSuffix: Option[String] = None
  override def name: String = "Node.js"
  override def extension: Option[String] = Some(if isWindows then "zip" else "tar.gz")
  override def cacheDirectory: String = "nodejs"

  override def downloadUrl(version: Version): String =
    downloadUrl(version, classifier, extension.get)

  private[node] def downloadUrl(
    version: Version,
    classifier: Option[String],
    extension: String
  ): String =
    s"https://nodejs.org/dist/v$version/$artifact-v$version${Strings.prefix("-", classifier)}.$extension"

  // rememberedClassifier wins after a configuration-cache restore. computedClassifier is this JVM's fallback.
  // FreeBSD throws: nodejs.org does not publish that distribution.
  override def classifier: Option[String] =
    rememberedClassifier.orElse:
      synchronized:
        computedClassifier.orElse:
          val computed: Option[String] = Some(computeClassifier())
          computedClassifier = computed
          computed

  private[node] def distributionSupported: Boolean = os != Os.FreeBSD

  private[node] def requirePathNode(version: Option[Version], pathNodePresent: Boolean): Unit =
    if version.isDefined || !pathNodePresent then
      throw IllegalArgumentException(freeBsdDownloadMessage)

  private val freeBsdDownloadMessage: String =
    "Node.js does not publish a FreeBSD distribution. Install Node.js so that node and npm are on PATH, and leave the Node version unset."

  private def computeClassifier(): String =
    val arch: String =
      if os.hasUname then Exec(Seq("uname", "-m")) else System.getProperty("os.arch")
    classifierFor(os, arch)

  // Gradle Node plugin's code claims that Java returns "arm" on all ARM variants.
  private[node] def classifierFor(os: Os, arch: String): String =
    val osName: String = os match
      case Os.Windows => "win"
      case Os.Mac     => "darwin"
      case Os.Linux   => "linux"
      case Os.FreeBSD => throw IllegalArgumentException(freeBsdDownloadMessage)
      case Os.SunOS   => "sunos"
      case Os.Aix     => "aix"
      case _ => throw IllegalArgumentException(s"Unsupported OS: $os")

    val osArch: String = arch.toLowerCase match
      case "x86_64"  => "x64"
      case "amd64"   => "x64"
      case "aarch64" => "arm64"
      case "arm64"   => "arm64"
      case "ppc64"   => "ppc64"
      case "ppc64le" => "ppc64le"
      case "s390x"   => "s390x"
      case "i686"    => "x86"
      case "x86"     => "x86"
      case "nacl"    => "x86"
      case "arm"     => "armv7l"
      case "armv6l"  => "armv6l"
      case "armv7l"  => "armv7l"
      case "armv8l"  => "arm64" // *not* "armv8l"!
      case _ => throw IllegalArgumentException(s"Unsupported architecture: $arch")

    s"$osName-$osArch"

  override def archiveSubdirectoryPath(version: Version): Seq[String] = Seq(
    s"$artifact-v$version${Strings.prefix("-", classifier)}"
  )

  override def installation(root: File): Node =
    val bin: File = if !isWindows then File(root, "bin") else root

    Node(
      node = File(bin, if isWindows then "node.exe" else "node"),
      npm  = File(bin, if isWindows then "npm.cmd"  else "npm" )
    )

  override def exists(node: Node): Boolean =
    node.node.exists && node.npm.exists

  override def fixup(node: Node): Unit = if !isWindows then
    relinkCli(node.npm.toPath, File(node.root, "lib/node_modules/npm/bin/npm-cli.js"))
    relinkCli(File(node.bin, "npx").toPath, File(node.root, "lib/node_modules/npm/bin/npx-cli.js"))

  private def relinkCli(link: Path, targetFile: File): Unit =
    if targetFile.isFile then
      Files.deleteIfExists(link)
      Files.createSymbolicLink(
        link,
        link.getParent.relativize(Paths.get(targetFile.getAbsolutePath))
      )

  override def fromOs: Option[Node] =
    val path: String = Option(System.getenv("PATH")).getOrElse("")
    nodeOnPath(path, windows = isWindows).map((node, npm) => Node(node, npm))
