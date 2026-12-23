const $ = id => document.getElementById(id);
let photoSize = 230, hideTimer;
const activeBubbles = new Set();
let speechQueue = [], speaking = false;
let liveConnected = false;
const seenLiveEvents = new Map();
const defaults = {
 showComment:true,speakComment:true,sayCommentName:true,joinEnabled:true,followEnabled:true,
 giftEnabled:true,shareEnabled:true,photoEnabled:true,soundEnabled:true,zodiacAutoEnabled:true,giftMeaningEnabled:false,voiceVolume:80,
 voiceLanguage:"id-ID",voiceName:"",voiceRate:0.92,voicePitch:1.08,bubbleDuration:60,
 joinText:"Selamat bergabung, {nama}",
 followText:"Terima kasih {nama} sudah follow UNYIL ASISTEN",
 shareText:"Terima kasih {nama} sudah membagikan LIVE ini",
 giftText:"Terima kasih {nama} sudah mengirim {gift}"
};
let settings = {...defaults};
try { settings = {...defaults, ...JSON.parse(localStorage.getItem("unyilOverlaySettings") || "{}")}; } catch {}
function saveSettings(){ localStorage.setItem("unyilOverlaySettings", JSON.stringify(settings)); }
function applySettings(){
 Object.keys(defaults).forEach(key=>{
  const el=$(key); if(!el)return;
  if(el.type==="checkbox")el.checked=!!settings[key];
  else if(el.tagName==="SELECT" || el.type==="text" || el.type==="range")el.value=settings[key];
 });
 updateRangeLabels();
}
function updateRangeLabels(){
 $("rateValue").textContent=Number(settings.voiceRate).toFixed(2);
 $("pitchValue").textContent=Number(settings.voicePitch).toFixed(2);
 $("volumeValue").textContent=settings.voiceVolume+"%";
}
function eventEnabled(type){
 if(type==="comment") return settings.showComment;
 if(type==="join") return settings.joinEnabled;
 if(type==="follow") return settings.followEnabled;
 if(type==="gift") return settings.giftEnabled;
 if(type==="share") return settings.shareEnabled;
 return true;
}
function status(message, connected) {
 const el = $("status"), text = String(message || "");
 el.textContent = text; el.classList.remove("is-connected", "is-connecting");
 if (connected === true) el.classList.add("is-connected");
 else if (/menghubungkan|memulai koneksi|connecting|mencoba menyambung/i.test(text)) el.classList.add("is-connecting");
}
function availableVoices(){ return window.speechSynthesis ? window.speechSynthesis.getVoices() : []; }
function refreshVoiceList(){
 const select=$("voiceName"), voices=availableVoices(), previous=settings.voiceName;
 select.innerHTML='<option value="">Otomatis (suara sistem)</option>';
 voices.forEach((voice,index)=>{
  const option=document.createElement("option");
  option.value=voice.name; option.textContent=voice.name+" ("+voice.lang+")";
  select.appendChild(option);
 });
 const selectedLanguage=String(settings.voiceLanguage||"id-ID").toLowerCase().split("-")[0];
 if(previous && voices.some(v=>v.name===previous && String(v.lang||"").toLowerCase().startsWith(selectedLanguage+"-")))select.value=previous;
 else { select.value=""; settings.voiceName=""; saveSettings(); }
}
function getVoice(){
 const voices=availableVoices();
 const lang=String(settings.voiceLanguage||"id-ID").toLowerCase();
 const prefix=lang.split("-")[0];
 if(settings.voiceName){
  const chosen=voices.find(v=>v.name===settings.voiceName && String(v.lang||"").toLowerCase().startsWith(prefix+"-"));
  if(chosen)return chosen;
 }
 return voices.find(v=>String(v.lang||"").toLowerCase()===lang)
  || voices.find(v=>String(v.lang||"").toLowerCase().startsWith(prefix+"-"))
  || (prefix==="jv" ? voices.find(v=>/^id([_-]|$)/i.test(v.lang||"")) : null)
  || null;
}
function makePhrase(data){
 const name=String(data.name||"Teman").trim().slice(0,50);
 const gift=String(data.giftName||"hadiah").slice(0,50);
 const templates={join:settings.joinText,follow:settings.followText,share:settings.shareText,gift:settings.giftText};
 if(templates[data.type])return String(templates[data.type]).replaceAll("{nama}",name).replaceAll("{gift}",gift);
 if(data.type==="comment"){
  const comment=String(data.comment||data.text||"").trim().slice(0,160);
  if(!comment)return "";
  return (settings.sayCommentName ? name+" berkomentar, " : "")+comment;
 }
 return "";
}
function speakEvent(data){
 if(!("speechSynthesis" in window)||!("SpeechSynthesisUtterance" in window))return;
 if(!settings.soundEnabled || (data.type==="comment"&&!settings.speakComment))return;
 const phrase=makePhrase(data); if(!phrase)return;
 speechQueue.push(phrase); if(speechQueue.length>5)speechQueue.shift(); playNextSpeech();
}
function playNextSpeech(){
 if(speaking||!speechQueue.length||!window.speechSynthesis)return;
 speaking=true;
 const phrase=speechQueue.shift(), utterance=new SpeechSynthesisUtterance(phrase);
 utterance.lang=settings.voiceLanguage||"id-ID";
 const voice=getVoice(); if(voice)utterance.voice=voice;
 utterance.volume=Math.max(0,Math.min(1,Number(settings.voiceVolume)/100));
 utterance.rate=Number(settings.voiceRate)||0.92;
 utterance.pitch=Number(settings.voicePitch)||1.08;
 utterance.onend=utterance.onerror=()=>{speaking=false;setTimeout(playNextSpeech,180);};
 window.speechSynthesis.speak(utterance);
}
if(window.speechSynthesis){
 refreshVoiceList();
 window.speechSynthesis.onvoiceschanged=refreshVoiceList;
}
function setSize(){ $("avatar").style.width=photoSize+"px"; }
function hidePhoto(){
 $("avatar").style.display="none";$("fallback").style.display="none";
 $("who").textContent="Menunggu penonton…";$("event").textContent="";
 $("eventCard").style.display="none";
}
function createFloatingBubble(data){
 if(!settings.photoEnabled||!["join","comment","gift"].includes(data.type))return;
 const layer=$("bubbleLayer"); if(!layer)return;
 const bubble=document.createElement("div");
 bubble.className="photo-bubble"+(data.type==="comment"?" comment-bubble":"");
 const bubbleSize=data.type==="comment"?58:(data.type==="gift"?68:78);
 const maxX=Math.max(8,layer.clientWidth-bubbleSize),maxY=Math.max(90,layer.clientHeight-bubbleSize-8);
 bubble.style.left=(12+Math.random()*Math.max(0,maxX-12))+"px";
 bubble.style.top=(72+Math.random()*Math.max(0,maxY-72))+"px";
 const url=String(data.profilePictureUrl||data.profilePicture||"");
 if(url){
  const img=document.createElement("img");img.alt="Foto profil "+String(data.name||"penonton");img.src=url;
  img.onerror=()=>{img.remove();const fallback=document.createElement("div");fallback.className="bubble-fallback";fallback.textContent="👤";bubble.appendChild(fallback);};
  bubble.appendChild(img);
 }else{const fallback=document.createElement("div");fallback.className="bubble-fallback";fallback.textContent="👤";bubble.appendChild(fallback);}
 layer.appendChild(bubble);activeBubbles.add(bubble);
 const duration=Math.max(10,Number(settings.bubbleDuration)||60)*1000;
 setTimeout(()=>{bubble.style.transition="opacity .7s ease";bubble.style.opacity="0";setTimeout(()=>{bubble.remove();activeBubbles.delete(bubble);},750);},duration);
}
function showEvent(data){
 if(!liveConnected || !data)return;
 const eventId = data.eventId || data.id || data.msgId || data.messageId || data.createTime || data.timestamp;
 const fingerprint = [data.type,data.name||"",data.comment||data.text||"",data.giftName||"",data.repeatCount||""].join("|");
 const dedupeKey = eventId ? "id:"+String(eventId) : "fp:"+fingerprint;
 const now = Date.now();
 for (const [key,time] of seenLiveEvents) if (now-time > 24*60*60*1000) seenLiveEvents.delete(key);
 const previous = seenLiveEvents.get(dedupeKey);
 if (previous && (eventId || now-previous < 120000)) return;
 seenLiveEvents.set(dedupeKey,now);
 if(data.type==="comment" || eventEnabled(data.type))createFloatingBubble(data);
 if(!eventEnabled(data.type))return;
 const name=data.name||"Penonton";
 const labels={join:"PENONTON BARU MASUK",comment:"KOMENTAR LIVE",gift:"PENGIRIM HADIAH",follow:"FOLLOW BARU",share:"BAGIKAN LIVE"};
 $("who").textContent=name;$("event").textContent=labels[data.type]||"AKTIVITAS LIVE";
 let message="";
 if(data.type==="comment")message=(settings.sayCommentName?name+" berkomentar: ":"")+(data.comment||data.text||"Mengirim komentar");
 else if(data.type==="gift")message=name+" mengirim "+(data.giftName||"hadiah")+(Number(data.repeatCount)>1?" × "+data.repeatCount:"");
 else if(data.type==="join")message="Baru saja bergabung ke LIVE";
 else if(data.type==="follow")message="Mulai mengikuti akun ini";
 else if(data.type==="share")message="Membagikan LIVE ini";
 $("eventKind").textContent=labels[data.type]||"AKTIVITAS LIVE";$("eventMessage").textContent=message;$("eventCard").style.display="block";
 const url=data.profilePictureUrl||data.profilePicture;
 if(url){$("avatar").onerror=()=>{$("avatar").style.display="none";$("fallback").style.display="block";};$("avatar").src=url;$("avatar").style.display="block";$("fallback").style.display="none";}
 else{$("avatar").style.display="none";$("fallback").style.display="block";}
 clearTimeout(hideTimer);hideTimer=setTimeout(hidePhoto,7000);
 if(data.type==="comment"||data.type==="chat"){
  const comment=String(data.comment||data.text||"").trim();
  const birth=comment.match(/^\\s*(.*?)\\s*(\\d{1,2})[\\s\\-\\/.]+(\\d{1,2})[\\s\\-\\/.]+(\\d{2}|19\\d{2}|20\\d{2})\\s*$/);
  if(settings.zodiacAutoEnabled&&birth){
   const day=Number(birth[2]),month=Number(birth[3]),year=Number(birth[4]);
   const signs=["Capricorn","Aquarius","Pisces","Aries","Taurus","Gemini","Cancer","Leo","Virgo","Libra","Scorpio","Sagittarius"];
   const ranges=[[1,20],[2,19],[3,21],[4,20],[5,21],[6,21],[7,23],[8,23],[9,23],[10,23],[11,22],[12,22]];
   let sign="Capricorn";
   for(let i=0;i<ranges.length;i++){const [m,start]=ranges[i];if(month===m&&day>=start)sign=signs[i];else if(month===m&&day<start)sign=signs[(i+11)%12];}
   const zodiacText="Nama "+(birth[1].trim().split(/\\s+/)[0]||name)+". Tanggal lahir "+day+" "+month+" "+year+". Zodiak kamu "+sign+". Ramalan ini untuk hiburan dan refleksi, bukan kepastian masa depan.";
   $("eventMessage").textContent=zodiacText;
   if(settings.zodiacAutoEnabled){speechQueue.push(zodiacText);playNextSpeech();}
   return;
  }
  if(comment.startsWith("#")){
   const requested=comment.slice(1).trim().split(/\\s+/)[0];
   if(requested&&requested.length>=2){
    const meanings=["bijaksana dan tenang","berani dan pantang menyerah","penyayang serta peduli","ceria dan membawa semangat","tekun dan sabar","cerdas dan gemar belajar"];
    let hash=0;for(const ch of requested.toLowerCase())hash=(hash*31+ch.charCodeAt(0))>>>0;
    const meaning="Nama "+requested+". Makna inspiratif nama ini adalah "+meanings[hash%meanings.length]+".";
    $("eventMessage").textContent=meaning;
    speechQueue.push(meaning,"Kalau ingin membaca zodiak, tulis nama dan tanggal lahir di komentar.");
    playNextSpeech();return;
   }
  }
 }
 if(data.type==="gift"&&settings.giftMeaningEnabled){
  const giftName=String(data.name||"Teman").trim().split(/\\s+/)[0];
  const meanings=["bijaksana dan tenang","berani dan pantang menyerah","penyayang serta peduli","ceria dan membawa semangat","tekun dan sabar","cerdas dan gemar belajar"];
  let hash=0;for(const ch of giftName.toLowerCase())hash=(hash*31+ch.charCodeAt(0))>>>0;
  const aiText="Terima kasih "+giftName+" sudah mengirim "+(data.giftName||"hadiah")+". Arti nama kamu memiliki makna inspiratif: "+meanings[hash%meanings.length]+".";
  $("eventMessage").textContent=aiText;
  speechQueue.push(aiText,"Kalau ingin dibacakan arti nama, komentar dengan tanda pagar lalu nama kamu.");
  playNextSpeech();return;
 }
 speakEvent(data);
}
$("connect").addEventListener("click",async()=>{
 try{const result=await window.unyilOverlay.connect($("username").value);status(result.message,false);}
 catch(error){status("Gagal menghubungkan: "+error.message,false);}
});
$("min").addEventListener("click",()=>window.unyilOverlay.minimize());
$("close").addEventListener("click",()=>window.unyilOverlay.close());
$("smaller").addEventListener("click",()=>{photoSize=Math.max(90,photoSize-20);setSize();});
$("bigger").addEventListener("click",()=>{photoSize=Math.min(320,photoSize+20);setSize();});
$("hide").addEventListener("click",hidePhoto);
$("settingsToggle").addEventListener("click",()=> $("settings").classList.toggle("open"));
window.unyilOverlay.onStatus(data=>{
 const wasConnected=liveConnected;
 liveConnected=!!data.connected;
 if(!liveConnected){
  speechQueue=[];
  if(window.speechSynthesis)window.speechSynthesis.cancel();
  speaking=false;
 }else if(!wasConnected){
  speechQueue=[];
 }
 status(data.message+(data.connected?" ✓":""),data.connected);
});
window.unyilOverlay.onEvent(showEvent);
applySettings();
Object.keys(defaults).forEach(key=>{
 const el=$(key);if(!el)return;
 el.addEventListener("change",()=>{
  settings[key]=el.type==="checkbox"?el.checked:(el.type==="range"?Number(el.value):el.value);
  saveSettings();updateRangeLabels();
  if(key==="voiceLanguage"||key==="voiceName"){
  if(key==="voiceLanguage"){settings.voiceName="";$("voiceName").value="";}
  if(window.speechSynthesis)window.speechSynthesis.cancel();
  speechQueue=[];speaking=false;refreshVoiceList();
 }
 });
});
["voiceRate","voicePitch","voiceVolume"].forEach(key=>{
 $(key).addEventListener("input",()=>{
  settings[key]=Number($(key).value);updateRangeLabels();saveSettings();
 });
});
