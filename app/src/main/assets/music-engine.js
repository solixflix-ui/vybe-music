/* VYBE multi-source music engine. Search and playback use provider-owned URLs. */
(function () {
  "use strict";
  const API = {
    audius: "https://api.audius.co/v1",
    archive: "https://archive.org",
    lyrics: "https://lrclib.net/api"
  };
  const APP_NAME = "VYBE_Music";
  const JAMENDO_CLIENT_ID = "d7ae221b"; // Jamendo developer client_id.
  const state = { results: [], current: null, audio: null, playlists: JSON.parse(localStorage.getItem("vybe_playlists") || "{}"), favorites: JSON.parse(localStorage.getItem("vybe_favorites") || "[]"), searchTimer: null };
  const $ = (id) => document.getElementById(id);
  const esc = (s) => String(s || "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const save = () => { localStorage.setItem("vybe_playlists", JSON.stringify(state.playlists)); localStorage.setItem("vybe_favorites", JSON.stringify(state.favorites)); };
  const json = async (url) => { const r = await fetch(url, { headers: { "X-User-Agent": "VYBE Music/1.3 (https://github.com/solixflix-ui/vybe-music)" } }); if (!r.ok) throw new Error("HTTP " + r.status); return r.json(); };
  function art(t) { return t.artwork && (t.artwork["480x480"] || t.artwork["1000x1000"] || t.artwork["150x150"]) || t.cover || "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=480"; }
  function normalAudius(t) {
    return { key:"audius:"+t.id, id:String(t.id), provider:"Audius", title:t.title, artist:(t.user && t.user.name)||"Audius artist", album:(t.album && t.album.name)||"", cover:art(t), duration:Number(t.duration)||0, stream:API.audius+"/tracks/"+encodeURIComponent(t.id)+"/stream?app_name="+APP_NAME, download:!!t.downloadable, downloadUrl:API.audius+"/tracks/"+encodeURIComponent(t.id)+"/download?app_name="+APP_NAME, sourceUrl:t.permalink ? "https://audius.co"+t.permalink : "https://audius.co", raw:t };
  }
  function normalArchive(item, meta) {
    const files=(meta.files||[]).filter(f=>/\.(mp3|m4a|ogg|flac|wav)$/i.test(f.name||"") && !f.name.includes("__ia_thumb"));
    if(!files.length) return null;
    const lic=String(meta.metadata && (meta.metadata.licenseurl||meta.metadata.license||meta.metadata.rights)||"").toLowerCase();
    const permitted=/(creativecommons\.org\/(licenses|publicdomain)|public domain|cc0|cc-by|cc-by-sa)/i.test(lic);
    const file=files.find(f=>/\.mp3$/i.test(f.name))||files[0];
    return {key:"archive:"+item.identifier, id:item.identifier, provider:"Internet Archive", title:item.title||item.identifier, artist:Array.isArray(item.creator)?item.creator.join(", "):(item.creator||"Unknown artist"), album:item.collection||"Archive audio", cover:"https://archive.org/services/img/"+encodeURIComponent(item.identifier), duration:0, stream:API.archive+"/download/"+encodeURIComponent(item.identifier)+"/"+encodeURIComponent(file.name), download:permitted && /\.mp3$/i.test(file.name), downloadUrl:API.archive+"/download/"+encodeURIComponent(item.identifier)+"/"+encodeURIComponent(file.name), sourceUrl:"https://archive.org/details/"+encodeURIComponent(item.identifier), license:lic, raw:item};
  }
  async function searchAudius(q) {
    const u=new URL(API.audius+"/tracks/search"); u.searchParams.set("query",q);u.searchParams.set("limit","20");u.searchParams.set("app_name",APP_NAME);
    const d=await json(u.toString()); return (d.data||[]).map(normalAudius);
  }
  async function searchArchive(q) {
    const u=new URL(API.archive+"/advancedsearch.php");u.searchParams.set("q",'mediatype:audio AND ('+q.replace(/[():"]/g," ") +')');u.searchParams.set("fl[]","identifier,title,creator,collection");u.searchParams.set("rows","12");u.searchParams.set("output","json");
    const d=await json(u.toString()); const items=(d.response&&d.response.docs)||[];
    const settled=await Promise.all(items.map(async item=>{try{return normalArchive(item,await json(API.archive+"/metadata/"+encodeURIComponent(item.identifier)));}catch(e){return null;}}));
    return settled.filter(Boolean);
  }
  async function searchJamendo(q) {
    if(!JAMENDO_CLIENT_ID) return [];
    const u=new URL("https://api.jamendo.com/v3.0/tracks/");u.searchParams.set("client_id",JAMENDO_CLIENT_ID);u.searchParams.set("format","json");u.searchParams.set("limit","15");u.searchParams.set("search",q);u.searchParams.set("audioformat","mp31");u.searchParams.set("include","licenses");
    const d=await json(u.toString());return (d.results||[]).filter(t=>t.audio).map(t=>({key:"jamendo:"+t.id,id:String(t.id),provider:"Jamendo",title:t.name,artist:t.artist_name,album:t.album_name||"",cover:t.album_image||t.image||"",duration:Number(t.duration)||0,stream:t.audio,download:!!t.audiodownload_allowed&&!!t.audiodownload,downloadUrl:t.audiodownload_allowed&&t.audiodownload?t.audiodownload:"",sourceUrl:t.shareurl,license:t.license_ccurl||"",raw:t}));
  }
  function row(t) {
    const i=state.results.indexOf(t), fav=state.favorites.includes(t.key);
    return '<div class="song remote-song"><img class="art" loading="lazy" src="'+esc(t.cover)+'" alt=""><div class="song-info"><b>'+esc(t.title)+'</b><small>'+esc(t.artist)+' · '+esc(t.provider)+'</small></div><button class="play" onclick="VYBEEngine.play('+i+')" aria-label="Play">▶</button><button class="play" onclick="VYBEEngine.favorite('+i+')" aria-label="Favorite">'+(fav?"♥":"♡")+'</button></div>';
  }
  function showResults(items, localItems=[]) {
    state.results=items;
    const target=$("remote-results"); if(!target)return;
    const localHtml=localItems.map(x=>'<div class="song"><img class="art" loading="lazy" src="'+esc(x.t.cover)+'" alt=""><div class="song-info"><b>'+esc(x.t.title)+'</b><small>'+esc(x.t.artist)+' · Recommended</small></div><button class="play" onclick="playSong('+x.i+')" aria-label="Play">▶</button></div>').join("");
    const remoteHtml=items.map(row).join("");
    target.innerHTML=localHtml+remoteHtml||'<div class="empty">No matching tracks found. Try another song or artist.</div>';
  }
  async function search(q) {
    q=String(q||"").trim(); if(!q)return;
    showPage("browse");
    const allSongs=$("all-songs"); if(allSongs)allSongs.style.display="none";
    const localItems=tracks.map((t,i)=>({t,i})).filter(x=>(x.t.title+" "+x.t.artist+" "+x.t.mood).toLowerCase().includes(q.toLowerCase()));
    const target=$("remote-results"); if(target)target.innerHTML='<div class="empty">Searching recommended songs and online music…</div>';
    const jobs=await Promise.allSettled([searchAudius(q),searchArchive(q),searchJamendo(q)]);
    const results=jobs.flatMap(x=>x.status==="fulfilled"?x.value:[]);
    const unique=[...new Map(results.map(t=>[t.key,t])).values()];
    showResults(unique,localItems);
    const errors=jobs.filter(x=>x.status==="rejected").length;
    if(errors&&target)target.insertAdjacentHTML("beforeend",'<div class="empty">'+errors+' online provider(s) could not be reached. Recommended songs are still shown when they match.</div>');
  }
  function setNow(t) {
    state.current=t;
    $("now-cover").src=t.cover;$("now-title").textContent=t.title;$("now-artist").textContent=t.artist+" · "+t.provider;
    $("mini-cover").src=t.cover;$("mini-title").textContent=t.title;$("mini-artist").textContent=t.artist;
    $("mini").style.display="flex";$("toggle").textContent="Ⅱ";$("mini-play").textContent="Ⅱ";
    const wrap=$("yt-wrap");if(wrap)wrap.innerHTML='<div class="empty">Audio stream · '+esc(t.provider)+'</div>';
    const download=$("vybe-download"); if(download){download.disabled=!t.download;download.textContent=t.download?"↓ Download":"Download unavailable";}
    showPage("player-screen"); loadLyrics(t);
  }
  function play(i) {
    const t=state.results[i]; if(!t)return; setNow(t);
    try {
      if(window.VYBECast && VYBECast.isConnected && VYBECast.isConnected()) {
        const mime=/\\.flac/i.test(t.stream)?"audio/flac":/\\.(ogg|opus)/i.test(t.stream)?"audio/ogg":/\\.m4a/i.test(t.stream)?"audio/mp4":"audio/mpeg";
        VYBECast.play(t.stream,t.title,t.artist,t.cover,mime);
      } else if(window.VYBEAudio && VYBEAudio.play) VYBEAudio.play(t.stream,t.title,t.artist,t.cover);
      else {
        if(state.audio){state.audio.pause();state.audio=null;}
        state.audio=new Audio(t.stream);state.audio.play().catch(()=>alert("Playback could not start. Try another track."));
      }
    } catch(e) { alert("Could not start this stream: "+e.message); }
    $("toggle").textContent="Ⅱ";$("mini-play").textContent="Ⅱ";
  }
  function toggle() {
    if(!state.current)return;
    if(window.VYBECast && VYBECast.isConnected && VYBECast.isConnected()) {
      const paused=$("toggle").textContent==="▶";
      if(paused)VYBECast.resume();else VYBECast.pause();
      $("toggle").textContent=paused?"Ⅱ":"▶";$("mini-play").textContent=paused?"Ⅱ":"▶";
    } else if(window.VYBEAudio && VYBEAudio.pause && VYBEAudio.resume) {
      const paused=$("toggle").textContent==="▶";
      if(paused)VYBEAudio.resume();else VYBEAudio.pause();
      $("toggle").textContent=paused?"Ⅱ":"▶";$("mini-play").textContent=paused?"Ⅱ":"▶";
    } else if(state.audio) {
      if(state.audio.paused){state.audio.play();$("toggle").textContent="Ⅱ";$("mini-play").textContent="Ⅱ";}
      else{state.audio.pause();$("toggle").textContent="▶";$("mini-play").textContent="▶";}
    }
  }
  async function loadLyrics(t) {
    const box=$("remote-lyrics");if(!box)return;box.textContent="Finding lyrics…";
    try{
      const u=new URL(API.lyrics+"/search");u.searchParams.set("track_name",t.title);u.searchParams.set("artist_name",t.artist);
      const data=await json(u.toString());const match=(data||[]).find(x=>x.trackName&&x.artistName)||data[0];
      if(!match){box.textContent="Lyrics not available for this track.";return;}
      const full=await json(API.lyrics+"/get/"+match.id);const text=full.syncedLyrics||full.plainLyrics;
      box.textContent=text||"Lyrics not available.";
    }catch(e){box.textContent="Lyrics service is temporarily unavailable.";}
  }
  function favorite(i){const t=state.results[i];if(!t)return;state.favorites=state.favorites.includes(t.key)?state.favorites.filter(x=>x!==t.key):[...state.favorites,t.key];save();showResults(state.results);}
  function download() {
    const t=state.current;if(!t||!t.download){alert("This provider does not mark this track as downloadable.");return;}
    if(window.VYBEAudio&&VYBEAudio.download){VYBEAudio.download(t.downloadUrl||t.stream,t.title);return;}
    const a=document.createElement("a");a.href=t.downloadUrl||t.stream;a.download=(t.title||"VYBE-track")+".mp3";a.rel="noopener";document.body.appendChild(a);a.click();a.remove();
  }
  function createPlaylist(){
    const name=prompt("Playlist name?");if(!name||!name.trim())return;
    state.playlists[name.trim()]=state.playlists[name.trim()]||[];save();renderPlaylists();
  }
  function addToPlaylist(){
    const t=state.current;if(!t)return;const names=Object.keys(state.playlists);if(!names.length){createPlaylist();return;}
    const name=prompt("Enter playlist name:\n"+names.join("\n"));if(!name||!state.playlists[name])return;
    if(!state.playlists[name].some(x=>x.key===t.key))state.playlists[name].push(t);save();renderPlaylists();
  }
  function renderPlaylists(){
    const box=$("vybe-playlists");if(!box)return;const names=Object.keys(state.playlists);
    box.innerHTML='<button class="primary" onclick="VYBEEngine.createPlaylist()">＋ New playlist</button>'+names.map(n=>'<div class="lyrics" style="margin-top:10px"><b>'+esc(n)+'</b><div style="font-size:12px;color:var(--muted);margin:5px 0">'+state.playlists[n].length+' tracks</div>'+state.playlists[n].map(t=>'<div class="song"><img class="art" src="'+esc(t.cover)+'"><div class="song-info"><b>'+esc(t.title)+'</b><small>'+esc(t.artist)+'</small></div><button class="play" onclick="VYBEEngine.playSaved('+JSON.stringify(n)+','+JSON.stringify(t.key)+')">▶</button></div>').join("")+'</div>').join("")||'<div class="empty">No playlists yet.</div>';
  }
  function playSaved(name,key){const t=(state.playlists[name]||[]).find(x=>x.key===key);if(!t)return;state.results=[t];play(0);}
  function init(){
    const searchInput=$("search"), browseInput=document.querySelector("#browse .search input");
    const handleSearch=(input)=>{clearTimeout(state.searchTimer);const q=input.value.trim();if(q){search(input.value);}else{showPage("browse");const all=$("all-songs");if(all)all.style.display="flex";const target=$("remote-results");if(target)target.innerHTML='<div class="empty">All recommended songs are listed above. Search to discover more music.</div>';}};
    if(searchInput)searchInput.oninput=()=>handleSearch(searchInput);
    if(browseInput)browseInput.oninput=()=>handleSearch(browseInput);
    const player=$("player-screen");
    if(player&&!$("vybe-audio-tools"))player.insertAdjacentHTML("beforeend",'<section class="section" id="vybe-audio-tools"><div class="section-head"><h2>Track tools</h2></div><div style="display:flex;gap:9px;flex-wrap:wrap"><button class="primary" onclick="VYBEEngine.addToPlaylist()">＋ Add to playlist</button><button class="primary" id="vybe-download" onclick="VYBEEngine.download()">↓ Download</button></div><div class="section-head" style="margin-top:22px"><h2>Lyrics</h2></div><div class="lyrics" id="remote-lyrics">Play a track to find lyrics.</div></section>');
    const library=$("library");if(library&&!$("vybe-playlists"))library.insertAdjacentHTML("beforeend",'<section class="section"><div class="section-head"><h2>Your playlists</h2></div><div id="vybe-playlists"></div></section>');
    const browse=$("browse");if(browse&&!$("remote-results"))browse.insertAdjacentHTML("beforeend",'<section class="section"><div class="section-head"><h2>Music from free libraries</h2><button onclick="VYBEEngine.search(document.querySelector(\'#browse .search input\').value)">SEARCH</button></div><div id="remote-results"><div class="empty">Search to discover music from Audius and Internet Archive.</div></div></section>');
    renderPlaylists();
    if(window.VYBEAudio&&VYBEAudio.setListener) VYBEAudio.setListener("state",function(s){if(s==="playing"){$("toggle").textContent="Ⅱ";$("mini-play").textContent="Ⅱ";}else if(s==="paused"){$("toggle").textContent="▶";$("mini-play").textContent="▶";}});
  }
  window.VYBEEngine={search,play,toggle,favorite,download,createPlaylist,addToPlaylist,playSaved,renderPlaylists};
  const oldToggle=window.togglePlay;window.togglePlay=function(){if(state.current){toggle();return;}if(oldToggle)oldToggle();};
  window.filterSongs=function(q){if(q&&q.trim())search(q);else showPage("browse");};
  if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",init);else init();
})();