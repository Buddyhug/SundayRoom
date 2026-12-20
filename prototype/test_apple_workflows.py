from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[1]


class AppleWorkflowTests(unittest.TestCase):
    def test_apple_workflows_have_a_hosted_default_and_explicit_override(self):
        expected = "runs-on: ${{ vars.SUNDAYROOM_APPLE_RUNNER || 'macos-15' }}"
        for filename in ("apple-tv.yml", "apple-mobile.yml"):
            workflow = (ROOT / ".github" / "workflows" / filename).read_text(encoding="utf-8")
            self.assertIn(expected, workflow)
            self.assertNotIn("[self-hosted, macOS, ARM64, tvos]", workflow)

    def test_apple_docs_explain_the_runner_override(self):
        for filename in ("apple-tv/README.md", "apple-mobile/README.md", "docs/Backlog.md"):
            document = (ROOT / filename).read_text(encoding="utf-8")
            self.assertIn("SUNDAYROOM_APPLE_RUNNER", document)
            self.assertIn("macos-15", document)


if __name__ == "__main__":
    unittest.main()
