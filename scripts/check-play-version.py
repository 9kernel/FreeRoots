#!/usr/bin/env python3
"""Check a Play version and optionally select the latest live release track."""
import base64
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.parse
import urllib.error
import urllib.request


def encoded(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def request(url, method="GET", data=None, token=None, content_type="application/json"):
    headers = {"Content-Type": content_type}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=30) as response:
        body = response.read()
        return json.loads(body) if body else {}


def access_token(credentials):
    now = int(time.time())
    header = encoded(b'{"alg":"RS256","typ":"JWT"}')
    claims = encoded(json.dumps({
        "iss": credentials["client_email"], "scope": "https://www.googleapis.com/auth/androidpublisher",
        "aud": "https://oauth2.googleapis.com/token", "iat": now, "exp": now + 3600
    }, separators=(",", ":")).encode())
    message = (header + "." + claims).encode()
    with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8") as key:
        key.write(credentials["private_key"])
        key.flush()
        signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", key.name],
                                   input=message, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, check=True).stdout
    assertion = message.decode() + "." + encoded(signature)
    body = urllib.parse.urlencode({"grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
                                   "assertion": assertion}).encode()
    return request("https://oauth2.googleapis.com/token", "POST", body,
                   content_type="application/x-www-form-urlencoded")["access_token"]


def highest_code(tracks):
    return max((int(code) for track in tracks for release in track.get("releases", [])
                for code in release.get("versionCodes", [])), default=0)


def select_track(tracks, summaries):
    """Select only a fully published, non-staged track. Fail closed on ambiguity."""
    for name in ("production", "alpha"):
        releases = [release for track in tracks if track.get("track") == name
                    for release in track.get("releases", [])]
        states = summaries.get(name, [])
        if not releases and not states:
            continue
        if not releases or not states:
            return None, f"{name} has inconsistent release information"
        if any(item.get("releaseLifecycleState") != "RELEASE_LIFECYCLE_STATE_PUBLISHED"
               for item in states):
            return None, f"{name} has a release awaiting action or review"
        if any(release.get("status") != "completed" for release in releases):
            return None, f"{name} has a draft, staged or halted release"
        published = {int(artifact["versionCode"]) for item in states
                     for artifact in item.get("activeArtifacts", []) if "versionCode" in artifact}
        if not published or any(not release.get("versionCodes") or
                                not {int(code) for code in release["versionCodes"]} <= published
                                for release in releases):
            return None, f"{name} has unconfirmed published artifacts"
        return name, f"{name} is fully published"
    return None, "no fully published closed or production track exists"


def release_summaries(tracks, token):
    base = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/org.freeroots.app/tracks/"
    summaries = {}
    for name in ("production", "alpha"):
        try:
            summaries[name] = request(base + name + "/releases", token=token).get("releases", [])
        except urllib.error.HTTPError as error:
            empty_track = not any(track.get("track") == name and track.get("releases") for track in tracks)
            if error.code != 404 or not empty_track:
                raise
            summaries[name] = []
    return summaries


def main():
    if len(sys.argv) not in (2, 3) or (len(sys.argv) == 3 and sys.argv[2] != "--select-active"):
        raise ValueError("Expected a version code and optional --select-active")
    code = int(sys.argv[1])
    if not 1 <= code <= 2_100_000_000:
        raise ValueError("Invalid version code")
    credentials = json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"])
    token = access_token(credentials)
    base = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/org.freeroots.app/edits"
    edit = request(base, "POST", b"{}", token)["id"]
    selected = None
    try:
        tracks = request(base + "/" + urllib.parse.quote(edit, safe="") + "/tracks", token=token).get("tracks", [])
        if len(sys.argv) == 3:
            selected, reason = select_track(tracks, release_summaries(tracks, token))
            print("Play routing: " + reason, file=sys.stderr)
            if selected is None:
                return
        edit_url = base + "/" + urllib.parse.quote(edit, safe="")
        bundles = request(edit_url + "/bundles", token=token).get("bundles", [])
        apks = request(edit_url + "/apks", token=token).get("apks", [])
        used = max([highest_code(tracks)] + [int(item["versionCode"]) for item in bundles + apks])
        if code <= used:
            raise ValueError("Version code does not exceed existing Play artifacts")
    finally:
        request(base + "/" + urllib.parse.quote(edit, safe=""), "DELETE", token=token)
    if len(sys.argv) == 3:
        print(selected)
    else:
        print("Candidate version exceeds existing Play tracks and artifacts.")


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        # API responses and credential contents can contain sensitive values.
        print("Play version verification failed: " + type(error).__name__, file=sys.stderr)
        sys.exit(1)
