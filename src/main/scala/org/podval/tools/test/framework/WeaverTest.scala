package org.podval.tools.test.framework

import org.podval.tools.build.{ScalaTestFramework, Version}

object WeaverTest extends ScalaTestFramework(
  name = "Weaver-test",
  nameSbt = "weaver-cats-effect",
  group = "org.typelevel",
  artifact = "weaver-cats",
  versionDefault = Version("0.13.2"),
  className = "weaver.framework.CatsEffect",
  sharedPackages = Array("weaver"),
  tagOptions = None,
  usesTestSelectorAsNested = false,
  additionalOptions = new Array[String](0)
)
