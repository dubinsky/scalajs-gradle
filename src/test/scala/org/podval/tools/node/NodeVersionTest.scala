package org.podval.tools.node

import org.podval.tools.util.Files
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import java.nio.file.Files as JFiles

class NodeVersionTest extends AnyFlatSpec, Matchers:
  "version" should "read node -v once the binary exists" in:
    val bin: File = File(JFiles.createTempDirectory("node version").toFile, "bin")
    bin.mkdirs()
    val nodeFile: File = File(bin, "node")
    val node: Node = Node(node = nodeFile, npm = File(bin, "npm"))

    node.version.toString shouldBe "0.0.0"

    Files.write(nodeFile, "#!/bin/sh\necho v9.8.7\n")
    nodeFile.setExecutable(true)

    node.version.toString shouldBe "9.8.7"
    node.version.toString shouldBe "9.8.7"
