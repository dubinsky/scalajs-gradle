package org.podval.tools.node

import org.podval.tools.build.Version
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class NodeClassifierTest extends AnyFlatSpec, Matchers:
  "downloadUrl" should "format nodejs.org tar.gz and zip URLs" in:
    NodeInstaller.downloadUrl(Version("26.15.1"), Some("linux-x64"), "tar.gz") shouldBe
      "https://nodejs.org/dist/v26.15.1/node-v26.15.1-linux-x64.tar.gz"
    NodeInstaller.downloadUrl(Version("26.15.1"), Some("linux-x64-musl"), "tar.gz") shouldBe
      "https://nodejs.org/dist/v26.15.1/node-v26.15.1-linux-x64-musl.tar.gz"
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
    NodeInstaller.classifierFor(Os.Linux, "amd64", musl = true) shouldBe "linux-x64-musl"
    NodeInstaller.classifierFor(Os.Linux, "x86_64", musl = true) shouldBe "linux-x64-musl"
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

  it should "select the musl x64 classifier and reject other musl architectures" in:
    val arm: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.classifierFor(Os.Linux, "arm64", musl = true)
    }
    arm.getMessage should include("does not publish a build for this musl architecture")
    arm.getMessage should include("PATH")
    arm.getMessage should not include "FreeBSD"

    val unknown: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.classifierFor(Os.Linux, "sparc", musl = true)
    }
    unknown.getMessage should include("does not publish a build for this musl architecture")

  "libc detection" should "treat musl as present only when a musl linker exists and no glibc linker exists" in:
    NodeInstaller.libcIsMusl(path => path == "/lib/ld-musl-x86_64.so.1") shouldBe true
    NodeInstaller.libcIsMusl(path => path == "/lib/ld-musl-aarch64.so.1") shouldBe true
    NodeInstaller.libcIsMusl(path => path == "/lib/ld-musl-x86_64.so.1" || path == "/lib64/ld-linux-x86-64.so.2") shouldBe false
    NodeInstaller.libcIsMusl(_ => false) shouldBe false

  "publishedDistribution" should "allow musl x64 and reject FreeBSD and musl arm64" in:
    NodeInstaller.publishedDistribution(Os.Linux, Some("amd64"), musl = true) shouldBe true
    NodeInstaller.publishedDistribution(Os.Linux, Some("arm64"), musl = true) shouldBe false
    NodeInstaller.publishedDistribution(Os.Linux, Some("amd64"), musl = false) shouldBe true
    NodeInstaller.publishedDistribution(Os.FreeBSD, None, musl = false) shouldBe false

  "requirePathNode" should "accept an unset version when node and npm are on PATH" in:
    NodeInstaller.requirePathNode(version = None, pathNodePresent = true, NodeInstaller.freeBsdDownloadMessage)

  it should "fail when a FreeBSD download would be required" in:
    val missingPath: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.requirePathNode(version = None, pathNodePresent = false, NodeInstaller.freeBsdDownloadMessage)
    }
    missingPath.getMessage should include("does not publish a FreeBSD distribution")

    val explicitVersion: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.requirePathNode(
        version = Some(NodeInstaller.versionDefault),
        pathNodePresent = true,
        NodeInstaller.freeBsdDownloadMessage
      )
    }
    explicitVersion.getMessage should include("does not publish a FreeBSD distribution")

  it should "fail with the musl message when an unsupported musl download would be required" in:
    val missingPath: IllegalArgumentException = intercept[IllegalArgumentException] {
      NodeInstaller.requirePathNode(version = None, pathNodePresent = false, NodeInstaller.muslDownloadMessage)
    }
    missingPath.getMessage should include("does not publish a build for this musl architecture")
    missingPath.getMessage should not include "FreeBSD"

  "resolveSystemNode" should "keep stored Node files when they still exist" in:
    val root = java.nio.file.Files.createTempDirectory("stored-node").toFile
    val nodeFile = java.io.File(root, "node")
    val npmFile = java.io.File(root, "npm")
    org.podval.tools.util.Files.write(nodeFile, "node")
    org.podval.tools.util.Files.write(npmFile, "npm")
    val stored: Node = Node(node = nodeFile, npm = npmFile)
    NodeInstaller.resolveSystemNode(Some(stored)).map(_.node.getAbsolutePath) shouldBe Some(nodeFile.getAbsolutePath)

  it should "use the supplied PATH Node when the stored Node files are missing" in:
    val root = java.nio.file.Files.createTempDirectory("path-node").toFile
    val nodeFile = java.io.File(root, "node")
    val npmFile = java.io.File(root, "npm")
    org.podval.tools.util.Files.write(nodeFile, "node")
    org.podval.tools.util.Files.write(npmFile, "npm")
    val pathNode: Node = Node(node = nodeFile, npm = npmFile)
    val stored: Node = Node(node = java.io.File("/missing-node"), npm = java.io.File("/missing-npm"))
    NodeInstaller.resolveSystemNode(Some(stored), Some(pathNode)).map(_.node.getAbsolutePath) shouldBe
      Some(nodeFile.getAbsolutePath)

  it should "report a PATH miss when neither stored files nor PATH have Node" in:
    val stored: Node = Node(node = java.io.File("/missing-node"), npm = java.io.File("/missing-npm"))
    NodeInstaller.resolveSystemNode(None, None) shouldBe None
    NodeInstaller.resolveSystemNode(Some(stored), None) shouldBe None

  "prependNodeBinToPath" should "put the Node bin directory first and keep the host PATH" in:
    val bin = java.io.File("/opt/node/bin")
    val updated = NodeProject.prependNodeBinToPath(
      environment = Map("NODE_PATH" -> "/proj/node_modules"),
      nodeBin = bin,
      hostEnvironment = Map("PATH" -> "/usr/bin")
    )
    updated("PATH") shouldBe s"${bin.getAbsolutePath}${java.io.File.pathSeparator}/usr/bin"
    updated("NODE_PATH") shouldBe "/proj/node_modules"

  it should "prepend onto a user Path and keep that key casing" in:
    val bin = java.io.File("C:\\nodejs")
    val updated = NodeProject.prependNodeBinToPath(
      environment = Map("Path" -> "C:\\Windows"),
      nodeBin = bin,
      hostEnvironment = Map("PATH" -> "C:\\Other")
    )
    updated("Path") shouldBe s"${bin.getAbsolutePath}${java.io.File.pathSeparator}C:\\Windows"
    updated.contains("PATH") shouldBe false

  it should "use the Node bin directory alone when PATH is empty" in:
    val bin = java.io.File("/opt/node/bin")
    val updated = NodeProject.prependNodeBinToPath(
      environment = Map.empty,
      nodeBin = bin,
      hostEnvironment = Map.empty
    )
    updated("PATH") shouldBe bin.getAbsolutePath
