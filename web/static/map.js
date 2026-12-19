/* All overlays are drawn locally. Tiles never receive tag names or identifiers. */
window.makeTrackerMap = (choose, selectPoint) => {
  'use strict';
  const canvas = document.getElementById('map');
  const map = L.map(canvas, {zoomControl:false, preferCanvas:true, minZoom:2, zoomSnap:0.5,
    attributionControl:true, trackResize:false, zoomAnimation:false, fadeAnimation:true});
  map.attributionControl.setPrefix(false);
  const layers = [
    ['Google マップ', 'https://{s}.google.com/vt/lyrs=m&hl=ja&x={x}&y={y}&z={z}', '© Google',21],
    ['OpenStreetMap', 'https://tile.openstreetmap.org/{z}/{x}/{y}.png','© OpenStreetMap contributors',19],
    ['Google 航空写真＋地図', 'https://{s}.google.com/vt/lyrs=y&hl=ja&x={x}&y={y}&z={z}','© Google',21],
    ['Google 航空写真', 'https://{s}.google.com/vt/lyrs=s&x={x}&y={y}&z={z}','© Google',21],
    ['航空写真（Esri）','https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', '© Esri',19]
  ];
  const error = document.getElementById('tileError');
  let tiles, current, ok = false, remembered;
  try { remembered = localStorage.getItem('layer'); } catch {}
  function changeLayer(i) {
    const [name,url,attrib,maxZoom] = layers[i];
    if (tiles) tiles.remove();
    current=i;
    canvas.classList.toggle('imagery',i>1);
    error.hidden=true;
    const next=L.tileLayer(url,{attribution:attrib,subdomains:['mt0','mt1','mt2','mt3'],
      maxZoom,updateWhenIdle:true,keepBuffer:2});
    tiles=next;
    next.on('loading',()=>{ok=false;});
    next.on('tileload',()=>{if(tiles===next) {error.hidden=true;ok=true;}});
    next.on('load',()=>{if(tiles===next) error.hidden=ok;});
    next.addTo(map);
    if(map.getZoom()>maxZoom) map.setZoom(maxZoom);
    try {localStorage.setItem('layer',name);} catch {}
  }
  changeLayer(Math.max(0,layers.findIndex(l=>l[0]===remembered)));
  document.getElementById('retryTile').onclick=()=>changeLayer(current);
  const pins=L.layerGroup().addTo(map), path=L.layerGroup().addTo(map),
    selection=L.layerGroup().addTo(map), dots=L.layerGroup().addTo(map);
  let frame, bounds=[], fitOnSize=true, track=[], showDots=true;
  function resize() {
    map.invalidateSize({pan:true,animate:false,debounceMoveend:true});
    if(fitOnSize) fit();
  }
  function fit(resetEmpty=false) {
    fitOnSize=true;
    if (!bounds.length) { if(resetEmpty || !Number.isFinite(map.getZoom())) map.setView([36,138],5); return; }
    const height=canvas.clientHeight, width=canvas.clientWidth;
    const top = Math.min(80, Math.floor(height * .34));
    map.fitBounds(bounds, {paddingTopLeft:[Math.min(48,width*.18),top],
      paddingBottomRight:[Math.min(65,width*.21),Math.min(66,height*.28)],maxZoom:16,animate:false});
  }
  function handleSize() {
    cancelAnimationFrame(frame);
    frame=requestAnimationFrame(resize);
  }
  if(window.ResizeObserver) new ResizeObserver(handleSize).observe(canvas);
  else window.addEventListener('resize',handleSize);
  map.on('dragstart',()=>{fitOnSize=false;});
  canvas.addEventListener('wheel',()=>{fitOnSize=false;},{passive:true});
  canvas.addEventListener('touchstart',e=>{if(e.touches.length>1)fitOnSize=false;},{passive:true});
  function marker(d,ll,live) {
    const size=live?60:46;
    const icon=L.divIcon({className:'pin'+(live?' pin-live':''),iconSize:[size,size],
      iconAnchor:[size/2,size*1.1+3],
      html:'<div class="pin-core"><div class="product">'+deviceArt(d.name,d.id)+'</div></div>'});
    const pin=L.marker(ll,{icon,keyboard:true,riseOnHover:true,title:d.name});
    pin.on('add',()=>pin.getElement()?.setAttribute('aria-label',d.name));
    pin.on('click',()=>choose(d.id)).addTo(pins);
  }
  function radius(ll,r,group) {
    if(r>0) L.circle(ll,{radius:r,weight:1.2,color:'#3279db',opacity:.25,fillOpacity:.11,interactive:false}).addTo(group);
  }
  const valid=p=>p && Number.isFinite(p.lat) && Number.isFinite(p.lon);
  function clear() {
    [pins,path,selection,dots].forEach(l=>l.clearLayers());
    track=[];bounds=[];
  }
  function overview(devices,reset) {
    clear();
    for(const d of devices) {
      if(d.last_lat==null || d.last_lon==null) continue;
      const ll=[d.last_lat,d.last_lon];bounds.push(ll);
      marker(d,ll,false);
    }
    // Avoid leaving an archived device's location centered on an empty overview.
    if(reset || !bounds.length || !Number.isFinite(map.getZoom())) fit(true);
  }
  function renderDots() {
    dots.clearLayers();
    if (!showDots) return;
    // Keep the map responsive with years of logs. All records remain in the list and player.
    const step=Math.max(1, Math.ceil(track.length / 850));
    for(let i=0;i<track.length;i+=step) {
      const p=track[i];
      L.circleMarker([p.lat,p.lon],{radius:i===0?5:3.8,weight:2,opacity:1,color:'#fff',
        fillColor:i?'#3d73e0':'#00876c',fillOpacity:1}).on('click',()=>selectPoint(p)).addTo(dots);
    }
  }
  function route(d,rows,details,reset) {
    clear();
    track=rows.filter(valid).reverse();
    bounds=track.map(p=>[p.lat,p.lon]);
    if(bounds.length>1) {
      const opts={interactive:false,smoothFactor:.6,opacity:.96};
      L.polyline(bounds,{...opts,color:'#fff',weight:7.5}).addTo(path);
      L.polyline(bounds,{...opts,color:'#3a76e9',weight:4.3}).addTo(path);
    }
    renderDots();
    const latest=details && d.last_lat!=null && d.last_lon!=null ?
      {lat:d.last_lat,lon:d.last_lon,accuracy:d.last_accuracy} : rows.find(valid);
    if(latest){
      const ll=[latest.lat,latest.lon];
      if(details) bounds.push(ll);
      radius(ll,latest.accuracy,pins);
      marker(d,ll,true);
    }
    if(reset || !Number.isFinite(map.getZoom())) fit();
  }
  function focus(point,label,index) {
    if(!valid(point))return;
    fitOnSize=false;
    selection.clearLayers();
    const playing=Number.isInteger(index);
    if(playing && index>0) {
      L.polyline(track.slice(0,index+1).map(p=>[p.lat,p.lon]),{
        weight:5,color:'#e78136',opacity:1,interactive:false}).addTo(selection);
    }
    const ll=[point.lat,point.lon];
    radius(ll,point.accuracy,selection);
    const bubble=L.circleMarker(ll,{radius:7,weight:3,color:'#fff',fillColor:'#244cbe',fillOpacity:1})
      .addTo(selection);
    const text=document.createElement('span');text.textContent=label;
    bubble.bindTooltip(text,{permanent:true,direction:'top',className:'log-bubble',offset:[0,-9],opacity:1}).openTooltip();
    if(!playing) map.setView(ll,Math.max(16,map.getZoom()),{animate:false});
    else if(!map.getBounds().pad(-.19).contains(ll))map.panTo(ll,{animate:false});
  }
  return {
    overview,route,focus,resize,fit:()=>{selection.clearLayers();fit();},
    changeLayer,layers:()=>layers.map((l,i)=>({name:l[0],selected:i===current})),
    showPoints:on=>{showDots=on;renderDots();}
  };
};
