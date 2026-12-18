"""Construct a localized source commit in an isolated, read-only GitHub Actions job."""
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import urllib.error
import urllib.request

from localize import render
from translate import translate, validate

CONTROL = Path(__file__).resolve().parents[1]
UPSTREAM = "https://github.com/Shekh-Muhsen/tag-tracker.git"
ORIGIN = "neco222/tag-tracker.JP"
BUILD_JSON = "ja/build.json"
CACHE = "ja/cache.json"


def git(repo, *args):
    return subprocess.check_output(["git", "-C", str(repo), *args], text=True).strip()


def latest(repo):
    req = urllib.request.Request(f"https://api.github.com/repos/{repo}/releases/latest",
                                 headers={"Accept": "application/vnd.github+json", "User-Agent": "TagTracker-JP"})
    if token := os.getenv("GH_TOKEN"):
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=25) as f:
            return json.load(f)["tag_name"]
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return ""
        raise


def write_json(file, value):
    file.write_text(json.dumps(value, sort_keys=True, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def prepare(control, repo, output, remote, run, published, translator=translate):
    output.mkdir(parents=True, exist_ok=True)
    main = git(control, "rev-parse", "HEAD")
    old = git(control, "branch", "-r", "--list", "origin/ja")
    previous = {}
    cache = {}
    if old:
        previous = json.loads(git(control, "show", f"refs/remotes/origin/ja:{BUILD_JSON}"))
        cache = validate(json.loads(git(control, "show", f"refs/remotes/origin/ja:{CACHE}")))
    git(control, "fetch", "--no-tags", remote, "+refs/heads/main:refs/remotes/source/main",
        "+refs/tags/v*:refs/tags/source/v*")
    rev = git(control, "rev-parse", "refs/remotes/source/main")
    if old and previous["upstream"] != rev:
        git(control, "merge-base", "--is-ancestor", previous["upstream"], rev)
    tags = git(control, "tag", "--merged", rev, "--list", "source/v*", "--sort=-version:refname").splitlines()
    tag = next(t.split("/")[1] for t in tags if re.fullmatch(r"source/v[0-9]+(?:\.[0-9]+){1,3}", t))
    identity = {"upstream": rev, "overlay": main, "base": tag}
    if old and all(previous.get(k) == v for k, v in identity.items()) and previous["version"] == published:
        print("Already published", published)
        return None
    if published and not re.fullmatch(r"v[0-9.]+-jp\.[1-9][0-9]*", published):
        raise ValueError("The latest published release is not a Japanese build")
    code = max(int(run), 1 + previous.get("code", 0), 1 + int(published.split("-jp.")[-1] or 0))
    version = f"{tag}-jp.{code}"
    state = dict(identity, version=version, code=code)
    work = output.parent / "candidate"
    if work.exists():
        raise ValueError("Refusing to overwrite an existing work directory")
    for line in git(control, "ls-tree", "-r", rev).splitlines():
        mode, path = line.split("\t", 1)
        if mode[:6] not in ("100644", "100755"):
            raise ValueError("Upstream links/submodules require review")
        if path.startswith(("ja/", "data/", "vendor/")) or path == "README.ja.md":
            raise ValueError("Upstream path collision: " + path)
    git(control, "worktree", "add", "--detach", str(work), rev)
    # Never import upstream CI as a privileged workflow. Only copy trusted files from main.
    for name in (".github", "ja"):
        dest = work / name
        if dest.is_dir():
            shutil.rmtree(dest)
        shutil.copytree(control / name, dest, ignore=shutil.ignore_patterns("__pycache__", "*.pyc"))
    shutil.copy2(control / "README.ja.md", work / "README.ja.md")
    state["edition"] = "community"
    readme = work / "README.md"
    readme.write_text(f"# Tag Tracker 日本語版\n\n[日本語ガイド](README.ja.md) ・ [日本語版 APK](https://github.com/{repo}/releases/latest)\n\n"
                      "以下は本家の資料です。ダウンロード先とバージョンは本家のものです。\n\n---\n\n"
                      + readme.read_text("utf-8"), encoding="utf-8")
    # Detect changes to the vendor pin. The build fetches only a known repo and a SHA.
    workflow = git(control, "show", f"{rev}:.github/workflows/android.yml")
    pins = re.findall(r"git -C vendor/GoogleFindMyTools checkout ([0-9a-f]{40})\b", workflow)
    if len(pins) != 1:
        raise ValueError("Review upstream vendor dependency")
    state["vendor"] = pins[0]
    before = len(cache)
    render(work, repo, cache, translator)
    write_json(work / CACHE, validate(cache))
    write_json(work / BUILD_JSON, state)
    git(work, "add", "-f", "-A", "--", ".")
    tree = git(work, "write-tree")
    parents = ["-p", main]
    if old:
        parents = ["-p", "refs/remotes/origin/ja", *parents]
    commit = git(work, "-c", "user.name=github-actions[bot]", "-c",
                 "user.email=41898282+github-actions[bot]@users.noreply.github.com",
                 "commit-tree", tree, *parents, "-m", f"日本語版 {version} (upstream {rev[:12]})")
    git(control, "diff", "--exit-code", main, commit, "--", ".github")
    git(control, "update-ref", "refs/heads/ja", commit)
    git(control, "bundle", "create", str(output / "candidate.bundle"), "refs/heads/ja")
    changes = ""
    if previous.get("edition") != "community":
        changes = ("日本語版では購入キーなしで複数のタグと全期間の保存済み履歴、期間指定、ガードモードを使えます。"
                   "標準の Google ドライブ同期には期間選択を追加しました。初期設定は直近 24 時間です。\n")
    elif previous.get("upstream") and previous["upstream"] != rev:
        files = git(control, "diff", "--name-only", previous["upstream"], rev).splitlines()
        categories = [label for prefix, label in (("android/", "Android アプリ"), ("web/", "地図・Web 画面"),
                     ("server/", "データ処理"), ("vendor-patches/", "通信処理"))
                      if any(f.startswith(prefix) for f in files)]
        changes = "変更された箇所　" + ("、".join(categories) or "その他のファイル") + "。\n"
    elif not previous.get("version"):
        changes = "アプリと Web 画面を日本語化しました。更新通知から APK を取得できます。\n"
    else:
        changes = "日本語版の独自機能または翻訳を更新しました。\n"
    notes = (f"Tag Tracker 日本語版 {version}\n\n" + changes +
             f"本家 {tag} を含む main（{rev[:12]}）を取り込みました。\n"
             + f"対応ソース https://github.com/{repo}/tree/{commit}\n"
             + (f"新しい表示文 {len(cache) - before} 件を自動翻訳しました。\n" if len(cache) > before else "")
             + "\n初回は TagTracker-JP.apk をインストールしてください。本家とは別アプリです。"
             "日本語版は無料で、タグ数や保存済み履歴の表示期間に制限はありません。"
             "\nGoogle 非公式のクライアントです。自分の持ち物のみに使用してください。\n"
             f"\n本家の変更履歴 https://github.com/Shekh-Muhsen/tag-tracker/commits/{rev}\n")
    (output / "notes.txt").write_text(notes, encoding="utf-8")
    return dict(state, commit=commit)


if __name__ == "__main__":
    repo = os.environ["GITHUB_REPOSITORY"]
    if repo != ORIGIN or os.environ["GITHUB_REF"] != "refs/heads/main":
        sys.exit("Run from the Japanese fork main branch")
    release = latest(repo)
    os.environ.pop("GH_TOKEN", None)
    result = prepare(CONTROL, repo, Path(os.environ["RUNNER_TEMP"]) / "prepared", UPSTREAM,
                     os.environ["GITHUB_RUN_NUMBER"], release)
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
        print("changed=" + ("true" if result else "false"), file=out)
        for key, value in (result or {}).items():
            print(f"{key}={value}", file=out)
