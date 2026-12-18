"""Localize the server views and the same views embedded in the Android APK.

Parse strings rather than replacing words globally. Neither the site's scripts nor
any of its npm dependencies run during extraction. Keep HTML, JS expressions,
addresses, selectors, event names and API values out of the translation catalog.
"""
from html import escape, unescape
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import subprocess

_CATALOG = json.loads(Path(__file__).with_name("web.json").read_text("utf-8"))
_KEEP = {"Tag Tracker", "Google Find Hub", "OpenStreetMap", "CSV", "GPX", "m"}
_ATTR = re.compile(r"""(?<!\S)(?:title|placeholder|aria-label|alt)\s*=\s*(["'])(.*?)\1""", re.I | re.S)
_JA = re.compile(r"[ぁ-んァ-ヿ一-龯]")

# Node ships Acorn. Parse as data and never evaluate an upstream script. Positions
# in Acorn use UTF-16; Python counts code points (an emoji may occupy two units).
_PARSER = r"""
const {parse} = require('internal/deps/acorn/acorn/dist/acorn');
const s = require('node:fs').readFileSync(0, 'utf8');
const ast = parse(s, {ecmaVersion: 'latest', sourceType: 'module'});
const strings = [];
function ui(node, parents) {
    for (const p of parents) {
        if (p.type === 'AssignmentExpression')
            return /^(?:textContent|innerText|innerHTML|title|ariaLabel|placeholder|alt)$/.test(p.left.property?.name);
        if (p.type === 'CallExpression' || p.type === 'NewExpression') {
            const name = p.callee.name || p.callee.property?.name;
            if (name === 'setAttribute')
                return /^(?:title|placeholder|aria-label|alt)$/.test(p.arguments[0]?.value) && p.arguments[1] === node;
            return /^(?:alert|confirm|prompt|Error|Notification|bindPopup|bindTooltip|toast|showToast)$/.test(name);
        }
        if (p.type === 'Property') {
            if (p.key === node)
                return parents[2]?.type === 'VariableDeclarator' && parents[2].id?.name === 'bases';
            return /^(?:title|label|message|placeholder)$/.test(p.key.name);
        }
        if (p.type === 'ConditionalExpression' && p.test === node) return false;
        if (p.type === 'BinaryExpression' && p.operator !== '+') return false;
        if (p.type === 'ArrayExpression')
            return parents.some(a => a.type === 'FunctionDeclaration' && a.id.name === 'renderStats');
        if (p.type === 'ReturnStatement')
            return parents.some(a => a.type === 'FunctionDeclaration' && a.id.name === 'ago');
        if (p.type === 'VariableDeclarator')
            return /^(?:text|message|title|label|description|caption)$/.test(p.id.name);
        if (p.type === 'MemberExpression' || p.type === 'TaggedTemplateExpression') return false;
        node = p;
    }
    return false;
}
function walk(n, parents) {
    if (!n || typeof n !== 'object') return;
    if (Array.isArray(n)) return n.forEach(e => walk(e, parents));
    const literal = n.type === 'Literal' && typeof n.value === 'string';
    if (literal || n.type === 'TemplateElement') {
        const start = n.start + Number(literal), end = n.end - Number(literal);
        if (/[A-Za-z]/.test(s.slice(start, end)) && ui(n,parents))
            strings.push([Array.from(s.slice(0,start)).length, Array.from(s.slice(0,end)).length]);
    }
    for (const child of Object.values(n)) walk(child, [n, ...parents]);
}
walk(ast, []);
process.stdout.write(JSON.stringify(strings));
"""


def _js_spans(source, offset=0):
    result = subprocess.run(
        ["node", "--expose-internals", "-e", _PARSER], input=source, text=True,
        capture_output=True, timeout=45, cwd="/",
    )
    if result.returncode:
        raise ValueError("Cannot parse JavaScript: " + result.stderr[:500])
    for begin, end in json.loads(result.stdout):
        raw = source[begin:end]
        # A template placeholder can split a start tag across adjacent chunks.
        # Translate only full text runs; never edit a URL, attribute or expression.
        for match in re.finditer(r"(?:^|>|\\[rnt])([^<>\\]+)", raw):
            chunk = match[1]
            text = chunk.strip()
            if (not re.search("[a-zA-Z]", text) or text in _KEEP or _JA.search(text)
                    or re.match(r'^(?:[\w-]+=|https?://|/|&[a-z]+;|[?&]\w+=)', text)):
                continue
            pos = offset + begin + match.start(1) + len(chunk) - len(chunk.lstrip())
            yield pos, pos + len(text), text, "js"


class _Page(HTMLParser):
    def __init__(self, source):
        super().__init__()
        self.source = source
        self.spans = []
        self.offsets = [0] + [m.end() for m in re.finditer("\n", source)]
        self.feed(source)
        self.close()

    def at(self):
        line, col = self.getpos()
        return self.offsets[line - 1] + col

    def label(self, start, raw):
        text = " ".join(unescape(raw).split())
        if re.search("[a-zA-Z]", text) and text not in _KEEP and not _JA.search(text):
            a = start + len(raw) - len(raw.lstrip())
            self.spans.append((a, start + len(raw.rstrip()), text, "html"))

    def handle_starttag(self, tag, attrs):
        for match in _ATTR.finditer(self.get_starttag_text()):
            self.label(self.at() + match.start(2), match[2])

    def handle_data(self, data):
        if self.cdata_elem == "script":
            if data.strip():
                self.spans.extend(_js_spans(data, self.at()))
        elif self.cdata_elem != "style":
            # Use the original source length (the parser decodes &amp; and &nbsp;).
            start = self.at()
            self.label(start, self.source[start:].split("<", 1)[0])


def _views(root):
    web = Path(root) / "web"
    if web.is_symlink():
        raise ValueError("Refusing symbolic link to web/")
    for name in ("index.html", "login.html", "help.html", "static/app.js", "static/style.css",
                 "static/manifest.webmanifest"):
        if not (web / name).is_file():
            raise ValueError(f"Upstream web layout changed: missing {name}")
    paths = sorted(web.rglob("*"))
    if any(path.is_symlink() for path in paths):
        raise ValueError("Refusing symbolic link under web/")
    for path in paths:
        if path.suffix not in {".html", ".js", ".mjs"} or path.name.endswith(".min.js"):
            continue
        source = path.read_text("utf-8")
        spans = _Page(source).spans if path.suffix == ".html" else list(_js_spans(source))
        yield path, source, spans


def missing(root):
    """Return new UI labels for the shared translation cache."""
    return sorted({key for _, _, spans in _views(root) for _, _, key, _ in spans} - _CATALOG.keys())


def _translate(source, spans, translations):
    stop = len(source)
    for a, b, key, kind in sorted(set(spans), reverse=True):
        if a < 0 or b > stop or a >= b:
            raise ValueError("Overlapping localization ranges")
        stop = a
        value = translations.get(key)
        if not isinstance(value, str) or not _JA.search(value) or re.search(r"[<>\x00-\x1f]", value):
            raise ValueError(f"Missing or invalid Japanese web text: {key!r}")
        if kind == "html":
            value = escape(value, quote=True)
        else:
            value = json.dumps(value, ensure_ascii=False)[1:-1]
            value = value.replace("'", r"\'").replace("`", r"\`").replace("$" + "{", r"\$" + "{")
        source = source[:a] + value + source[b:]
    return source


def _once(source, before, after):
    if source.count(before) != 1:
        raise ValueError("Upstream web code changed around " + before[:64])
    return source.replace(before, after)


def _map(source):
    source = _once(source, "toLocaleString([],", "toLocaleString('ja-JP',")
    source = _once(source, "reverse?format=jsonv2&", "reverse?format=jsonv2&accept-language=ja&")
    source = _once(source, "L.control.zoom({", "L.control.zoom({ zoomInTitle: '拡大', zoomOutTitle: '縮小',")
    source = _once(source, "const saved = store.get('layer');", """const savedLayer = store.get('layer');
  const saved = ({
    'Google Streets': 'Google マップ', 'Google Satellite': 'Google 航空写真',
    'Google Hybrid': 'Google 航空写真＋地図', 'Satellite (Esri)': '航空写真（Esri）'
  })[savedLayer] || savedLayer;""")
    source = _once(source, "L.control.layers(control, null, { position: 'topright' }).addTo(map);",
                  """const layerSwitch = L.control.layers(control, null, { position: 'topright' }).addTo(map);
  const switchButton = layerSwitch.getContainer().querySelector('.leaflet-control-layers-toggle');
  if (switchButton) {
    switchButton.title = '地図の種類';
    switchButton.setAttribute('aria-label', switchButton.title);
  }""")
    return source


_STYLES = """
/* Japanese header, date range and action buttons on small cover screens. */
:lang(ja) .panel-head { gap: 5px; flex-wrap: wrap; }
:lang(ja) .sync-badge { padding-inline: 7px; gap: 4px; }
:lang(ja) .panel-body { grid-template-columns: minmax(0, 1fr); }
:lang(ja) .row > button { padding-inline: 4px; min-width: 76px; }
:lang(ja) .latest, :lang(ja) .muted { overflow-wrap: anywhere; }
:lang(ja) .custom { grid-template-columns: minmax(0, 1fr); }
:lang(ja) .custom button { grid-column: auto; }
:lang(ja) .custom input { min-width: 0; }
@media (max-width: 385px) {
  :lang(ja) .panel-head { padding-inline: 10px; }
  :lang(ja) .panel-head .brand { font-size: 14px; }
  :lang(ja) .sync-badge { font-size: 10px; }
}
"""


def apply(root, additions=None):
    """Apply reviewed terms first and refuse to ship unrecognized UI labels."""
    translations = {**(additions or {}), **_CATALOG}
    pending = {}
    for path, source, spans in _views(root):
        text = _translate(source, spans, translations)
        if path.suffix == ".html":
            text = _once(text, '<html lang="en">', '<html lang="ja">')
            _Page(text)  # Check the syntax of the translated inline scripts.
        else:
            if path == Path(root) / "web/static/app.js":
                text = _map(text)
            list(_js_spans(text))  # Parse the translated JavaScript again.
        pending[path] = text
    css = Path(root) / "web/static/style.css"
    manifest = css.with_name("manifest.webmanifest")
    pending[css] = css.read_text("utf-8") + _STYLES
    obj = json.loads(manifest.read_text("utf-8"))
    obj["lang"] = "ja"
    pending[manifest] = json.dumps(obj, ensure_ascii=False, indent=2) + "\n"
    for path, text in pending.items():
        path.write_text(text, encoding="utf-8")
