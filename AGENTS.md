# scalajs-gradle

This repo's gate is `./gradlew check`.
CI runs `./gradlew check`.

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

Master requires a pull request.
Admin enforcement is off, so a direct push can succeed.
That bypass is not how changes land.
