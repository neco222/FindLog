"""Render a disposable upstream checkout. No credentials are needed for translation."""
import json
import re
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

import free_android
import free_data
import free_web
import python_ja
import web_ja
from update import apply_update

HERE = Path(__file__).resolve().parent
APP_ID = "com.tagtracker.app.jp"
SOURCE = Path("android/app/src/main")
JAVA = SOURCE / "java"
REVIEWED = {key: value for filename in ("android.json", "extra.json")
            for key, value in json.loads((HERE / filename).read_text("utf-8")).items()}
TOKEN = re.compile(r"""//[^\n]*|/\*.*?\*/|'(?:\\.|[^'\\])*'|("(?:\\.|[^"\\])*")""", re.S)
JAPANESE = re.compile("[ぁ-ヿ一-鿿]")
UI = re.compile(
    r"\b(?:heading|title|head|big|note|info|button|toast|toastUi|setText|setTitle|setMessage|"
    r"setDescription|setContentTitle|setContentText|setContentDescription|setHint|setPositiveButton|"
    r"setNegativeButton|setNeutralButton|setSubtitle|setHeaderTitle|setSummary|setLabel)\s*\(\s*$"
    r"|\b(?:makeText|createChooser|NotificationChannel)\s*\([^,]*,\s*$"
    r"|\bmenu\.add\([^;()]*,\s*$"
)
KEEP = {"OK", "Tag Tracker Pro", "CSV", "GPX", "Find Hub", "Google", "GitHub", "Google Drive"}


def candidate(s):
    return bool(re.search(r"[A-Za-z]", s) and not JAPANESE.search(s) and s not in KEEP)


def java_labels(root):
    for path in sorted((root / JAVA).rglob("*.java")):
        if path.name in {"UpdateChecker.java", "ReleaseChecks.java"}:
            continue
        source = path.read_text("utf-8")
        spans = []
        for m in TOKEN.finditer(source):
            if not m[1]:
                continue
            try:
                s = json.loads(m[1])
            except ValueError:
                if UI.search(source[max(0, m.start()-240):m.start()]):
                    raise ValueError(f"Review nonstandard Java escape in {path}")
                continue
            # Match known fragments (including concatenations), or an explicit UI argument.
            # Never feed URLs, method names, permission IDs or API keys into translation.
            before = source[max(0, m.start()-240):m.start()]
            if s in REVIEWED or (candidate(s) and UI.search(before)):
                if re.search(r'\b(?:equals|optInt|getInt|callAttr|put|getString|contains|optBoolean)\s*\(\s*$', before):
                    continue
                spans.append((m.start(), m.end(), s))
        yield path, source, spans


def resources(root):
    for path in sorted((root / SOURCE / "res/values").glob("*.xml")):
        tree = ET.parse(path)
        labels = []
        for el in tree.findall("string") + tree.findall("string-array/item") + tree.findall("plurals/item"):
            if el.get("translatable", "true") == "false" or not el.text:
                continue
            if candidate(el.text):
                if len(el):
                    raise ValueError("Review styled Android text: " + str(path))
                labels.append(el)
        if labels:
            yield path, tree, labels


def android_missing(root):
    labels = {s for _, _, spans in java_labels(root) for _, _, s in spans}
    labels.update(el.text for _, _, entries in resources(root) for el in entries)
    return sorted(labels - REVIEWED.keys())


def android(root, extra):
    translations = {**extra, **REVIEWED}
    for path, source, spans in java_labels(root):
        for start, end, s in reversed(spans):
            value = translations[s]
            source = source[:start] + json.dumps(value, ensure_ascii=False) + source[end:]
        path.write_text(source, encoding="utf-8")
    for path, tree, labels in resources(root):
        for el in labels:
            el.text = translations[el.text].replace("'", "\\'").replace('"', '\\"')
        tree.write(path, encoding="utf-8", xml_declaration=True)

    gradle = root / "android/app/build.gradle"
    src = gradle.read_text("utf-8")
    changes = {
        'applicationId "com.tagtracker.app"': f'applicationId "{APP_ID}"',
        'signingConfig ks ? signingConfigs.release : signingConfigs.debug':
            'signingConfig null // The isolated release job signs the unsigned APK.',
    }
    for old, new in changes.items():
        if src.count(old) != 1:
            raise ValueError(f"Unexpected upstream Gradle config: {old}")
        src = src.replace(old, new)
    src = src.replace("// Without a keystore secret the release build falls back to the debug key.",
                      "// Never sign a Japanese release with a temporary key.")
    gradle.write_text(src, encoding="utf-8")


def render(root, repo, cache, translate):
    if any(p.is_symlink() for p in root.rglob("*")):
        raise ValueError("Unexpected symlink in upstream source")
    apply_update.apply(root, repo)
    missing = sorted((set(android_missing(root)) | set(web_ja.missing(root))) - cache.keys())
    print(f"New UI strings: {len(missing)}")
    if missing:
        cache.update(translate(missing))
    android(root, cache)
    web_ja.apply(root, cache)
    python_ja.apply(root)
    free_android.apply(root)
    free_data.apply(root)
    free_web.apply(root)
    for path in [*root.glob("server/*.py"), *(root / SOURCE / "python").rglob("*.py")]:
        compile(path.read_bytes(), str(path), "exec")
    for path in (root / SOURCE).rglob("*.xml"):
        ET.parse(path)
    subprocess.run(["node", "--check", root / "web/static/app.js"], check=True)
    checker = (root / JAVA / "com/tagtracker/app/UpdateChecker.java").read_text("utf-8")
    if f'REPO = "{repo}"' not in checker or 'Shekh-Muhsen/' in checker:
        raise ValueError("Wrong release channel")
    if web_ja.missing(root):
        raise ValueError("Remaining web labels need review")
    if android_missing(root):
        raise ValueError("Remaining Android labels need review")
    if "日本語版" not in (root / SOURCE / "res/values/strings.xml").read_text("utf-8"):
        raise ValueError("Japanese app name was lost")
