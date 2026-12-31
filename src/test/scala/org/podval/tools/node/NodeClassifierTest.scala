package org.podval.tools.node

import org.podval.tools.build.Version
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NodeClassifierTest extends AnyFlatSpec, Matchers:
  "downloadUrl" should "format nodejs.org tar.gz and zip URLs" in:
    NodeInstaller.downloadUrl(Version("26.15.1"), Some("linux-x64"), "tar.gz") shouldBe
      "https://nodejs.org/dist/v26.15.1/node-v26.15.1-linux-x64.tar.gz"
    NodeInstaller.downloadUrl(Version("26.15.1"), Some("win-x64"), "zip") shouldBe
      "https://nodejs.org/dist/v26.15.1/node-v26.15.1-win-x64.zip"

  "Os.from" should "recognize AIX" in:
    Os.from("AIX", "IBM Corporation") shouldBe Os.Aix

  "NodeTask.splitArguments" should "drop empty tokens and handle quoted arguments" in:
    NodeTask.splitArguments("") shouldBe Nil
    NodeTask.splitArguments("   ") shouldBe Nil
    NodeTask.splitArguments("exec  vite build") shouldBe List("exec", "vite", "build")
    NodeTask.splitArguments("""-e "console.log('a b')" 'c d'""") shouldBe List("-e", "console.log('a b')", "c d")
    NodeTask.splitArguments("""C:\foo\bar.js""") shouldBe List("""C:\foo\bar.js""")
    NodeTask.splitArguments("""\\server\share\file.js""") shouldBe List("""\\server\share\file.js""")

  "classifierFor" should "map Linux amd64, arm64, and x86" in:
    NodeInstaller.classifierFor(Os.Linux, "amd64") shouldBe "linux-x64"
    NodeInstaller.classifierFor(Os.Linux, "arm64") shouldBe "linux-arm64"
    NodeInstaller.classifierFor(Os.Windows, "x86") shouldBe "win-x86"

  "NodeProject.pathKey" should "preserve existing Path casing on Windows" in:
    NodeProject.pathKey(Map("Path" -> "C:\\Windows", "HOME" -> "C:\\Users\\me")) shouldBe "Path"
    NodeProject.pathKey(Map("PATH" -> "/usr/bin")) shouldBe "PATH"
    NodeProject.pathKey(Map("HOME" -> "/home/me")) shouldBe "PATH"

  "NodeInstaller.fixup" should "relink both bin/npm and bin/npx on Unix" in:
    if Os.get != Os.Windows then
      val root = java.nio.file.Files.createTempDirectory("node-fixup-test").toFile
      val bin = java.io.File(root, "bin")
      val cliDir = java.io.File(root, "lib/node_modules/npm/bin")
      bin.mkdirs()
      cliDir.mkdirs()
      val npmCli = java.io.File(cliDir, "npm-cli.js")
      val npxCli = java.io.File(cliDir, "npx-cli.js")
      org.podval.tools.util.Files.write(npmCli, "npm")
      org.podval.tools.util.Files.write(npxCli, "npx")
      val nodeBin = java.io.File(bin, "node")
      val npmBin = java.io.File(bin, "npm")
      val npxBin = java.io.File(bin, "npx")
      org.podval.tools.util.Files.write(nodeBin, "node")
      org.podval.tools.util.Files.write(npmBin, "copied-npm")
      org.podval.tools.util.Files.write(npxBin, "copied-npx")
      NodeInstaller.fixup(Node(node = nodeBin, npm = npmBin))
      java.nio.file.Files.isSymbolicLink(npmBin.toPath) shouldBe true
      java.nio.file.Files.isSymbolicLink(npxBin.toPath) shouldBe true
      npmBin.toPath.toRealPath().toString shouldBe npmCli.toPath.toRealPath().toString
      npxBin.toPath.toRealPath().toString shouldBe npxCli.toPath.toRealPath().toString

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
      NodeInstaller.requirePathNode(version = Some(NodeInstaller.versionDefault), pathNodePresent = true)
    }
    explicitVersion.getMessage should include("does not publish a FreeBSD distribution")
