"""Exercise the APK's actual map pages in Chrome with a simulated Native bridge.

Requires Playwright and Chrome/Chromium. UI_OFFLINE=1 skips map tile requests.
No account, geolocation permission, or production device data is used.
"""
from datetime import datetime, timedelta, timezone
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path
import shutil
import tempfile
from threading import Thread

from playwright.sync_api import TimeoutError as PlaywrightTimeout, expect, sync_playwright


WEB = Path(__file__).resolve().parents[1] / "web"
OUT = Path(os.environ.get("RUNNER_TEMP", tempfile.gettempdir())) / "preview"
JST = timezone(timedelta(hours=9))

# Fictional Tokyo Station area devices and a route, newest first. Use unique ids
# to emulate the same stable pagination cursor as the phone's SQLite query.
FIXTURE = """
(() => {
  const now = Math.floor(Date.now()/60000)*60 - 120;
  const places = [
    ['車のキー', 35.68116,139.76671,0],
    ['黒い財布', 35.67854,139.76073,11],
    ['旅行バッグ',35.68337,139.75873,28],
    ['Galaxy Buds',35.67901,139.77398,56],
    ['Moto Tag',35.68516,139.77196,133]
  ];
  const devices = places.map(([name,lat,lon,minutes],i)=>({
    id:'test-'+i, name, last_lat:lat, last_lon:lon, last_accuracy:32,
    last_seen_ts:now-minutes*60, last_ts:now-minutes*60, point_count:60
  }));
  const route = [
    [35.68116,139.76671,'東京駅 丸の内中央口'], [35.68145,139.76550,'東京駅前広場'],
    [35.68154,139.76435,'行幸通り'], [35.68178,139.76232,'丸の内仲通り'],
    [35.68218,139.76036], [35.68299,139.75942], [35.68449,139.76029],
    [35.68625,139.76121], [35.68563,139.76477], [35.68512,139.76751],
    [35.68394,139.76733], [35.68353,139.77070], [35.68198,139.77028],
    [35.67961,139.76943], [35.67825,139.76832], [35.67695,139.76717],
    [35.67535,139.76574], [35.67720,139.76159], [35.67944,139.76263]
  ];
  const records = (deviceId, start, end) => {
    const d = devices.find(it=>it.id===deviceId);
    return Array.from({length:60}, (_,i)=>{
      const pos = i<4 ? i : 3+(i-3)*(route.length-4)/56;
      const a = route[Math.floor(pos)], b = route[Math.ceil(pos)];
      const at = k=>a[k]+(b[k]-a[k])*(pos%1);
      return {id:60-i, ts:d.last_ts-i*900, lat:at(0)+d.last_lat-places[0][1],
        lon:at(1)+d.last_lon-places[0][2], accuracy:32-i%8, is_own_report:i%3===0?1:0,
        semantic_name: i<4 && d===devices[0] ? a[2] : null};
    }).filter(r=>r.ts>=start && r.ts<=end);
  };
  let archived = new Set();
  let status = {}, backup = {};
  window.setPollStatus = (poll, sync={}) => {
    status = poll;
    backup = sync;
    return window.__ttRefresh();
  };
  window.setArchivedIds = ids => {
    archived = new Set(ids);
    return window.__ttRefresh();
  };
  window.Native = {
    devices:()=>JSON.stringify({
      devices:devices.filter(d=>!archived.has(d.id)),
      archived:devices.filter(d=>archived.has(d.id)).map(d=>({...d,archived_at:now})),
      guard:false,
      poller:{enabled:true,running:false,interval_minutes:15,last_run:now,...status},
      backup:{enabled:false,...backup}}),
    historyPage(id,start,end,limit,ts=0,key=0){
      const all=records(id,start,end);
      const rows=all.filter(p=>!key || p.ts<ts || (p.ts===ts && p.id<key));
      return JSON.stringify({points:rows.slice(0,limit),total:all.length,more:rows.length>limit});
    },
    history:(id,start,end)=>JSON.stringify({points:records(id,start,end).reverse()}),
    export(id,start,end,format){window.fixtureExport={id,format};},
    openSettings(){window.settingsOpened=true}
  };
  window.fixtureTime=now;
})();
"""


class Handler(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass


def capture(page, name):
    # Leaflet tiles are decorative for these interaction tests. A provider
    # outage may leave a blank background; it must not block testing the logs.
    page.evaluate("document.fonts.ready.then(()=>true)")
    try:
        page.wait_for_function("""() => {
          const tiles = [...document.querySelectorAll('#map img.leaflet-tile')];
          return tiles.length > 0 && tiles.every(img=>img.complete &&
                 (!img.naturalWidth || +getComputedStyle(img).opacity > 0.98));
        }""", timeout=5000)
    except PlaywrightTimeout:
        print(f"Tile request still pending at {name}")
    page.wait_for_function("""() => !document.getAnimations().some(
        a=>a.playState==='running' && Number.isFinite(a.effect.getTiming().iterations))""",
        timeout=4000)
    page.screenshot(path=OUT / (name + ".png"), animations="disabled")
    page.evaluate("""() => {
      for (const id of ['layout','scroll','sheet']) {
        const elem=document.getElementById(id);
        if (elem.scrollWidth > elem.clientWidth + 1)
          throw Error(id + ' has horizontal overflow');
      }
      const rect=id=>document.getElementById(id).getBoundingClientRect();
      const map=rect('map'), sheet=rect('sheet');
      if(map.height < 80 || map.width < 120 || sheet.height < 180)
        throw Error('Map or list is clipped');
      if(innerWidth>=720 && sheet.right>map.left+1)
        throw Error('Fold view should use two separate panes');
    }""")


def exercise_status(page):
    status = page.locator("#sync")
    raw_error = "private-fixture <b>do-not-display</b>"
    for code, hint in (("connection", "通信環境"), ("auth", "Google アカウント"),
                       ("rate_limit", "利用制限"), ("format", "タグ一覧"),
                       ("storage", "空き容量"), ("location", "位置情報"),
                       (None, "更新ボタン"), ("unknown", "更新ボタン"),
                       ("private-fixture", "更新ボタン")):
        page.evaluate("p => window.setPollStatus(p)", {"last_error": raw_error, "error_code": code})
        expect(status).to_be_in_viewport()
        expect(status).to_contain_text(hint)
        assert "private-fixture" not in page.locator("#list").inner_html()
    page.evaluate("window.setPollStatus({running:true,last_error:'old',archive_deferred:true})")
    expect(status).to_have_text("確認中…")
    page.evaluate("window.setPollStatus({roster_only:true})")
    expect(status).to_have_text("タグ一覧を更新しました")
    page.evaluate("window.setPollStatus({archive_deferred:true},{enabled:true,last_error:'private-fixture'})")
    for text in ("最終確認", "自動アーカイブ", "保留", "同期エラー"):
        expect(status).to_contain_text(text)
    assert "private-fixture" not in status.inner_html()
    page.evaluate("window.setPollStatus({})")
    expect(status).not_to_contain_text("保留")
    expect(status).to_contain_text("最終確認")


def exercise_archive(page):
    page.set_viewport_size({"width": 390, "height": 954})
    layout = page.locator("#layout")
    devices = page.locator("#devices .device")
    pins = page.locator("#map .pin")
    archive = page.locator("#list [data-act=archive]")
    archived = page.locator("#archived .device[data-archived]")
    active_names = ["旅行バッグ", "Galaxy Buds", "Moto Tag"]

    # The device currently open in detail disappears on the next sync.
    page.evaluate("window.setArchivedIds(['test-0','test-1'])")
    expect(layout).to_have_attribute("data-page", "list")
    expect(devices.locator("b")).to_have_text(active_names)
    expect(pins).to_have_count(3)
    expect(page.locator('#map .pin[aria-label="黒い財布"], #map .pin[aria-label="車のキー"]')).to_have_count(0)
    devices.filter(has_text="旅行バッグ").click()
    page.locator("#detail [data-act=history]").click()
    page.locator("#switch").click()
    expect(page.locator("#dialog [data-act=chooseLog]")).to_have_text(active_names)
    page.locator("#dialog [data-act=close]").click()
    page.locator("nav [data-act=list]").click()

    archive.click()
    expect(layout).to_have_attribute("data-page", "archive")
    expect(archived).to_have_count(2)
    expect(pins).to_have_count(0)
    expect(archived.filter(has_text="黒い財布")).to_be_visible()
    capture(page, "archive")
    archived.filter(has_text="車のキー").click()
    expect(layout).to_have_attribute("data-page", "history")
    expect(page.locator("#archiveBadge")).to_be_visible()
    expect(page.locator("#logs .log")).to_have_count(50)
    expect(page.locator("#logs .line1").first).to_have_text("東京駅 丸の内中央口")
    expect(page.locator("#ranges [data-h=custom]")).to_be_visible()
    for action in ("ring", "locate", "rename", "more"):
        expect(page.locator(f"[data-act={action}]")).to_be_hidden()
    page.locator("#history [data-act=export]").click()
    page.locator("#dialog [data-format=csv]").click()
    assert page.evaluate("window.fixtureExport") == {"id": "test-0", "format": "csv"}
    page.locator("[data-act=back]").click()
    expect(layout).to_have_attribute("data-page", "archive")
    page.evaluate("window.__ttBack()")
    expect(layout).to_have_attribute("data-page", "list")
    page.locator("nav [data-act=history]").click()
    expect(layout).to_have_attribute("data-page", "history")
    expect(page.locator("#archiveBadge")).to_be_hidden()
    expect(page.locator("#switch")).to_have_text("旅行バッグ")
    page.locator("nav [data-act=list]").click()

    # The archive remains accessible even when there are no active devices.
    page.evaluate("ids=>window.setArchivedIds(ids)", [f"test-{i}" for i in range(5)])
    expect(devices).to_have_count(0)
    expect(pins).to_have_count(0)
    page.evaluate("window.setPollStatus({last_error:true,error_code:'connection'})")
    expect(page.locator("#sync")).to_be_in_viewport()
    expect(page.locator("#sync")).to_contain_text("通信環境")
    page.evaluate("window.setPollStatus({})")
    archive.click()
    expect(archived).to_have_count(5)
    archived.filter(has_text="黒い財布").click()
    expect(page.locator("#archiveBadge")).to_be_visible()
    page.evaluate("window.setArchivedIds([])")
    expect(layout).to_have_attribute("data-page", "list")
    expect(archive).to_be_hidden()
    expect(devices).to_have_count(5)
    expect(pins).to_have_count(5)
    devices.filter(has_text="黒い財布").click()
    expect(page.locator("#recent .log")).to_have_count(4)
    expect(page.locator("[data-act=locate]")).to_be_enabled()


def exercise(page, url):
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.add_init_script(script=FIXTURE)
    page.route("https://nominatim.openstreetmap.org/**", lambda r: r.fulfill(
        json={"display_name": "東京都千代田区丸の内"}, headers={"Access-Control-Allow-Origin": "*"}))
    if os.environ.get("UI_OFFLINE") == "1":
        page.route("https://*.google.com/**", lambda r: r.abort())
        page.route("https://tile.openstreetmap.org/**", lambda r: r.abort())
    page.goto(url, wait_until="domcontentloaded")
    layout = page.locator("#layout")
    devices = page.locator("#devices .device")
    expect(layout).to_have_attribute("data-page", "list")
    expect(devices).to_have_count(5)
    expect(page.locator("#map .pin")).to_have_count(5)
    capture(page, "list")
    exercise_status(page)

    devices.filter(has_text="車のキー").click()
    expect(layout).to_have_attribute("data-page", "detail")
    expect(page.locator("#recent .log")).to_have_count(4)
    expect(page.locator("#name")).to_have_text("車のキー")
    expect(page.locator("#map .pin-live")).to_have_count(1)
    expect(page.locator("#recent .line1").first).to_have_text("東京駅 丸の内中央口")
    expect(page.locator("#recent .line1").last).to_have_text("丸の内仲通り")
    capture(page, "detail")
    page.locator("#handle").click()
    capture(page, "expanded")

    page.locator("#detail [data-act=history]").click()
    expect(layout).to_have_attribute("data-page", "history")
    logs = page.locator("#logs .log")
    expect(logs).to_have_count(50)
    expect(page.locator("#scrub")).to_have_attribute("max", "59")
    capture(page, "history")
    page.set_viewport_size({"width": 825, "height": 905})
    capture(page, "fold")
    page.locator("#moreLogs").click()
    expect(logs).to_have_count(60)
    expect(page.locator("#moreLogs")).to_be_hidden()

    page.set_viewport_size({"width": 390, "height": 954})
    page.locator("#ranges [data-h=custom]").click()
    newest = datetime.fromtimestamp(page.evaluate("window.fixtureTime"), JST)
    # Exactly three records, with space for minute rounding on either side.
    page.locator("#from").fill((newest-timedelta(minutes=35)).strftime("%Y-%m-%dT%H:%M"))
    page.locator("#to").fill((newest+timedelta(minutes=1)).strftime("%Y-%m-%dT%H:%M"))
    capture(page, "filter")
    page.locator("#dateForm button[type=submit]").click()
    expect(logs).to_have_count(3)
    expect(page.locator("#moreLogs")).to_be_hidden()
    page.set_viewport_size({"width": 320, "height": 784})
    capture(page, "narrow")
    page.locator("nav [data-act=list]").click()
    expect(layout).to_have_attribute("data-page", "list")
    devices.filter(has_text="黒い財布").click()
    expect(page.locator("#name")).to_have_text("黒い財布")
    expect(page.locator("#recent .log")).to_have_count(4)
    page.locator("nav [data-act=settings]").click()
    page.wait_for_function("() => window.settingsOpened === true")
    exercise_archive(page)
    assert not errors, errors


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    handler = partial(Handler, directory=str(WEB))
    with ThreadingHTTPServer(("127.0.0.1", 0), handler) as server, sync_playwright() as pw:
        Thread(target=server.serve_forever, daemon=True).start()
        chrome = shutil.which("google-chrome") or shutil.which("chromium")
        browser = pw.chromium.launch(executable_path=chrome, headless=True)
        page = browser.new_page(locale="ja-JP", timezone_id="Asia/Tokyo", is_mobile=True,
                                has_touch=True, device_scale_factor=2,
                                viewport={"width": 390, "height": 954})
        try:
            exercise(page, f"http://127.0.0.1:{server.server_port}/")
            print("Device list, history, pagination, filtering, adaptive layout and archive passed")
        except Exception:
            page.screenshot(path=OUT / "failure.png")
            raise
        finally:
            browser.close()
            server.shutdown()
