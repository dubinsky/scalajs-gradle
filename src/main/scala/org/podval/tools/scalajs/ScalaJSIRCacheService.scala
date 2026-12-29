package org.podval.tools.scalajs

import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.api.services.{BuildService, BuildServiceParameters}
import java.util.concurrent.ConcurrentHashMap
import scala.jdk.CollectionConverters.CollectionHasAsScala

// Holds a shared Scala.js IRFileCache across link tasks in a Gradle build.
// Types are erased to AnyRef here so Gradle can instantiate the BuildService before
// PluginClasspath adds scalajs-linker jars during a task action.
abstract class ScalaJSIRCacheService extends BuildService[BuildServiceParameters.None] with AutoCloseable:
  private val caches: ConcurrentHashMap[String, (AnyRef, () => Unit)] = new ConcurrentHashMap
  @volatile private var sharedIrFileCache: AnyRef = null

  def cacheFor[C <: AnyRef](
    key: String,
    createIrFileCache: () => AnyRef,
    newCache: AnyRef => C,
    freeCache: C => Unit
  ): C =
    val irFileCache: AnyRef =
      val existing: AnyRef = sharedIrFileCache
      if existing != null then existing
      else synchronized:
        if sharedIrFileCache == null then sharedIrFileCache = createIrFileCache()
        sharedIrFileCache
    val entry: (AnyRef, () => Unit) = caches.computeIfAbsent(key, _ =>
      val cache: C = newCache(irFileCache)
      (cache, () => freeCache(cache))
    )
    entry._1.asInstanceOf[C]

  override def close(): Unit =
    caches.values.asScala.foreach(_._2())
    caches.clear()
    sharedIrFileCache = null

object ScalaJSIRCacheService:
  private val serviceName: String = "org.podval.tools.scalajs.irFileCache"

  def register(project: Project): Provider[ScalaJSIRCacheService] =
    project.getGradle.getSharedServices.registerIfAbsent(
      serviceName,
      classOf[ScalaJSIRCacheService],
      _ => ()
    )
