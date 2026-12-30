package org.podval.tools.node

import org.gradle.api.Project
import org.gradle.api.file.{DirectoryProperty, RegularFileProperty}
import org.gradle.api.provider.ProviderFactory
import org.gradle.process.ExecSpec
import org.podval.tools.build.{Installer, Version}
import org.podval.tools.util.{Projects, Strings}
import java.io.File
import java.nio.file.{Files, Path, Paths}

// Describes Node distribution's packaging and structure.
object NodeInstaller extends Installer[Node]:
  // Filled by prepare() from ProviderFactory so configuration does not call System.getProperty or `uname`.
  @volatile private var preparedOs: Option[Os] = None
  @volatile private var preparedArch: Option[String] = None
  // Set from the task at execution. The configuration cache does not restore the fields above.
  private var rememberedClassifier: Option[String] = None
  private var computedClassifier: Option[String] = None

  private def os: Os = preparedOs.getOrElse(Os.get)

  private def isWindows: Boolean = os == Os.Windows

  // Os, architecture, and PATH are configuration inputs when nodeSetup is realized.
  def prepare(providers: ProviderFactory): Unit = synchronized {
    // Read on every configuration so the configuration cache fingerprints the values.
    // The first result is kept for the daemon; the machine does not change arch mid-build.
    val resolved: Os = Os.from(
      providers.systemProperty("os.name").getOrNull,
      providers.systemProperty("java.specification.vendor").getOrNull
    )
    val arch: String =
      if resolved.hasUname then
        providers.exec((spec: ExecSpec) =>
          spec.setCommandLine(java.util.List.of("uname", "-m"))
          ()
        ).getStandardOutput.getAsText.get.trim
      else providers.systemProperty("os.arch").getOrNull
    if preparedOs.isEmpty then
      preparedOs = Some(resolved)
      preparedArch = Some(arch)
  }

  // An explicit version is installed even when node is on PATH.
  // An unset version uses PATH node when present without downloading a distribution.
  // FreeBSD has no nodejs.org distribution. PATH node is enough when the version is unset.
  def wireDistribution(
    project: Project,
    version: Option[Version],
    installRoot: DirectoryProperty,
    systemNode: RegularFileProperty,
    systemNpm: RegularFileProperty
  ): Unit =
    val providers: ProviderFactory = project.getProviders
    prepare(providers)
    val pathNode: Option[(File, File)] = systemNodeOnPath(providers)
    pathNode.foreach { (node, npm) =>
      systemNode.set(node)
      systemNpm.set(npm)
    }
    if !distributionSupported then
      requirePathNode(version, pathNode.isDefined)
    else if version.isDefined || pathNode.isEmpty then
      val effective: Version = version.getOrElse(versionDefault)
      installRoot.set(installationRoot(Projects.gradleUserHomeDir(project), effective))

  def rememberClassifier(value: String): Unit = synchronized {
    rememberedClassifier = Some(value)
  }

  private def systemNodeOnPath(providers: ProviderFactory): Option[(File, File)] =
    val path: String = Option(providers.environmentVariable("PATH").getOrNull).getOrElse("")
    nodeOnPath(path)

  private def nodeOnPath(path: String): Option[(File, File)] =
    val windows: Boolean = isWindows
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
  override def classifier: Option[String] = synchronized {
    rememberedClassifier.orElse {
      computedClassifier.orElse {
        val computed: Option[String] = Some(computeClassifier())
        computedClassifier = computed
        computed
      }
    }
  }

  private[node] def distributionSupported: Boolean = os != Os.FreeBSD

  private[node] def requirePathNode(version: Option[Version], pathNodePresent: Boolean): Unit =
    if version.isDefined || !pathNodePresent then
      throw IllegalArgumentException(freeBsdDownloadMessage)

  private val freeBsdDownloadMessage: String =
    "Node.js does not publish a FreeBSD distribution. Install Node.js so that node and npm are on PATH, and leave the Node version unset."

  private def computeClassifier(): String =
    // prepare() supplies the architecture from ProviderFactory. This fallback is execution-only.
    val arch: String = preparedArch.getOrElse(
      if os.hasUname then Exec(Seq("uname", "-m")) else System.getProperty("os.arch")
    )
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
      case "ppc64"   => "ppc64"
      case "ppc64le" => "ppc64le"
      case "s390x"   => "s390x"
      case "i686"    => "x86"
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
    val npm: Path = node.npm.toPath
    val deleted: Boolean = Files.deleteIfExists(npm)
    if deleted then
      val npmCliJs: String = File(node.root, s"lib/node_modules/npm/bin/npm-cli.js").getAbsolutePath
      Files.createSymbolicLink(
        npm,
        npm.getParent.relativize(Paths.get(npmCliJs))
      )

  override def fromOs: Option[Node] =
    val path: String = Option(System.getenv("PATH")).getOrElse("")
    nodeOnPath(path).map((node, npm) => Node(node, npm))
