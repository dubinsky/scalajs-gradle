package org.podval.tools.util

import org.gradle.api.artifacts.Configuration
import org.gradle.api.internal.tasks.JvmConstants
import org.gradle.api.plugins.jvm.internal.JvmPluginServices
import org.gradle.api.plugins.scala.ScalaBasePlugin
import org.gradle.api.plugins.{JavaPluginExtension, JvmTestSuitePlugin}
import org.gradle.api.tasks.SourceSet
import org.gradle.api.{Action, Project}
import scala.jdk.CollectionConverters.CollectionHasAsScala

object Configurations:
  def scalaCompilerPluginsName: String = ScalaBasePlugin.SCALA_COMPILER_PLUGINS_CONFIGURATION_NAME

  def testScalaCompilerPluginsName: String = s"test${scalaCompilerPluginsName.capitalize}"

  private def sourceSet(project: Project, sourceSetName: String): SourceSet = Extensions
    .getByType(project, classOf[JavaPluginExtension])
    .getSourceSets
    .getByName(sourceSetName)

  def sourceSet(project: Project, isTest: Boolean): SourceSet =
    if isTest
    then testSourceSet(project)
    else mainSourceSet(project)

  def mainSourceSet(project: Project): SourceSet = sourceSet(project, JvmConstants.JAVA_MAIN_FEATURE_NAME)
  def testSourceSet(project: Project): SourceSet = sourceSet(project, JvmTestSuitePlugin.DEFAULT_TEST_SUITE_NAME)

  def configuration(project: Project, configurationName: String): Configuration = project
    .getConfigurations
    .getByName(configurationName)

  def implementationName(project: Project): String = mainSourceSet(project).getImplementationConfigurationName
  def implementation(project: Project): Configuration = configuration(project, implementationName(project))
  def runtimeClasspathName(project: Project): String = mainSourceSet(project).getRuntimeClasspathConfigurationName
  def runtimeClasspath(project: Project): Configuration = configuration(project, runtimeClasspathName(project))
  def testImplementationName(project: Project): String = testSourceSet(project).getImplementationConfigurationName
  def testImplementation(project: Project): Configuration = configuration(project, testImplementationName(project))
  def testRuntimeOnlyName(project: Project): String = testSourceSet(project).getRuntimeOnlyConfigurationName

  // Direct declarations on this configuration and its parents. getAllDependencies
  // realizes addAllLater providers, and a parent walk must not enter those.
  def declaredDependencies(configuration: Configuration): Seq[org.gradle.api.artifacts.Dependency] =
    val seen: scala.collection.mutable.Set[String] = scala.collection.mutable.Set.empty
    val found: scala.collection.mutable.ArrayBuffer[org.gradle.api.artifacts.Dependency] =
      scala.collection.mutable.ArrayBuffer.empty
    def walk(current: Configuration): Unit =
      if seen.add(current.getName) && !current.getName.startsWith(backendDependenciesPrefix) then
        found ++= current.getDependencies.asScala
        current.getExtendsFrom.asScala.foreach(walk)
    walk(configuration)
    found.toSeq

  val backendDependenciesPrefix: String = "scalaBackendDependencies_"

  def addDependency(
    project: Project,
    configurationName: String,
    dependencyNotation: AnyRef
  ): Unit = project.getDependencies.add(
    configurationName,
    dependencyNotation
  )

  def create(
    project: Project,
    configurationName: String,
    isTransitive: Boolean,
    description: String,
    jvmPluginServices: Option[JvmPluginServices]
  ): Configuration = project.getConfigurations.create(
    configurationName,
    new Action[Configuration]:
      override def execute(configuration: Configuration): Unit =
        configuration.setTransitive   (isTransitive)
        configuration.setCanBeResolved(true)
        configuration.setCanBeDeclared(true)
        configuration.setCanBeConsumed(false)
        configuration.setDescription(description)
        jvmPluginServices.foreach(_.configureAsRuntimeClasspath(configuration))
  )
