# scalajs-gradle

This repo's gate is `./gradlew check`.
GitHub CI covers that gate with `./gradlew --no-daemon build`.
Do not run `./gradlew check`, `./gradlew build`, or `./gradlew --no-daemon build` locally before opening a draft pull request.
Run targeted local checks and tests while iterating.
A green CI run has taken 21 minutes, and a cold `./gradlew build` takes about 25.
When `./gradlew check` is run locally — a desktop run, or debugging a CI failure — wait 40 minutes.
Block the shell for that whole command.
When the shell timeout is in milliseconds, that is 2400000.
A return at 10 minutes or at 15 minutes is not the result.
If the build is still running, wait again for the remainder of the 40 minutes.
Do not continue until Gradle prints `BUILD SUCCESSFUL` or `BUILD FAILED`.

Nested TestKit builds pass `-Dorg.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=512m`.
The Gradle property `org.podval.tools.test.nestedMaxHeap` replaces the `-Xmx` size.
The environment variable `ORG_PODVAL_TOOLS_TEST_NESTED_MAX_HEAP` supplies that size when the property is absent.
The value is one `-Xmx` size, such as `8g`.
`./gradlew check -Porg.podval.tools.test.nestedMaxHeap=8g` uses that larger heap for a desktop run.
The same property in `gradle.properties` applies to every `./gradlew` run in that checkout.

Version names in `gradle.properties` and in the README attribute block come from
`org.podval.tools.backend.VersionsWriter`.
That object names the Gradle version, the plugin version, the dependency versions, and the test-framework versions (`TestFramework.all`,
plus the Specs2 lines).
`./gradlew writeVersions` runs `VersionsWriter` and writes the two files.
`VersionsWriterTest` fails when the files drift.
Do not hand-edit those lines.
Change the version on the object that owns it, then run `./gradlew writeVersions`.
README install snippets keep `{version-plugin}` so a reader can copy a published plugin version.
A plugin-version change still runs `writeVersions`.
`ScalaBinaryVersion` repeats its `versionDefault` values in `cross-compile-example` `settings.gradle`.
`VersionsWriter` does not write that file.
Update that map in the same commit that changes a `versionDefault`.
The weekly dependency-updates hook reads the latest stable Node.js version from `nodejs.org` and rewrites
`NodeInstaller.versionDefault`.
Resolution-only configurations in `build.gradle` expose the other consumer defaults that this project does not compile.

`cross-compile-example` `./gradlew build` is verification that GitHub CI of this repository does not run.
Do not run it before opening a draft pull request.
Run it right after opening the draft pull request (without waiting for CI or for the user to ask), when that checkout is present.
The change is ready for review only after that build has passed.
Run it from that checkout.
That one build compiles and tests every Scala version in the settings map.
Wait 60 minutes.
Block the shell for that command.
When the shell timeout is in milliseconds, that is 3600000.
A return at 10 minutes or at 15 minutes is not the result.
If the build is still running, wait again until Gradle prints `BUILD SUCCESSFUL` or `BUILD FAILED`.

Master requires a pull request.
Admin enforcement is off, so a direct push can succeed.
That bypass is not how changes land.
