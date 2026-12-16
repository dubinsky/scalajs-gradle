# scalajs-gradle

This repo's gate is `./gradlew check`.
CI runs `./gradlew check`.
A green CI run has taken 21 minutes, and a cold `./gradlew build` takes about 25.
Wait 40 minutes for `./gradlew check`.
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
`VersionsWriter.main` writes the two files.
There is no Gradle task for it.
`VersionsWriterTest` fails when the files drift.
Do not hand-edit those lines.
Change the version on the object that owns it, then run `VersionsWriter`.
`ScalaBinaryVersion` repeats its `versionDefault` values in `cross-compile-example/bin/check-scala-versions`.
`VersionsWriter` does not write that script.
Update the script in the same commit.

A change here is not done until `cross-compile-example` has run `./bin/check-scala-versions`, when that checkout is
present.
Run it from that checkout.
The script runs `./gradlew clean build` once per Scala version, four times, and each pass cleans.
A CI run of one such build is about 7 to 9 minutes.
Wait 30 minutes for each pass.
When the shell timeout is in milliseconds, that is 1800000 for that pass.
Do not wrap the script in one 15-minute shell cap.

Master requires a pull request.
Admin enforcement is off, so a direct push can succeed.
That bypass is not how changes land.
