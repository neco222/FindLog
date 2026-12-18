"""Use a single feature set for the web map and its Android WebView copy."""
import re


def _drop(text, pattern, count=1):
    result, found = re.subn(pattern, "", text, flags=re.MULTILINE)
    if found != count:
        raise ValueError(f"Review changed map controls: {pattern[:60]} ({found}/{count})")
    return result


def apply(root):
    web = root / "web"
    index, script, style = web / "index.html", web / "static/app.js", web / "static/style.css"
    html = _drop(index.read_text("utf-8"), r'^ +<button id="pro" [^<>\n]*>[^<>\n]*</button>\n')
    css = _drop(style.read_text("utf-8"),
                r'^(?:\.chips button\.locked(?:::after)?|\.sync-badge\.off#pro) \{[^{}\n]*\}\n', 3)

    js = script.read_text("utf-8")
    js = _drop(js, r"^    renderLicense\(res\.license\);\n")
    # Match only the two dedicated helpers. A new adjacent function must survive.
    js = _drop(js, r"^  let licensed = true;\n"
                   r"  function openLicense\(\) \{\n(?:    .*\n)+  \}\n"
                   r"  function renderLicense\(lic\) \{\n(?:    .*\n)+  \}\n\n")
    js = _drop(js, r"^    if \(!licensed && !\(h === 'today' \|\| h === '24'\)\)"
                   r" \{ openLicense\(\); return; \}\n")
    js = _drop(js, r"^    if \(!licensed\) \{ openLicense\(\); return; \}(?: +//.*)?\n", 2)
    js = _drop(js, r"^    if \(d && d\.locked\) \{ openLicense\(\); e\.target\.value = deviceId; return; \}\n")
    # The selected ID must still be present in the authenticated device list.
    selector = "    const d = devices.find((x) => x.id === e.target.value);\n"
    if js.count(selector) != 1:
        raise ValueError("Review changed device selector")
    js = js.replace(selector, selector + "    if (!d) { e.target.value = deviceId; return; }\n")
    js = _drop(js, r"^  // Re-check devices \+ license .*\n(?:  // .*\n){3}")
    if re.search(r"openLicense|renderLicense|\blicensed?\b|\.locked\b|#pro\b|無料版|Pro 版", js + html + css):
        raise ValueError("Review new map tier controls before publishing")
    for path, content in ((index, html), (script, js), (style, css)):
        path.write_text(content, encoding="utf-8")
