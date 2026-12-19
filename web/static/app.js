(() => {
  'use strict';
  const $ = id => document.getElementById(id);
  const action = name => document.querySelector('[data-act="'+name+'"]');
  const native = window.Native;
  const save = (k,v) => {try {localStorage.setItem(k,v);} catch {}};
  const saved = k => {try {return localStorage.getItem(k);} catch {return null;}};
  const escape = s => String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const now = () => Math.floor(Date.now()/1000);
  const valid = p => Number.isFinite(p?.lat) && Number.isFinite(p?.lon);
  const wide = matchMedia('(min-width:720px),(orientation:landscape) and (min-width:540px)');
  const f = n => String(n).padStart(2,'0');
  const dateValue = d => d.getFullYear()+'-'+f(d.getMonth()+1)+'-'+f(d.getDate())+'T'+f(d.getHours())+':'+f(d.getMinutes());
  const time = ts => {const d=new Date(ts*1000);return f(d.getHours())+':'+f(d.getMinutes());};
  function day(ts,short=false) {
    const d=new Date(ts*1000),today=new Date();
    if(d.toDateString()===today.toDateString()) return '今日';
    const y=today.getFullYear();
    today.setDate(today.getDate()-1);
    if(d.toDateString()===today.toDateString()) return '昨日';
    const prefix=d.getFullYear()===y?'':d.getFullYear()+'/';
    return short?prefix+(d.getMonth()+1)+'/'+d.getDate():prefix+(d.getMonth()+1)+'月'+d.getDate()+'日';
  }
  function latest(d){ return d.last_seen_ts || d.last_ts; }
  function lastLabel(d) {
    const t=latest(d);
    if(!t)return d.last_error?'位置情報を取得できません':'検出待ち';
    if(now()-t<60)return 'たった今';
    if(now()-t<3600)return Math.floor((now()-t)/60)+'分前';
    return day(t)+' '+time(t);
  }
  const shortStamp = t => day(t,true)+' '+time(t);
  const coords = p => p.lat.toFixed(5)+', '+p.lon.toFixed(5);
  // The archive selection is temporary and never replaces the saved active device.
  const selected = () => archiveId===null ? devices.find(d=>d.id===id) : archived.find(d=>d.id===archiveId);
  const MAX_TIME=2**40;
  let devices=[],id=saved('device'),guard=false,page='list',mode='middle',snapshot,epoch=0,refreshId=0;
  let archived=[],archiveId=null;
  let rows=[],total=0,shown=0,period='all',start=0,end=MAX_TIME,custom,route=[],timer,noteTimer;
  let showPoints=saved('dots')!=='0',auto=saved('auto')!=='0',focusId,showing=null;
  const map=makeTrackerMap(key=>{if(page==='list')choose(key);else if(selected()?.id===key)map.fit();},focus);
  map.showPoints(showPoints);
  action('points').setAttribute('aria-pressed',String(showPoints));
  function notify(text) {
    clearTimeout(noteTimer); $('toast').textContent=text; $('toast').hidden=false;
    noteTimer=setTimeout(()=>{$('toast').hidden=true;},3400);
  }
  const error = e => notify(e?.message||'通信できませんでした。もう一度お試しください。');
  async function api(path,method='GET',body) {
    const options={method,credentials:'same-origin',cache:'no-store'};
    if(body){options.headers={'Content-Type':'application/json'};options.body=JSON.stringify(body);}
    const res=await fetch('/api/'+path,options);
    if(res.status===401){location.href='/login';throw new Error('ログインしてください。');}
    const data=await res.json().catch(()=>({}));
    if(!res.ok)throw new Error(data.detail||'読み込めませんでした。');
    return data;
  }
  const data = {
    devices:async()=>native?JSON.parse(native.devices()):api('devices'),
    page:async(key,a,b,n,last)=>{
      const ts=last?.ts||0, cursor=last?.id||0;
      return native?JSON.parse(native.historyPage(key,a,b,n,ts,cursor)):
        api('history-page/'+encodeURIComponent(key)+'?'+new URLSearchParams({start:a,end:b,limit:n,before_ts:ts,before_id:cursor}));
    },
    poll:()=>native?native.pollNow():api('poll-now','POST'),
    locate:key=>native?native.locateNow(key):api('locate/'+encodeURIComponent(key),'POST'),
    ring:key=>native?native.playSound(key):api('sound/'+encodeURIComponent(key),'POST'),
    park:on=>native?native.setParked(on):api('guard','POST',{parked:on}),
    rename:(key,name)=>native?native.rename(key,name):api('devices/'+encodeURIComponent(key),'PUT',{name})
  };

  // The map stays above a draggable sheet on phones and beside it on a wide display.
  const sheet=$('sheet'),layout=$('layout'),handle=$('handle');
  const heights=()=>({peek:Math.min(113,innerHeight*.32),middle:Math.max(185,Math.round(innerHeight*(page==='list'?.59:.56))),full:Math.max(214,innerHeight-115)});
  function snap(next) {
    mode=next;
    const peek=!wide.matches&&mode==='peek';
    layout.classList.toggle('peek',peek);
    if(peek)$('scroll').scrollTop=0;
    handle.setAttribute('aria-expanded',String(!peek));
    layout.style.setProperty('--sheet',heights()[mode]+'px');
    window.requestAnimationFrame(map.resize);
  }
  let drag=null,dragged=false;
  handle.onpointerdown=e=>{
    handle.setPointerCapture(e.pointerId);
    drag={y:e.clientY,height:sheet.offsetHeight}; dragged=false;
  };
  handle.onpointermove=e=>{
    if(!drag||wide.matches)return;
    const dy=drag.y-e.clientY;
    if(Math.abs(dy)<4&&!dragged)return;
    dragged=true;
    const h=heights();
    layout.style.setProperty('--sheet',Math.max(h.peek,Math.min(h.full,drag.height+dy))+'px');
  };
  handle.onpointerup=handle.onpointercancel=()=>{
    drag=null;
    const h=heights(),y=sheet.offsetHeight;
    if(dragged)snap(Object.keys(h).sort((a,b)=>Math.abs(h[a]-y)-Math.abs(h[b]-y))[0]);
  };
  handle.onclick=e=>{if(!dragged||!e.detail)snap(mode==='peek'?'middle':mode==='middle'?'full':'peek');dragged=false;};
  window.addEventListener('resize',()=>snap(mode));
  if(wide.addListener)wide.addListener(()=>snap(mode));

  function go(next) {
    if(page==='archive')$('archived').replaceChildren();
    stop();epoch++;page=next;layout.dataset.page=next;
    if(next!=='history')archiveId=null;
    ['list','archive','detail','history'].forEach(v=>{$(v).hidden=v!==next;});
    for(const b of document.querySelectorAll('nav button')) {
      if(b.dataset.act===(next==='history'?'history':'list'))b.setAttribute('aria-current','page');
      else b.removeAttribute('aria-current');
    }
    $('scroll').scrollTop=0; snap('middle');
    map.resize();
  }
  function list(reset=true){
    if(page!=='list')go('list');
    else if(reset)snap('middle');
    map.overview(devices,reset);
  }
  function archive(){
    go('archive');
    map.overview([],true);
    renderArchive();
  }
  function renderArchive(){
    $('archiveCount').textContent=archived.length.toLocaleString()+' 件';
    $('archived').innerHTML=archived.map((d,i)=>
      '<button class="device" data-archived="'+i+'"><span class="art">'+deviceArt(d.name,d.id)+'</span>'+
      '<span class="grow"><b>'+escape(d.name)+'</b><small>'+shortStamp(d.archived_at)+' にアーカイブ</small></span>'+
      icon('next')+'</button>').join('')||empty('アーカイブは空です','');
  }
  function empty(title,body,act,label) {
    return '<div class="empty"><div class="empty-icon">'+icon('pin')+'</div><strong>'+escape(title)+'</strong>'+
      escape(body)+(act?'<button class="text" data-act="'+act+'">'+label+'</button>':'')+'</div>';
  }
  function pollMessage(p){
    if(p.running)return '確認中…';
    if(p.last_error){
      // Older builds saved raw exceptions. Never display the error or unknown codes.
      switch(p.error_code){
        case 'auth':return native?'設定で Google アカウントの連携と暗号鍵の解除を確認してください。':'サーバーの Google アカウント連携を確認してください。';
        case 'connection':return 'Find Hub に接続できません。通信環境を確認して再度更新してください。';
        case 'rate_limit':return 'Find Hub の利用制限中です。時間をおいて更新してください。';
        case 'format':return 'タグ一覧を読み取れません。時間をおいて更新してください。';
        case 'storage':return '履歴を保存できません。空き容量を確認してください。';
        case 'location':return '位置情報を取得できません。時間をおいて更新してください。';
        default:return '確認できませんでした。右上の更新ボタンでもう一度お試しください。';
      }
    }
    return p.roster_only?'タグ一覧を更新しました':p.last_run?'最終確認 '+shortStamp(p.last_run):'';
  }
  function renderList(state){
    const p=state.poller||{},b=state.backup||{},sync=$('sync');
    const failed=!p.running && !!p.last_error;
    action('archive').hidden=!archived.length;
    $('devices').innerHTML=devices.map((d,i)=>
      '<button class="device" data-device="'+i+'"><span class="art">'+deviceArt(d.name,d.id)+'</span>'+
      '<span class="grow"><b>'+escape(d.name)+'</b><small class="'+(latest(d)&&now()-latest(d)<3600?'fresh':'')+
      '">'+escape(d.last_place?d.last_place+' · ':'')+lastLabel(d)+'</small></span>'+icon('next')+'</button>').join('')||
      (archived.length?empty('デバイスがありません','保存済みの履歴はアーカイブから確認できます。'):
      failed||p.running?'':
      empty('デバイスがありません',native?'設定でアカウントを連携し、タグの一覧を取得してください。':'タグの検出を待っています。',native?'settings':'sync',native?'設定を開く':'もう一度確認'));
    const summary=[pollMessage(p),
      !p.running&&!failed&&p.archive_deferred?'自動アーカイブは次回の確認まで保留中です':'',
      b.enabled?b.last_error?'同期エラー':b.last_run?'同期済み':'同期準備中':''].filter(Boolean);
    sync.classList.toggle('issue',failed);
    sync.setAttribute('role','status');
    sync.innerHTML=summary.length?icon(failed?'refresh':b.enabled?'cloud':'history')+'<span>'+escape(summary.join('　·　'))+'</span>':'';
    sync.hidden=!summary.length;
  }

  let addressKey='',address='';
  async function labelAddress(d){
    const key=[d.id,d.last_lat,d.last_lon].join('/');
    $('address').hidden=true;
    if(!Number.isFinite(d.last_lat)||!Number.isFinite(d.last_lon))return;
    if(key!==addressKey){
      addressKey=key;address='';
      try{
        const res=await fetch('https://nominatim.openstreetmap.org/reverse?format=jsonv2&accept-language=ja&zoom=16&lat='+d.last_lat+'&lon='+d.last_lon);
        const json=await res.json(),a=json.address||{};
        if(key!==addressKey)return;
        address=[...new Set([a.state,a.city||a.town||a.village,a.city_district,a.suburb,a.neighbourhood||a.road].filter(Boolean))].join('')||
          (json.display_name||'').split(',').slice(0,3).join(' ');
      }catch{}
    }
    if(page==='detail'&&id===d.id&&addressKey===key){
      $('address').textContent=d.last_place||address||coords({lat:d.last_lat,lon:d.last_lon});
      $('address').hidden=false;
    }
  }
  function header(d) {
    if(page==='history'){
      $('archiveBadge').hidden=archiveId===null;
      $('switch').innerHTML=escape(d.name)+icon('down');
      return;
    }
    $('name').textContent=d.name;
    $('last').textContent=latest(d)?'最終検出　'+shortStamp(latest(d)):lastLabel(d);
    action('guard').setAttribute('aria-pressed',String(guard));
    for (const k of ['share','directions'])action(k).disabled=d.last_lat==null||d.last_lon==null;
    labelAddress(d);
  }
  function choose(key){
    const d=devices.find(x=>x.id===key);
    if(!d)return;
    id=d.id;save('device',id); go('detail');header(d);load(true);
  }
  function history(archivedKey=null){
    if(archivedKey===null && !devices.some(d=>d.id===id)){
      if(!devices.length){notify('表示できるデバイスがありません。');return;}
      if(devices.length>1){switchDevice();return;}
      id=devices[0].id;
    }
    if(archiveId!==null && archivedKey===null)map.overview([],true);
    archiveId=archivedKey;
    go('history');header(selected());
    period='all';
    load(true);
  }
  function setPeriod(){
    const today=new Date();
    today.setHours(0,0,0,0);
    [start,end]=period==='custom'?custom:[period==='all'?0:period==='today'?Math.floor(+today/1000):now()-Number(period)*3600,MAX_TIME];
    document.querySelectorAll('#ranges button').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.h===period)));
    $('period').hidden=period!=='custom';
    $('period').textContent=period==='custom'?shortStamp(start)+' 〜 '+shortStamp(end):'';
  }
  function logRow(p,i) {
    const name=p.semantic_name || (valid(p)?coords(p):'座標なし');
    const source=p.is_own_report?'このスマートフォン':'Find Hub';
    const accuracy=Number.isFinite(p.accuracy)?'　±'+Math.round(p.accuracy)+' m':'';
    return '<button class="log" data-log="'+i+'" aria-current="'+(p.id===focusId)+'"><span class="node"></span>'+
      '<span class="grow"><span class="line1">'+escape(name)+'</span><span class="line2">'+source+accuracy+'</span></span>'+
      '<span class="when"><small>'+day(p.ts,true)+'</small>'+time(p.ts)+'</span>'+icon('next')+'</button>';
  }
  function addRows(limit) {
    const target=page==='detail'?$('recent'):$('logs');
    const to=Math.min(limit,rows.length);
    if(!shown)target.replaceChildren();
    if(to>shown)target.insertAdjacentHTML('beforeend',rows.slice(shown,to).map((p,i)=>logRow(p,shown+i)).join(''));
    shown=to;
    $('moreLogs').hidden=page!=='history'||shown>=total;
    $('moreLogs').textContent='さらに表示（'+shown.toLocaleString()+' / '+total.toLocaleString()+'）';
    if(!total)target.innerHTML=empty('履歴はありません',page==='history'&&period!=='all'?'期間を変えてお試しください。':
      archiveId!==null?'このデバイスに保存済みの記録はありません。':'新しい検出地点がここに表示されます。');
  }
  function updatePlayer(loading=false){
    $('scrub').max=Math.max(0,route.length-1);$('scrub').value=$('scrub').max;
    $('scrub').disabled=action('play').disabled=loading||route.length<2;
    let dist=0;
    for(let i=1;i<route.length;i++)dist+=L.latLng(route[i-1].lat,route[i-1].lon).distanceTo([route[i].lat,route[i].lon]);
    $('stats').textContent=loading?'経路を読み込み中…':total.toLocaleString()+' 件　·　'+(dist/1000).toLocaleString('ja-JP',{maximumFractionDigits:2})+' km';
  }
  async function load(reset) {
    const ticket=++epoch,d=selected(),short=page==='detail',target=short?$('recent'):$('logs');
    if(!d)return list();
    const key=d.id;
    stop();focusId=null;showing=null;
    if(!short)setPeriod();
    const wanted=short?4:reset?50:Math.max(50,shown);
    const a=short?0:start,b=short?MAX_TIME:end;
    rows=[];route=[];shown=0;total=0;$('moreLogs').hidden=true;updatePlayer(true);
    if(reset){
      target.innerHTML='<p class="waiting">履歴を読み込み中…</p>';
      map.route(d,[],short,true);
    }
    try{
      let chunk=await data.page(key,a,b,short?4:50);
      if(ticket!==epoch)return;
      rows=chunk.points; total=chunk.total;
      addRows(wanted);
      map.route(d,rows,short,reset);
      if(short)return;
      // Fetch the route incrementally; only visible batches become DOM rows.
      while(chunk.more){
        const last=rows.at(-1);
        await new Promise(resolve=>setTimeout(resolve,8));
        if(ticket!==epoch)return;
        chunk=await data.page(key,a,b,500,last);
        if(ticket!==epoch)return;
        if(!chunk.points.length)break;
        rows.push(...chunk.points);
        if(shown<wanted)addRows(wanted);
      }
      total=rows.length;addRows(Math.max(shown,wanted));
      route=rows.filter(valid).reverse();
      map.route(d,rows,false,reset&&!focusId);updatePlayer();
      if(showing)map.focus(showing,shortStamp(showing.ts));
    }catch(e){
      if(ticket!==epoch)return;
      if(!rows.length)target.replaceChildren();
      $('moreLogs').hidden=true;
      target.insertAdjacentHTML('beforeend',empty('履歴の読み込みに失敗しました','', 'retry','もう一度試す'));
      updatePlayer();error(e);
    }
  }
  function focus(p){
    if(!p)return;
    stop();focusId=p.id;showing=p;
    document.querySelectorAll('#'+page+' .log').forEach(btn=>btn.setAttribute('aria-current',String(rows[Number(btn.dataset.log)]?.id===p.id)));
    if(!valid(p)){notify('この記録に地図上の座標はありません。');return;}
    if(mode==='full')snap('middle');
    map.focus(p,shortStamp(p.ts));
  }
  function stop(){
    clearInterval(timer);timer=null;
    action('play').innerHTML=icon('play'); action('play').setAttribute('aria-label','移動経路を再生');
  }
  function seek(i) {
    const point=route[i];if(!point)return;
    showing=point;
    $('scrub').value=i;$('stats').textContent=shortStamp(point.ts)+'　'+(i+1)+' / '+route.length;
    map.focus(point,shortStamp(point.ts),i);
  }
  $('scrub').oninput=()=>{stop();seek(Number($('scrub').value));};
  function play(){
    if(timer)return stop();
    if(route.length<2)return;
    if(mode==='full')snap('middle');
    let i=Number($('scrub').value);
    if(i>=route.length-1)i=0;
    action('play').innerHTML=icon('pause'); action('play').setAttribute('aria-label','一時停止');
    seek(i);
    const stride=Math.max(1,Math.ceil(route.length/1200));
    timer=setInterval(()=>{
      i=Math.min(i+stride,route.length-1);seek(i);
      if(i===route.length-1)stop();
    },Math.max(30,Math.min(700,24000/route.length)));
  }

  const dialog=$('dialog');
  function close(){ if(dialog.open)dialog.close(); }
  function modal(title,html) {
    stop();$('dialogTitle').textContent=title;$('content').innerHTML=html;
    if(!dialog.open)dialog.showModal();
    dialog.scrollTop=0;
  }
  function option(act,label,glyph,on=null,extra=''){
    return '<button class="option" data-act="'+act+'" '+extra+(on===null?'':' aria-pressed="'+on+'"')+'>'+
      icon(glyph)+'<span>'+escape(label)+'</span>'+(on===true?icon('check'):on===null?icon('next'):'')+'</button>';
  }
  function switchDevice(){
    if(!devices.length){notify('表示できるデバイスがありません。');return;}
    modal('デバイスを選択',devices.map((d,i)=>option('chooseLog',d.name,'devices',d.id===id,'data-choice="'+i+'"')).join(''));
  }
  function rangeForm() {
    const until=custom?new Date(custom[1]*1000):new Date();
    const from=custom?new Date(custom[0]*1000):new Date(+until-7*86400000);
    modal('期間指定','<form id="dateForm"><label>開始日時<input id="from" required type="datetime-local" value="'+dateValue(from)+'"></label>'+
      '<label>終了日時<input id="to" required type="datetime-local" value="'+dateValue(until)+'"></label>'+
      '<p class="error" id="rangeError" role="alert"></p><button class="full" type="submit">この期間を表示</button></form>');
    $('dateForm').onsubmit=e=>{
      e.preventDefault();
      const a=Date.parse($('from').value)/1000,b=Date.parse($('to').value)/1000;
      if(!Number.isFinite(a)||!Number.isFinite(b)||a>b){$('rangeError').textContent='終了日時は開始日時以降にしてください。';return;}
      custom=[a,b+59];period='custom';close();load(true);
    };
  }
  function more(){
    modal(selected().name,option('rename','名前を変更','edit')+
      option('fit','経路全体を表示','locate')+option('history','すべての移動履歴','history')+
      option('settings','設定','settings'));
  }
  function settings(){
    if(native)return native.openSettings();
    modal('設定',option('layers','地図の種類','layers')+option('auto','1分ごとに表示を更新','refresh',auto)+
      option('points','検出地点を表示','points',showPoints)+option('guard','全デバイスのガード','shield',guard)+
      (window.TagTrackerApp?option('server','接続先を変更','cloud'):'')+option('logout','ログアウト','logout'));
  }
  function rename(){
    const d=selected();
    modal('名前を変更','<form id="renameForm"><label>デバイス名<input id="newName" maxlength="90" required></label>'+
        '<p id="nameError" class="error" role="alert"></p><button class="full" type="submit">保存</button></form>');
    $('newName').value=d.name;$('newName').focus();
    $('renameForm').onsubmit=async e=>{
      e.preventDefault();const name=$('newName').value.trim();
      if(!name){$('nameError').textContent='名前を入力してください。';return;}
      try {await data.rename(d.id,name);close();await refresh(true);}catch { $('nameError').textContent='名前を変更できませんでした。'; }
    };
  }
  async function share() {
    const d=selected();
    const text=d.name+'　'+shortStamp(d.last_ts)+'\nhttps://www.google.com/maps?q='+d.last_lat+','+d.last_lon;
    if(native)native.share(text);
    else if(navigator.share){try{await navigator.share({title:d.name,text});}catch(e){if(e.name!=='AbortError')throw e;}}
    else if(navigator.clipboard){await navigator.clipboard.writeText(text);notify('位置情報をコピーしました。');}
    else modal('位置情報を共有','<p>'+escape(text)+'</p>');
  }
  async function refresh(force=false){
    const req=++refreshId;
    try{
      const state=await data.devices();
      if(req!==refreshId)return;
      const old=selected(), next=JSON.stringify(state.devices), changed=snapshot!==next;
      devices=state.devices; archived=state.archived||[]; guard=!!state.guard;
      renderList(state);
      const d=selected();
      if(changed && dialog.open && dialog.querySelector('[data-act=chooseLog]')){
        if(devices.length)switchDevice();else close();
      }
      if(page==='list'){
        if(force||changed)list(snapshot==null||force);
      } else if(page==='archive'){
        renderArchive();
      } else if(!d){
        close();list();
      } else{
        header(d);
        if(force || (!timer && !dialog.open && (old?.point_count!==d.point_count||latest(old)!==latest(d)||old.name!==d.name)))load(false);
      }
      snapshot=next;
    }catch(e){
      if(req!==refreshId)return;
      if(!snapshot)$('devices').innerHTML=empty('デバイスを読み込めません','ログインと通信状態を確認してください。','sync','もう一度試す');
      error(e);
    }
  }
  async function check(button,one) {
    button.classList.add('busy');button.disabled=true;
    const key=id;
    try{
      if(one)await data.locate(key);else await data.poll();
      notify(one?'現在地を確認しています…':'デバイスを更新しています…');
      if(native || !one) [2500,8500,20000].forEach(ms=>setTimeout(()=>refresh(),ms));
      await refresh(true);
    }finally{setTimeout(()=>{button.classList.remove('busy');button.disabled=false;},1500);}
  }
  function togglePoints(){
    showPoints=!showPoints;save('dots',showPoints?'1':'0');map.showPoints(showPoints);
    action('points').setAttribute('aria-pressed',String(showPoints));
  }
  function back(){
    if(dialog.open)close();
    else if(archiveId!==null)archive();
    else if(page==='history')choose(id);
    else if(page==='detail'||page==='archive')list();
    else if(mode!=='middle')snap('middle');
    else return false;
    return true;
  }
  window.__ttBack=back;
  window.__ttRefresh=()=>refresh();
  dialog.addEventListener('click',e=>{
    if(e.target!==dialog)return;
    const r=dialog.getBoundingClientRect();
    if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)close();
  });
  const handlers={
    back,close,list:()=>list(),archive,settings,history:()=>{if(page==='history')switchDevice();else history();},
    switch:()=>archiveId===null?switchDevice():archive(),more,rename,share,play,
    chooseLog:b=>{id=devices[+b.dataset.choice].id;save('device',id);history();},
    retry:()=>load(true),nextLogs:()=>{if(shown<rows.length)addRows(shown+50);else notify('続きを読み込んでいます…');},
    points:togglePoints,auto:()=>{auto=!auto;save('auto',auto?'1':'0');settings();},
    server:()=>window.TagTrackerApp.changeServer(),
    logout:async()=>{await api('logout','POST');location.href='/login';},
    fit:()=>{stop();if(mode==='full')snap('middle');map.fit();},
    layers:()=>modal('地図の種類',map.layers().map((layer,i)=>option('layer',layer.name,'layers',layer.selected,'data-choice="'+i+'"')).join('')),
    layer:b=>map.changeLayer(+b.dataset.choice),
    sync:b=>check(b,false),locate:b=>check(b,true),
    ring:async b=>{
      b.disabled=true;
      try{await data.ring(id);if(!native)notify('音を鳴らすリクエストを送信しました。');}
      finally{setTimeout(()=>{b.disabled=false;},2200);}
    },
    directions:()=>{
      const d=selected();const url='https://www.google.com/maps/dir/?api=1&destination='+d.last_lat+','+d.last_lon;
      if(native)location.href=url;else window.open(url,'_blank','noopener,noreferrer');
    },
    guard:()=>modal('ガードモード','<p>アーカイブ中のデバイスは通知の対象外です。'+
        (guard?'解除すると移動を検出しても通知しません。':'移動を検出するとアラートでお知らせします。')+'</p>'+
        '<button class="full" data-act="setGuard">'+(guard?'ガードを解除':'ガードをオンにする')+'</button>'),
    setGuard:async()=>{const on=!guard;await data.park(on);guard=on;action('guard').setAttribute('aria-pressed',String(on));notify(on?'ガードをオンにしました。':'ガードを解除しました。');},
    export:()=>modal('履歴の書き出し','<p>選択期間の履歴を保存します。GPX には座標のある地点だけが含まれます。</p>'+
      option('saveFile','CSV を保存','export',null,'data-format="csv"')+option('saveFile','GPX を保存','export',null,'data-format="gpx"')),
    saveFile:b=>{
      const key=selected().id,fmt=b.dataset.format,until=end===MAX_TIME?now():end;
      if(native)native.export(key,start,until,fmt);
      else location.href='/api/history/'+encodeURIComponent(key)+'?start='+start+'&end='+until+'&format='+fmt;
    }
  };
  document.addEventListener('click',async e=>{
    const b=e.target.closest('button');if(!b||b.disabled||b.closest('[hidden],dialog:not([open])'))return;
    try{
      if(b.dataset.act){
        if(dialog.contains(b))close();
        await handlers[b.dataset.act](b);
      }else if(b.dataset.device!=null)choose(devices[+b.dataset.device].id);
      else if(b.dataset.archived!=null)history(archived[+b.dataset.archived].id);
      else if(b.dataset.log!=null)focus(rows[+b.dataset.log]);
      else if(b.dataset.h==='custom')rangeForm();
      else if(b.dataset.h){period=b.dataset.h;load(true);}
    }catch(ex){error(ex);}
  });
  document.addEventListener('keydown',e=>{if(e.key==='Escape'&&!dialog.open)back();});
  document.addEventListener('visibilitychange',()=>{if(document.hidden)stop();else refresh();});
  setInterval(()=>{if(auto&&!document.hidden&&!dialog.open&&!timer)refresh();},60000);
  snap(mode);refresh();
})();
