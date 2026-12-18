"""The Japanese edition has no purchase flow. Keep network backup scope opt-in."""
from pathlib import Path
import re


def span(s, start, end, new=""):
    if s.count(start) != 1 or s.count(end) != 1:
        raise ValueError("Review upstream changes near " + start)
    i = s.index(start)
    return s[:i] + new + s[s.index(end, i):]


def once(s, old, new):
    if s.count(old) != 1:
        raise ValueError("Unexpected number of matches for " + old)
    return s.replace(old, new)


def apply(root: Path):
    src = root / "android/app/src/main"
    path = src / "python/tagapp.py"
    s = path.read_text("utf-8")
    s = span(s, "def _license_path(", "def _atomic_write(")
    s = span(s, "# ---------- license storage", "# ---------- account")
    s = span(s, "def set_phone_id(", '        "guard": bool(parked),', '''def devices_json(interval_minutes: int, backup_enabled: bool, parked: bool = False) -> str:
    from server import db
    s = _load_status()
    return json.dumps({
        "devices": db.get_devices(),
''')
    s = span(s, "def history_json(", "def rename(", '''def history_json(device_id: str, start: int, end: int) -> str:
    from server import db
    return json.dumps({"points": db.get_history(device_id, int(start), int(end))})


''')
    s = span(s, "    pro = False", '        "error": s.get("drive_default_error")', '''    return json.dumps({
        "on": bool(s.get("drive_default")),
        "folder": "TagTracker / history",
        "last_sync": int(s.get("drive_default_last") or 0),
        "locations": total,
        "scope": "全期間の履歴" if s.get("jp_drive_all", False) else "直近 24 時間の履歴",
''')
    s = once(s, "def drive_status_json()", '''def set_drive_full_history(enabled: bool):
    # Installing an update must never expand the set of uploaded locations.
    _save_status(jp_drive_all=bool(enabled))


def drive_status_json()''')
    s = span(s, "    # Free tier: back up", "        floor = int(time.time()) - 24 * 3600",
             '    if not _load_status().get("jp_drive_all", False):\n')
    s = once(s, "直近 24 時間の履歴を同期しました（無料版）", "直近 24 時間の履歴を同期しました")
    if re.search(r"license|FREE_HISTORY_HOURS|FREE_TAGS|phone_id|無料版", s):
        raise ValueError("New purchase logic requires review")
    path.write_text(s, encoding="utf-8")
    (root / "server/license.py").unlink()

    prefs = src / "java/com/tagtracker/app/SettingsActivity.java"
    java = prefs.read_text("utf-8")
    marker = "        // Default (automatic) mode:"
    java = once(java, marker, '''        note("標準の自動同期は初期設定で直近 24 時間が対象です。全期間を選ぶと、次の同期でこの端末に記録した過去の位置情報も Google ドライブに保存します。同期範囲を狭めても保存済みのファイルは削除されません。");
        button("同期する期間を選ぶ", v -> new AlertDialog.Builder(this)
                .setTitle("標準の自動同期の対象")
                .setItems(new String[]{"直近 24 時間", "全期間"}, (dialog, which) -> new Thread(() -> {
                    try {
                        TagApp.py(this).callAttr("set_drive_full_history", which == 1);
                        toast(which == 1 ? "同期対象を全期間にしました" : "同期対象を直近 24 時間にしました");
                        runOnUiThread(this::render);
                    } catch (Exception e) {
                        toast("同期する期間を保存できませんでした");
                    }
                }).start())
                .setNegativeButton("キャンセル", null).show());

''' + marker)
    java = once(java, "別の保存先を選ぶ（任意のアカウント・ファイル）", "別の保存先を選ぶ（全期間の CSV ファイル）")
    java = once(java, "移動履歴は端末とご自身の Google ドライブに保存され、開発者には送信されません。",
                "移動履歴は端末に保存します。Google ドライブへの同期は任意です。住所表示のため、最新の検出地点の緯度と経度を Nominatim に送信します。")
    java = once(java, "このアプリは独自のサーバーを持たず、開発者に履歴を送信しません。",
                "地図は外部から読み込み、住所表示のため最新の検出地点の緯度と経度を Nominatim に送信します。更新は GitHub に問い合わせます。")
    prefs.write_text(java, encoding="utf-8")

    legal = root / "LEGAL.md"
    text = once(legal.read_text("utf-8"),
                "- The app has **no servers of its own** and sends **no data to the developer or any third party.**",
                "- The Japanese app does not need a developer server. Google supplies Find Hub data. "
                "The map loads Leaflet from cdnjs and tiles from map providers. Address lookup sends the "
                "latest point's coordinates to Nominatim. GitHub serves update checks and APKs.")
    legal.write_text(text, encoding="utf-8")
