import importlib.util
import contextlib
import io
from pathlib import Path
import unittest
import urllib.error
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

    @staticmethod
    def release(name, code, status="completed"):
        return {"track": name, "releases": [{"versionCodes": [str(code)], "status": status}]}

    @staticmethod
    def summary(code, state="PUBLISHED"):
        return {"releaseLifecycleState": "RELEASE_LIFECYCLE_STATE_" + state,
                "activeArtifacts": [{"versionCode": code}]}

    def test_selects_closed_then_production_only_when_published(self):
        alpha = self.release("alpha", 15)
        production = self.release("production", 20)
        summaries = {"alpha": [self.summary(15)], "production": []}
        self.assertEqual("alpha", play.select_track([alpha], summaries)[0])
        summaries["production"] = [self.summary(20)]
        self.assertEqual("production", play.select_track([alpha, production], summaries)[0])

    def test_never_bootstraps_or_falls_back_while_production_is_pending(self):
        alpha = self.release("alpha", 15)
        for state in ("DRAFT", "NOT_SENT_FOR_REVIEW", "IN_REVIEW", "APPROVED_NOT_PUBLISHED", "NOT_APPROVED"):
            with self.subTest(state=state):
                summaries = {"alpha": [self.summary(15)], "production": [self.summary(20, state)]}
                self.assertIsNone(play.select_track([alpha, self.release("production", 20, "draft")], summaries)[0])
        self.assertIsNone(play.select_track([self.release("alpha", 15, "draft")],
                                            {"alpha": [self.summary(15, "DRAFT")]})[0])
        self.assertIsNone(play.select_track([], {})[0])

    def test_skips_staged_halted_and_unconfirmed_releases(self):
        for status in ("inProgress", "halted", "draft", "statusUnspecified"):
            with self.subTest(status=status):
                self.assertIsNone(play.select_track([self.release("production", 20, status)],
                                                    {"production": [self.summary(20)]})[0])
        self.assertIsNone(play.select_track([self.release("alpha", 15)],
                                            {"alpha": [self.summary(14)]})[0])

    def test_skips_upload_check_and_deletes_edit_when_no_live_track(self):
        responses = [{"id": "temporary"}, {"tracks": [self.release("alpha", 15, "draft")]},
                     {}, {"releases": [self.summary(15, "DRAFT")]}, {}]
        with patch.object(play.sys, "argv", ["check", "16", "--select-active"]), \
             patch.dict(play.os.environ, {"PLAY_SERVICE_ACCOUNT_JSON": "{}"}), \
             patch.object(play, "access_token", return_value="test-token"), \
             patch.object(play, "request", side_effect=responses) as request, \
             contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            play.main()
        self.assertEqual("DELETE", request.call_args.args[1])
        self.assertEqual(5, request.call_count)

    def test_selects_track_only_after_version_check(self):
        responses = [{"id": "temporary"}, {"tracks": [self.release("alpha", 15)]},
                     {}, {"releases": [self.summary(15)]}, {"bundles": [{"versionCode": 15}]},
                     {"apks": []}, {}]
        output = io.StringIO()
        with patch.object(play.sys, "argv", ["check", "16", "--select-active"]), \
             patch.dict(play.os.environ, {"PLAY_SERVICE_ACCOUNT_JSON": "{}"}), \
             patch.object(play, "access_token", return_value="test-token"), \
             patch.object(play, "request", side_effect=responses), \
             contextlib.redirect_stdout(output), contextlib.redirect_stderr(io.StringIO()):
            play.main()
        self.assertEqual("alpha", output.getvalue().strip())

    def test_only_missing_empty_tracks_may_return_404(self):
        missing = urllib.error.HTTPError("", 404, "not found", {}, None)
        with patch.object(play, "request", side_effect=[missing, {}]):
            self.assertEqual({"production": [], "alpha": []}, play.release_summaries([], "token"))
        with patch.object(play, "request", side_effect=missing):
            with self.assertRaises(urllib.error.HTTPError):
                play.release_summaries([self.release("production", 20)], "token")
        forbidden = urllib.error.HTTPError("", 403, "forbidden", {}, None)
        with patch.object(play, "request", side_effect=forbidden):
            with self.assertRaises(urllib.error.HTTPError):
                play.release_summaries([], "token")


if __name__ == "__main__":
    unittest.main()
