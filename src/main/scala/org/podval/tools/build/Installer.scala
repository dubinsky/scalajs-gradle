package org.podval.tools.build

import org.gradle.api.file.{ArchiveOperations, FileSystemOperations}
import org.podval.tools.util.Files
import java.io.File
import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.nio.channels.FileChannel
import java.nio.file.{AtomicMoveNotSupportedException, Files as JFiles, Path, StandardCopyOption, StandardOpenOption}
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock

object Installer:
  // FileChannel.lock() is JVM-scoped, not thread-scoped: two threads in the same Gradle daemon
  // locking the same file throw OverlappingFileLockException unless serialized in-JVM first.
  private val jvmLocks: ConcurrentHashMap[Path, ReentrantLock] = new ConcurrentHashMap

  private[build] def withLock[A](lockPath: Path)(body: => A): A =
    val canonical: Path = lockPath.toAbsolutePath.normalize
    val jvmLock: ReentrantLock = jvmLocks.computeIfAbsent(canonical, _ => new ReentrantLock)
    jvmLock.lock()
    try
      Option(canonical.getParent).foreach(JFiles.createDirectories(_))
      val channel: FileChannel = FileChannel.open(
        canonical,
        StandardOpenOption.CREATE,
        StandardOpenOption.WRITE
      )
      try
        val fileLock = channel.lock()
        try body
        finally fileLock.release()
      finally channel.close()
    finally jvmLock.unlock()

trait Installer[T] extends Dependency:
  // Where retrieved distributions are cached
  def cacheDirectory: String

  def archiveSubdirectoryPath(version: Version): Seq[String]

  def downloadUrl(version: Version): String

  def installation(root: File): T

  def exists(installation: T): Boolean

  def fixup(installation: T): Unit

  def fromOs: Option[T]

  final def getInstalled(
    version: Option[Version],
    gradleUserHomeDir: File,
    installRoot: Option[File] = None,
    systemInstallation: Option[T] = None,
    output: Output
  ): T = get(
    version = version,
    gradleUserHomeDir = gradleUserHomeDir,
    installRoot = installRoot,
    systemInstallation = systemInstallation,
    output = output,
    ifDoesNotExist = (dependencyWithVersion, _) => output.abort(s"Needed dependency does not exist: $dependencyWithVersion")
  )

  // Downloading and unpacking happen in the task action, only when needed.
  // A file lock and staging directory serialize concurrent unpacks across parallel builds.
  final def materialize(
    version: Option[Version],
    gradleUserHomeDir: File,
    installRoot: Option[File],
    systemInstallation: Option[T],
    archiveOperations: ArchiveOperations,
    fileSystemOperations: FileSystemOperations,
    output: Output
  ): T = get(
    version = version,
    gradleUserHomeDir = gradleUserHomeDir,
    installRoot = installRoot,
    systemInstallation = systemInstallation,
    output = output,
    ifDoesNotExist = (dependencyWithVersion, result) =>
      val depth: Int = archiveSubdirectoryPath(dependencyWithVersion.version.nonCompound).size
      val targetDir: File = installRoot
        .flatMap(root => (0 until depth).foldLeft(Option(root))((dir, _) => dir.flatMap(f => Option(f.getParentFile))))
        .getOrElse(installsInto(gradleUserHomeDir, dependencyWithVersion))
      installLocked(
        dependencyWithVersion,
        result,
        targetDir,
        archiveOperations,
        fileSystemOperations,
        output
      )
  )

  final def installationRoot(gradleUserHomeDir: File, version: Version): File =
    val dependencyVersion: DependencyVersion = this.withVersion(
      version = version,
      scalaVersion = None
    )
    Files.fileSeq(
      installsInto(gradleUserHomeDir, dependencyVersion),
      archiveSubdirectoryPath(version)
    )

  private def get(
    version: Option[Version],
    gradleUserHomeDir: File,
    installRoot: Option[File] = None,
    systemInstallation: Option[T] = None,
    output: Output,
    ifDoesNotExist: (DependencyVersion, T) => Unit
  ): T =
    def located(version: Version): File =
      installRoot.getOrElse(installationRoot(gradleUserHomeDir, version))

    def getInternal(version: Version) =
      val dependencyVersion: DependencyVersion = this.withVersion(
        version = version,
        scalaVersion = None
      )

      val result: T = installation(root = located(version))
  
      if exists(result)
      then output.info("Installer", s"Existing $dependencyVersion detected: $result")
      else ifDoesNotExist(dependencyVersion, result)
      result

    val usableSystem: Option[T] = systemInstallation.filter(exists)
    
    version
      .map(getInternal)
      .orElse(usableSystem)
      .orElse(fromOs)
      .getOrElse:
        val version: Version = versionDefault
        output.info("Installer", s"Needed dependency is not installed locally and no version to install is specified: $this; installing default version: $version")
        getInternal(version)

  private def installLocked(
    dependencyVersion: DependencyVersion,
    result: T,
    installsInto: File,
    archiveOperations: ArchiveOperations,
    fileSystemOperations: FileSystemOperations,
    output: Output
  ): Unit =
    val cacheRoot: File = installsInto.getParentFile
    cacheRoot.mkdirs()
    val lockPath: Path = File(cacheRoot, s"${installsInto.getName}.lock").toPath
    Installer.withLock(lockPath):
      if exists(result) then
        output.info("Installer", s"Existing $dependencyVersion detected after waiting for lock: $result")
      else
        installByDownload(
          dependencyVersion,
          result,
          cacheRoot,
          installsInto,
          archiveOperations,
          fileSystemOperations,
          output
        )

  private def installByDownload(
    dependencyVersion: DependencyVersion,
    result: T,
    cacheRoot: File,
    installsInto: File,
    archiveOperations: ArchiveOperations,
    fileSystemOperations: FileSystemOperations,
    output: Output
  ): Unit =
    val version: Version = dependencyVersion.version.nonCompound
    val url: String = downloadUrl(version)
    output.lifecycle("Installer", s"Installing $dependencyVersion as $result")
    output.info("Installer", s"Downloading $url")

    val suffix: String = extension.fold("")(ext => s".$ext")
    val archiveFile: Path = JFiles.createTempFile(cacheRoot.toPath, s"${installsInto.getName}-", suffix)
    val stagingDir: Path = JFiles.createTempDirectory(cacheRoot.toPath, s"${installsInto.getName}-staging-")
    try
      download(url, archiveFile, output)
      output.info("Installer", s"Unpacking $archiveFile into $stagingDir")

      Files.unpack(
        archiveOperations,
        fileSystemOperations,
        archiveFile.toFile,
        stagingDir.toFile
      )

      val stagedInstallation: T = installation(
        Files.fileSeq(stagingDir.toFile, archiveSubdirectoryPath(version))
      )
      if !exists(stagedInstallation) then
        output.abort(s"Does not exist after installation: $stagedInstallation")
      fixup(stagedInstallation)

      deleteRecursively(installsInto)
      moveDirectory(stagingDir, installsInto.toPath)
      if !exists(result) then output.abort(s"Does not exist after installation: $result")
    finally
      JFiles.deleteIfExists(archiveFile)
      if JFiles.exists(stagingDir) then deleteRecursively(stagingDir.toFile)

  private def download(url: String, target: Path, output: Output): Unit =
    val client: HttpClient = HttpClient
      .newBuilder()
      .followRedirects(HttpClient.Redirect.NORMAL)
      .connectTimeout(Duration.ofSeconds(30))
      .build()
    try
      val request: HttpRequest = HttpRequest
        .newBuilder(URI.create(url))
        .timeout(Duration.ofMinutes(5))
        .GET()
        .build()
      val response: HttpResponse[Path] =
        try client.send(request, HttpResponse.BodyHandlers.ofFile(target))
        catch
          case e: InterruptedException =>
            Thread.currentThread().interrupt()
            output.abort(s"Interrupted while downloading $url", e)
          case e: Exception =>
            val detail: String = Option(e.getMessage).filter(_.nonEmpty).getOrElse(e.getClass.getSimpleName)
            output.abort(s"Failed to download $url: $detail", e)
      if response.statusCode() != 200 then
        output.abort(s"Failed to download $url: HTTP ${response.statusCode()}")
    finally
      client.asInstanceOf[Matchable] match
        case closeable: AutoCloseable => closeable.close()
        case _ => ()

  private def moveDirectory(source: Path, target: Path): Unit =
    try JFiles.move(source, target, StandardCopyOption.ATOMIC_MOVE)
    catch
      case _: AtomicMoveNotSupportedException =>
        JFiles.move(source, target)

  private def deleteRecursively(file: File): Unit =
    if file.exists || JFiles.isSymbolicLink(file.toPath) then
      if file.isDirectory && !JFiles.isSymbolicLink(file.toPath) then
        Option(file.listFiles).foreach(_.foreach(deleteRecursively))
      file.delete()

  // Although Gradle caches resolved artifacts and npm caches packages that it retrieves,
  // unpacking frameworks under `/build` after each `./gradlew clean` takes noticeable time (around 14 seconds);
  // so, I am caching unpacked frameworks under `~/.gradle`.
  private def installsInto(
    gradleUserHomeDir: File,
    dependencyVersion: DependencyVersion
  ): File = Files.file(
    gradleUserHomeDir,
    cacheDirectory,
    dependencyVersion.fileName
  )
