// A common 24px stroke grid for map, sheet and navigation controls.
(() => {
  const paths = {
    check: 'M4 12.5 9.5 18 20 6',
    back: 'M20 12H4m7-7-7 7 7 7',
    next: 'm9 6 6 6-6 6',
    down: 'm6 9 6 6 6-6',
    x: 'M6 6l12 12m0-12L6 18',
    layers: 'M12 3 2 9l10 6 10-6L12 3ZM3 14l9 5 9-5',
    locate: 'M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0ZM12 1v3m0 16v3M1 12h3m16 0h3M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
    refresh: 'M20 5v6h-6M20 11a8 8 0 1 0-1.8 6.2',
    dots: 'M5 12h.01M12 12h.01M19 12h.01',
    devices: 'M11 17H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h13a2 2 0 0 1 2 2v1M6 20h5M8 17v3M15 9h5q2 0 2 2v8q0 2-2 2h-5q-2 0-2-2v-8q0-2 2-2ZM17 18h1',
    history: 'M3 5v5h5m-5 0a9 9 0 1 1 1.6 7M12 7v5l3.5 2.3',
    archive: 'M3 3h18v5H3zM5 8v11q0 2 2 2h10q2 0 2-2V8M9 12h6',
    settings: 'M10 2h4l.6 2.5 2 .9L19 4.2l2.8 3.6-1.9 2 .2 2.4 1.9 1.9-2.3 4-2.7-.7-2 1.4-.6 2.9H9.7l-.6-2.8-2.3-1.3-2.5.5-2.2-3.9L4 12.1l.1-2.3-1.8-2 2.6-3.6 2.5 1.2 2-.9L10 2ZM15.4 12a3.4 3.4 0 1 1-6.8 0 3.4 3.4 0 0 1 6.8 0Z',
    sound: 'M11 4 5.5 9H2v6h3.5l5.5 5V4Zm4.5 4.5a5 5 0 0 1 0 7m3-10a9.5 9.5 0 0 1 0 13',
    route: 'M10.7 2.5a1.8 1.8 0 0 1 2.6 0l8.2 8.2a1.8 1.8 0 0 1 0 2.6l-8.2 8.2a1.8 1.8 0 0 1-2.6 0l-8.2-8.2a1.8 1.8 0 0 1 0-2.6ZM9 15v-3q0-1 1-1h6m-2.5-2.5L16 11l-2.5 2.5',
    shield: 'M12 2 4 5v6c0 6 4 9 8 11 4-2 8-5 8-11V5L12 2ZM8.5 12l2.2 2.2 4.8-5',
    share: 'M8 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0Zm13-7a3 3 0 1 1-6 0 3 3 0 0 1 6 0Zm0 14a3 3 0 1 1-6 0 3 3 0 0 1 6 0ZM7.6 10.6l7.8-4.2m-7.8 7 7.8 4.2',
    export: 'M12 2v13m-5-5 5 5 5-5M4 15v4q0 2 2 2h12q2 0 2-2v-4',
    calendar: 'M5 5h14q2 0 2 2v12q0 2-2 2H5q-2 0-2-2V7q0-2 2-2ZM7 3v4m10-4v4M3 10h18M8 15h2m4 0h2',
    play: 'M8 5v14l11-7Z', pause: 'M7.5 6v12m9-12v12',
    points: 'M7 6a2.5 2.5 0 1 1-5 0 2.5 2.5 0 1 1 5 0ZM22 18a2.5 2.5 0 1 1-5 0 2.5 2.5 0 1 1 5 0ZM7 6h8a3 3 0 0 1 0 6H9a3 3 0 0 0 0 6h8',
    pin: 'M20 10c0 5.5-8 12-8 12S4 15.5 4 10a8 8 0 1 1 16 0ZM15 10a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
    edit: 'm4 16 12-12q2-2 4 0t0 4L8 20l-5 1 1-5Zm10-10 4 4',
    logout: 'M10 3H5Q3 3 3 5v14q0 2 2 2h5M9 12h12m-5-5 5 5-5 5',
    cloud: 'M6 18a4.5 4.5 0 0 1-.6-9A7 7 0 0 1 19 10a4.1 4.1 0 0 1-1 8Z',
    link: 'M10 14a5 5 0 0 0 7 0l4-4a5 5 0 0 0-7-7l-2 2M14 10a5 5 0 0 0-7 0l-4 4a5 5 0 0 0 7 7l2-2'
  };
  window.icon = (key) => '<svg class="ico" viewBox="0 0 24 24" aria-hidden="true" fill="' +
    (key === 'play' ? 'currentColor' : 'none') + '" stroke="currentColor" stroke-width="' +
    (key === 'dots' || key === 'pause' ? 3.6 : 1.85) + '" stroke-linecap="round" stroke-linejoin="round"><path d="' + paths[key] + '"/></svg>';
  document.querySelectorAll('[data-icon]').forEach(el => { el.innerHTML = icon(el.dataset.icon); });
})();
