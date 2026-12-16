import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location(
    "play_version", Path(__file__).resolve().parents[1] / "check-play-version.py"
)
play = importlib.util.module_from_spec(spec)
spec.loader.exec_module(play)


class PlayVersionTest(unittest.TestCase):
    def test_highest_code_includes_all_tracks(self):
        tracks = [
            {"releases": [{"versionCodes": ["12", "15"]}]},
            {"releases": [{"versionCodes": ["22"]}]},
        ]
        self.assertEqual(22, play.highest_code(tracks))
        self.assertEqual(0, play.highest_code([]))

    def test_rejects_existing_artifact_and_deletes_temporary_edit(self):
        responses = [
            {"id": "temporary"}, {"tracks": [{"releases": [{"versionCodes": ["7"]}]}]},
            {"bundles": [{"versionCode": 9}]}, {"apks": []}, {},
        ]
        with patch.object(play.sys, "argv", ["check", "9"]), \
             patch.dict(play.os.environ, {"PLAY_SERVICE_ACCOUNT_JSON": "{}"}), \
             patch.object(play, "access_token", return_value="test-token"), \
             patch.object(play, "request", side_effect=responses) as request:
            with self.assertRaises(ValueError):
                play.main()
        self.assertEqual("DELETE", request.call_args.args[1])
        self.assertTrue(request.call_args.args[0].endswith("/temporary"))

    def test_rejects_invalid_code_without_network(self):
        with patch.object(play.sys, "argv", ["check", "0"]), patch.object(play, "request") as request:
            with self.assertRaises(ValueError):
                play.main()
        request.assert_not_called()


if __name__ == "__main__":
    unittest.main()
