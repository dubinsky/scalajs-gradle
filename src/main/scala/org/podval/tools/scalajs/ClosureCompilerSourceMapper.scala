package org.podval.tools.scalajs

import com.google.debugging.sourcemap.SourceMapConsumerV3
import com.google.debugging.sourcemap.proto.Mapping.OriginalMapping
import org.podval.tools.build.SourceMapper
import org.podval.tools.util.Files
import java.io.File
import java.net.URI
import java.nio.file.Paths
import scala.util.matching.Regex

final class ClosureCompilerSourceMapper(sourceMapFile: File) extends SourceMapper:
  private var consumer: Option[SourceMapConsumerV3] = None

  override protected def getMapping(line: Int, column: Int): Option[SourceMapper.SourceLocation] =
    if consumer.isEmpty then
      val result: SourceMapConsumerV3 = new SourceMapConsumerV3
      result.parse(Files.read(sourceMapFile).mkString("\n"))
      consumer = Some(result)

    Option(consumer.get.getMappingForLine(line, column))
      .map(ClosureCompilerSourceMapper.toSourceLocation)

object ClosureCompilerSourceMapper:
  private val SourceMappingUrl: Regex = "^//# sourceMappingURL=(.+)$".r

  def sourceMapFile(entryFile: File): Option[File] =
    val parent: File = entryFile.getParentFile
    require(parent != null, s"source map entry has no parent: $entryFile")
    val base: URI = directoryUri(parent)
    Files.read(entryFile).findLast:
      case SourceMappingUrl(_) => true
      case _ => false
    .flatMap:
      case SourceMappingUrl(raw) => localFile(base, raw)
      case _ => None

  private def directoryUri(directory: File): URI =
    val uri: URI = directory.getAbsoluteFile.toURI
    if uri.getPath.endsWith("/") then uri
    else new URI(uri.getScheme, uri.getUserInfo, uri.getPath + "/", uri.getQuery, uri.getFragment)

  private def localFile(base: URI, raw: String): Option[File] =
    try
      val resolved: URI = base.resolve(URI.create(raw))
      if resolved.getScheme == "file" && resolved.getRawQuery == null && resolved.getRawFragment == null
      then Some(Paths.get(resolved).toFile)
      else None
    catch
      case _: IllegalArgumentException => None

  private def toSourceLocation(result: OriginalMapping): SourceMapper.SourceLocation = SourceMapper.SourceLocation(
    file = result.getOriginalFile,
    line = result.getLineNumber,
    column = result.getColumnPosition
  )
