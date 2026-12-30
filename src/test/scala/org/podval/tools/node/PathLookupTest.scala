package org.podval.tools.node

import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import java.nio.file.Files as JFiles

class PathLookupTest extends AnyFlatSpec, Matchers:
  "PATH lookup" should "find node and npm in a directory whose name contains a space" in:
    val root: File = JFiles.createTempDirectory("node path").toFile
    val bin: File = File(root, "bin dir")
    bin.mkdirs()
    val node: File = File(bin, PathLookup.nodeCommand(windows = false))
    val npm: File = File(bin, PathLookup.npmCommand(windows = false))
    Files.write(node, "node")
    Files.write(npm, "npm")
    node.setExecutable(true)
    npm.setExecutable(true)

    val path: String = bin.getAbsolutePath
    PathLookup.find(PathLookup.nodeCommand(windows = false), path).map(_.getAbsolutePath) shouldBe Some(node.getAbsolutePath)
    PathLookup.find(PathLookup.npmCommand(windows = false), path).map(_.getAbsolutePath) shouldBe Some(npm.getAbsolutePath)

  it should "look for Windows executable names" in:
    PathLookup.nodeCommand(windows = true) shouldBe "node.exe"
    PathLookup.npmCommand(windows = true) shouldBe "npm.cmd"

    val bin: File = JFiles.createTempDirectory("windows-node-path").toFile
    val node: File = File(bin, "node.exe")
    val npm: File = File(bin, "npm.cmd")
    Files.write(node, "node")
    Files.write(npm, "npm")
    node.setExecutable(true)
    npm.setExecutable(true)

    PathLookup.find("node.exe", bin.getAbsolutePath).map(_.getAbsolutePath) shouldBe Some(node.getAbsolutePath)
    PathLookup.find("npm.cmd", bin.getAbsolutePath).map(_.getAbsolutePath) shouldBe Some(npm.getAbsolutePath)
    PathLookup.find("node", bin.getAbsolutePath).map(_.getAbsolutePath) shouldBe None

  it should "skip a non-executable file and keep walking PATH" in:
    val root: File = JFiles.createTempDirectory("node-path-order").toFile
    val first: File = File(root, "first")
    val second: File = File(root, "second")
    first.mkdirs()
    second.mkdirs()
    val shadowed: File = File(first, "node")
    val real: File = File(second, "node")
    Files.write(shadowed, "not executable")
    Files.write(real, "node")
    shadowed.setExecutable(false)
    real.setExecutable(true)

    val path: String = s"${first.getAbsolutePath}${File.pathSeparator}${second.getAbsolutePath}"
    PathLookup.find("node", path, windows = false).map(_.getAbsolutePath) shouldBe Some(real.getAbsolutePath)

  it should "not require POSIX execute bits when windows is true" in:
    val bin: File = JFiles.createTempDirectory("windows-node-exec").toFile
    val node: File = File(bin, "node.exe")
    Files.write(node, "node")
    node.setExecutable(false)

    PathLookup.find("node.exe", bin.getAbsolutePath, windows = true).map(_.getAbsolutePath) shouldBe
      Some(node.getAbsolutePath)

  it should "strip surrounding quotes on Windows PATH entries" in:
    val bin: File = JFiles.createTempDirectory("windows-quoted-node-path").toFile
    val node: File = File(bin, "node.exe")
    Files.write(node, "node")

    val quoted: String = s"\"${bin.getAbsolutePath}\""
    PathLookup.find("node.exe", quoted, windows = true).map(_.getAbsolutePath) shouldBe
      Some(node.getAbsolutePath)
