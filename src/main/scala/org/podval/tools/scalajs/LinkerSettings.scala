package org.podval.tools.scalajs

import org.gradle.api.GradleException
import org.scalajs.linker.interface.StandardConfig

// Built from the link task's string properties when the task action starts.
// The properties stay the task inputs. These checks used to run at the start of ScalaJSLink.link.
final class LinkerSettings(
  val moduleKind: ModuleKind,
  val useWebAssembly: Boolean,
  val useJSPI: Boolean,
  val optimization: Optimization,
  val moduleSplitStyle: ModuleSplitStyle,
  val esVersion: ESVersion,
  val smallModulesFor: List[String],
  val minify: Boolean,
  val sourceMap: Boolean,
  val checkIR: Boolean,
  val jsHeader: String,
  val productionMode: Boolean,
  val jsEnv: JSEnvKind
):
  if moduleKind == ModuleKind.NoModule && moduleSplitStyle != ModuleSplitStyle.FewestModules then
    invalid("`moduleKind = 'NoModule'` requires `moduleSplitStyle = 'FewestModules'`")

  if useWebAssembly then
    if moduleSplitStyle != ModuleSplitStyle.FewestModules then
      invalid(s"`useWebAssembly = true` requires `moduleSplitStyle = 'FewestModules'`; see ${LinkerSettings.webAssemblyDoc}")

    if moduleKind != ModuleKind.ESModule then
      invalid(s"`useWebAssembly = true` requires `moduleKind = 'ESModule'`; see ${LinkerSettings.webAssemblyDoc}")

    if esVersion.year < 2022 then
      invalid(s"`useWebAssembly = true` requires `esVersion` of at least '2022'; see ${LinkerSettings.webAssemblyDoc}")

  if jsEnv == JSEnvKind.JSDOMNodeJS && moduleKind != ModuleKind.NoModule then
    invalid("`jsEnv = 'Node.js+DOM'` requires `moduleKind = 'NoModule'`")

  if !StandardConfig.isValidJSHeader(jsHeader) then
    invalid("Invalid `jsHeader`: it must be empty or a JS comment that ends with a UNIX new line.")

  private def invalid(message: String): Nothing = throw GradleException(message)

object LinkerSettings:
  private val webAssemblyDoc: String = "https://www.scala-js.org/doc/project/webassembly.html"
