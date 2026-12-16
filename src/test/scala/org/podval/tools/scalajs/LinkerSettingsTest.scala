package org.podval.tools.scalajs

import org.gradle.api.GradleException
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class LinkerSettingsTest extends AnyFlatSpec, Matchers:
  private val doc: String = "https://www.scala-js.org/doc/project/webassembly.html"

  private def settings(
    moduleKind: ModuleKind = ModuleKind.NoModule,
    useWebAssembly: Boolean = false,
    moduleSplitStyle: ModuleSplitStyle = ModuleSplitStyle.FewestModules,
    esVersion: ESVersion = ESVersion.ES2015
  ): LinkerSettings = LinkerSettings(
    moduleKind = moduleKind,
    useWebAssembly = useWebAssembly,
    useJSPI = false,
    optimization = Optimization.Fast,
    moduleSplitStyle = moduleSplitStyle,
    esVersion = esVersion,
    smallModulesFor = List.empty,
    minify = false,
    sourceMap = true,
    checkIR = false,
    jsHeader = "",
    productionMode = false
  )

  "the default link settings" should "be valid" in:
    settings()

  "NoModule" should "require FewestModules" in:
    val caught: GradleException = intercept[GradleException]:
      settings(moduleSplitStyle = ModuleSplitStyle.SmallestModules)
    caught.getMessage shouldBe "`moduleKind = 'NoModule'` requires `moduleSplitStyle = 'FewestModules'`"

  "WebAssembly" should "require FewestModules, ESModule, and ES2022" in:
    val split: GradleException = intercept[GradleException]:
      settings(
        moduleKind = ModuleKind.ESModule,
        useWebAssembly = true,
        moduleSplitStyle = ModuleSplitStyle.SmallestModules,
        esVersion = ESVersion.ES2022
      )
    split.getMessage shouldBe s"`useWebAssembly = true` requires `moduleSplitStyle = 'FewestModules'`; see $doc"

    val kind: GradleException = intercept[GradleException]:
      settings(
        moduleKind = ModuleKind.CommonJSModule,
        useWebAssembly = true,
        esVersion = ESVersion.ES2022
      )
    kind.getMessage shouldBe s"`useWebAssembly = true` requires `moduleKind = 'ESModule'`; see $doc"

    val year: GradleException = intercept[GradleException]:
      settings(
        moduleKind = ModuleKind.ESModule,
        useWebAssembly = true,
        esVersion = ESVersion.ES2021
      )
    year.getMessage shouldBe s"`useWebAssembly = true` requires `esVersion` of at least '2022'; see $doc"

  it should "accept ESModule, FewestModules, and ES2022" in:
    settings(
      moduleKind = ModuleKind.ESModule,
      useWebAssembly = true,
      esVersion = ESVersion.ES2022
    )
