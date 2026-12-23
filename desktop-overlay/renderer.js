const $ = id => document.getElementById(id);
let photoSize = 230;
let hideTimer;
function status(message) { $("status").textContent = message || ""; }
function setSize() { $("avatar").style.width = photoSize + "px"; }
function hidePhoto() {
  $("avatar").style.display = "none";
  $("fallback").style.display = "none";
  $("who").textContent = "Menunggu penonton…";
  $("event").textContent = "";
}
function showEvent(data) {
  const name = data.name || "Penonton";
  const labels = { join:"BARU MASUK", comment:"KOMENTAR", gift:"KIRIM HADIAH", follow:"FOLLOW", share:"SHARE LIVE" };
  $("who").textContent = name;
  $("event").textContent = labels[data.type] || "PENONTON LIVE";
  const url = data.profilePictureUrl;
  if (url) {
    $("avatar").onerror = () => {
      $("avatar").style.display = "none";
      $("fallback").style.display = "block";
    };
    $("avatar").src = url;
    $("avatar").style.display = "block";
    $("fallback").style.display = "none";
  } else {
    $("avatar").style.display = "none";
    $("fallback").style.display = "block";
  }
  clearTimeout(hideTimer);
  hideTimer = setTimeout(hidePhoto, 7000);
}
$("connect").addEventListener("click", async () => {
  const result = await window.unyilOverlay.connect($("username").value);
  status(result.message);
});
$("min").addEventListener("click", () => window.unyilOverlay.minimize());
$("close").addEventListener("click", () => window.unyilOverlay.close());
$("smaller").addEventListener("click", () => { photoSize = Math.max(90, photoSize - 20); setSize(); });
$("bigger").addEventListener("click", () => { photoSize = Math.min(320, photoSize + 20); setSize(); });
$("hide").addEventListener("click", hidePhoto);
window.unyilOverlay.onStatus(data => status(data.message + (data.connected ? " ✓" : "")));
window.unyilOverlay.onEvent(showEvent);
