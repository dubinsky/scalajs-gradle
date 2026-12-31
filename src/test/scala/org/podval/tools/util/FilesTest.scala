package org.podval.tools.util

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import java.nio.file.Files as NioFiles

class FilesTest extends AnyFlatSpec, Matchers:
  "listDirectories" should "return directory names in sorted order" in:
    // File.listFiles order depends on the filesystem. The assertion is the sorted result,
    // not the order the directories were created.
    val root: File = NioFiles.createTempDirectory("list-directories").toFile
    try
      File(root, "zeta").mkdir()
      File(root, "alpha").mkdir()
      File(root, "mu").mkdir()
      File(root, "note.txt").createNewFile()
      Files.listDirectories(root).map(_.getName) shouldBe Seq("alpha", "mu", "zeta")
    finally
      root.listFiles.nn.foreach(_.delete())
      root.delete()
      ()
