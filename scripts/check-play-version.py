#!/usr/bin/env python3
"""Check a candidate version against current Play tracks without uploading a bundle."""
import base64
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.parse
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


def main():
    code = int(sys.argv[1])
    if not 1 <= code <= 2_100_000_000:
        raise ValueError("Invalid version code")
    credentials = json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"])
    token = access_token(credentials)
    base = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/org.freeroots.app/edits"
    edit = request(base, "POST", b"{}", token)["id"]
    try:
        tracks = request(base + "/" + urllib.parse.quote(edit, safe="") + "/tracks", token=token).get("tracks", [])
        edit_url = base + "/" + urllib.parse.quote(edit, safe="")
        bundles = request(edit_url + "/bundles", token=token).get("bundles", [])
        apks = request(edit_url + "/apks", token=token).get("apks", [])
        used = max([highest_code(tracks)] + [int(item["versionCode"]) for item in bundles + apks])
        if code <= used:
            raise ValueError("Version code does not exceed existing Play artifacts")
    finally:
        request(base + "/" + urllib.parse.quote(edit, safe=""), "DELETE", token=token)
    print("Candidate version exceeds existing Play tracks and artifacts.")


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        # API responses and credential contents can contain sensitive values.
        print("Play version verification failed: " + type(error).__name__, file=sys.stderr)
        sys.exit(1)
