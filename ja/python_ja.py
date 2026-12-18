"""Localize messages exposed by Chaquopy and the HTTP API, preserving expressions."""

import ast
import json
import re
from pathlib import Path


MESSAGES = {
    "android/app/src/main/python/tagapp.py": {
        "No GPS. Each check wakes for a few seconds, then sleeps.":
            "GPS は使用しません。確認のたびに数秒間だけ動作し、休止します。",
        "full history": "全期間の履歴",
        "last 1 day (free)": "直近 24 時間の履歴（無料版）",
        "Not signed in to Google yet.": "Google にログインしていません。",
        "Not signed in yet. Do step 1 in Setup.":
            "ログインしていません。設定の手順 1 でログインしてください。",
        "Encryption is locked. Do step 2 (Unlock encryption keys) in Setup to see locations.":
            "位置情報を表示するには、設定の手順 2 で暗号鍵のロックを解除してください。",
        "Not signed in yet.": "ログインしていません。",
        "Not signed in to Google yet. Do Setup → Sign in first.":
            "Google にログインしていません。先に設定画面からログインしてください。",
        "Couldn't get Google Drive access from the sign-in. Use the CUSTOM Drive file "
        "option in Setup instead (it's reliable). Details: ":
            "ログイン時に Google ドライブのアクセス権を取得できませんでした。"
            "設定画面からドライブのファイルを手動で指定してください。詳細　",
        "Google Drive rejected access (the unofficial login may not grant Drive). "
        "Use the CUSTOM Drive file option in Setup instead. Details: ":
            "Google ドライブへのアクセスが拒否されました。非公式のログイン方法ではアクセスできない場合があります。"
            "設定画面からドライブのファイルを手動で指定してください。詳細　",
        "synced last 1 day (free)": "直近 24 時間の履歴を同期しました（無料版）",
        "synced ": "分割ファイル ",
        " chunk(s)": " 件を同期しました",
    },
    "server/app.py": {
        "Not logged in": "ログインしていません",
        "Too many attempts. Try again in 15 minutes.":
            "試行回数が上限に達しました。15 分後にもう一度お試しください。",
        "Wrong username or password": "ユーザー名またはパスワードが違います",
        "Polling is disabled on this server": "このサーバーでは定期確認が無効です",
        "Google account not fully connected (needs sign-in + encryption unlock)":
            "Google アカウントの接続が完了していません。ログインと暗号鍵のロック解除が必要です。",
        "Could not locate: ": "位置情報を取得できませんでした。詳細　",
        "This server isn't connected to Google yet, so it can't ring the tag. "
        "Ring/Locate need the Google location sign-in (Drive backup is separate).":
            "このサーバーは Google に未接続のため、タグを鳴らせません。"
            "タグを鳴らしたり位置を確認したりするには、ドライブのバックアップとは別に位置情報用のログインが必要です。",
        "Could not ring tag: ": "タグを鳴らせませんでした。詳細　",
    },
    "server/backup.py": {
        "rclone is not installed (see README: Google Drive backup)":
            "rclone がインストールされていません。README の Google ドライブへのバックアップ手順をご覧ください。",
        "rclone exit ": "rclone 終了コード　",
    },
    "server/finder.py": {
        # GoogleAuthActivity matches "try again" and "BadAuthentication" for retries.
        # Leave the transient registration error and server-provided codes untouched.
        "Google sign-in failed: ": "Google へのログインに失敗しました。詳細　",
        "This file isn't a valid Google login file (no account token found).":
            "Google のログインファイルが無効です。アカウントのトークンが見つかりません。",
        "Network problem reaching Google (check internet): %s":
            "Google に接続できません。インターネット接続を確認してください。詳細　%s",
        "Google's reply didn't arrive in %ds. The request reached Google fine "
        "(connect %.1fs%s, send %.1fs) — only the pushed-back location was late, which is "
        "an FCM/network delay, not a missing location. It can still show in Find Hub. "
        "Tap Locate now again; the connection is now warm and usually answers.":
            "Google から %d 秒以内に応答が届きませんでした。リクエストは送信済みです"
            "（接続 %.1f 秒%s、送信 %.1f 秒）。FCM またはネットワークの遅延で位置情報の通知が遅れています。"
            "Find Hub では表示される場合があります。もう一度、現在地を確認してください。",
        " – reconnected": "・再接続",
        "Could not decrypt this tag's key. If you reset Find Hub end-to-end encryption, "
        "delete data/google_secrets.json and run the Google login setup again.":
            "タグの鍵を復号できませんでした。Find Hub のエンドツーエンド暗号化をリセットした場合は、"
            "data/google_secrets.json を削除し、もう一度 Google へのログインを設定してください。",
    },
    "server/license.py": {
        "Invalid or corrupted key": "キーが無効か破損しています",
        "This key belongs to a different phone": "このキーは別の端末用です",
        "Key expired": "キーの有効期限が切れています",
    },
    "server/poller.py": {
        "Google account not connected yet (run the Google sign-in step)":
            "Google アカウントが未接続です。Google にログインしてください。",
    },
}


def _localized(source, messages):
    """Only replace existing, allowlisted text nodes, including adjacent strings."""
    tree = ast.parse(source)
    edits = []
    lines = source.encode("utf-8").splitlines(keepends=True)
    starts = [0]
    for line in lines:
        starts.append(starts[-1] + len(line))

    def translate(node):
        if not isinstance(node, ast.Constant) or node.value not in messages:
            return False
        value = messages[node.value]
        if re.findall(r"%[.0-9]*[sdf]", node.value) != re.findall(r"%[.0-9]*[sdf]", value):
            raise ValueError(f"Format placeholders changed on line {node.lineno}")
        node.value = value
        return True

    class Visitor(ast.NodeVisitor):
        def edit(self, node, text):
            edits.append((starts[node.lineno - 1] + node.col_offset,
                          starts[node.end_lineno - 1] + node.end_col_offset,
                          text.encode("utf-8")))

        def visit_Constant(self, node):
            if translate(node):
                self.edit(node, json.dumps(node.value, ensure_ascii=False))

        def visit_JoinedStr(self, node):
            # f-string text and expressions share source ranges in Python 3.11.
            # Re-emit just this string and never translate expression contents.
            if sum(translate(piece) for piece in node.values):
                self.edit(node, ast.unparse(node))

    Visitor().visit(tree)
    data = source.encode("utf-8")
    for start, end, text in sorted(edits, reverse=True):
        data = data[:start] + text + data[end:]
    result = data.decode("utf-8")
    if ast.dump(ast.parse(result)) != ast.dump(tree):
        raise ValueError("Unexpected Python syntax change during translation")
    return result


def apply(root: Path):
    for relative, messages in MESSAGES.items():
        path = root / relative
        source = path.read_text(encoding="utf-8")
        localized = _localized(source, messages)
        if localized != source:
            path.write_text(localized, encoding="utf-8")
