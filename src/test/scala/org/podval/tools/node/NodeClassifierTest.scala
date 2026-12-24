package org.podval.tools.node

import org.podval.tools.build.Version
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NodeClassifierTest extends AnyFlatSpec, Matchers:
  "classifierFor" should "map Linux amd64 to linux-x64" in:
    NodeInstaller.classifierFor(Os.Linux, "amd64") shouldBe "linux-x64"

  it should "map bare arm to armv7l" in:
    NodeInstaller.classifierFor(Os.Linux, "arm") shouldBe "linux-armv7l"

  it should "reject FreeBSD instead of selecting a Linux distribution" in:
    val error: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.classifierFor(Os.FreeBSD, "amd64")
    }
    error.getMessage should include("does not publish a FreeBSD distribution")
    error.getMessage should include("PATH")

  it should "name the unknown architecture" in:
    val error: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.classifierFor(Os.Linux, "sparc")
    }
    error.getMessage shouldBe "Unsupported architecture: sparc"

  "requirePathNode" should "accept an unset version when node and npm are on PATH" in:
    NodeInstaller.requirePathNode(version = None, pathNodePresent = true)

  it should "fail when a FreeBSD download would be required" in:
    val missingPath: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.requirePathNode(version = None, pathNodePresent = false)
    }
    missingPath.getMessage should include("does not publish a FreeBSD distribution")

    val explicitVersion: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.requirePathNode(version = Some(Version("26.15.1")), pathNodePresent = true)
    }
    explicitVersion.getMessage should include("does not publish a FreeBSD distribution")
