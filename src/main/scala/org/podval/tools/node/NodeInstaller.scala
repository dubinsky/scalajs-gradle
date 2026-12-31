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
  pathNode: Option[(File, File)],
  distributionSupported: Boolean
)

// Describes Node distribution's packaging and structure.
object NodeInstaller extends Installer[Node]:
  // Set from the task at execution. The configuration cache does not restore configuration-time state.
  @volatile private var rememberedClassifier: Option[String] = None
  private var computedClassifier: Option[String] = None

  private def os: Os = Os.get

  private def isWindows: Boolean = os == Os.Windows

  private val muslLinkerPaths: Seq[String] = Seq(
    "/lib/ld-musl-x86_64.so.1",
    "/lib/ld-musl-x32.so.1",
    "/lib/ld-musl-i386.so.1",
    "/lib/ld-musl-aarch64.so.1",
    "/lib/ld-musl-aarch64_be.so.1",
    "/lib/ld-musl-armhf.so.1",
    "/lib/ld-musl-arm.so.1",
    "/lib/ld-musl-armebhf.so.1",
    "/lib/ld-musl-armeb.so.1",
    "/lib/ld-musl-powerpc64le.so.1",
    "/lib/ld-musl-powerpc64.so.1",
    "/lib/ld-musl-powerpc.so.1",
    "/lib/ld-musl-s390x.so.1",
    "/lib/ld-musl-riscv64.so.1",
    "/lib/ld-musl-riscv64-sp.so.1",
    "/lib/ld-musl-riscv64-sf.so.1",
    "/lib/ld-musl-loongarch64.so.1"
  )

  private val glibcLinkerPaths: Seq[String] = Seq(
    "/lib/ld-linux.so.2",
    "/lib/ld-linux.so.3",
    "/lib/ld-linux-armhf.so.3",
    "/lib/ld-linux-x86-64.so.2",
    "/lib64/ld-linux-x86-64.so.2",
    "/lib/ld-linux-aarch64.so.1",
    "/lib64/ld-linux-aarch64.so.1",
    "/lib/ld64.so.1",
    "/lib64/ld64.so.1",
    "/lib64/ld64.so.2"
  )

  // A symlink at the musl or glibc linker path counts as present.
  private[node] def linkerPresent(path: String, exists: String => Boolean = fileExists): Boolean =
    exists(path)

  private def fileExists(path: String): Boolean = File(path).exists

  private[node] def libcIsMusl(exists: String => Boolean = fileExists): Boolean =
    muslLinkerPaths.exists(linkerPresent(_, exists)) &&
      !glibcLinkerPaths.exists(linkerPresent(_, exists))

  // Read OS, architecture, libc, and PATH once per project through ProviderFactory so the configuration
  // cache fingerprints them and downstream tasks do not fork `uname -m` repeatedly.
  def detectPlatform(providers: ProviderFactory): NodePlatform =
    val resolved: Os = Os.from(
      providers.systemProperty("os.name").getOrNull,
      providers.systemProperty("java.specification.vendor").getOrNull
    )
    val arch: Option[String] =
      if resolved == Os.FreeBSD then None
      else Some(detectArch(resolved, providers))
    val musl: Boolean = resolved == Os.Linux && libcIsMusl()
    val distributionSupported: Boolean = publishedDistribution(resolved, arch, musl)
    val detectedClassifier: Option[String] =
      if !distributionSupported then None
      else arch.map(classifierFor(resolved, _, musl))
    val path: String = Option(providers.environmentVariable("PATH").getOrNull).getOrElse("")
    val pathNode: Option[(File, File)] = nodeOnPath(path, windows = resolved == Os.Windows)
    NodePlatform(
      os = resolved,
      classifier = detectedClassifier,
      pathNode = pathNode,
      distributionSupported = distributionSupported
    )

  private def detectArch(resolved: Os, providers: ProviderFactory): String =
    if resolved.hasUname then
      providers.exec((spec: ExecSpec) =>
        spec.setCommandLine(java.util.List.of("uname", "-m"))
        ()
      ).getStandardOutput.getAsText.get.trim
    else providers.systemProperty("os.arch").getOrNull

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
  // FreeBSD and unsupported musl throw: nodejs.org does not publish those distributions.
  override def classifier: Option[String] =
    rememberedClassifier.orElse:
      synchronized:
        computedClassifier.orElse:
          val computed: Option[String] = Some(computeClassifier())
          computedClassifier = computed
          computed

  // Configuration-cache restore does not re-run detectPlatform, and Os.get cannot tell musl x64 from musl arm64.
  private[node] def distributionSupported: Boolean =
    val resolved: Os = os
    val arch: Option[String] =
      if resolved == Os.FreeBSD then None
      else Some(currentArch(resolved))
    publishedDistribution(resolved, arch, resolved == Os.Linux && libcIsMusl())

  private[node] def publishedDistribution(os: Os, arch: Option[String], musl: Boolean): Boolean =
    os != Os.FreeBSD && !(os == Os.Linux && musl && !arch.exists(linuxArchMapsToX64))

  private[node] def linuxArchMapsToX64(arch: String): Boolean =
    linuxClassifierArch(arch).contains("x64")

  private def currentArch(resolved: Os): String =
    if resolved.hasUname then Exec(Seq("uname", "-m")) else System.getProperty("os.arch")

  private[node] def requirePathNode(
    version: Option[Version],
    pathNodePresent: Boolean,
    message: String
  ): Unit =
    if version.isDefined || !pathNodePresent then
      throw IllegalArgumentException(message)

  private[node] def pathRequiredMessage: String =
    if os == Os.FreeBSD then freeBsdDownloadMessage else muslDownloadMessage

  private[node] def resolveSystemNode(
    stored: Option[Node],
    pathNode: Option[Node] = fromOs
  ): Option[Node] =
    stored.filter(exists).orElse(pathNode)

  private[node] val freeBsdDownloadMessage: String =
    "Node.js does not publish a FreeBSD distribution. Install Node.js so that node and npm are on PATH, and leave the Node version unset."

  private[node] val muslDownloadMessage: String =
    "Node.js does not publish a build for this musl architecture. Install Node.js so that node and npm are on PATH, and leave the Node version unset, or use a glibc host."

  private def computeClassifier(): String =
    val musl: Boolean = os == Os.Linux && libcIsMusl()
    classifierFor(os, currentArch(os), musl)

  // Gradle Node plugin's code claims that Java returns "arm" on all ARM variants.
  private[node] def classifierFor(os: Os, arch: String, musl: Boolean = false): String =
    val osName: String = os match
      case Os.Windows => "win"
      case Os.Mac     => "darwin"
      case Os.Linux   => "linux"
      case Os.FreeBSD => throw IllegalArgumentException(freeBsdDownloadMessage)
      case Os.SunOS   => "sunos"
      case Os.Aix     => "aix"
      case _ => throw IllegalArgumentException(s"Unsupported OS: $os")

    if musl then
      if os != Os.Linux then throw IllegalArgumentException(muslDownloadMessage)
      linuxClassifierArch(arch) match
        case Some("x64") => "linux-x64-musl"
        case _ => throw IllegalArgumentException(muslDownloadMessage)
    else
      val osArch: String = linuxClassifierArch(arch)
        .getOrElse(throw IllegalArgumentException(s"Unsupported architecture: $arch"))
      s"$osName-$osArch"

  private def linuxClassifierArch(arch: String): Option[String] =
    Option(arch).map(_.toLowerCase).flatMap:
      case "x86_64"  => Some("x64")
      case "amd64"   => Some("x64")
      case "aarch64" => Some("arm64")
      case "arm64"   => Some("arm64")
      case "ppc64"   => Some("ppc64")
      case "ppc64le" => Some("ppc64le")
      case "s390x"   => Some("s390x")
      case "i686"    => Some("x86")
      case "x86"     => Some("x86")
      case "nacl"    => Some("x86")
      case "arm"     => Some("armv7l")
      case "armv6l"  => Some("armv6l")
      case "armv7l"  => Some("armv7l")
      case "armv8l"  => Some("arm64") // *not* "armv8l"!
      case _ => None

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
