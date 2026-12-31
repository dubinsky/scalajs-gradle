package org.podval.tools.build

import org.gradle.api.logging.LogLevel
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.{Project, Task}
import org.podval.tools.util.Tasks

trait OutputTask extends Task:
  @Internal def getLogLevelEnabled: Property[LogLevel]
  @Internal def getRunningInIntelliJ: Property[Boolean]

  final protected def output: Output = Output(
    logLevelEnabled = currentLogLevel,
    isRunningInIntelliJ = getRunningInIntelliJ.get,
    logSource = getName
  )

  // Read the logger at execution. A configuration-cache hit must follow the current log level,
  // including --warn and --quiet.
  private def currentLogLevel: LogLevel =
    val logger = getLogger
    if logger.isDebugEnabled then LogLevel.DEBUG
    else if logger.isInfoEnabled then LogLevel.INFO
    else if logger.isLifecycleEnabled then LogLevel.LIFECYCLE
    else if logger.isWarnEnabled then LogLevel.WARN
    else if logger.isQuietEnabled then LogLevel.QUIET
    else LogLevel.ERROR

object OutputTask:
  def configureTasks(
    project: Project,
    isRunningInIntelliJ: Boolean
  ): Unit =
    val logLevel: LogLevel = project.getGradle.getStartParameter.getLogLevel
    
    Tasks.configureEach(
      project,
      classOf[OutputTask],
      (task: OutputTask) =>
        task.getLogLevelEnabled.set(logLevel)
        task.getRunningInIntelliJ.set(isRunningInIntelliJ)
    )
  
