package org.podval.tools.build

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import java.nio.file.{Files, Path}
import java.util.concurrent.{CountDownLatch, Executors, Future}
import java.util.concurrent.atomic.AtomicInteger

class InstallerLockTest extends AnyFlatSpec, Matchers:
  "Installer.withLock" should "serialize concurrent threads in the same JVM without OverlappingFileLockException" in:
    val dir: Path = Files.createTempDirectory("installer-lock-test")
    val lockPath: Path = dir.resolve("node.lock")
    val threadCount: Int = 8
    val active: AtomicInteger = new AtomicInteger(0)
    val maxConcurrent: AtomicInteger = new AtomicInteger(0)
    val completed: AtomicInteger = new AtomicInteger(0)
    val startLatch: CountDownLatch = new CountDownLatch(1)
    val executor = Executors.newFixedThreadPool(threadCount)
    try
      val futures: Seq[Future[?]] = (1 to threadCount).map: _ =>
        executor.submit(new Runnable:
          override def run(): Unit =
            startLatch.await()
            Installer.withLock(lockPath):
              val now = active.incrementAndGet()
              maxConcurrent.accumulateAndGet(now, Math.max)
              Thread.sleep(15)
              completed.incrementAndGet()
              active.decrementAndGet()
              ()
        )
      startLatch.countDown()
      futures.foreach(_.get())
      maxConcurrent.get() shouldBe 1
      completed.get() shouldBe threadCount
    finally
      executor.shutdownNow()
      Files.deleteIfExists(lockPath)
      Files.deleteIfExists(dir)
