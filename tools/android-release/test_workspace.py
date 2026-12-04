import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from workspace import create_workspace, module_dependencies


class WorkspaceTest(unittest.TestCase):
    def test_module_dependencies_include_qualified_entries(self):
        module = """
dependencies:
  - //core/editing: exported
  - //render # Shared renderer
  - org.example:library:1.0
dependencies@android:
  - //player/playerKit
"""
        self.assertEqual(module_dependencies(module), {"core/editing", "render", "player/playerKit"})

    def test_failed_preparation_allows_retry_at_the_same_destination(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            game = root / "game.json"
            icon = root / "icon.png"
            game.write_text("{}", encoding="utf-8")
            icon.write_bytes(b"icon")
            output = root / "release"
            arguments = (output, game, icon, "dev.spawnkit.workspace.test", "Test Game", 1, "1.0", "HEAD")

            with patch("workspace.prepare_release", side_effect=subprocess.CalledProcessError(1, "kotlin")) as prepare:
                with self.assertRaises(subprocess.CalledProcessError):
                    create_workspace(*arguments)
                failed_workspace, = prepare.call_args.args

            self.assertFalse(output.exists())
            self.assertFalse(failed_workspace.exists())

            def prepare_game(candidate):
                self.assertFalse(output.exists())
                compiled_game = candidate / "build/tasks/prepare/spawnkit/game.spawnkit.json"
                compiled_game.parent.mkdir(parents=True)
                compiled_game.write_bytes(game.read_bytes())

            with patch("workspace.prepare_release", side_effect=prepare_game):
                create_workspace(*arguments)

            self.assertEqual((output / "build/tasks/prepare/spawnkit/game.spawnkit.json").read_bytes(), game.read_bytes())
