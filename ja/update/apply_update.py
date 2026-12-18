"""Apply the Japanese release channel before generic string localization."""
from pathlib import Path
import re

HERE = Path(__file__).resolve().parent


def _once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"Upstream update hook changed: {old!r}")
    return text.replace(old, new, 1)


def apply(root, repo):
    """Install the updater into a clean checkout. Fail on integration drift."""
    if not re.fullmatch(r"[A-Za-z0-9-]+/[A-Za-z0-9_.-]+", repo) or repo.split("/")[1] in {".", ".."}:
        raise ValueError("Expected a GitHub owner/repository")
    base = Path(root) / "android/app/src/main"
    java = base / "java/com/tagtracker/app"
    manifest = (base / "AndroidManifest.xml").read_text(encoding="utf-8")
    for hook in ["android.permission.REQUEST_INSTALL_PACKAGES", "android.permission.POST_NOTIFICATIONS",
                 "${applicationId}.files", "androidx.core.content.FileProvider"]:
        if hook not in manifest:
            raise ValueError(f"Upstream manifest missing {hook}")
    if "UpdateChecker.checkDaily(" not in (java / "PollWorker.java").read_text(encoding="utf-8"):
        raise ValueError("Upstream background update hook changed")

    settings = (java / "SettingsActivity.java").read_text(encoding="utf-8")
    start = settings.index('        heading("7. App updates");')
    end_marker = '            UpdateChecker.check(this, true);\n        });'
    end = settings.index(end_marker, start) + len(end_marker)
    if settings[start:end].count('heading(') != 1 or "TagApp.KEY_AUTO_UPDATE" not in settings[start:end]:
        raise ValueError("Upstream settings layout changed")
    settings = settings[:start] + '''        heading("7. アプリの更新");
        note("1 日に 1 回、起動時またはバックグラウンド処理時に GitHub で日本語版の更新を確認します。"
                + "更新通知をタップすると、変更内容を確認してダウンロードできます。");
        button("今すぐ更新を確認", v -> {
            toast("更新を確認中…");
            UpdateChecker.check(this, true);
        });''' + settings[end:]

    main = (java / "MainActivity.java").read_text(encoding="utf-8")
    if "UpdateChecker.checkDaily(" not in main or "UpdateChecker.check(this, true)" not in main:
        raise ValueError("Upstream foreground update hook changed")
    main = _once(main, '"Check for updates"', '"更新を確認"')
    main = _once(main, '"Checking for updates…"', '"更新を確認中…"')
    main = main.replace("notifies / auto-installs as the user chose.", "only notifies the user.")
    notify = (java / "Notify.java").read_text(encoding="utf-8")
    for old, new in [
        ('"App updates"', '"アプリの更新"'),
        ('"Tells you when a new version of the app is available"', '"日本語版の更新があるときに通知します"'),
        ('"Update available (" + tag + ")"', '"日本語版の更新があります（" + tag + "）"'),
        ('"Tap to update Tag Tracker. Your login and history stay."', '"タップして変更内容を確認し、ダウンロードできます。"'),
    ]:
        notify = _once(notify, old, new)

    source = _once((HERE / "UpdateChecker.java").read_text(encoding="utf-8"), "__JP_REPOSITORY__", repo)
    checks = (HERE / "ReleaseChecks.java").read_text(encoding="utf-8")
    if (java / "ReleaseChecks.java").exists():
        raise ValueError("ReleaseChecks.java already exists. Apply to a clean upstream tree.")
    for name, content in [("UpdateChecker", source), ("ReleaseChecks", checks), ("MainActivity", main),
                          ("Notify", notify), ("SettingsActivity", settings)]:
        (java / f"{name}.java").write_text(content, encoding="utf-8")
