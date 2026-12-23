const $ = id => document.getElementById(id);
let photoSize = 230, hideTimer;
function status(message){ $("status").textContent=message||""; }
function setSize(){ $("avatar").style.width=photoSize+"px"; }
function hidePhoto(){
 $("avatar").style.display="none";$("fallback").style.display="none";
 $("who").textContent="Menunggu penonton…";$("event").textContent="";
 $("eventCard").style.display="none";
}
function showEvent(data){
 const name=data.name||"Penonton";
 const labels={join:"PENONTON BARU MASUK",comment:"KOMENTAR LIVE",gift:"KIRIM HADIAH",follow:"FOLLOW BARU",share:"BAGIKAN LIVE"};
 $("who").textContent=name;$("event").textContent=labels[data.type]||"EVENT LIVE";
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
}
$("connect").addEventListener("click",async()=>{
 const result=await window.unyilOverlay.connect($("username").value);status(result.message);
});
$("min").addEventListener("click",()=>window.unyilOverlay.minimize());
$("close").addEventListener("click",()=>window.unyilOverlay.close());
$("smaller").addEventListener("click",()=>{photoSize=Math.max(90,photoSize-20);setSize();});
$("bigger").addEventListener("click",()=>{photoSize=Math.min(320,photoSize+20);setSize();});
$("hide").addEventListener("click",hidePhoto);
window.unyilOverlay.onStatus(data=>status(data.message+(data.connected?" ✓":"")));
window.unyilOverlay.onEvent(showEvent);