package org.podval.tools.scalajs

import com.google.debugging.sourcemap.SourceMapConsumerV3
import com.google.debugging.sourcemap.proto.Mapping.OriginalMapping
import org.podval.tools.build.SourceMapper
import org.podval.tools.util.Files
import java.io.{BufferedReader, File, FileInputStream, InputStreamReader}
import java.net.URI
import java.nio.charset.StandardCharsets
import java.nio.file.Paths
import scala.util.Using
import scala.util.matching.Regex

final class ClosureCompilerSourceMapper(sourceMapFile: File) extends SourceMapper:
  // Published after parse. Lookups read this field; Closure Compiler v20240317
  // getMappingForLine only reads the lists parse built.
  @volatile private var consumer: SourceMapConsumerV3 = null
  @volatile private var parseFailed: Boolean = false
  private val lock: Object = new Object

  override protected def getMapping(line: Int, column: Int): Option[SourceMapper.SourceLocation] =
    if !sourceMapFile.isFile || parseFailed then None
    else
      val parsed: SourceMapConsumerV3 = parsedConsumer()
      if parsed == null then None
      else Option(parsed.getMappingForLine(line, column)).map(ClosureCompilerSourceMapper.toSourceLocation)

  private def parsedConsumer(): SourceMapConsumerV3 =
    val current: SourceMapConsumerV3 = consumer
    if current != null || parseFailed then current
    else lock.synchronized:
      if consumer == null && !parseFailed then
        try
          val result: SourceMapConsumerV3 = new SourceMapConsumerV3
          result.parse(Files.read(sourceMapFile).mkString("\n"))
          consumer = result
        catch
          case _: com.google.debugging.sourcemap.SourceMapParseException =>
            parseFailed = true
      consumer

object ClosureCompilerSourceMapper:
  private val SourceMappingUrl: Regex = "^//# sourceMappingURL=(.+)$".r

  def sourceMapFile(entryFile: File): Option[File] =
    val parent: File = entryFile.getParentFile
    require(parent != null, s"source map entry has no parent: $entryFile")
    val base: URI = directoryUri(parent)
    val lastUrl: Option[String] =
      Using.resource(BufferedReader(InputStreamReader(FileInputStream(entryFile), StandardCharsets.UTF_8))): reader =>
        Iterator
          .continually(reader.readLine())
          .takeWhile(_ != null)
          .foldLeft(Option.empty[String]): (last, line) =>
            line match
              case SourceMappingUrl(raw) => Some(raw.trim)
              case _ => last
    lastUrl.filter(_.nonEmpty).flatMap(localFile(base, _))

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
