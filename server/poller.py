import threading
import time
import traceback

from . import db, finder
from .config import GOOGLE_SECRETS_PATH, POLL_MINUTES

status = {"last_run": None, "last_error": None, "running": False, "next_run": None}
_wake = threading.Event()
_list_lock = threading.Lock()


def _read_roster() -> dict[str, str]:
    trackers = finder.list_trackers()
    if not isinstance(trackers, list):
        raise RuntimeError("Find Hub のタグ一覧を取得できませんでした。")
    current = {}
    for entry in trackers:
        if not isinstance(entry, (list, tuple)) or len(entry) != 2:
            raise RuntimeError("Find Hub のタグ情報が不完全です。")
        name, cid = entry
        if not isinstance(name, str) or not isinstance(cid, str) or not cid.strip():
            raise RuntimeError("Find Hub のタグ情報が不完全です。")
        current[cid] = name
    return current


def sync_trackers() -> list[tuple[str, str]]:
    """Reconcile account membership, independently of individual location reports."""
    with _list_lock:
        current = _read_roster()
        active = db.active_ids() - {"demo-tag"}
        missing = active.difference(current)
        if missing:
            # Also confirm the empty list when the last tag is removed. If either
            # request fails or the snapshots disagree, leave the database alone.
            check = _read_roster()
            if current.keys() != check.keys():
                raise RuntimeError("Find Hub のタグ一覧が変化したため、次回の確認時に再取得します。")
            current = check
        db.sync_devices(current, missing)
        return [(name, cid) for cid, name in current.items()]


def poll_once() -> int:
    """Fetches every tag once. Returns the number of new locations stored."""
    total = 0
    if not GOOGLE_SECRETS_PATH.exists() or not finder.is_connected():
        # Without this the library would try to open Chrome for sign-in on every poll.
        status["last_error"] = "Google アカウントが未接続です。Google にログインしてください。"
        status["last_run"] = int(time.time())
        return 0
    status["running"] = True
    try:
        trackers = sync_trackers()
        for name, canonic_id in trackers:
            if not db.is_active(canonic_id):
                continue
            try:
                locs = finder.locate(canonic_id)
                added = db.insert_locations(canonic_id, locs, live=True)
                total += added
                db.mark_polled(canonic_id, None)
                print(f"[poller] {name}: {len(locs)} reports, {added} new")
            except Exception as e:
                db.mark_polled(canonic_id, str(e))
                print(f"[poller] {name}: {e}")
        status["last_error"] = None
    except Exception as e:
        status["last_error"] = str(e)
        traceback.print_exc()
    finally:
        status["running"] = False
        status["last_run"] = int(time.time())
    return total


def _loop():
    while True:
        poll_once()
        status["next_run"] = int(time.time() + POLL_MINUTES * 60)
        _wake.wait(POLL_MINUTES * 60)
        _wake.clear()


def start():
    threading.Thread(target=_loop, name="poller", daemon=True).start()


def trigger_now():
    _wake.set()
