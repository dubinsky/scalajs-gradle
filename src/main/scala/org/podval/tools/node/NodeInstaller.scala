package org.podval.tools.node

import org.gradle.api.Project
import org.gradle.api.file.{DirectoryProperty, RegularFileProperty}
import org.gradle.api.provider.ProviderFactory
import org.gradle.process.ExecSpec
import org.podval.tools.build.{Dependency, Installer, Version}
import org.podval.tools.util.{Projects, Strings}
import java.io.File
import java.nio.file.{Files, Path, Paths}

// Describes Node distribution's packaging and structure.
object NodeInstaller extends Installer[Node]:
  // Filled by prepare() from ProviderFactory so configuration does not call System.getProperty or `uname`.
  private var preparedOs: Option[Os] = None
  private var preparedArch: Option[String] = None
  // Set from the task at execution. The configuration cache does not restore the fields above.
  private var rememberedClassifier: Option[String] = None
  private var computedClassifier: Option[String] = None

  private def os: Os = preparedOs.getOrElse(Os.get)

  private def isWindows: Boolean = os == Os.Windows

  // Os, architecture, and `which` are configuration inputs when nodeSetup is realized.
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
  // An unset version prefers the node and npm paths found here, and still resolves the default
  // distribution so execution can unpack it when those paths are gone.
  def wireDistribution(
    project: Project,
    version: Option[Version],
    archive: RegularFileProperty,
    installRoot: DirectoryProperty,
    systemNode: RegularFileProperty,
    systemNpm: RegularFileProperty
  ): Unit =
    val providers: ProviderFactory = project.getProviders
    prepare(providers)
    val effective: Version = version.getOrElse(versionDefault)
    archive.set(resolveArchive(project, effective))
    installRoot.set(installationRoot(Projects.gradleUserHomeDir(project), effective))
    systemNodeOnPath(providers).foreach { (node, npm) =>
      systemNode.set(node)
      systemNpm.set(npm)
    }

  def rememberClassifier(value: String): Unit = synchronized {
    rememberedClassifier = Some(value)
  }

  private def systemNodeOnPath(providers: ProviderFactory): Option[(File, File)] =
    if isWindows then None
    else
      for
        node <- which(providers, "node")
        npm <- which(providers, "npm")
      yield (File(node), File(npm))

  private def which(providers: ProviderFactory, command: String): Option[String] =
    try
      val exec = providers.exec((spec: ExecSpec) =>
        spec.setCommandLine(java.util.List.of("which", command))
        spec.setIgnoreExitValue(true)
        ()
      )
      val result = exec.getResult.get
      if result.getExitValue == 0 then Some(exec.getStandardOutput.getAsText.get.trim).filter(_.nonEmpty)
      else None
    catch case _: Exception => None

  override def versionDefault: Version = Version("26.13.1")
  override def group: String = "org.nodejs"
  override def artifact: String = "node"
  override def backendSuffix: Option[String] = None
  override def name: String = "Node.js"
  override def extension: Option[String] = Some(if isWindows then "zip" else "tar.gz")
  override def cacheDirectory: String = "nodejs"

  override def repository: Option[Dependency.Repository] = Some(Dependency.Repository(
    url = "https://nodejs.org/dist",
    artifactPattern = "v[revision]/[artifact](-v[revision]-[classifier]).[ext]",
    ivy = "v[revision]/ivy.xml"
  ))

  // rememberedClassifier wins after a configuration-cache restore. computedClassifier is this JVM's fallback.
  override def classifier: Option[String] = synchronized {
    rememberedClassifier.orElse {
      computedClassifier.orElse {
        val computed: Option[String] = Some(computeClassifier())
        computedClassifier = computed
        computed
      }
    }
  }

  private def computeClassifier(): String =
    val osName: String = os match
      case Os.Windows => "win"
      case Os.Mac     => "darwin"
      case Os.Linux   => "linux"
      case Os.FreeBSD => "linux"
      case Os.SunOS   => "sunos"
      case Os.Aix     => "aix"
      case _ => throw IllegalArgumentException(s"Unsupported OS: $os")

    // Gradle Node plugin's code claims that Java returns "arm" on all ARM variants.
    // prepare() supplies the architecture from ProviderFactory. This fallback is execution-only.
    val arch: String = preparedArch.getOrElse(
      if os.hasUname then Exec("uname -m") else System.getProperty("os.arch")
    )

    val osArch: String = arch.toLowerCase match
      case "x86_64"  => "x64"
      case "amd64"   => "x64"
      case "aarch64" => "arm64"
      case "ppc64"   => "ppc64"
      case "ppc64le" => "ppc64le"
      case "s390x"   => "s390x"
      case "i686"    => "x86"
      case "nacl"    => "x86"
      case "armv6l"  => "armv6l"
      case "armv7l"  => "armv7l"
      case "armv8l"  => "arm64" // *not* "armv8l"!
      case _ => throw IllegalArgumentException(s"Unsupported architecture: $name")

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

  override def fromOs: Option[Node] = if isWindows then None else
    for
      node <- Exec.which("node")
      npm  <- Exec.which("npm")
    yield Node(
      node,
      npm
    )
