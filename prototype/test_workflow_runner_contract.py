from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[1]


class WorkflowRunnerContractTests(unittest.TestCase):
    def test_linux_workflow_has_hosted_default_and_sdk_resolution(self):
        workflow = (ROOT / ".github" / "workflows" / "regression-linux.yml").read_text(encoding="utf-8")
        self.assertIn("runs-on: ${{ vars.SUNDAYROOM_LINUX_RUNNER || 'ubuntu-24.04' }}", workflow)
        self.assertIn("ANDROID_SDK_ROOT", workflow)
        self.assertIn("ANDROID_HOME", workflow)
        self.assertIn("/usr/local/lib/android/sdk", workflow)
        self.assertNotIn("runs-on: [self-hosted, Linux, X64, sundayroom-wsl]", workflow)

    def test_linux_docs_explain_the_override(self):
        for filename in ("docs/Developer-Toolkit.md", "docs/Backlog.md"):
            document = (ROOT / filename).read_text(encoding="utf-8")
            self.assertIn("SUNDAYROOM_LINUX_RUNNER", document)
            self.assertIn("hosted Ubuntu", document)

    def test_windows_android_build_uses_stable_kotlin_compiler_strategy(self):
        workflow = (ROOT / ".github" / "workflows" / "regression.yml").read_text(encoding="utf-8")
        self.assertIn("-Pkotlin.compiler.execution.strategy=in-process", workflow)


if __name__ == "__main__":
    unittest.main()
