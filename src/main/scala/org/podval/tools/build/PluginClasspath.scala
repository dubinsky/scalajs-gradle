package org.podval.tools.build

import org.gradle.api.Task
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.tasks.Internal
import org.podval.tools.util.Classpath
import scala.jdk.CollectionConverters.SetHasAsScala

// The linker jars are added to this plugin's class loader.
// Configuration-time installation is skipped when the configuration cache is reused, so each task installs them again.
trait PluginClasspath extends Task:
  @Internal def getPluginClasspath: ConfigurableFileCollection

  final def addPluginClasspath(): Unit =
    val files = getPluginClasspath.getFiles.asScala
    if files.nonEmpty then Classpath.addTo(files)
