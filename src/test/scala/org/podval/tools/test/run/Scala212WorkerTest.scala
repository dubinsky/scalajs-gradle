package org.podval.tools.test.run

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import java.net.{URL, URLClassLoader}

// The worker runs on the project's Scala library, which may be 2.12.
// This loader has scala-library 2.12.21 and no Scala 3 library, so a StringOps or productHash call fails here.
class Scala212WorkerTest extends AnyFlatSpec, Matchers:
  "worker classes" should "read TestClassRun and hash Result and Selectors on Scala 2.12" in:
    val loader: URLClassLoader = workerLoader()
    try
      try
        loader.loadClass("scala.collection.StringOps$")
        fail("scala-library 2.12 must not contain scala.collection.StringOps$")
      catch case _: ClassNotFoundException => ()
      loader.loadClass("scala.collection.immutable.StringOps")

      val module: AnyRef = loader
        .loadClass("org.podval.tools.test.run.TestClassRun$")
        .getField("MODULE$")
        .get(null)
      // readNames is private. "1:11:a" is the payload that called String.toInt.
      val readNames: java.lang.reflect.Method =
        module.getClass.getDeclaredMethod("readNames", classOf[String])
      readNames.setAccessible(true)
      readNames.invoke(module, "1:11:a").asInstanceOf[Array[String]].toSeq shouldBe Seq("a")

      // read parses the names, then loads the framework class.
      // That framework class is built for Scala 3 and needs Mirror, which Scala 2.12 does not have.
      val serialized: String = serializedRun()
      val readFields: java.lang.reflect.Method =
        module.getClass.getDeclaredMethod("readFields", classOf[String], Integer.TYPE)
      readFields.setAccessible(true)
      val fields: Array[String] = readFields.invoke(module, serialized, Integer.valueOf(9)).asInstanceOf[Array[String]]
      readNames.invoke(module, fields(3)).asInstanceOf[Array[String]].toSeq shouldBe Seq("alpha")
      try
        val restored: AnyRef = module.getClass.getMethod("read", classOf[String])
          .invoke(module, serialized)
          .asInstanceOf[AnyRef]
        restored.getClass.getMethod("className").invoke(restored).asInstanceOf[String] shouldBe "org.example.Foo"
        restored.getClass.getMethod("testNames").invoke(restored).asInstanceOf[Array[String]].toSeq shouldBe Seq("alpha")
      catch
        case error: java.lang.reflect.InvocationTargetException =>
          // Names are parsed before the framework load, and they were asserted above.
          // The remaining failure is the Scala 3 framework class, which this 2.12 loader cannot define.
          // The production worker still receives the plugin Scala 3 library.
          val cause: Throwable = rootCause(error)
          cause.getClass.getName shouldBe "java.lang.ClassNotFoundException"
          cause.getMessage shouldBe "scala.deriving.Mirror$Singleton"

      hash(loader, "org.podval.tools.test.run.Result$Failure", classOf[Throwable], new RuntimeException("boom"))
      hash(loader, "org.podval.tools.test.run.Result$Skipped", java.lang.Boolean.TYPE, java.lang.Boolean.TRUE)
      hash(
        loader,
        "org.podval.tools.test.run.Selectors$NestedSuite",
        loader.loadClass("sbt.testing.NestedSuiteSelector"),
        loader.loadClass("sbt.testing.NestedSuiteSelector").getConstructor(classOf[String]).newInstance("suite")
      )
      hash(
        loader,
        "org.podval.tools.test.run.Selectors$Test",
        loader.loadClass("sbt.testing.TestSelector"),
        loader.loadClass("sbt.testing.TestSelector").getConstructor(classOf[String]).newInstance("alpha")
      )
      hash(
        loader,
        "org.podval.tools.test.run.Selectors$NestedTest",
        loader.loadClass("sbt.testing.NestedTestSelector"),
        loader.loadClass("sbt.testing.NestedTestSelector")
          .getConstructor(classOf[String], classOf[String])
          .newInstance("suite", "alpha")
      )
      val selectorClass: Class[?] = loader.loadClass("sbt.testing.Selector")
      val selectors: AnyRef = java.lang.reflect.Array.newInstance(selectorClass, 1)
      java.lang.reflect.Array.set(
        selectors,
        0,
        loader.loadClass("sbt.testing.SuiteSelector").getConstructor().newInstance()
      )
      hash(loader, "org.podval.tools.test.run.Selectors$Tests", selectors.getClass, selectors)
    finally loader.close()

  private def rootCause(error: Throwable): Throwable =
    if error.getCause == null then error else rootCause(error.getCause)

  private def hash(loader: ClassLoader, className: String, argumentType: Class[?], argument: AnyRef): Unit =
    val clazz: Class[?] = loader.loadClass(className)
    val instance: AnyRef = clazz.getConstructor(argumentType).newInstance(argument).asInstanceOf[AnyRef]
    instance.hashCode

  private def serializedRun(): String =
    TestClassRun.write(TestClassRun(
      framework = org.podval.tools.build.TestFramework.forNameSbt("ScalaTest").load,
      className = "org.example.Foo",
      fingerprint = new sbt.testing.SubclassFingerprint:
        override val superclassName: String = "org.example.Base"
        override val isModule: Boolean = false
        override val requireNoArgConstructor: Boolean = true
      ,
      explicitlySpecified = true,
      testNames = Array("alpha"),
      testWildcards = Array.empty
    ))

  private def workerLoader(): URLClassLoader =
    val scala212: File = File(sys.props("org.podval.tools.test.scala212Library"))
    scala212.isFile shouldBe true
    val current: Array[URL] = sys.props("java.class.path")
      .split(File.pathSeparator)
      .map(path => File(path).toURI.toURL)
    val kept: Array[URL] = current.filterNot: url =>
      val name: String = File(url.getPath).getName
      name.startsWith("scala-library-") || name.startsWith("scala3-library")
    new URLClassLoader(kept :+ scala212.toURI.toURL, ClassLoader.getPlatformClassLoader)
