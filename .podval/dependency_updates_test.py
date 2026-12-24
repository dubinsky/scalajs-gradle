import importlib.machinery
import importlib.util
import tempfile
import unittest
from pathlib import Path

HOOK = Path(__file__).resolve().parent / "dependency-updates"
LOADER = importlib.machinery.SourceFileLoader("scalajs_dependency_updates", str(HOOK))
SPEC = importlib.util.spec_from_loader(LOADER.name, LOADER)
hook = importlib.util.module_from_spec(SPEC)
LOADER.exec_module(hook)


def write(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")


def report_row(group, name, version, release=None, milestone=None):
    return {
        "group": group,
        "name": name,
        "version": version,
        "available": {"release": release, "milestone": milestone},
    }


def leftover(group, name, current, reason="not on one line"):
    return {"group": group, "name": name, "current": current, "reason": reason}


class HookTest(unittest.TestCase):
    def _tree(self, root: Path) -> None:
        write(root / "gradle.properties", "version_scala = 3.10.1\nversion_node = 26.15.1\n")
        write(
            root / "build.gradle",
            "\n".join(
                [
                    "scala.scalaVersion = version_scala",
                    "dependencies {",
                    '  compileOnly "org.example:node:$version_node"',
                    "}",
                    "",
                ]
            ),
        )
        write(
            root / "src/main/scala/org/podval/tools/backend/VersionsWriter.scala",
            "\n".join(
                [
                    "object VersionsWriter:",
                    '  private val gradleVersion: Version = Version("9.9.4")',
                    '  private val pluginVersion: Version = Version("2.4.0")',
                    "",
                ]
            ),
        )
        write(
            root / "src/main/scala/org/podval/tools/build/ScalaBinaryVersion.scala",
            "\n".join(
                [
                    "object ScalaBinaryVersion:",
                    "  case object Scala3WithScala3Library extends Scala3(",
                    '    versionDefault = Version("3.10.1")',
                    "  )",
                    "  case object Scala3WithScala2Library extends Scala3(",
                    '    versionDefault = Version("3.7.4")',
                    "  )",
                    "  case object Scala2_13 extends Scala2(",
                    '    versionDefault = Version("2.13.18")',
                    "  )",
                    "  case object Scala2_12 extends Scala2(",
                    '    versionDefault = Version("2.12.21")',
                    "  )",
                    "",
                ]
            ),
        )
        write(
            root / "src/main/scala/org/podval/tools/node/NodeInstaller.scala",
            'object NodeInstaller:\n  override def versionDefault: Version = Version("26.15.1")\n',
        )

    def test_version_scala_matches_only_scala3_library_3(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._tree(root)
            report = {
                "outdated": {
                    "dependencies": [
                        report_row("org.scala-lang", "scala3-library_3", "3.10.1", release="3.10.2"),
                        report_row("org.scala-lang", "scala3-library", "3.10.1", release="3.10.9"),
                        report_row("org.scala-lang", "scala-library", "2.13.18", release="2.13.19"),
                        report_row("org.example", "node", "26.15.1", release="26.16.0"),
                    ]
                }
            }
            generic = {
                "not_applied": [
                    leftover("org.scala-lang", "scala3-library_3", "3.10.1"),
                    leftover("org.scala-lang", "scala3-library", "3.10.1"),
                    leftover("org.scala-lang", "scala-library", "2.13.18"),
                    leftover("org.example", "node", "26.15.1"),
                ],
                "gradle_to": "",
                "gradle_from": "9.9.4",
            }
            result = hook.apply_hook(root, report, generic)
            scala = (
                root / "src/main/scala/org/podval/tools/build/ScalaBinaryVersion.scala"
            ).read_text(encoding="utf-8")
            self.assertIn('versionDefault = Version("3.10.2")', scala)
            self.assertIn('versionDefault = Version("3.7.4")', scala)
            self.assertIn('versionDefault = Version("2.13.18")', scala)
            self.assertIn('versionDefault = Version("2.12.21")', scala)
            node = (root / "src/main/scala/org/podval/tools/node/NodeInstaller.scala").read_text(
                encoding="utf-8"
            )
            self.assertIn('Version("26.15.1")', node)
            reasons = {row["name"]: row["reason"] for row in result["not_applied"]}
            self.assertEqual(reasons["scala3-library"], "not on one line")
            self.assertEqual(reasons["scala-library"], "not on one line")
            self.assertEqual(reasons["node"], "not on one line")
            self.assertEqual(result["applied"][0]["name"], "scala3-library_3")
            self.assertTrue(result["scala_script"])
            self.assertEqual(
                result["changed"],
                ["src/main/scala/org/podval/tools/build/ScalaBinaryVersion.scala"],
            )

    def test_gradle_version_literal_not_plugin_version(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._tree(root)
            result = hook.apply_hook(
                root,
                {"outdated": {"dependencies": []}},
                {"not_applied": [], "gradle_to": "9.9.5", "gradle_from": "9.9.4"},
            )
            text = (
                root / "src/main/scala/org/podval/tools/backend/VersionsWriter.scala"
            ).read_text(encoding="utf-8")
            self.assertIn('private val gradleVersion: Version = Version("9.9.5")', text)
            self.assertIn('private val pluginVersion: Version = Version("2.4.0")', text)
            self.assertEqual(result["applied"], [])
            self.assertFalse(result["scala_script"])
            self.assertTrue(result["rewrite"])

    def test_ambiguous_version_literal(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write(root / "gradle.properties", "version_foo = 1.2.3\n")
            write(root / "build.gradle", 'implementation "com.example:foo:$version_foo"\n')
            write(
                root / "src/main/scala/Sample.scala",
                "\n".join(
                    [
                        "object Alpha:",
                        '  versionDefault = Version("1.2.3")',
                        "object Beta:",
                        '  versionDefault = Version("1.2.3")',
                        "",
                    ]
                ),
            )
            original = (root / "src/main/scala/Sample.scala").read_text(encoding="utf-8")
            result = hook.apply_hook(
                root,
                {
                    "outdated": {
                        "dependencies": [
                            report_row("com.example", "foo", "1.2.3", release="1.2.4")
                        ]
                    }
                },
                {
                    "not_applied": [leftover("com.example", "foo", "1.2.3")],
                    "gradle_to": "",
                    "gradle_from": "",
                },
            )
            self.assertEqual(result["not_applied"][0]["reason"], "ambiguous Version literal")
            self.assertEqual((root / "src/main/scala/Sample.scala").read_text(encoding="utf-8"), original)
            self.assertEqual(result["applied"], [])


if __name__ == "__main__":
    unittest.main()
