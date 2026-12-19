import sqlite3
import threading
import time

from . import db, finder
from .config import GOOGLE_SECRETS_PATH, POLL_MINUTES

status = {"last_run": None, "last_error": None, "error_code": None, "archive_deferred": False,
          "running": False, "next_run": None}
_wake = threading.Event()
_list_lock = threading.Lock()

# Never pass response bodies, account names, request URLs or tokens to status surfaces.
ERRORS = {
    "auth": "設定で Google アカウントの連携と暗号鍵のロック解除を確認してください。",
    "connection": "Find Hub に接続できません。通信環境を確認してください。",
    "rate_limit": "Find Hub の利用が一時的に制限されています。時間をおいて再度お試しください。",
    "format": "Find Hub のタグ一覧を読み取れません。しばらくしてから再取得してください。",
    "storage": "履歴を保存できません。端末の空き容量を確認してください。",
    "location": "タグの位置情報を取得できませんでした。時間をおいて再度お試しください。",
    "unknown": "Find Hub の確認を完了できませんでした。もう一度お試しください。",
}


def error_code(exc: BaseException) -> str:
    if isinstance(exc, sqlite3.Error):
        return "storage"
    if isinstance(exc, finder.RosterError) or type(exc).__name__ == "DecodeError":
        return "format"
    reason = str(exc).lower()
    if "http 429" in reason:
        return "rate_limit"
    if any(x in reason for x in ("http 401", "http 403", "badauthentication", "needsbrowser",
                                 "invalid_grant", "unauthorized", "未接続")):
        return "auth"
    if isinstance(exc, (TimeoutError, ConnectionError)) or any(
            x in reason for x in ("timed out", "connection", "resolve", "http 5", "network", "ssl")):
        return "connection"
    return "unknown"


def _read_roster() -> tuple[dict[str, str], bool]:
    entries = finder.list_trackers()
    if not isinstance(entries, list):
        raise finder.RosterError("タグ一覧を読み取れませんでした。")
    current = {}
    complete = True
    for entry in entries:
        if not isinstance(entry, (list, tuple)) or len(entry) != 2:
            complete = False
            continue
        name, cid = entry
        if not isinstance(name, str) or not isinstance(cid, str) or not cid.strip():
            complete = False
            continue
        current[cid] = name
    if not current and not complete:
        raise finder.RosterError("タグ ID を読み取れませんでした。")
    return current, complete


def sync_trackers() -> tuple[list[tuple[str, str]], bool]:
    """Return usable tags and whether reconciliation must wait for another check."""
    with _list_lock:
        try:
            current, complete = _read_roster()
        except Exception as exc:
            if error_code(exc) != "connection":
                raise
            # One bounded retry for a transient failure. Never retry a rejected login.
            time.sleep(1)
            current, complete = _read_roster()

        missing = db.active_ids().difference(current, {"demo-tag"})
        deferred = bool(missing) and not complete
        if complete and missing:
            # The second request is for safe archiving only. Its failure must
            # not discard usable results or stop unrelated location checks.
            try:
                check, check_complete = _read_roster()
            except Exception:
                if not current:
                    raise  # Neither request supplied a usable tag or confirmed an empty account.
                deferred = True
            else:
                deferred = not check_complete or current.keys() != check.keys()
                current = check
        db.sync_devices(current, set() if deferred else missing)
        return [(name, cid) for cid, name in current.items()], deferred


def poll_once() -> int:
    """Fetches every usable tag once. Returns the number of new locations stored."""
    total = 0
    code = None
    deferred = False
    stage = "account"
    status["running"] = True
    try:
        if not GOOGLE_SECRETS_PATH.exists() or not finder.is_connected():
            code = "auth"
            return 0
        stage = "roster"
        trackers, deferred = sync_trackers()
        stage = "location"
        failures = []
        succeeded = False
        for _, canonic_id in trackers:
            if not db.is_active(canonic_id):
                continue
            try:
                locs = finder.locate(canonic_id)
                added = db.insert_locations(canonic_id, locs, live=True)
                total += added
                db.mark_polled(canonic_id, None)
                succeeded = True  # No new reports is also a successful request.
            except Exception as exc:
                cause = error_code(exc)
                failures.append(cause)
                db.mark_polled(canonic_id, ERRORS[cause if cause != "unknown" else "location"])
        if failures and not succeeded:
            code = failures[0] if len(set(failures)) == 1 and failures[0] != "unknown" else "location"
    except (Exception, SystemExit) as exc:
        code = error_code(exc)
    finally:
        status.update(running=False, last_run=int(time.time()), last_error=ERRORS.get(code),
                      error_code=code, failed_stage=stage if code else None, archive_deferred=deferred)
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
