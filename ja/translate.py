"""Only translate new UI strings. The model runs locally in an unprivileged job."""
import json
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import zipfile
from pathlib import Path

# English -> Japanese archive published in argosopentech/argospm-index (version 1.1).
MODEL = "https://argos-net.com/v1/translate-en_ja-1_1.argosmodel"
BAD = re.compile(r"[%{}<>\\\x00-\x1f]|https?://|\$\(|@\w+")
JA = re.compile("[ぁ-ヿ一-鿿]")


def validate(pairs):
    for s, t in pairs.items():
        if (not isinstance(t, str) or not JA.search(t) or BAD.search(t)
                or BAD.search(s) or len(t) > max(80, len(s) * 3)
                or re.findall(r"\d+", s) != re.findall(r"\d+", t)):
            raise ValueError(f"Translation needs manual review: {s!r}")
    return pairs


def translate(texts):
    if not texts:
        return {}
    if len(texts) > 250 or any(len(s) > 420 or BAD.search(s) for s in texts):
        raise ValueError("Add reviewed translations in ja/ for complex or numerous new strings")
    with tempfile.TemporaryDirectory() as work:
        tmp = Path(work)
        # Don't install anything into the Android/Python build or signing jobs.
        deps = tmp / "packages"
        subprocess.run([sys.executable, "-m", "pip", "install", "--only-binary=:all:",
                        "--target", str(deps), "ctranslate2==4.6.0", "sentencepiece==0.2.1"], check=True)
        sys.path.insert(0, str(deps))
        import ctranslate2
        import sentencepiece
        archive = tmp / "model.zip"
        with urllib.request.urlopen(MODEL, timeout=90) as r, archive.open("wb") as f:
            shutil.copyfileobj(r, f)
        with zipfile.ZipFile(archive) as z:
            files = [n for n in z.namelist() if n.endswith("/metadata.json") and n.count("/") == 1]
            if len(files) != 1:
                raise ValueError("Unexpected model format")
            meta = json.loads(z.read(files[0]))
            if (meta.get("from_code"), meta.get("to_code")) != ("en", "ja"):
                raise ValueError("Unexpected language pair")
            prefix = files[0].split("/")[0] + "/"
            for member in z.infolist():
                name = member.filename.removeprefix(prefix)
                if not re.fullmatch(r"(sentencepiece\.model|model/[a-zA-Z0-9_.-]+\.(?:bin|json|txt))", name):
                    continue
                dest = tmp / name
                dest.parent.mkdir(exist_ok=True)
                with z.open(member) as src, dest.open("xb") as target:
                    shutil.copyfileobj(src, target)
        tokenizer = sentencepiece.SentencePieceProcessor(model_file=str(tmp / "sentencepiece.model"))
        model = ctranslate2.Translator(str(tmp / "model"), device="cpu", compute_type="int8")
        result = model.translate_batch([tokenizer.encode(x.strip(), out_type=str) for x in texts],
                                       beam_size=4, max_batch_size=8, max_decoding_length=384)
        translations = {}
        for s, prediction in zip(texts, result, strict=True):
            jp = tokenizer.decode(prediction.hypotheses[0]).strip()
            translations[s] = s[:len(s)-len(s.lstrip())] + jp + s[len(s.rstrip()):]
        return validate(translations)
