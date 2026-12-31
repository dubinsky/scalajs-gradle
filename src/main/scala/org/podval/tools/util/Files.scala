package org.podval.tools.util

import org.gradle.api.file.{ArchiveOperations, CopySpec, FileSystemOperations, FileTree}
import org.slf4j.{Logger, LoggerFactory}
import scala.io.Source
import scala.util.Using
import java.io.{BufferedWriter, File, FileOutputStream, OutputStreamWriter}
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Paths

object Files:
  private val logger: Logger = LoggerFactory.getLogger(getClass)

  def write(file: File, content: String): Unit =
    logger.debug(s"Writing $file")
    Option(file.getParentFile).foreach(_.mkdirs())
    Using.resource(new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))):
      _.write(content)

  def read(file: File): Seq[String] =
    // `toList` materializes the iterator before closing the source
    Using.resource(Source.fromFile(file, StandardCharsets.UTF_8.name))(_.getLines().toList)

  def readBytes(file: File): Array[Byte] =
    java.nio.file.Files.readAllBytes(Paths.get(file.toURI))

  def writeBytes(file: File, content: Array[Byte]): Unit =
    java.nio.file.Files.write(Paths.get(file.toURI), content)

  def url2file(url: URL): File = Paths.get(url.toURI).toFile

  def file(directory: File, segments: String*): File = fileSeq(directory, segments)

  @scala.annotation.tailrec
  def fileSeq(directory: File, segments: Seq[String]): File =
    if segments.isEmpty then directory
    else fileSeq(File(directory, segments.head), segments.tail)

  // File.listFiles order depends on the filesystem. Sort by name so callers see a stable order.
  def listDirectories(directory: File): Seq[File] = Option(directory.listFiles)
    .map(_.toSeq.filter(_.isDirectory).sortBy(_.getName))
    .getOrElse(Seq.empty)

  def write(
    file: File,
    content: Seq[String]
  ): Unit = write(
    file.getAbsoluteFile, 
    Strings.toString(content)
  )
    
  def splice(
    file: File,
    boundary: String,
    patch: Seq[String]
  ): Unit = write(
    file,
    Strings.splice(
      in = read(file.getAbsoluteFile),
      boundary = boundary,
      patch = patch
    )
  )

  def unpack(
    archiveOperations: ArchiveOperations,
    fileSystemOperations: FileSystemOperations,
    artifact: File,
    into: File
  ): Unit =
    val isZip: Boolean = artifact.getName.endsWith(".zip")
    val from: FileTree =
      if isZip then archiveOperations.zipTree(artifact) else archiveOperations.tarTree(artifact)
    into.mkdirs()
    fileSystemOperations.copy((spec: CopySpec) =>
      spec.from(from)
      spec.into(into)
      ()
    )
