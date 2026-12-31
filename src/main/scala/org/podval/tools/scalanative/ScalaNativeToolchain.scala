package org.podval.tools.scalanative

import org.gradle.api.provider.{ListProperty, ValueSource, ValueSourceParameters}
import scala.jdk.CollectionConverters.ListHasAsScala
import java.io.File
import java.nio.charset.StandardCharsets
import scala.jdk.CollectionConverters.SeqHasAsJava

// Clang and clang++ identity used as Native link cache inputs.
// Scala Native 0.5.14 finds the compilers through LLVM_BIN or PATH.
final case class ScalaNativeToolchain(
  clangPath: String,
  clangVersion: String,
  clangTriple: String,
  clangppPath: String,
  clangppVersion: String
) extends Serializable

object ScalaNativeToolchain:
  abstract class Source extends ValueSource[ScalaNativeToolchain, Source.Parameters]:
    override def obtain(): ScalaNativeToolchain =
      val compileOptions: Seq[String] = getParameters.getCompileOptions.getOrElse(java.util.List.of[String]()).asScala.toSeq.map(_.trim)
      val clang: File = discover("clang")
      val clangpp: File = discover("clang++")
      val clangProbe: Probe = probe(clang, targetOptions(compileOptions))
      val clangppProbe: Probe = probe(clangpp, Seq.empty)
      ScalaNativeToolchain(
        clangPath = clang.getAbsolutePath,
        clangVersion = clangProbe.version,
        clangTriple = clangProbe.triple,
        clangppPath = clangpp.getAbsolutePath,
        clangppVersion = clangppProbe.version
      )

  object Source:
    trait Parameters extends ValueSourceParameters:
      def getCompileOptions: ListProperty[String]

  // Same target options Scala Native 0.5.14 collects from compile options.
  def targetOptions(compileOptions: Seq[String]): Seq[String] =
    val options: Seq[String] = compileOptions.map(_.trim)
    options.filter(_.startsWith("--target=")) ++ options.sliding(2).collect:
      case Seq("-target", value) => Seq("-target", value)
    .flatten
    .toSeq

  private[scalanative] final case class Probe(version: String, triple: String)

  private[scalanative] def discover(binary: String): File =
    val llvmBin: Option[String] = Option(System.getenv("LLVM_BIN")).filter(_.nonEmpty)
    val command: Seq[String] =
      if System.getProperty("os.name", "").startsWith("Win") then
        val name: String = s"$binary.exe"
        Seq("where", llvmBin.fold(name)(path => s"$path:$name"))
      else
        Seq("which", llvmBin.fold(binary)(path => File(path, binary).getPath))
    val output: String = run(command)
    val path: String = output.linesIterator.map(_.trim).find(_.nonEmpty).getOrElse:
      throw IllegalStateException(s"'$binary' not found in PATH or LLVM_BIN.")
    File(path).getAbsoluteFile

  private[scalanative] def probe(compiler: File, targetOptions: Seq[String]): Probe =
    val command: Seq[String] = (compiler.getAbsolutePath +: targetOptions) :+ "--version"
    val lines: Seq[String] = run(command).linesIterator.map(_.trim).filter(_.nonEmpty).toSeq
    lines match
      case versionLine +: targetLine +: _ =>
        val version: String = versionLine.split(" ").dropWhile(_ != "version").drop(1).headOption.getOrElse:
          throw IllegalStateException(s"Unexpected version output from ${compiler.getPath}: $versionLine")
        val triple: String =
          if targetLine.startsWith("Target:") then targetLine.drop("Target:".length).trim
          else throw IllegalStateException(s"Unexpected target output from ${compiler.getPath}: $targetLine")
        Probe(version, triple)
      case _ =>
        throw IllegalStateException(s"Could not read version and target from ${compiler.getPath}.")

  private def run(command: Seq[String]): String =
    val process: Process = ProcessBuilder(command.asJava).redirectErrorStream(true).start()
    val output: String = String(process.getInputStream.readAllBytes(), StandardCharsets.UTF_8)
    val exit: Int = process.waitFor()
    if exit != 0 then
      throw IllegalStateException(s"${command.mkString(" ")} failed with exit code $exit: $output")
    output
