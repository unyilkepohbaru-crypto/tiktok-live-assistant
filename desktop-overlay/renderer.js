const $ = id => document.getElementById(id);
let photoSize = 230, hideTimer;
let speechQueue = [], speaking = false;

function getIndonesianVoice() {
 const voices = window.speechSynthesis ? window.speechSynthesis.getVoices() : [];
 return voices.find(voice => /^id([_-]|$)/i.test(String(voice.lang || ""))) || null;
}

function status(message, connected) {
 const el = $("status");
 const text = String(message || "");
 el.textContent = text;
 el.classList.remove("is-connected", "is-connecting");
 if (connected === true) el.classList.add("is-connected");
 else if (/menghubungkan|memulai koneksi|connecting|mencoba menyambung/i.test(text)) el.classList.add("is-connecting");
}
function speakEvent(data) {
 if (!("speechSynthesis" in window) || !("SpeechSynthesisUtterance" in window)) return;
 const name = String(data.name || "Teman").trim().slice(0, 50);
 let phrase = "";
 if (data.type === "join") phrase = "Selamat bergabung, " + name;
 else if (data.type === "comment") {
   const comment = String(data.comment || data.text || "").trim().slice(0, 160);
   if (comment) phrase = name + " berkomentar, " + comment;
 }
 else if (data.type === "follow") phrase = "Terima kasih " + name + " sudah mengikuti UNYIL ASISTEN";
 else if (data.type === "share") phrase = "Terima kasih " + name + " sudah membagikan siaran langsung ini";
 else if (data.type === "gift") phrase = "Terima kasih " + name + " sudah mengirim " + String(data.giftName || "hadiah").slice(0, 50);
 if (!phrase) return;
 speechQueue.push(phrase);
 if (speechQueue.length > 5) speechQueue.shift();
 playNextSpeech();
}
function playNextSpeech() {
 if (speaking || !speechQueue.length || !window.speechSynthesis) return;
 speaking = true;
 const phrase = speechQueue.shift();
 const utterance = new SpeechSynthesisUtterance(phrase);
 utterance.lang = "id-ID";
 const indonesianVoice = getIndonesianVoice();
 if (indonesianVoice) utterance.voice = indonesianVoice;
 utterance.rate = 0.92;
 utterance.pitch = 1.08;
 utterance.onend = utterance.onerror = () => { speaking = false; setTimeout(playNextSpeech, 180); };
 window.speechSynthesis.speak(utterance);
}
if ("speechSynthesis" in window) {
 window.speechSynthesis.onvoiceschanged = () => {};
}
function setSize(){ $("avatar").style.width=photoSize+"px"; }
function hidePhoto(){
 $("avatar").style.display="none";$("fallback").style.display="none";
 $("who").textContent="Menunggu penonton…";$("event").textContent="";
 $("eventCard").style.display="none";
}
function showEvent(data){
 const name=data.name||"Penonton";
 const labels={join:"PENONTON BARU MASUK",comment:"KOMENTAR LIVE",gift:"KIRIM HADIAH",follow:"FOLLOW BARU",share:"BAGIKAN LIVE"};
 $("who").textContent=name;$("event").textContent=labels[data.type]||"AKTIVITAS LIVE";
 let message="";
 if(data.type==="comment") message=data.comment||data.text||"Mengirim komentar";
 else if(data.type==="gift") message="Mengirim "+(data.giftName||"hadiah")+(Number(data.repeatCount)>1?" × "+data.repeatCount:"");
 else if(data.type==="join") message="Baru saja bergabung ke LIVE";
 else if(data.type==="follow") message="Mulai mengikuti akun ini";
 else if(data.type==="share") message="Membagikan LIVE ini";
 $("eventKind").textContent=labels[data.type]||"AKTIVITAS LIVE";
 $("eventMessage").textContent=message;
 $("eventCard").style.display="block";
 const url=data.profilePictureUrl;
 if(url){
  $("avatar").onerror=()=>{$("avatar").style.display="none";$("fallback").style.display="block";};
  $("avatar").src=url;$("avatar").style.display="block";$("fallback").style.display="none";
 }else{$("avatar").style.display="none";$("fallback").style.display="block";}
 clearTimeout(hideTimer);hideTimer=setTimeout(hidePhoto,7000);
 speakEvent(data);
}
$("connect").addEventListener("click",async()=>{
 const result=await window.unyilOverlay.connect($("username").value);
 status(result.message, false);
});
$("min").addEventListener("click",()=>window.unyilOverlay.minimize());
$("close").addEventListener("click",()=>window.unyilOverlay.close());
$("smaller").addEventListener("click",()=>{photoSize=Math.max(90,photoSize-20);setSize();});
$("bigger").addEventListener("click",()=>{photoSize=Math.min(320,photoSize+20);setSize();});
$("hide").addEventListener("click",hidePhoto);
window.unyilOverlay.onStatus(data=>status(data.message+(data.connected?" ✓":""),data.connected));
window.unyilOverlay.onEvent(showEvent);