# Changelog
All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/), and this project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [2.7.0] - 2026-12-31
- Document that a dynamic Mac Catalyst library uses `.dylib` and a static one stays `.a`.
- Name Scala Native `outputFile` from the clang target triple recorded from the task `compileOptions`, not from the host OS.
  Remove the link-task input `targetOsName`.
  `outputFileName` now takes that triple in place of the host OS name.
  A `-target` set only in `SCALANATIVE_COMPILE_OPTIONS` can make the linked file's name differ from `outputFile`.
- Parse `TestClassRun` with `java.lang.String` methods and `Integer.parseInt`, and give the worker case classes an explicit `hashCode`,
  so a Scala 2.12 test worker does not call `scala.collection.StringOps` or `MurmurHash3.productHash`.
  Framework lookup initializes only the named framework, and framework package lists are arrays.
  Sort `Files.listDirectories` by name.
  Annotate the Groovy `scalaDependency` and `pluginDependency` closures with `@DelegatesTo`.
- Document the test-filter limits: a method pattern needs a class name, a method exclude drops the class, and
  `Class.succ*` matches a substring.
  Correct the README for the `nodeSetup` stamp, the `copyJs` snippet, `nativeDirectory`, and mixed-project tasks.
- Compile ordinary shared directories such as `scala-common`, inherit the mixed-parent Scala version through a
  lazy convention, and let a build-script `afterEvaluate` set that version.
  `evaluationDependsOnChildren()` requires the parent Scala version to be set before that call.
  Disable `processResources` and `test` on the mixed parent.
  Register backend dependencies before a build-script `afterEvaluate` can resolve `runtimeClasspath`.
  Those dependencies are added lazily from the Scala version and the declared dependencies when a configuration is observed.
  A version change after resolution fails the build.
- Attach IntelliJ shared sources to compile, resource, and sources-jar tasks during configuration, including the test tasks,
  so a shared-only backend is not `NO-SOURCE` and a shared-only change is not `UP-TO-DATE`.
- Pass sorted Scala Native debug source directories, include main sources for `linkTest`, and document that dependency sources jars are not mapped.
- Keep Gradle's dash before a custom jar appendix, map test-failure causes, and show `file:` source locations as filesystem paths.
- Keep Windows path backslashes in Node `arguments`, `--node-arguments`, `--npm-arguments`, and Scala Native `--args`.
  Outside single quotes, a backslash escapes only a quote or whitespace.
  `C:\foo\bar.js` and `\\server\share\file.js` stay intact, and `\\` is no longer collapsed to `\`.
- Download the Node.js `linux-x64-musl` build on Linux x64 musl hosts, including Alpine.
  Other musl architectures fail with a PATH fallback instead of installing a glibc build.
- Look up `node` and `npm` on `PATH` again when `nodeSetup` runs on FreeBSD and unsupported musl,
  including when the configuration-time lookup missed Node or the stored files disappeared.
- Put the resolved Node `bin` directory first on `PATH` for Scala.js `run` and `test`, matching the `node` and `npm` tasks.
- Match dependency artifacts before parsing compound versions, so an unrelated `+` version does not fail Scala Native configuration.
- Look up declared dependencies in extended configurations such as `api`.
- Select the plugin Scala library without depending on ambient classpath order, and recheck the whole library before shared sources attach.
- Track Native clang identity and the linker classpath as cache inputs, and follow the current log level on a configuration-cache hit.
- Write Specs2 and ZIO Test reports under the project's build directory, and log the ZIO framework name without ANSI escapes.
- Fix a Gradle daemon memory leak: store the Scala.js consumer `jsEnv` registry as a project
  extension so it is collected with the project, instead of a static `WeakHashMap` whose values
  retained their `Project` keys.
- Fix test detection and unify exception conversion: align `FingerprintDetector.hashCode` with `Fingerprints.equal`,
  enforce `SubclassFingerprint.requireNoArgConstructor` for non-module classes, null-check ASM `interfaces`,
  keep inherited class-level `@RunWith` above subclass `@Test` methods, pre-index fingerprint detectors by name,
  match only jar file names in `SbtTestFramework.matchesArtifact`, collapse `test/exception/*` into a single
  superclass-walking reflection-based `ExceptionConverter` (handling assertion/assumption/opentest4j/MUnit `null`
  failures properly), and move all 11 test-framework dependencies off `compileOnly` into `versionDefaultOnly`.
- Fix test event lifecycle, concurrency, non-forking `forkEvery`, and `test-retry` handling: keep dots in
  MUnit/JUnit4 test names intact instead of splitting them into bogus nested suites, forward suite-level
  (`@BeforeClass`/`beforeAll`/`SuiteAborted`) failures, report `SKIPPED` and throwable-less `FAILURE` on nested
  single-test tasks, synchronize `EventHandler` and mark `FixRootTestSuiteOutputTestResultProcessor.rootId`
  `@volatile`, skip `RestartEveryNTestDefinitionProcessor` on non-forking runs so `forkEvery > 0` does not
  duplicate ids, apply `TestRetryShieldingTestResultProcessor` before plugin result wrappers, broaden
  `RunTestClass` catch to `LinkageError`, handle throwing/`null` `runner.done()` across all runners, guard
  `TracingTestResultProcessor.failure`, and extract `DelegatingTestResultProcessor` /
  `DelegatingTestDefinitionProcessor`.
- Conduct Node.js `version`, `installRoot`, `systemNode`, and `systemNpm` lazily from `nodeSetup` to downstream
  `NodeProjectTask`s (removing `taskGraph.whenReady`, caching platform detection once per project, and converting
  `NodeTask.getArguments` to a managed Gradle property with quoted argument support); treat blank `node.version` as
  unset; restore the `bin/npx` symlink on Unix; require `canExecute` on Unix and strip quotes on Windows `PATH`
  entries; preserve case-insensitive `Path`/`PATH` keys on Windows; support `x86`/`arm64` arch names; hash
  `package-lock.json` in `NodeSetupStamp`.
- Fix test filter wildcard matching: match leading-wildcard class patterns (`*IntegTest`, `*.SomeClass`,
  `org.foo.*FooTest*`, `excludeTestsMatching '*SlowTest'`) against the actual class name instead of matching
  every class, treat mid-pattern method wildcards (`foo*bar`) and `**` as suite matches instead of literal test
  names, and guard empty class or method inputs.
- **Breaking:** Change `ScalaNativeLinkTask.getOutputFile` (and `ScalaJSLinkTask.getReportTextFile` /
  `getReportBinFile`) from `File` to Gradle `RegularFileProperty`, enabling declarative `flatMap` task wiring
  (for example, `from tasks.named('link').flatMap { it.outputFile }`) and automatic dependency replacement when
  reassigning `run.linkTask = ...`.
- Introduce `TaskOption` and `OptionNamespace` to conduct task conventions lazily without double `afterEvaluate`
  callbacks, consolidate the 12 scalar link-option companions into `ScalaJSOptions` / `ScalaNativeOptions`,
  replace `NonJvmBackend.assignLinkTask` casts with abstract task type members, and move Scala.js consumer
  `jsEnv` tracking off `project.ext` into a per-project registry that unregisters reassigned run tasks.
- Fix concurrency, UTF-8 streaming, and mutation regressions: serialize same-JVM parallel `Installer` locks with a
  per-path `ReentrantLock` before `FileChannel.lock()`, close `HttpClient` and preserve download error causes /
  `InterruptedException`, keep `CallbackOutputStream` buffering across `flush()` chunks until newline or `close()`,
  preserve a mutable `ArrayList` in `ScalaCompiles.ensureParameters`, mark `NodeInstaller` cached platform fields
  `@volatile`, and make `ScalaVersion.Known.equals(Unknown2_13)` return `false` symmetrically.
- Consumer ergonomics: register non-JVM `run` tasks in the `application` group; add `args` / `--args`, `environment`,
  and `workingDir` to `ScalaNativeRunTask.Main`, and `environment` / `nodeArgs` to `ScalaJSRunTask`; list allowed
  values in invalid option errors and mention `scalaBackend.backend` in backend-configuration messages; add
  `scalaBackend.junit4()` and `scalaBackend.includeDom` (default `true`); expose `useSbt { args(...) }` for extra sbt
  test runner arguments; expose lazy `DirectoryProperty` `jsDirectory` on `ScalaJSLinkTask` and share
  `StandardImpl.irFileCache()` across link tasks via a Gradle `BuildService`.
- Avoid eager configuration-time resolution of `pluginClasspath`, `runtimeClasspath`, `scalaCompilerPlugins`, and
  Scala 3.8+ `scala3-library`; configure all `ScalaCompile` tasks lazily via `configureEach`; separate Scala Native
  clang intermediates into `@LocalState` `workDirectory` so `outputFile` / `nativeDirectory` contain only the final
  linked artifact; wire `ScalaJSRunTask` / `ScalaNativeRunTask` link outputs lazily without clobbering shared
  `ScalaJSLinkTask` `jsEnv` checks or invalidating `NoModule` link caches.
- Mixed-project lookup searches direct child projects (`getChildProjects`) and compares project identity, and
  `includeBackendProjects()` skips directories already included under a custom project name.
- `Version` and `ScalaVersion.Known` implement `hashCode` consistent with `equals`, `BackendExtension.testFramework`
  matches framework class names exactly, `Files` uses UTF-8 with `Using.resource`, SLF4J log calls no longer pass
  trailing `null` varargs, and dead code / trivial internal Gradle utility imports were removed.
- `nodeSetup` no longer downloads a Node.js distribution during configuration when `node` and `npm` are already on
  `PATH` and `node.version` is unset; downloads now happen directly over HTTPS inside `nodeSetup` (compatible with
  `RepositoriesMode.FAIL_ON_PROJECT_REPOS` and `PREFER_SETTINGS`) with a file lock and staging directory to serialize
  parallel unpacks.
- Custom `NodeTask` subclasses preserve `arguments.set(...)` across configuration-cache reuse, empty `arguments` no
  longer passes `""` to `node`/`npm`, `NodeProject.node` runs in the project root with `node.bin` on `PATH`, `Os.Aix`
  matches `"AIX"`, and `PathLookup.find` accepts `windows` explicitly.
- `TestFilterPattern` preserves capitalized Scala test names and test names containing `.` after the class segment
  instead of running the entire suite or matching zero classes.
- Failed tests now emit `completed(FAILURE)` immediately after `failure`, nested test suites are explicitly completed
  before their enclosing suite completes, and unknown `-1` sbt event durations are clamped to `0`.
- Test runner robustness: handle `null` `expected`/`obtained` in MUnit comparison failures, avoid unsafe `CompositeId`
  cast in root suite output handling, make `RunTestDefinitionProcessor.stop()` idempotent (with `@volatile stoppedNow`)
  and allow frameworks returning zero or multiple tasks, preserve non-assertion failure details in `SourceMapper`, and
  stream `sourceMappingURL` lookup without crashing when the `.map` file is absent.
- Manually registered non-JVM test tasks (`ScalaJSRunTask.Test` and `ScalaNativeRunTask.Test`) now inherit
  `testsCanNotBeForked = true` so `getMaxParallelForks` clamps to `1`, and `README.adoc` fixes stale `testLink` /
  `dependsOn` references and typos.
- `Runner.CallbackOutputStream` decodes process output as UTF-8 and strips trailing `\r`, `ScalaJSRun.run` closes
  `JSRun` in `finally`, and `ScalaNativeLink.link` uses a link-scoped `Scope` instead of `Scope.forever`.
- JVM test detection inspects method-level annotations, so standard JUnit 4 test classes with `@Test` only on methods
  (including inherited `@Test` methods and `@RunWith` classes with `@Test` methods) are discovered without placing
  `@Test` on the class.
- Mixed-backend version-specific shared roots stay scoped to their own source set (`main` vs `test`), and IntelliJ
  mode attaches child-version shared roots even when the parent Scala version has no version-specific root.
- IntelliJ mode attaches shared test sources and resources to `testSourcesJar` and no longer attaches raw shared
  resources directly to `jar` (or registers `doFirst` twice on archive tasks).
- chore: dependency updates

## [2.6.0] - 2026-12-24

- This repository's `podvalPublish` sets `developerId`, `developerName`, `developerUrl`, and `developerTimezone`
  when the applied conventions plugin has those properties.
  Published `org.podval.conventions` `0.6.0` does not.
- Default Node.js is 26.15.1.
- The weekly dependency-updates hook tracks the latest stable Node.js release from `nodejs.org/dist/index.json`,
  including a new stable major, and rewrites `NodeInstaller.versionDefault`.
  Resolution-only configurations report `scalajs-dom`, `junit-interface`, Specs2 for Scala 2.13, and Scala 2.12/2.13
  so those consumer defaults can move with the same pull request.
- Scala.js `run` and `test` follow `moduleKind` and `useWebAssembly` from the paired link task even when the run or test
  task is configured first.
- A mixed backend that sets its own Scala version compiles only that version's `scala-` and `resources-` roots.
- Scala.js and Scala Native tests run on the Gradle task thread. Framework detection and test execution share one
  test-adapter process, so a Scala Native `test` task starts one `*-debug-test` binary.
- Mixed-backend shared source directories are read with `SourceDirectorySet.getSrcDirs`.
  IntelliJ attaches those directories in `doFirst` without capturing `Project`, so the configuration cache can store the build.
- Scala.js `link` and `linkTest` fail when the paired `run` or `test` uses `jsEnv = 'Node.js+DOM'` and
  `moduleKind` is not `NoModule`. `run` and `test` still reject that combination.
- Two `scala-library` versions on `implementation` fail and name both versions.
  A single library, including two declarations of the same version, is unchanged.
  Classpath lookup still takes the first match: the plugin classpath can contain both Scala 3 and Scala 2.13 libraries.
- FreeBSD does not download a Node.js distribution. `nodejs.org` has no FreeBSD build.
  An unset Node version uses `node` and `npm` on `PATH`. A set version, or a missing `PATH` Node, fails with that reason.
  An unknown CPU is reported as the detected architecture. Bare `arm` maps to `armv7l`.
- A Maven publication whose `artifactId` equals `base.archivesName` uses that name plus the artifact suffix,
  matching the jar.
- Test class display names no longer end with a quote. Forked test definitions use length-prefixed fields, so a
  `--tests` name may contain `---`, `-,-`, or a trailing empty entry.
- Node `node -v` keeps a path with spaces as one argument. An unset Node version walks `PATH` in Java, including
  `node.exe` and `npm.cmd` on Windows.
- Derived Scala.js link defaults and Scala Native `buildTarget` are read after a build-script `afterEvaluate`.
  An empty Scala Native `mainClass` is treated as absent, so `buildTarget` stays `library-dynamic`.
- Mixed-backend layout uses included child projects only. A share directory Gradle never included is ignored.
- Scala Native projects ignore `org.scala-native` artifacts published for a different Scala binary version.
  MUnit 1.3.7 depends on `portable-scala-reflect_native0.5_2.13`, and that POM still pulls Scala Native 0.5.2 libraries for Scala 2.13.
  Scala 3 before 3.8 still keeps `scalalib` for Scala 2.13.
- README uses a live Gradle Plugin Portal badge. Install snippets keep `{version-plugin}`.
- The weekly dependency-updates job can run executable `.podval/dependency-updates`.
  That hook applies leftover report rows whose versions live on Scala owners, then runs
  `writeVersions` and `VersionsWriterTest`.
- Pushing a `v*` tag no longer starts Gradle Plugin Portal publication.
  `publish.yaml` (`workflow_dispatch` on `master`) is the publishing entry.
- An invalid boolean Gradle property or environment variable fails with `Invalid <name> '<value>'.`
  `true` and `false` match in any letter case.
- A Maven publication whose `artifactId` is still the project name uses `base.archivesName` plus the artifact suffix.
  The suffix is omitted when `useArtifactSuffix` is false.
  `base.archivesName` defaults to the project name.
  An `artifactId` set to anything else is unchanged.
- `includeBackendProjects()` names each backend project from its path.
  `:core:js` becomes `core-js`, and the project path is `:core:core-js`.
  The directory name stays `js`, `jvm`, `native`, or `shared`.
  A version-specific `scala-` or `resources-` directory next to a shared `srcDir` is compiled for the matching Scala version.
- Several Scala versions are separate subprojects in one build, gathered into one Central Portal bundle when
  `podvalCentral=true`.
  A single-version project can still select a version with `-PscalaVersion` and a clean build per version.
- Scala.js `optimization = 'Full'` no longer runs the Closure Compiler.
  It uses `Semantics.Defaults.optimized`.
  `minify`, `checkIR`, and `productionMode` default to true for `Full`.
  A value set on the task, a Gradle property, or a `SCALAJS_*` variable still wins.
  `link` and `testLink` take `sourceMap` (default `true`), `checkIR`, `jsHeader` (default empty), and `productionMode`.
  `prettyPrint` has a convention of `false`.
- Scala.js linker options can be set with `-Porg.podval.tools.scalajs.<name>` or a `SCALAJS_*` environment variable.
  The task property wins, then the Gradle property, then the environment variable, then the default.
- Scala Native `optimize` defaults to `true`.
  `link` and `testLink` take `sourceLevelDebugging` (default `false`), `buildTarget`
  (`application`, `library-dynamic`, `library-static`), and `sanitizer`
  (`none`, `address`, `thread`, `undefined`, default `none`).
  `buildTarget` defaults to `application` when the task is a test or `mainClass` is set, and to `library-dynamic`
  otherwise.
  A static library is named with `.a`, or `.lib` on Windows.
  When `sourceLevelDebugging` is true, the link passes `SourceLevelDebuggingConfig.enabled` with the task's
  source directories as custom source roots.
- Scala Native linker options can be set with `-Porg.podval.tools.scalanative.<name>`.
  `SCALANATIVE_MODE`, `SCALANATIVE_LTO`, `SCALANATIVE_GC`, and `SCALANATIVE_OPTIMIZE` still apply.
  The task property wins, then the Gradle property, then one of those environment variables, then the default.
- Vite bundles Scala.js output with the existing tasks.
  `link` with `moduleKind = 'ESModule'` writes `main.js` in `link.JSDirectory` (`build/tmp/link/js` for the task named `link`).
  `node.devModules` installs Vite.
  A task registered as `org.podval.tools.node.NodeTask.NpmRunTask` with `arguments = 'exec vite build'` runs `npm` in the project directory, depends on `nodeSetup`, and splits that string on spaces.
- Assigning `linkTask` on a custom run task selects that link task and makes the run task depend on it.
- Configuration cache. `nodeSetup` resolves the Node distribution during configuration, including the install directory and any node and npm already on `PATH`, and does not use the project
  while the task runs. `run` copies the link outputs instead of retaining the link task. Link and test install the
  linker jars when they run, including when a cached configuration is reused. Scala Native writes the linked binary's
  file name into `binary-path.txt`, and `run` resolves that name beside the file. `idea.active` is read with
  `ProviderFactory.systemProperty`. The test builds pass `--configuration-cache`.
- `nodeSetup` skips `npm install` when `build/node/setup.stamp` matches the resolved Node.js version, the module
  list, and `package.json`, and `node_modules` is present.
  The task still resolves Node.js.
  `clean` removes the stamp.
  Deleting `node_modules` makes the next `nodeSetup` install again.
  An unpinned module stays at the version the last install resolved until the stamp no longer matches.
- Nested TestKit builds pass `-Xmx2g -XX:MaxMetaspaceSize=512m`.
  The Gradle property `org.podval.tools.test.nestedMaxHeap`, or `ORG_PODVAL_TOOLS_TEST_NESTED_MAX_HEAP`
  when that property is absent, replaces the `-Xmx` size.
- `node.devModules` lists development npm packages.
  `nodeSetup` installs them with `npm install --save-dev --save-exact --include=dev`, and installs `node.modules`
  with `npm install --save-prod --save-exact --include=dev`.
  A spec moved from `devModules`, or listed in both, is saved in `dependencies`.
  `--include=dev` is on every install, so `NODE_ENV=production` does not prune `devDependencies`.
  `--save-exact` stores `jsdom@26.1.0` as `26.1.0`.
  The setup stamp includes both lists.
  An empty `devModules` list leaves an existing stamp unchanged.
- Kotlin passes a lambda to `scalaDependency` and `pluginDependency`.
  The lambda returns the `ScalaDependency`, as the Groovy closure does.
- Documentation and messages use plugin id `org.podval.tools.scala`.
  `org.podval.tools.scalajs` remains available.
- Node.js is resolved from `nodejs.org` without clearing the project repositories. The Node repository is removed after that resolution, so repositories declared in settings stay in effect.
- `npm` prepends the Node `bin` directory to `PATH` with the platform path separator.
- A `version` set on a Node task is kept. The `node` extension supplies the value when the task does not set one.
- Scala library jars whose version contains a hyphen, such as `3.8.0-RC1`, are recognized on the classpath.
- `useArtifactSuffix` is inherited from the mixed project when the backend extension is created. The internal flag `org.podval.tools.useArtifactSuffix.inherited` is no longer set.
- A task the build registers with one of this plugin's task classes keeps the group and description the build set.
- A missing Scala plugin extension is reported as a plugin error.
- chore: dependency updates

## [2.5.0] - 2026-12-14

- ZIO Test runs on Scala Native for Scala 2.12 and 2.13.
  ZIO 2.1.28 is built with Scala Native 0.5.13.
- chore: dependency updates

## [2.4.0] - 2026-12-11

- Scala Native `link` and `linkTest` no longer fail with
  `NoClassDefFoundError: org/scalajs/linker/interface/LinkingException` in a build whose only backend is Scala Native.
  Scala Native's own `scala.scalanative.linker.LinkingException`, such as unreachable symbols, is reported as a build
  failure message without a stack trace.
- ZIO Test on Scala Native is limited to Scala 3 until a ZIO release built with Scala Native 0.5.13.
  ZIO 2.1.27 Scala 2 native jars fail to link with that linker.
- Scala.js `link` and `testLink` take `minify` (default `false`), passed to `StandardConfig.withMinify`.
  Full optimization still enables the Closure Compiler when `moduleKind` is not `ESModule`.
  `minify` does not replace that.
- Scala Native `link` and `testLink` take `multithreading` (`detect`, `true`, or `false`; default `detect`),
  `embedResources` (default `false`), `compileOptions`, and `linkingOptions`.
  The option lists default to empty and are appended after the options Scala Native discovers, including
  `SCALANATIVE_COMPILE_OPTIONS` and `SCALANATIVE_LINKING_OPTIONS`.
- Scala 3.8 and newer compiles get `-java-output-version:17` when the `ScalaCompile` task does not already set
  `-release` or `-java-output-version`.
- Link and test no longer call the deprecated Scala.js 1.23 `Report.Module` methods `jsFileName` and `sourceMapName`.
  The entry file name comes from `moduleFileName`.
  The test source map comes from the `//# sourceMappingURL=` line in that JavaScript file.
- dependency updates;

## [2.3.1] - 2026-11-01

- dependency updates;
- Scalaprops 0.12.0 runs on Scala.js and Scala Native.
  Tests are registered with `property("name") = ...`.
- Specs2 5.11.0 is used from Scala 3.9 on.
  Earlier Scala 3 stays on 5.9.1.
  5.11.0 depends on `scala3-library` 3.9.0, and Scala 3.7 cannot read that TASTy.

## [2.3.0] - 2026-10-07

- Project dependencies resolve the same jar file the `jar` task writes.
  The artifact suffix is applied before Gradle freezes that file.
- Gradle 9.8.1.
- A same-project build-script `afterEvaluate` can set `scalaBackend.useArtifactSuffix`.
  A nested `afterEvaluate` that sets it fails configuration because the property is already finalized.
  The 2.0.0 note "An `afterEvaluate` block is too late" and the 2.1.0 note "Set it in the build script body" are stale
  on that point.
  Those released lines are left as written.
- cleanup;

## [2.2.0] - 2026-10-07

- cleanup: CI;
- cleanup!

## [2.1.0] - 2026-10-06

- Scala 3.8 and newer compiles get `-release:17` when the `ScalaCompile` task does not already set `-release` or
  `-java-output-version`.
- `run`, `node`, and `npm` are no longer cacheable.
  `link` and `test` stay cacheable.
- A custom `run` task takes its link task from the `linkTask` property, set at configuration time.
- `scalaBackend.useArtifactSuffix` is finalized on read.
  Set it in the build script body.
- A Scala version that is not `digits.digits.digits` uses the full version in artifact suffixes and in dependency
  notation.
  `3.8.0-RC1` becomes `_3.8.0-RC1` (and `_sjs1_3.8.0-RC1` / `_native0.5_3.8.0-RC1`).
  `scalaBinaryVersion` stays the binary prefix.
- `nodeSetup` installs Node.js and the requested npm modules when it runs.
  `run`, `test`, `node`, and `npm` depend on it.
  `link` does not.
- Settings plugin `org.podval.tools.scala.settings`.
  `scalaBackend.backend` in `settings.gradle` is the default backend.
  The project property `org.podval.tools.backend`, including `-P`, overrides it.
  `scalaBackend.includeBackendProjects()` includes `js`, `jvm`, `native`, `shared`, and partial-share directories under
  projects that are already included.
- Project plugin id `org.podval.tools.scala` is an alias of `org.podval.tools.scalajs`.
- The test class filter follows Gradle's `ClassTestSelectionMatcher` (Gradle 9.8.0).
- cleanup: TODOs;

## [2.0.0] - 2026-10-05
Breaking: the artifact suffix is published by default.

- Maven coordinates include the artifact suffix unless `scalaBackend.useArtifactSuffix` is `false`.
  The main jar, sources jar, javadoc jar, POM `artifactId`, and Gradle Module Metadata use the project name plus the
  suffix (`_3`, `_2.13`, `_2.12`, `_sjs1_3`, `_native0.5_3`, and the other backend and Scala forms).
- Set `scalaBackend.useArtifactSuffix = false` in the build script body to publish and package under the project name
  with no suffix.
  An `afterEvaluate` block is too late.
- `scalaBackend.suffix` is unchanged.
  It is still the dependency-notation suffix and does not follow `useArtifactSuffix`.
- Sources and javadoc jars gain that suffix when the flag is on.
  On Scala.js and Scala Native, classified jars no longer use a `js` or `native` appendix, whether the flag is on or
  off.
- This repository's own publish still applies plugin 1.0.4, which does not rewrite `artifactId`, so the coordinates stay
  `org.podval.tools.scalajs`.
- chore: Scala 3.9.0;
- chore: Scala 3.10.0;
- chore: Gradle 9.7.1;
- chore: Gradle 9.8.0;
- chore: dependency updates;

## [1.0.4] - 2026-08-10
- chore: Scala.js 1.22.0;
  - `experimentalUseWebAssembly` is now `useWebAssembly`;
  - added `useJSPI`;
  - WASM requires `ES2022`;
- chore: Gradle 9.6.0;
- chore: Gradle 9.6.1;
- chore: Gradle 9.7.0;
- chore: Node.js 26.7.0;
- chore: dependency updates;
- chore: handled a couple of suggestions from Grok...;
- cleanup: remove support for obsolete versions of Node.js (< 8);
- cleanup: remove support for the dead PlayWright;

## [1.0.3] - 2026-06-08
- chore: Gradle 9.5.1;
- chore: Scala 3.8.4;
- chore: dependency updates;

## [1.0.2] - 2026-05-06
- chore: dependency updates;
- chore: cleanup;
- chore: Gradle 9.5.0;

## [1.0.1] - 2026-04-13
- chore: dependency updates;
- chore: Gradle 9.4.1;
- chore: Gradle 9.5.0-rc-2;
- chore: Scala 3.8.3;
- chore: Scala Native 0.5.11;
- chore: Scala.js 1.21.0;
- feat: Scala Native and Scala.js support enabled for Weaver Test;
- feat: Scala Native support enabled for Specs2 (on Scala 3);

## [1.0.0] - 2026-03-09

It's been months since:
- new features were requested, planned or added;
- bugs were reported or fixed.

Changes since then were:
- code cleanup;
- dependency updates;
- support for latest Gradle (currently 9.4.0);
- support for Scala 3.8.0 with standard library compiled by Scala 3;
- support for JVM-only options for MUnit 1.2.4.

It's time to declare v1.0.0 :)

## [0.9.19] - 2026-03-01
- chore: Gradle 9.4.0-rc-2;
- chore: Scala 3.8.2;
- chore: dependency updates;
- cleanup;

## [0.9.18] - 2026-02-11
- chore: Gradle 9.4.0-rc-1;
- chore: dependency updates;
- cleanup;

## [0.9.17] - 2026-02-09
- chore: Scala 3.8.1;
- chore: Scala Native 0.5.10;
- chore: Gradle 9.3.1;
- chore: dependency updates;
- cleanup;

## [0.9.16] - 2026-01-20
- feat: Scala 3.8.0;
- feat: Gradle 9.3.0;
- cleanup;

## [0.9.15] - 2026-01-16
- chore: Scala 3.7.4;
- chore: Scala 2.13.18;
- chore: Scala 2.12.21;
- chore: Scala.js 1.20.2;
- chore: Gradle 9.2.1;
- chore: dependency updates;
- cleanup;

## [0.9.14] - 2025-10-30
- chore: Scala 2.13.17;
- chore: Scala Native 0.5.9;
- chore: Gradle 9.2.0;
- chore: dependency updates;
- cleanup;

## [0.9.13] - 2025-10-06
- cleanup: remove failed attempt at supporting Gradle 8;
- chore: Gradle 9.1.0, Gradle 9.2.0-rc-1;
- chore: dependency updates;
- cleanup;

## [0.9.12] - 2025-09-17
- fix: set Node version on the tasks correctly;
- fix: suppress error output when running command like `which`;
- chore: Gradle 9.1.0-rc-4;
- chore: dependency updates;
- cleanup;

## [0.9.11] - 2025-09-11
- feat: include Scala-version-specific resources, not just Scala sources;
- feat: inclusion of Scala-version-specific Scala sources and resources is idempotent and permanent now;
- feat: include Scala-version-specific Scala sources and resources in the mixed project too;
- cleanup;

## [0.9.10] - 2025-09-10
- feat: fully shared code in the mixed project root;
- chore: Scala 3.7.3;
- chore: Gradle 9.1.0-rc-3;
- chore: dependency updates;
- cleanup;

## [0.9.9] - 2025-09-05
- fix: [108](https://github.com/dubinsky/scalajs-gradle/pull/108) from
  [FlorianKirmaier](https://github.com/FlorianKirmaier) - thank you!
- fix: run GitHub workflow on pull requests;

## [0.9.8] - 2025-09-05
- chore: Gradle 9.1.0-rc-2;
- chore: dependency updates;
- cleanup;

## [0.9.7] - 2025-08-14
- feat: support `Hedgehog` test framework on `Scala Native`;
- chore: Gradle 9.1.0-rc-1;
- chore: dependency updates;
- cleanup;

## [0.9.6] - 2025-08-07
- feat: support `Weaver Test` test framework;
- feat: support `Hedgehog` test framework;
- feat: support `AirSpec` test framework;
- feat: support `Scalaprops` test framework;
- chore: dependency updates;
- cleanup;

## [0.9.5] - 2025-08-01
- feat: code shared between _some_ of the backends (partial sharing);
- chore: Scala 3.7.2;
- chore: Gradle 9.0.0;
- chore: dependency updates;
- cleanup;

## [0.9.4] - 2025-07-28
- feat: `jsLink.esVersion`;
- chore: Gradle 9.0.0-rc-4;
- chore: dependency updates;
- cleanup;

## [0.9.3] - 2025-07-21
- feat: `ZIO Test` on `Scala.js` and `Scala Native`;
- chore: dependency updates;
- cleanup;

## [0.9.2] - 2025-07-18
- feat: `specs2` on `ScalaNative`;
- chore: Gradle 9.0.0-rc-3;
- chore: dependency updates;
- cleanup;

## [0.9.1] - 2025-07-11
- chore: Gradle 9.0.0-rc-2;
- chore: dependency updates;
- cleanup;

## [0.9.0] - 2025-07-10
- chore: dependency updates;
- cleanup;

## [0.8.8] - 2025-07-07
- chore: dependency updates;
- cleanup;

## [0.8.7] - 2025-06-18
- chore: Gradle 9.0.0-rc-1;

## [0.8.6] - 2025-06-18
- cleanup: prepare for Gradle 9.0.0-rc-1;

## [0.8.5] - 2025-06-18
- cleanup;

## [0.8.4] - 2025-06-16
- cleanup;
- cleanup: `Version`;
- feat: support WASM for Scala.js;
- feat: select JS environment for Scala.js;
- fix: add Scala Parallel Collections Module dynamically;
- cleanup: `*Dependency*`;

## [0.8.3] - 2025-06-12
- cleanup: package `org.podval.tools.backend`;
- cleanup: package `org.podval.tools.scalaplugin` renamed to `org.podval.tools.backendplugin`;
- fix: project path in `settings-includes.gradle`;
- cleanup: shared sources;
- fix: shared resources;

## [0.8.2] - 2025-06-11
- doc: README update;
- chore: dependency updates;
- cleanup: `scalajsplugin` renamed to `scalaplugin`;
- cleanup: `ScalaJSPlugin` renamed to `BackendPlugin`;
- cleanup: `ScalaBackendExtension` renamed to `BackendExtension`;
- cleanup: removed `TestTask.backend`;
- feat: `BackendExtension` improvements;

## [0.8.1] - 2025-05-28
- feat: Scala version-specific sources;
- feat: Scala version property;
- feat: `ScalaBackendExtension`;
- fix: test interface goes to `testRuntimeOnly`, not `testImplementation` configuration;
- fix: `testScalaCompilerPlugins` configuration;
- fix: no `run` task on JVM;
- chore: dependency updates;
- cleanup: `ScalaVersion` and `ScalaBinaryVersion`; removed `ScalaPlatform`;
- cleanup: `Dependency.Maker` knows its `ScalaBackend`;
- cleanup: `OutputPiper.start(BaseExecSpec)` implemented;
- cleanup: use `abort` for `ScalaNative` too;
- cleanup: very few `Version`s can be `Compound`;
- doc: README update;

## [0.8.0] - 2025-05-23
- cleanup: `TestProject` and `TestProjectWriter`;
- feat: multiple backends in subprojects;
- doc: added usage hints;
- doc: multiple backends documentation;

## [0.7.9] - 2025-05-09 - unpublished
- doc: Scala Native;
- cleanup: use TaskProvider instead of Task more;
- cleanup: `NonJvm`;
- cleanup: `BackendDelegate`;
- cleanup: `GardleNames` and `BackendDelegateBinding`;
- cleanup: `GroupingFunSpec` and `TestProject`;
- cleanup: `scalajs` and `scalanative`;
- dependency updates;
- feat (WIP): multiple backends in the same project;

## [0.7.0] - 2025-05-05
- feat: support for Scala Native;
- cleanup: `BackendDelegate`;
- cleanup: `Version` (Simple, Compound);
- cleanup: `DependencyRequirement`;
- cleanup: `Named`;
- dependency updates;

## [0.6.3] - 2025-04-30
- cleanup: install the default version of Node.js if none is installed locally nor a version to install specified;
- cleanup: `RunTestClassProcessor`;
- cleanup: `FrameworkProvider`;
- cleanup: `ScalaBackend` and `ScalaBackendKind`;
- cleanup: `FrameworkDescriptor`;
- cleanup: `BackendDelegate` and `BackendDelegateKind`;
- doc: `README` improvements;
- dependency updates;
- feat (WIP): support Scala Native;

## [0.6.2] - 2025-04-06
- cleanup: `ScalaJSPlugin` and `BackendDelegate`s;
- cleanup: introduced `Running`;
- cleanup: introduced `FrameworkProvider`;
- cleanup: `RunTestClassProcessor`;
- dependency updates;
- doc: `README` improvements;

## [0.6.1] - 2025-03-31
- fix: running test cases of the nested test suites on ScalaTest;
- fix: attribute test cases to the correct test classes;
- test: added `NestedSuitesTest` for testing of the nested test suite support;
- doc: Nested Test Suites, Credits, etc.
- cleanup: `RunTestClassProcessor`;
- dependency updates;
- WIP: mixing JVM and Scala.js;

## [0.6.0] - 2025-03-25
- fix: remaining Scala 2.12 incompatibilities;
- feat: classfile-based test detection (including JUnit4 for Scala.js);
- cleanup: removed analysis-based test detection;
- feat: dry run support;
- cleanup: TODOs;
- cleanup: `test.filter`;
- cleanup: `test.environment`;
- cleanup: `scalajsplugin`;
- cleanup: `TestEnvironment`;
- cleanup: logging;
- cleanup: notes;
- build: GitHub CI workflows;
- doc: README notes cleanup;

## [0.5.1] - 2025-03-13
- feat: support Scala.js JUnit4 on Scala 2;
- feat: support filtering multiple specific tests in a class;
- doc: test filtering;
- cleanup: underlying test framework;
- cleanup: ScalaJSPlugin.Delegate;
- cleanup: test filtering;
- cleanup: test detection;
- cleanup: taskdef;
- cleanup: RunningTestClassProcessor;
- chore: dependency updates;

## [0.5.0] - 2025-02-28
- feat: support JUnit4 Scala.js framework;
- feat: test tagging for JUnit4;
- feat: test tagging for MUnit;
- feat: test tagging for ScalaTest;
- feat: test tagging for specs2;
- feat: test tagging for ZIO Test;
- feat: support test tag inclusions;
- feat: support JUnit4 assumptions;
- feat: running tests on Scala 2.13 JVM and JS;
- feat: running tests on Scala 2.12 JVM and JS;
- doc: documented test framework dependencies;
- doc: documented test framework test tagging;
- cleanup: ScalaOnlyTest re-absorbed and removed;
- cleanup: ScalaPlatform;
- cleanup: Dependency.Maker;
- cleanup: OptionStyle;
- cleanup: FrameworkDescriptor;
- cleanup: Scala.js actions;
- cleanup: braces;
- cleanup: documentation;
- cleanup: `testing` package (renamed `test`);
- chore: dependency updates;

## [0.4.16] - 2025-02-02
- chore: cleanup;
- chore: dependency updates;
- chore: Scala.js dependency update;
- chore: moved `build`, `node` and `platform` packages and some utility classes back here from OpenTorah: the classes
  are only used here; if need be, I can package them into an artifact and publish them from here...
- cleanup: apply DependencyRequirement to configuration only, not to classpath, so not force resolution of the
  configurations!
- cleanup: split Scala.js dependencies;
- cleanup: add Scala.js dependencies to the plugin classpath in the plugin itself, not in the LinkTask;
- cleanup: add Zinc dependencies to the plugin classpath in the plugin itself, not in the TestTask;
- cleanup: no need to delay calculation of `analysisFile`;
- cleanup: ScalaJSTask.scalaJs;
- cleanup: set LinkTask.runtimeClassPath in the plugin to eliminate a `Task.getProject` call during task execution - the
  last such call!
- chore: Gradle update;
- cleanup: Node setup;
- cleanup: split the plugin class into `ScalaDelegate` and `ScalaJSDelegate`;
- cleanup: Gradle;
- doc: converted `README` from MarkDown to AsciiDoc;
- doc: refreshed `README`;
- doc: patch `README` with version attributes programmatically;
- build: set dependency versions from properties in `gradle.properties` written programmatically;
- build: `ScalaOnlyTest` now writes the `test-projects/scala-only` project instead of using prepared one;
- cleanup: org.podval.tools.testing.Sbt;
- cleanup: org.podval.tools.build.ScalaLibrary;
- cleanup: ScalaJS;
- cleanup: split out core Scala.js support;
- cleanup: *Dependency*;
- chore: updated Gradle Plugin Publishing Plugin to a just released version without Task.getProject() during execution;

## [0.4.15] - 2025-01-17
- cleanup: minor cleanup
- chore: minor dependency updates
- fix: eliminated calls to Task.getProject() during task execution
- chore: Scala.js dependency update;
- ZioTest dependency update;
- cleanup: changed deprecated `org.junit.Assert.assertThat` to `org.hamcrest.MatcherAssert.assertThat`;
- re-use Gradle's `JUnitOptions` as our TestFrameworkOptions (see the code for the reasons); as a result:
- `useSbt` block now uses `includeCategories`/`excludeCategories` instead of `includeTags`/`excludeTags`
- fix: eliminated calls to Project.afterEvaluate() in Gradle Tasks
- chore: Java 21
- chore: Scala 3.6.3
- chore: latest OpenTorah with Gradle cleanup

## [0.4.14] - 2025-01-07
- fix: OS detection fails in macOS https://github.com/opentorah/opentorah/issues/341

## [0.4.13] - 2024-12-22
- chore: Gradle 8.12 adjustments and forced update to sbt/zinc
- chore: update ScalaJS
- chore: update test framework versions
- chore: update Scala to 3.6.2
- chore: latest OpenTorah

## [0.4.12] - 2024-06-25
- chore: update test framework versions
- chore: Gradle 8.9 adjustments

## [0.4.11] - 2024-06-02
- chore: Gradle 8.4 adjustments
- chore: update test framework versions
- chore: update ScalaJs
- chore: update Scala to 3.4.2
- chore: update Scala version used in tests (some frameworks require it)
- chore: Gradle 8.7 adjustments
- chore: Gradle 8.8
- chore: tracking OpenTorah Dependency changes

## [0.4.10] - 2023-12-12
- chore: tracking OpenTorah Dependency changes
- chore: dependency updates
- chore: Gradle 8.3 adjustments

## [0.4.9] - 2023-05-31
- tests: better test testing infrastructure
- cleanup: ScalaJS tutorial and frameworks test projects are now written by the testing infrastructure
- chore: Scala 3.3.0
- chore: ScalaTest 3.2.16
- chore: ScalaJS 1.13.1
- chore: Gradle 8.1.1
- chore: tracking OpenTorah Node changes

## [0.4.8] - 2023-03-20
- feat: `node` extension
- feat: `node` and `npm` tasks
- feat: auto-install `NodeJS`
- feat: initialize Node project and install modules
- feat: `ZIO Test` support
- fix: running single test method needs to be wrapped in the implied suite
- fix: explicit `selectorsEqual()`
- fix: `FixUpRootTestOutputTestResultProcessor`
- test: tests for the assorted frameworks on ScalaJS
- cleanup: all ScalaJS code is in the `ScalaJS` subclasses
- cleanup: unfolded `TaskDefEx` into `TestClassProcessor`
- chore: latest `opentorah-util`

## [0.4.7] - 2023-03-13
- fix: do not specify success for the overall task completion in `TestClassProcessor.run()`
- fix: remove class name prefix from the test method names returned by `JUnit4` and `MUnit`
- fix: do not use `event.fullyQualifiedName` and `event.fingerprint`, lest Gradle interpret methods as classes
- feat: explicit `TestEnvironment.loadFrameworks(testClassPath)`
- feat: made running of the frameworks possible during test detection
- feat: made running Scala tests without forking possible
- cleanup: replaced `sbt.IO` calls
- cleanup: minimized classpath expansion
- cleanup: `TestClass` vs `TaskDefTestSpec`
- cleanup: dissolved `TaskDefTest`
- cleanup: updated to the latest Gradle's `DefaultTestExecuter`
- cleanup: processing test files one-by-one in the `TestFrameworkDetector`
- cleanup: delay some parameters of the `TestFramework`

## [0.4.6] - 2023-03-07
- build: automated test-projects tests
- fix: set `NODE_PATH` to point to `node_module` under the project root so that ScalaJS tests run
- feat: introduced `TestTask.useSbt` amd moved include/exclude tags into the `TestFrameworkOptions` closure
- cleanup: add `test-interface` to the `testImplementation` configuration when running plain Scala; then, there is no
  need to add the jar in the `TestFramework`'s `Action`
- cleanup: package structure
- cleanup: set test ids in the `TestClassProcessor`; use a placeholder for `rootTestSuiteId` and fix it up in
  `FixUpRootTestOutputTestResultProcessor`
- cleanup: switched from serializers to writers: deleted all serializers, serializer registry,
  `ForkingTestClassProcessor` and `TestWorker`
- cleanup: `AnalysisDetector`/`TestClass`
- cleanup: `sbt` configuration removed; `zinc` is used instead
- feat: ZIOTest
- feat: converting framework-specific exceptions to TestFailures
- chore: Gradle 8.0.2 and its DefaultTestExecuter

## [0.4.5] - 2023-02-26
- change: removed `groupByFramework` as not feasible
- chore: update ScalaJS DOM library
- fix: handle parentId for the nested tasks correctly (ScalaCheck uses them)
- cleanup: no TestStartEvent.parentId
- cleanup: no TaskDefTest.parentId
- cleanup: get rootTestSuiteId to the TestClassProcessor
- cleanup: all test ids are composite of any length, not just 2 as Gradle's serializer does
- cleanup: replicated all TestEventSerializer's serializers - but with my id serializer
- cleanup: no disambiguation needed in the TestSerializerRegistry
- cleanup: packaged proxying of the test events in the non-forking scenario into SingleThreadingTestResultProcessor
- cleanup: introduced TestFramework
- cleanup: packaged TestScanner as a TestFrameworkDetector
- cleanup: use Gradle's DefaultTest[Class|Method]Descriptor in test events instead of TaskDefTest
- cleanup: use Gradle's TestMainAction and WorkerTestClassProcessor
- cleanup: boiled down the differences between Gradle's ForkingTestClassProcessor and mine to overridable methods
- cleanup: boiled down the differences between Gradle's TestWorker and mine to overridable methods
- cleanup: boiled down the differences between Gradle's DefaultTestExecuter and mine to overridable methods
- cleanup: tested with the modified Gradle

## [0.4.4] - 2023-02-19
- fix: "Could not dispatch message" caused by the presence of a test classes with no tests in them
- cleanup: ForkingTestClassProcessor
- fix: tests fail to terminate when parallelized caused by the missing `TestFailureSerializer`
- feat: take Gradle log level into account when processing test output
- cleanup: consolidated test output processing in TestClassProcessor
- cleanup: factored out FrameworkRuns
- cleanup: removed TestResultProcessorEx
- chore: Gradle 8.0.1

## [0.4.3] - 2023-01-28
- chore: latest Gradle plugin publishing plugin
- chore: dependency updates

## [0.4.2] - 2022-12-19
- chore: Gradle 7.6 compatibility
- chore: update to the latest Scala, ScalaJS, ScalaTest, ScalaCheck, sbt

## [0.4.1] - 2022-09-15
- chore: dependency updates
- bug: fixed a Gradle issue with ModuleInitializers
- docs: documented Node.js version compatibility

## [0.3.0] - 2022-08-14
- chore: cleanup
- feat: run Scala-only tests in parallel
- feat: added groupByFramework option to the test task
- feat: support ScalaCheck
- feat: support uTest
- feat: support specs2
- feat: support MUnit
- feat: support JUnit4
- build: use the plugin for plugin tests

Release theme: forking

To make serialization work, my own:
- TestSerializerRegistry
- ForkingTestClassProcessor
- WorkerTestClassProcessor
- TestWorker.

ScalaCheck *does* produce nested tasks - adjusted TestClassProcessor to handle them.

## [0.2.0] - 2022-07-31
- feat: Scala 2.12 support
- feat: report ignored tests
- wip: running tests in parallel
- refactor: package test functionality using Gradle test-related classes
- wip: test filtering
- refactor: use sbt Selectors in filtering tests
- wip: filtering suites based on tags
- test: move test projects into `test-projects`
- chore: latest Gradle, Zinc, OpenTorah, ScalaTest etc.

## [0.1.0] - 2022-07-18
- testing integrated with Gradle;
- testing integrated with IntelliJ Idea;
- running sbt test frameworks without ScalaJS;
- working on test filtering;
- latest Gradle, Zinc and OpenTorah;

**BREAKING CHANGES:**
- no more extension;
- task names changed;

## [0.0.4] - 2022-07-03
- ScalaJS tutorial for both Scala 2 and Scala 3;
- add correct dependencies and configuration for both Scala 3 and Scala 2;
- using zinc configured by the Scala plugin;
- using ScalaJS dependencies dynamically;
- working on Gradle-ifying test listening;
- source-map test failure messages;

## [0.0.3] - 2022-06-26
- serializing/deserializing linking report;
- verifying that the 'main' module exists before running and testing;
- moving towards using Gradle testing classes;
- add dependencies and Scala compiler options needed for ScalaJS;
 
## [0.0.2] - 2022-06-21
- running the linked code;
- running tests;

**BREAKING CHANGES:**
- task names changed
- configuration property `scalajs.outputDirectory` removed

Plugin:
- split plugin classes;
- stage configuration;
- distinct output directories for main/test, fast/full optimization;
- write linker report to disk;
- tasks for linking of the test code;
- depend on opentorah-util;
- depend on org.scala-js:scalajs-env-jsdom-nodejs for running on Node;
- tasks for running the JavaScript code on Node;
- dependencies and Gradle updated;

Testing ScalaJS:
- depend on org.scala-js:scalajs-sbt-test-adapter;
- depend on org.scala-sbt:test-interface;
- depend on org.scala-sbt:compiler-interface;
- depend on org.scala-sbt:zinc (persist, core, apiinfo);
- glue code inspired by a few classes from sbt (org.scala-sbt.testing, org.scala-sbt.actions);
- tasks for testing;

ScalaJS tutorial:
- added sbt-based project based on it;
- updated its dependencies;
- switched to Scala 3;
- switched to ScalaTest;
- added Gradle setup to it, using the plugin via composite build;
- depend on org.scala-js:scalajs-dom_sjs1;
- depend on org.scalatest:scalatest_sjs1 for tests;
- depend on org.scala-js:scalajs-test-bridge (something the plugin should add automatically);

## [0.0.1] - 2022-05-12
- first release;
- basic functionality (ScalaJS linker);
