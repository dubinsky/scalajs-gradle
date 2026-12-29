package org.podval.tools.backend

import org.gradle.api.Project
import org.gradle.api.file.SourceDirectorySet
import org.gradle.api.tasks.{ScalaSourceDirectorySet, SourceSet}
import org.podval.tools.build.{ScalaVersion, Version}
import org.podval.tools.util.{Configurations, Extensions, Files, Strings}
import scala.jdk.CollectionConverters.SetHasAsScala
import java.io.File

abstract class SingleProject(project: Project) extends BackendProject(project):
  final def addVersionSpecificSources(scalaVersion: ScalaVersion): Unit =
    project.afterEvaluate(_ => addVersionSpecificSourcesNow(scalaVersion))

  // Call this from inside the project's own afterEvaluate.
  // A callback registered there runs too late for children that copy these directories.
  final def addVersionSpecificSourcesNow(scalaVersion: ScalaVersion): Unit =
    addVersionSpecificSourcesNow(scalaVersion, (_, _) => Seq.empty)

  // extraParents are shared source parents whose version-specific directories were not copied.
  // A share can have resources-3 and no plain resources directory.
  // Look them up per source set and directory set so main and test roots do not cross-contaminate.
  final def addVersionSpecificSourcesNow(
    scalaVersion: ScalaVersion,
    extraParents: (Project => SourceSet, SourceSet => SourceDirectorySet) => Seq[File]
  ): Unit =
    val version: Version = scalaVersion.version
    val versionSuffixes: Seq[String] = 1
      .to(version.length)
      .map(version.take)
      .map(_.toString)

    addSources(
      (
        sourceSetGetter: Project => SourceSet,
        prefix: String,
        directorySetGetter: SourceSet => SourceDirectorySet
      ) =>
        val sourceSet: SourceSet = sourceSetGetter(project)
        val directorySet: SourceDirectorySet = directorySetGetter(sourceSet)
        val owned: Seq[File] = Files.listDirectories(File(srcDirectory, sourceSet.getName))
        // A srcDir of ../shared/src/main/scala also takes ../shared/src/main/scala-3.
        val siblings: Seq[File] = (directorySet.getSrcDirs.asScala.toSeq
          .flatMap(dir => Option(dir.getParentFile)) ++ extraParents(sourceSetGetter, directorySetGetter))
          .flatMap(Files.listDirectories)
        (owned ++ siblings)
          .distinct
          .filter(file => Strings
            .detectPrefix(file.getName, s"$prefix-")
            .exists(versionSuffixes.contains)
          )
    )  

  final protected def addSources(
    f: (
      Project => SourceSet,
      String,
      SourceSet => SourceDirectorySet
    ) => Seq[File]
  ): Unit =
    for
      sourceSetGetter <- Set[Project => SourceSet](
        Configurations.mainSourceSet,
        Configurations.testSourceSet
      )
      (prefix, directorySetGetter) <- Set[(String, SourceSet => SourceDirectorySet)](
        ("scala"    , Extensions.getByType(_, classOf[ScalaSourceDirectorySet])),
        ("resources", _.getResources)
      )
    do
      // Note: idempotent: adds only directories that are not yet there
      // to obviate the need to remove anything
      // and to accommodate adding shared directories manually
      val directorySet: SourceDirectorySet = directorySetGetter(sourceSetGetter(project))
      val existing: Set[File] = directorySet
        .getSrcDirs
        .asScala
        .toSet
      f(sourceSetGetter, prefix, directorySetGetter)
        .filterNot(existing.contains)
        .foreach(directorySet.srcDir)

  // Snapshot shared directories during configuration.
  // IntelliJ attaches them later, and a task action cannot capture Project
  // or a SourceDirectorySet.
  // Version-specific shared roots stay off the copy; matching siblings are included
  // from those parents, including a share that has resources-3 and no plain resources directory.
  final protected def sharedSourceAttachments(shared: Project): Seq[IntelliJSharedSources.Attachment] =
    val scalaVersion: Version = BackendExtension.get(project).getScalaLibrary.scalaVersion.version
    val versionSuffixes: Seq[String] = 1
      .to(scalaVersion.length)
      .map(scalaVersion.take)
      .map(_.toString)
    for
      (sourceSetName, sourceSetGetter) <- Seq(
        ("main", Configurations.mainSourceSet),
        ("test", Configurations.testSourceSet)
      )
      (resources, prefix, directorySetGetter) <- Seq[(Boolean, String, SourceSet => SourceDirectorySet)](
        (false, "scala"    , Extensions.getByType(_, classOf[ScalaSourceDirectorySet])),
        (true , "resources", _.getResources)
      )
    yield
      val sharedDirectories: Seq[File] =
        IntelliJSharedSources.directories(directorySetGetter(sourceSetGetter(shared)))
      val plain: Seq[File] = sharedDirectories.filterNot(SingleBackendProject.isVersionSpecific)
      val matching: Seq[File] = sharedDirectories
        .flatMap(directory => Option(directory.getParentFile))
        .distinct
        .flatMap(Files.listDirectories)
        .filter(file => Strings
          .detectPrefix(file.getName, s"$prefix-")
          .exists(versionSuffixes.contains)
        )
      IntelliJSharedSources.Attachment(
        sourceSetName = sourceSetName,
        resources = resources,
        directories = (plain ++ matching).distinct
      )
