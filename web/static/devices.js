// Self-contained artwork for the device sheet and pins. No device data leaves the page.
(() => {
  'use strict';
  let serial = 0;
  const colors = {
    ink: ['#626975', '#32363e', '#13171c'],
    rubber: ['#37393d', '#1e2024', '#080a0d'],
    rim: ['#b4bbc3', '#535862', '#0e1013'],
    silver: ['#fafcfe', '#cbd2db', '#7d8794'],
    pearl: ['#ffffff', '#f0efeb', '#bbbec0'],
    sage: ['#b7cbaa', '#6e9474', '#365446'],
    blue: ['#b7ddf2', '#7397c0', '#394e85'],
    coral: ['#ffcab4', '#e38e78', '#a9534b'],
    gold: ['#fff3a0', '#f8d640', '#c59814'],
    ochre: ['#deb175', '#b17243', '#73452c'],
    leather: ['#ae6d44', '#8b4b2c', '#512c21'],
    glass: ['#afdfec', '#598898', '#1e3148'],
    mist: ['#e5f1f9', '#c5bfea', '#6b6993'],
  };

  function gradient(id, key) {
    if (key === 'shade') {
      return `<radialGradient id="${id}"><stop stop-color="#1b2236" stop-opacity=".25"/>
        <stop offset="1" stop-color="#1b2236" stop-opacity="0"/></radialGradient>`;
    }
    const [a, b, c] = colors[key];
    return `<linearGradient id="${id}" x1=".15" y1="0" x2=".82" y2="1">
      <stop stop-color="${a}"/><stop offset=".53" stop-color="${b}"/><stop offset="1" stop-color="${c}"/>
    </linearGradient>`;
  }

  const puck = tone => `<g transform="rotate(-17 32 32)">
    <ellipse cx="32" cy="33" rx="23" ry="23.5" fill="$${tone}" stroke="#71808d" stroke-opacity=".4"/>
    <ellipse cx="32" cy="33" rx="23" ry="23.5" fill="#000" opacity=".22"/>
    <circle cx="32" cy="30.7" r="22.6" fill="$${tone}" stroke="#fff" stroke-opacity=".4"/>
    <circle cx="32" cy="30.7" r="18.8" stroke="#000" stroke-opacity=".13"/>
    <circle cx="32" cy="31.4" r="18.8" stroke="#fff" stroke-opacity=".2"/>
    <circle cx="32" cy="30.7" r="11.7" fill="$${tone}" stroke="#fff" stroke-opacity=".2"/>
    <circle cx="32" cy="15.8" r="1.2" fill="#171c26" opacity=".52"/>
    <path d="M14 24Q19 10 34 10" stroke="#fff" stroke-opacity=".4"/>
  </g>`;

  const fob = tone => `<g transform="rotate(29 32 32)">
    <path fill="$${tone}" fill-rule="evenodd" stroke="#626d79" stroke-width=".85" stroke-opacity=".48" d="M32 6C23 6 10 19 10 35a22 22 0 0 0 44 0C54 19 41 6 32 6Zm0 5a4 4 0 1 1 0 8 4 4 0 0 1 0-8Z"/>
    <path d="M11 37a21 21 0 0 0 42 0" stroke="#000" stroke-opacity=".22" stroke-width="2.4"/>
    <circle cx="32" cy="15" r="4.5" stroke="#000" stroke-opacity=".23"/>
    <circle cx="32" cy="36" r="15.3" fill="$${tone}" stroke="#fff" stroke-opacity=".32"/>
    <path d="M18 17Q25 6 33 7" stroke="#fff" stroke-opacity=".48" stroke-width="1.5"/>
  </g>`;

  const square = tone => `<g transform="rotate(14 32 32)">
    <path fill="$${tone}" fill-rule="evenodd" stroke="#626d79" stroke-width=".85" stroke-opacity=".48" d="M25 10H39Q54 10 54 25V39Q54 54 39 54H25Q10 54 10 39V25Q10 10 25 10Zm-3 6a5 5 0 1 1 0 10 5 5 0 0 1 0-10Z"/>
    <path d="M11.5 39Q11 52.6 25 52.6H39Q52.6 52.6 52.6 39" stroke="#000" opacity=".16" stroke-width="2.6"/>
    <path d="M12 24Q12 11.5 25 11.5H37" stroke="#fff" opacity=".4" stroke-width="1.4"/>
    <circle cx="22" cy="21" r="5.2" stroke="$rim" stroke-width="1.5"/>
    <circle cx="36" cy="35" r="10.7" fill="$${tone}" stroke="#fff" stroke-opacity=".26"/>
  </g>`;

  const clip = `<g transform="rotate(-29 32 32)">
    <path d="M11 24a23 23 0 0 1 42 0" stroke="$gold" stroke-width="6"/>
    <path d="M13 34a19 19 0 0 0 38 0V29a19 19 0 0 0-38 0Z" fill="$rubber" transform="translate(0 4)"/>
    <rect x="11" y="15" width="42" height="37" rx="18.5" fill="$ink" stroke="$rim" stroke-width="2"/>
    <path d="M14 26C18 16 36 12 46 22" stroke="#fff" stroke-opacity=".28"/>
    <circle cx="32" cy="47" r="1.3" fill="#d7dbe1"/>
  </g>`;
  const card = `<circle cx="32" cy="32" r="25" fill="$gold"/>
    <g transform="rotate(13 32 32)">
      <rect x="15" y="6" width="34" height="54" rx="4" fill="$rubber"/>
      <rect x="15" y="4" width="34" height="54" rx="4" fill="$ink" stroke="#ffffff" stroke-opacity=".4"/>
      <circle cx="23" cy="12" r="1.5" fill="#94a2ad"/>
      <path d="M36 51h7" stroke="#81888d" stroke-width="2"/>
    </g>`;

  const wallet = `<g transform="rotate(-11 32 32)">
    <rect x="5" y="14" width="53" height="38" rx="7" fill="$leather"/>
    <rect x="10" y="12" width="42" height="26" rx="3" fill="$blue" transform="rotate(-7 31 25)"/>
    <rect x="11" y="15" width="43" height="19" rx="3" fill="$pearl"/>
    <rect x="5" y="19" width="53" height="34" rx="6" fill="$ochre"/>
    <rect x="8" y="22" width="47" height="28" rx="4" stroke="#653419" stroke-opacity=".55" stroke-dasharray="2 2"/>
    <rect x="37" y="30" width="23" height="12" rx="4" fill="$leather"/>
    <circle cx="44" cy="36" r="3" fill="$gold"/>
  </g>`;

  const keys = `<g transform="rotate(14 32 32)">
    <path d="M28 20v28l-6 8-5-5 3-3-2-3 4-4-1-19Z" fill="$silver" stroke="#8d96a2" stroke-linejoin="round" transform="rotate(24 28 20)"/>
    <circle cx="28" cy="21" r="10" fill="$silver" stroke="#838996"/>
    <circle cx="28" cy="21" r="4" fill="#646d78"/>
    <path d="M28 21Q24 1 37 5T39 26" stroke="#656b76" stroke-width="4"/>
    <path d="M27.5 19Q25 2 37 5T40 24" stroke="#e4e9ef" stroke-width="2"/>
    <rect x="27" y="18" width="26" height="39" rx="12" fill="$ink" stroke="$rim" stroke-width="2.4"/>
    <path d="M37 23h6" stroke="#8e97a0" stroke-width="2"/>
    <circle cx="40" cy="39" r="6" fill="$blue" stroke="#919cab"/>
  </g>`;

  const suitcase = `<g transform="rotate(9 32 32)">
    <path d="M25 22V5H39V22" stroke="$rim" stroke-width="3"/>
    <path d="M25 5H39M21 55V58M43 55V58" stroke="#34393f" stroke-width="5"/>
    <rect x="12" y="15" width="40" height="41" rx="7" fill="$blue" stroke="#43566b"/>
    <path d="M21 21v28M28 21v28M35 21v28M42 21v28" stroke="#17243b" stroke-width="3" opacity=".23"/>
    <path d="M20 21v28M27 21v28M34 21v28M41 21v28" stroke="#fff" stroke-width="1.5" opacity=".38"/>
    <rect x="37" y="17" width="10" height="15" rx="2" transform="rotate(-24 42 24)" fill="$gold"/>
  </g>`;

  const phone = fold => `<g>
    ${fold ? `<rect x="8" y="7" width="24" height="50" rx="3" fill="$silver" stroke="#85929b"/>
      <rect x="10" y="10" width="6.5" height="19" rx="3.25" fill="$rim"/>
      <g fill="#17191e" stroke="#697079"><circle cx="13.25" cy="13.5" r="2.7"/>
      <circle cx="13.25" cy="19.5" r="2.7"/><circle cx="13.25" cy="25.5" r="2.7"/></g>` : ''}
    <g transform="translate(${fold ? 29 : 17} 4)">
      <rect width="30" height="56" rx="4" fill="$rubber" stroke="$rim" stroke-width="1.5"/>
      <rect x="1.7" y="1.7" width="26.6" height="52.6" rx="2.7" fill="$glass"/>
      <path d="M1.7 47Q8 24 28.3 18V51Q28.3 54.3 25 54.3H5Q1.7 54.3 1.7 51Z" fill="$mist"/>
      <path d="M1.7 47Q22 44 28.3 27V51Q28.3 54.3 25 54.3H5Q1.7 54.3 1.7 51Z" fill="$ink"/>
      <circle cx="15" cy="4" r="1.4" fill="#131419"/>
      <path d="M12 52H18" stroke="#fff" stroke-opacity=".6"/>
    </g>
  </g>`;

  const bud = `<g transform="translate(.5 1.7) scale(.94) rotate(-32 15 31)">
    <rect x="17" y="33" width="13" height="12" rx="5.5" fill="$rubber" stroke="#646971" stroke-width=".7"/>
    <ellipse cx="14" cy="31" rx="11.6" ry="14.7" fill="$rubber"/>
    <ellipse cx="13.3" cy="29" rx="10.4" ry="12.6" fill="$ink" stroke="#626568"/>
    <path d="M5 27Q9 13 19 20" stroke="#b7c3cd" opacity=".55" stroke-width="1.5"/>
    <circle cx="15.5" cy="37" r="1.5" fill="#d5a85f"/>
  </g>`;
  const headphones = `<g transform="rotate(16 32 32)">
    <path d="M11 40V30A21 22 0 0 1 53 30V40" stroke="$rubber" stroke-width="6"/>
    <path d="M11 30A21 22 0 0 1 53 30" stroke="$ink" stroke-width="6"/>
    <path d="M10 26Q14 5 34 6" stroke="#989da6" stroke-width="1.6"/>
    <g transform="rotate(-9 15 43)">
      <rect x="11" y="30" width="15" height="27" rx="7.5" fill="$rubber" stroke="#646971" stroke-width=".65"/>
      <rect x="5" y="30" width="13" height="25" rx="6" fill="$ink" stroke="#4c535b"/>
    </g>
    <g transform="rotate(9 49 43)">
      <rect x="38" y="30" width="15" height="27" rx="7.5" fill="$rubber" stroke="#646971" stroke-width=".65"/>
      <rect x="46" y="30" width="13" height="25" rx="6" fill="$ink" stroke="#4c535b"/>
    </g>
  </g>`;

  function choose(name, id) {
    if (/fold|折りたたみ|フォールド/.test(name)) return phone(true);
    if (/headphone|wh[- ]?\d|ヘッド[ホフ]ォ?ン/.test(name)) return headphones;
    if (/buds|earphone|airpods|wf[- ]?\d|イヤ[ホフ]ォ?ン|イヤバッズ/.test(name))
      return bud + `<g transform="translate(64 0) scale(-1 1)">${bud}</g>`;
    if (/tile|smart ?tag|スマートタグ/.test(name)) return square('pearl');
    if (/phone|pixel|galaxy|xperia|aquos|スマホ|携帯|スマートフォン/.test(name)) return phone(false);
    if (/card|カード/.test(name)) return card;
    if (/wallet|purse|財布|さいふ|サイフ/.test(name)) return wallet;
    if (/key|鍵|カギ|かぎ/.test(name)) return keys;
    if (/suitcase|luggage|スーツケース|キャリー|旅行|バッグ|かばん|カバン|鞄/.test(name)) return suitcase;
    if (/clip|pebble|switch|クリップ|ペブル/.test(name)) return clip;
    if (/chipolo|チポロ/.test(name)) return fob('blue');
    if (/moto|モトタグ/.test(name)) return puck('ink');
    if (/green|緑|グリーン|こはく/.test(name)) return puck('sage');
    let hash = 2166136261;
    for (const c of id || name) hash = Math.imul(hash ^ c.codePointAt(0), 16777619) >>> 0;
    const shape = [puck, square, fob][hash % 3];
    return shape(['sage', 'ink', 'blue', 'pearl', 'coral', 'gold'][Math.floor(hash / 3) % 6]);
  }

  window.deviceArt = (name, id) => {
    const prefix = 'ttdv' + (++serial) + '-';
    const uses = new Set();
    // Only templates and palette constants are rendered. Names and IDs are never injected.
    const art = choose(String(name || '').normalize('NFKC').toLowerCase(), String(id || ''));
    const content = (`<ellipse cx="32" cy="57" rx="25" ry="3.2" fill="$shade"/>` + art)
      .replace(/\$([a-z]+)/g, (_, key) => {
        uses.add(key);
        return `url(#${prefix + key})`;
      });
    const defs = Array.from(uses, key => gradient(prefix + key, key)).join('');
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" fill="none" stroke="none"
      stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
      <defs>${defs}</defs>${content}</svg>`;
  };
})();
