#!/usr/bin/env python3

import html
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

BRANCH = "welcome"
WELCOME_FILE = Path("welcome.json")

def run(*args: str) -> str:
    result = subprocess.run(
        args,
        check=True,
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    return result.stdout.strip()

def github_get(url: str, token: str) -> dict:
    request = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "Authorization": f"Bearer {token}",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "GStore-welcome-updater",
        },
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)

def markdown_to_html(text: str) -> str:
    """Use Python-Markdown when installed; otherwise preserve readable formatting."""
    try:
        import markdown  # type: ignore
        return markdown.markdown(text, extensions=["extra", "sane_lists"])
    except ImportError:
        escaped = html.escape(text.strip())
        return "<p>" + escaped.replace("\r\n", "\n").replace("\n", "<br>\n") + "</p>"

def build_content(version: str, release_body: str) -> str:
    release_html = markdown_to_html(release_body) if release_body.strip() else "<p>No release notes provided.</p>"
    return (
        "<p><b>Important Notice</b></p>"
        "<p>Always use the latest version of GStore to get the newest features, improvements, "
        "bug fixes, and compatibility updates. Older versions may not work as expected.</p>"
        "<br><p><b>Support</b></p>"
        "<p>If you find this build useful, you can support its development and help keep the project alive.</p>"
        "<p>• <a href='https://ko-fi.com/kangrio'>ko-fi.com/kangrio</a></p>"
        "<br><p><b>Latest Release: "
        + html.escape(version)
        + "</b></p><br>"
        + release_html
    )

def main() -> None:
    repo = os.getenv("GITHUB_REPOSITORY")
    token = os.getenv("GITHUB_TOKEN") or os.getenv("GH_TOKEN")
    if not repo or not token:
        raise SystemExit("GITHUB_REPOSITORY and GITHUB_TOKEN (or GH_TOKEN) are required.")

    # Fetch and check out the target branch.
    run("git", "fetch", "origin", BRANCH)
    run("git", "checkout", "-B", BRANCH, f"origin/{BRANCH}")
    run("git", "pull", "--ff-only", "origin", BRANCH)

    release = github_get(f"https://api.github.com/repos/{repo}/releases/latest", token)
    version = release.get("tag_name") or release.get("name") or "Unknown"
    release_body = release.get("body") or ""

    if not WELCOME_FILE.is_file():
        raise SystemExit(f"Welcome JSON file not found: {WELCOME_FILE}")

    data = json.loads(WELCOME_FILE.read_text(encoding="utf-8"))
    new_content = build_content(version, release_body)

    if data.get("content") == new_content:
        print("Welcome content is already up to date; no commit needed.")
        return

    data["updateTs"] = int(time.time())
    data["content"] = new_content
    WELCOME_FILE.write_text(
        json.dumps(data, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    run("git", "config", "--local", "user.name", "github-actions[bot]")
    run("git", "config", "--local", "user.email", "41898282+github-actions[bot]@users.noreply.github.com")
    run("git", "add", str(WELCOME_FILE))
    changed = subprocess.run(
        ["git", "diff", "--cached", "--quiet"],
        check=False,
    ).returncode != 0

    if not changed:
        print("No changes to commit.")
        return

    run("git", "commit", "-m", f"chore: update welcome content for {version}")
    run("git", "push", "origin", BRANCH)
    print(f"Updated {WELCOME_FILE} with release {version}.")


if __name__ == "__main__":
    try:
        main()
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")
        print(f"GitHub API error ({error.code}): {detail}", file=sys.stderr)
        raise
