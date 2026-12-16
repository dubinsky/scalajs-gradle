package org.podval.tools.build

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.{ArchiveOperations, FileSystemOperations}
import org.podval.tools.util.Files
import java.io.File

trait Installer[T] extends Dependency:
  // Where retrieved distributions are cached
  def cacheDirectory: String

  def archiveSubdirectoryPath(version: Version): Seq[String]

  def installation(root: File): T

  def exists(installation: T): Boolean

  def fixup(installation: T): Unit

  def fromOs: Option[T]

  final def getInstalled(
    version: Option[Version],
    gradleUserHomeDir: File,
    output: Output
  ): T = get(
    version = version,
    gradleUserHomeDir = gradleUserHomeDir,
    output = output,
    ifDoesNotExist = (dependencyWithVersion, _) => output.abort(s"Needed dependency does not exist: $dependencyWithVersion")
  )

  // The archive and install directory were chosen during configuration. Unpacking stays in the task action.
  final def materialize(
    version: Option[Version],
    gradleUserHomeDir: File,
    installRoot: File,
    systemNode: Option[T],
    archive: Option[File],
    archiveOperations: ArchiveOperations,
    fileSystemOperations: FileSystemOperations,
    output: Output
  ): T = get(
    version = version,
    gradleUserHomeDir = gradleUserHomeDir,
    installRoot = Some(installRoot),
    systemNode = systemNode,
    output = output,
    ifDoesNotExist = (dependencyWithVersion, result) => installFromArchive(
      dependencyWithVersion,
      result,
      installRoot.getParentFile,
      archive,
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

  final def resolveArchive(project: Project, version: Version): File =
    val dependencyVersion: DependencyVersion = this.withVersion(
      version = version,
      scalaVersion = None
    )
    dependencyVersion.resolve(
      project = project,
      transitive = false,
      resolve = (configuration: Configuration) =>
        try configuration.getSingleFile
        catch
          case _: IllegalStateException =>
            throw org.gradle.api.GradleException(s"No artifact found for $dependencyVersion")
    )

  private def get(
    version: Option[Version],
    gradleUserHomeDir: File,
    installRoot: Option[File] = None,
    systemNode: Option[T] = None,
    output: Output,
    ifDoesNotExist: (DependencyVersion, T) => Unit
  ): T =
    def located(version: Version): File = installRoot.getOrElse {
      val dependencyVersion: DependencyVersion = this.withVersion(
        version = version,
        scalaVersion = None
      )
      Files.fileSeq(
        installsInto(gradleUserHomeDir, dependencyVersion),
        archiveSubdirectoryPath(version)
      )
    }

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

    val usableSystem: Option[T] = systemNode.filter(exists)
    
    version
      .map(getInternal)
      .orElse(usableSystem)
      .orElse(fromOs)
      .getOrElse:
        val version: Version = versionDefault
        output.info("Installer", s"Needed dependency is not installed locally and no version to install is specified: $this; installing default version: $version")
        getInternal(version)

  private def installFromArchive(
    dependencyVersion: DependencyVersion,
    result: T,
    installsInto: File,
    archive: Option[File],
    archiveOperations: ArchiveOperations,
    fileSystemOperations: FileSystemOperations,
    output: Output
  ): Unit =
    val artifact: File = archive.getOrElse(output.abort(
      s"No distribution archive for $dependencyVersion. Configuration did not resolve it."
    ))
    output.lifecycle("Installer", s"Installing $dependencyVersion as $result")
    output.info("Installer", s"Resolved $dependencyVersion: $artifact")
    output.info("Installer", s"Unpacking $artifact into $installsInto")

    Files.unpack(
      archiveOperations,
      fileSystemOperations,
      artifact,
      installsInto
    )

    if !exists(result) then output.abort(s"Does not exist after installation: $result")
    fixup(result)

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
