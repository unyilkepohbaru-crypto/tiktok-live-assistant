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
function deteksiTanggalLahir(teks){
 const m=String(teks||"").match(/(?:^|\D)([0-3]?\d)[\s\-\/.]+([01]?\d)[\s\-\/.]+(\d{2}|19\d{2}|20\d{2})(?:$|\D)/);
 if(!m)return null;
 const day=Number(m[1]),month=Number(m[2]),rawYear=String(m[3]);
 const year=rawYear.length===2?(Number(rawYear)<=29?2000+Number(rawYear):1900+Number(rawYear)):Number(rawYear);
 const d=new Date(year,month-1,day);
 if(d.getFullYear()!==year||d.getMonth()!==month-1||d.getDate()!==day)return null;
 return {day,month,year};
}
function zodiakDariTanggal(day,month){
 const x=month*100+day;
 if(x>=321&&x<=419)return "Aries"; if(x>=420&&x<=520)return "Taurus";
 if(x>=521&&x<=620)return "Gemini"; if(x>=621&&x<=722)return "Cancer";
 if(x>=723&&x<=822)return "Leo"; if(x>=823&&x<=922)return "Virgo";
 if(x>=923&&x<=1022)return "Libra"; if(x>=1023&&x<=1121)return "Scorpio";
 if(x>=1122&&x<=1221)return "Sagittarius"; if(x>=1222||x<=119)return "Capricorn";
 if(x>=120&&x<=218)return "Aquarius"; return "Pisces";
}
const artiNamaUnyil={
 budi:"berakal baik, bijaksana, dan berbudi luhur",
 adi:"unggul, utama, dan mulia",
 agus:"baik dan terpuji",
 joko:"pemuda atau laki-laki muda",
 satria:"kesatria yang berani dan melindungi",
 putra:"anak laki-laki",
 putri:"anak perempuan",
 dewi:"perempuan yang anggun dan mulia",
 ayu:"cantik dan elok",
 bagus:"baik, tampan, dan terpuji",
 rizky:"rezeki atau karunia",
 rizki:"rezeki atau karunia",
 rizq:"rezeki dan pemberian",
 muhammad:"yang terpuji",
 ahmad:"yang banyak dipuji",
 ali:"tinggi, luhur, dan mulia",
 hasan:"baik dan tampan",
 husain:"baik dan elok",
 abdullah:"hamba Allah",
 abdurrahman:"hamba Allah Yang Maha Pengasih",
 amir:"pemimpin atau penguasa",
 farhan:"gembira dan penuh kebahagiaan",
 faiz:"berhasil dan memperoleh kemenangan",
 fajar:"cahaya awal pagi",
 nur:"cahaya",
 nisa:"perempuan",
 aisyah:"hidup dan penuh kehidupan",
 siti:"perempuan yang dihormati",
 zahra:"bersinar dan cemerlang",
 hana:"kebahagiaan atau bunga",
 zahira:"bercahaya dan bersinar",
 salma:"selamat dan damai",
 salman:"selamat dan sejahtera",
 fitri:"suci dan bersih",
 fitriya:"kesucian",
 rahma:"kasih sayang",
 rahman:"Maha Pengasih",
 rahmat:"kasih sayang dan anugerah",
 joko:"pemuda",
 wahyu:"petunjuk atau pesan",
 joko:"pemuda",
 eka:"satu atau pertama",
 dwi:"dua",
 tri:"tiga",
 candra:"bulan",
 surya:"matahari",
 satria:"kesatria pemberani",
 melati:"bunga melati yang harum",
 mawar:"bunga mawar",
 intan:"permata yang berharga",
 permata:"batu mulia yang berharga",
 cinta:"kasih sayang",
 kasih:"sayang dan cinta",
 dewi:"perempuan yang mulia",
 wulan:"bulan",
 lestari:"abadi dan terjaga",
 joko:"pemuda",
 abimanyu:"tokoh pemberani dan pantang menyerah",
 aditya:"matahari atau cahaya yang bersinar",
 agung:"besar, luhur, dan mulia",
 alif:"huruf pertama hijaiyah; lambang awal yang baik",
 andika:"bangsawan atau sosok yang dihormati",
 angga:"tubuh atau sosok yang kuat",
 anggun:"elok, sopan, dan berwibawa",
 anisa:"perempuan yang ramah",
 anindya:"sempurna, unggul, dan tanpa cela",
 aris:"bijaksana dan memiliki kehormatan",
 arya:"bangsawan atau sosok mulia",
 aziz:"mulia, kuat, dan dihormati",
 azka:"suci, bersih, dan berkembang dalam kebaikan",
 bagas:"kuat dan sehat",
 bambang:"ksatria atau pemuda",
 bayu:"angin; lambang kekuatan dan kehidupan",
 bella:"cantik dan menawan",
 bintang:"benda langit yang bercahaya",
 cahya:"cahaya atau sinar",
 cahyo:"cahaya yang menerangi",
 citra:"gambaran, rupa, atau kesan yang baik",
 danang:"sosok yang teguh dan berwibawa",
 danar:"cahaya atau penerang",
 daniel:"Tuhan adalah hakimku",
 deva:"bersifat ilahi atau mulia",
 dhika:"anak yang baik dan bijaksana",
 dimas:"adik laki-laki atau panggilan penuh kasih",
 dita:"anugerah atau pemberian",
 donny:"pemimpin yang berani",
 endra:"pemimpin atau penguasa",
 erlina:"perempuan yang berharga",
 fauzan:"kemenangan dan keberhasilan",
 fauzi:"kemenangan atau keberuntungan",
 febri:"lahir pada bulan Februari",
 firman:"perkataan atau petunjuk",
 galih:"inti atau bagian yang paling dalam",
 galang:"menghimpun dan menyatukan",
 gilang:"berkilau dan bercahaya",
 gina:"perempuan yang anggun",
 habib:"orang yang dicintai",
 hafiz:"penjaga atau penghafal",
 haikal:"bangunan yang tinggi dan kokoh",
 hanif:"lurus dan teguh dalam kebaikan",
 haris:"penjaga atau pelindung",
 hasna:"baik, indah, dan cantik",
 ibrahim:"nama nabi; teladan keteguhan iman",
 ilham:"inspirasi atau bisikan kebaikan",
 imam:"pemimpin atau panutan",
 indah:"elok dan menyenangkan dipandang",
 indri:"perempuan yang cantik",
 irma:"perempuan yang baik dan terhormat",
 ismail:"nama nabi; dikaitkan dengan ketaatan",
 jihan:"dunia atau alam kehidupan",
 kevin:"tampan dan baik hati",
 lala:"perempuan yang ceria",
 laras:"selaras, seimbang, dan harmonis",
 latif:"lembut dan baik",
 mahesa:"agung dan perkasa",
 maulana:"pelindung atau pemimpin",
 mega:"awan di langit",
 mentari:"matahari yang memberi cahaya",
 mira:"menawan dan mengagumkan",
 nadia:"harapan",
 naila:"yang berhasil atau memperoleh karunia",
 najwa:"bisikan atau percakapan rahasia",
 nanda:"anak atau keturunan",
 naufal:"dermawan dan murah hati",
 nayla:"yang meraih keberhasilan",
 nazwa:"bisikan hati",
 nyoman:"nama urutan ketiga dalam tradisi Bali",
 oktavia:"nama yang berkaitan dengan urutan kedelapan",
 panji:"lambang kehormatan atau gelar bangsawan",
 pratama:"yang pertama atau utama",
 prasetyo:"setia dan teguh pada janji",
 raden:"gelar kehormatan dalam tradisi Jawa",
 rahayu:"selamat, tenteram, dan sejahtera",
 rama:"ayah atau sosok yang dihormati",
 rangga:"ksatria atau sosok bangsawan",
 ratna:"permata yang berharga",
 reza:"kerelaan atau kepuasan hati",
 ridwan:"keridaan dan kerelaan",
 rio:"sungai; lambang aliran kehidupan",
 risma:"perempuan yang lembut",
 rudi:"kemasyhuran atau kehormatan",
 rully:"pemimpin yang terkenal",
 sabrina:"nama yang dikaitkan dengan kesabaran",
 salwa:"ketenangan dan penghiburan",
 sandi:"rahasia atau tanda",
 saputra:"anak laki-laki",
 sekarsari:"bunga yang indah dan utama",
 sekartaji:"bunga yang indah; nama tokoh dalam kisah Jawa",
 shafa:"kejernihan dan ketulusan",
 sholeh:"baik dan taat",
 sholehah:"perempuan yang baik dan taat",
 sinta:"nama tokoh perempuan dalam kisah Ramayana",
 syifa:"kesembuhan atau penawar",
 taufik:"petunjuk dan pertolongan untuk berbuat baik",
 teguh:"kuat pendirian dan tidak mudah menyerah",
 widya:"ilmu pengetahuan",
 wijaya:"kemenangan dan kejayaan",
 winda:"perempuan yang penuh harapan",
 wira:"pahlawan atau sosok pemberani",
 yoga:"pengendalian diri dan ketenangan",
 yudha:"pejuang atau perjuangan",
 yuni:"nama yang sering dikaitkan dengan bulan Juni",
 yusuf:"nama nabi; dikaitkan dengan ketampanan dan kesabaran",
 zaki:"suci, cerdas, dan baik",
 zakiya:"perempuan yang suci dan baik",
 zain:"keindahan atau perhiasan",
 zainal:"hiasan atau keindahan",
 zulfikar:"nama pedang yang dikenal dalam tradisi Islam"
};
function artiNamaDepan(nama){
 const k=String(nama||"").toLowerCase().replace(/[^a-z]/g,"");
 if(artiNamaUnyil[k])return artiNamaUnyil[k];
 // Makna inspiratif untuk nama yang belum ada di kamus; dibuat stabil
 // berdasarkan ejaan nama agar tidak memakai satu arti cadangan untuk semua.
 const sifat=[
  "bijaksana dan tenang dalam mengambil keputusan",
  "berani, teguh, dan pantang menyerah",
  "penyayang, tulus, serta peduli kepada sesama",
  "ceria dan membawa semangat bagi lingkungan",
  "tekun, sabar, dan rajin berusaha",
  "cerdas, ingin tahu, dan gemar belajar",
  "adil, bertanggung jawab, dan berjiwa pemimpin",
  "rendah hati serta menghargai orang lain",
  "kreatif dan penuh gagasan yang bermanfaat",
  "damai serta mengutamakan kerukunan",
  "mandiri, percaya diri, dan dapat diandalkan",
  "dermawan dan senang membantu sesama",
  "kuat, tabah, dan penuh harapan",
  "ramah serta mudah menjalin persahabatan",
  "jujur dan selalu menjaga kepercayaan",
  "mengutamakan keluarga dan kasih sayang"
 ];
 const harapan=[
  "menjadi penerang bagi orang di sekitarnya",
  "membawa kebahagiaan dan ketenteraman",
  "meraih cita-cita dengan usaha yang baik",
  "menebarkan manfaat di mana pun berada",
  "menjadi pribadi yang dihormati dan dipercaya",
  "menjalani hidup dengan hati yang lapang",
  "mendapat ilmu dan pengalaman yang berharga",
  "membangun hubungan yang penuh kebaikan",
  "menjadi sumber semangat bagi keluarga",
  "selalu tumbuh menjadi lebih baik"
 ];
 let h1=2166156261,h2=2246822519;
 for(let i=0;i<k.length;i++){
  const c=k.charCodeAt(i);
  h1=Math.imul(h1^c,16777619)>>>0;
  h2=Math.imul(h2^c,3266489917)>>>0;
 }
 const a=sifat[h1%sifat.length],b=harapan[h2%harapan.length];
 return "makna inspiratif: "+a+", dengan harapan "+b;
}
function ramalanAcakDariTanggal(teks){
 const lahir=deteksiTanggalLahir(teks); if(!lahir)return null;
 const cocok=String(teks||"").match(/^\s*(.*?)\s*(?:[0-3]?\d)[\s\-\/.]+(?:[01]?\d)[\s\-\/.]+(?:\d{2}|19\d{2}|20\d{2})\s*$/);
 const calonNama=(cocok&&cocok[1]?cocok[1].trim().split(/\s+/)[0]:"");
 const nama=(calonNama.startsWith("@")||calonNama.toLowerCase().startsWith("assa"))?"":calonNama;
 const sign=zodiakDariTanggal(lahir.day,lahir.month);
 const keys=Object.keys(zodiacTopics);
 const topic=keys[Math.floor(Math.random()*keys.length)];
 const pilihan=zodiacTopics[topic];
 const isi=pilihan[Math.floor(Math.random()*pilihan.length)];
 const identitas="Tanggal "+lahir.day+" "+String(lahir.month).padStart(2,"0")+" "+String(lahir.year).slice(-2)+". Zodiak "+sign+". ";
 const ramalan="Ramalan "+(zodiacTopicNames[topic]||topic)+". "+isi+" Ramalan ini untuk hiburan dan refleksi, bukan kepastian masa depan."; 
 const arti=(nama?" Nama "+nama+". Arti nama "+nama+" adalah "+artiNamaDepan(nama)+".":"");
 return identitas+ramalan+arti;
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
 if(speaking||!speechQueue.length||!window.unyilOverlay?.speak)return;
 speaking=true;
 const phrase=speechQueue.shift();
 window.unyilOverlay.speak({
  text:phrase,
  language:settings.voiceLanguage||"id-ID",
  volume:Number(settings.voiceVolume ?? 80),
  rate:Number(settings.voiceRate)||0.92
 }).then(result=>{
  speaking=false;
  if(result && result.ok===false) $("eventMessage").textContent="Suara Windows gagal: "+(result.error||"periksa perangkat audio dan suara Windows");
  setTimeout(playNextSpeech,180);
 }).catch(error=>{
  speaking=false;
  $("eventMessage").textContent="Suara Windows gagal: "+error.message;
 });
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
 if(data.type==="comment"){
  const commentText=String(data.comment||data.text||data.message||"").trim();
  if(commentText){
   const caption=document.createElement("div");caption.className="bubble-comment";
   const author=document.createElement("strong");author.textContent=String(data.name||"Penonton");
   const message=document.createElement("span");message.textContent=commentText.slice(0,110);
   caption.appendChild(author);caption.appendChild(message);bubble.appendChild(caption);
  }
 }
 layer.appendChild(bubble);activeBubbles.add(bubble);
 // Each photo bubble wanders independently across the whole overlay, staying inside its edges.
 let x=parseFloat(bubble.style.left)||12, y=parseFloat(bubble.style.top)||72;
 const moveBubble=()=>{
  if(!bubble.isConnected){clearInterval(bubble._wanderTimer);return;}
  const w=layer.clientWidth,h=layer.clientHeight;
  const maxLeft=Math.max(4,w-bubbleSize-12),minTop=64,maxTop=Math.max(minTop,h-bubbleSize-12);
  const nextX=4+Math.random()*Math.max(0,maxLeft-4);
  const nextY=minTop+Math.random()*Math.max(0,maxTop-minTop);
  const dx=nextX-x,dy=nextY-y;
  const distance=Math.sqrt(dx*dx+dy*dy);
  const seconds=Math.max(1.1,Math.min(3.2,distance/95));
  bubble.style.transition="left "+seconds+"s ease-in-out, top "+seconds+"s ease-in-out, opacity .7s ease";
  bubble.style.left=nextX+"px";bubble.style.top=nextY+"px";
  x=nextX;y=nextY;
 };
 bubble._wanderTimer=setInterval(moveBubble,1250);
 setTimeout(moveBubble,500);
 const duration=Math.max(10,Number(settings.bubbleDuration)||60)*1000;
 bubble._lifeTimer=setTimeout(()=>{clearInterval(bubble._wanderTimer);bubble.style.transition="opacity .7s ease";bubble.style.opacity="0";setTimeout(()=>{bubble.remove();activeBubbles.delete(bubble);},750);},duration);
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
  const comment=String(data.comment||data.text||data.message||"").trim();
  if(comment){
   let khusus=false;
   if(settings.zodiacAutoEnabled){
    const ramalan=ramalanAcakDariTanggal(comment);
    if(ramalan){
     khusus=true;$("eventMessage").textContent=ramalan;
     speechQueue.push(ramalan);playNextSpeech();
    }
   }
   if(!khusus&&comment.startsWith("#")){
    const nama=comment.slice(1).trim().split(/\s+/)[0]||"";
    if(nama&&!nama.startsWith("@")&&nama.length>=2){
     khusus=true;
     const arti="Nama "+nama+". Arti nama "+nama+" adalah "+artiNamaDepan(nama)+".";
     $("eventMessage").textContent=arti;
     speechQueue.push(arti,"Kalau mau dibacakan arti nama, komen tanda pagar lalu nama panggilan kamu. Kalau mau dibacakan zodiak, komen nama dan tanggal, bulan, tahun lahir.");
     playNextSpeech();
    }
   }
   if(!khusus)speakEvent(data);
  }
 }
 if(data.type==="gift"&&settings.giftMeaningEnabled){
  const nama=String(data.name||"Teman").trim().split(/\s+/)[0];
  const gift=String(data.giftName||"hadiah");
  const count=Number(data.repeatCount||data.count||1);
  if(nama&&!nama.startsWith("@")){
   const arti="Terima kasih, "+nama+", sudah mengirim "+count+" "+gift+". Arti nama kamu adalah "+artiNamaDepan(nama)+".";
   $("eventMessage").textContent=arti;
   speechQueue.push(arti,"Kalau mau dibacakan arti nama, komen tanda pagar lalu nama panggilan kamu. Kalau mau dibacakan zodiak, komen nama dan tanggal lahir.");
   speechQueue.push("Ingat, bacaan arti nama dan zodiak ini hanya hiburan, bukan kepastian masa depan.");
   playNextSpeech();
  }
 }else{
  speakEvent(data);
 }

}
$("connect").addEventListener("click",async()=>{
 try{const result=await window.unyilOverlay.connect($("username").value);status(result.message,false);}
 catch(error){status("Gagal menghubungkan: "+error.message,false);}
});
$("min").addEventListener("click",()=>window.unyilOverlay.minimize());
$("lockToggle").addEventListener("click",async()=>{await window.unyilOverlay.toggleLock();});
window.unyilOverlay.onLockState(data=>{
 const locked=!!data.locked;
 $("lockToggle").textContent=locked?"🔒 TERKUNCI":"🔓 KUNCI";
 $("lockToggle").classList.toggle("is-locked",locked);
 $("lockToggle").title=locked?"Overlay terkunci. Tekan Ctrl + Shift + L untuk membuka kunci.":"Kunci posisi dan klik overlay";
 $("lockNote").textContent=locked?"🔒 Overlay terkunci • Ctrl + Shift + L untuk membuka kunci":"UNYIL OVERLAY • Selalu di atas aplikasi lain • Ctrl + Shift + L untuk kunci/buka kunci";
});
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

$("testZodiac").addEventListener("click",()=>{
 const result=ramalanAcakDariTanggal("Budi 17-08-1995");
 $("eventMessage").textContent=result||"Format tanggal belum benar.";
 speechQueue.push(result||"Format tanggal belum benar.");playNextSpeech();
});
$("testName").addEventListener("click",()=>{
 const result="Nama Budi. Arti nama Budi adalah "+artiNamaDepan("Budi")+".";
 $("eventMessage").textContent=result;speechQueue.push(result);playNextSpeech();
});
$("testAI").addEventListener("click",()=>{
 const result="Terima kasih, Budi, sudah mengirim Mawar. Arti nama kamu adalah "+artiNamaDepan("Budi")+".";
 $("eventMessage").textContent=result;speechQueue.push(result);playNextSpeech();
});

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
