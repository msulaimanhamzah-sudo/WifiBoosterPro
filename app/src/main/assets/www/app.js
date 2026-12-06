'use strict';
const NA = 'Tidak tersedia';
const $ = (id) => document.getElementById(id);
const hasBridge = typeof window.Android !== 'undefined';
const history = [];
let lastInfo = null;

function readWifi() {
  if (!hasBridge) return { connected: false, bridgeMissing: true };
  try { return JSON.parse(window.Android.getWifiInfo()); }
  catch (e) { return { connected: false, error: String(e) }; }
}

function qualityOf(rssi) {
  if (rssi == null) return { t: NA, c: '#7d8fa8' };
  if (rssi >= -50) return { t: 'Sangat baik', c: '#00e676' };
  if (rssi >= -60) return { t: 'Baik', c: '#69f0ae' };
  if (rssi >= -70) return { t: 'Cukup', c: '#ffb300' };
  return { t: 'Lemah', c: '#ff5252' };
}

function setText(id, v, suffix) { $(id).textContent = (v == null || v === '') ? NA : v + (suffix || ''); }

function render(info) {
  lastInfo = info;
  const chip = $('chip');
  if (info.bridgeMissing) { chip.textContent = 'Bukan di aplikasi Android'; chip.className = 'chip off'; }
  else if (!info.connected) { chip.textContent = 'WiFi tidak terhubung'; chip.className = 'chip off'; }
  else if (info.internetValidated) { chip.textContent = 'Terhubung · Internet OK'; chip.className = 'chip on'; }
  else { chip.textContent = 'Terhubung · Tanpa internet'; chip.className = 'chip mid'; }

  $('permBanner').hidden = !(hasBridge && info.connected && info.locationPermission === false);

  setText('ssid', info.connected ? info.ssid : null);
  $('rssi').textContent = info.rssi == null ? '--' : info.rssi;
  const q = qualityOf(info.connected ? info.rssi : null);
  $('quality').textContent = q.t; $('quality').style.color = q.c;

  setText('freq', info.frequencyMhz, ' MHz');
  $('band').textContent = info.band ? info.band + (info.channel > 0 ? ' · CH ' + info.channel : '') : NA;
  setText('link', info.linkSpeedMbps, ' Mbps');
  $('inet').textContent = !info.connected ? NA : (info.internetValidated ? 'Tervalidasi' : 'Tidak ada');
  setText('ip', info.ip); setText('gw', info.gateway);
  $('dns').textContent = info.dns && info.dns.length ? info.dns.join(', ') : NA;
  setText('bssid', info.bssid); setText('sec', info.security);

  if (info.connected && info.rssi != null) { history.push(info.rssi); if (history.length > 60) history.shift(); }
  drawGraph();
}

function drawGraph() {
  const c = $('graph'), g = c.getContext('2d'), W = c.width, H = c.height;
  g.clearRect(0, 0, W, H);
  g.strokeStyle = '#ffffff12'; g.lineWidth = 1;
  for (let i = 1; i < 4; i++) { g.beginPath(); g.moveTo(0, H * i / 4); g.lineTo(W, H * i / 4); g.stroke(); }
  if (history.length < 2) return;
  const lo = -100, hi = -30, pts = history.map((v, i) => [i / 59 * W, H - (Math.min(hi, Math.max(lo, v)) - lo) / (hi - lo) * H]);
  const grad = g.createLinearGradient(0, 0, W, 0); grad.addColorStop(0, '#2979ff'); grad.addColorStop(1, '#00e5ff');
  g.beginPath(); pts.forEach((p, i) => i ? g.lineTo(p[0], p[1]) : g.moveTo(p[0], p[1]));
  g.strokeStyle = grad; g.lineWidth = 3; g.shadowColor = '#00e5ff'; g.shadowBlur = 10; g.stroke(); g.shadowBlur = 0;
}

// ---------- Quick Optimize: tes latensi nyata + diagnosis ----------
const fmt = (v, u) => v == null ? NA : v.toFixed(1) + u;

function diagnose(r, info) {
  const out = [];
  const add = (lvl, title, text) => out.push({ lvl, title, text });
  if (!info.connected) { add('bad', 'WiFi tidak terhubung', 'Sambungkan ke jaringan WiFi lalu ulangi tes.'); return out; }
  if (!info.internetValidated) add('bad', 'WiFi tersambung tetapi internet tidak tervalidasi', 'Router mungkin kehilangan koneksi ISP atau ada captive portal. Restart router, atau buka browser untuk login jika ini WiFi publik.');
  if (r.error) { add('bad', 'Tes gagal', r.error); return out; }
  if (r.lossPercent >= 20) add('bad', 'Packet loss tinggi (' + r.lossPercent.toFixed(0) + '%)', 'Koneksi sering putus-sambung. Dekatkan HP ke router, kurangi gangguan, dan restart router. Jika tetap tinggi, hubungi ISP.');
  else if (r.lossPercent > 0) add('warn', 'Ada packet loss (' + r.lossPercent.toFixed(0) + '%)', 'Sedikit paket gagal. Ulangi tes beberapa kali untuk memastikan polanya.');
  if (r.avgMs != null) {
    if (r.avgMs > 150) add('bad', 'Ping tinggi (' + r.avgMs.toFixed(0) + ' ms)', 'Latensi besar terasa pada game dan panggilan video. Cek perangkat lain yang sedang mengunduh dan posisi router.');
    else if (r.avgMs > 80) add('warn', 'Ping cukup tinggi (' + r.avgMs.toFixed(0) + ' ms)', 'Masih bisa dipakai, tetapi bisa lebih baik jika sinyal diperkuat atau jaringan tidak padat.');
    else add('ok', 'Ping bagus (' + r.avgMs.toFixed(0) + ' ms)', 'Latensi ke server uji rendah.');
  }
  if (r.jitterMs != null && r.jitterMs > 30) add('warn', 'Jitter tinggi (' + r.jitterMs.toFixed(0) + ' ms)', 'Waktu respons tidak stabil; dapat membuat suara/video panggilan patah-patah.');
  if (info.rssi != null && info.rssi < -70) add('warn', 'Sinyal WiFi lemah (' + info.rssi + ' dBm)', 'Dekatkan HP ke router atau pindahkan router ke posisi lebih terbuka dan tinggi, jauh dari dinding tebal dan benda logam.');
  if (info.band === '2.4 GHz') add('ok', 'Tips band', 'Kamu di 2.4 GHz: jangkauan jauh tetapi lebih padat. Jika router mendukung 5 GHz dan dekat, 5 GHz biasanya lebih cepat.');
  if (!out.some(x => x.lvl !== 'ok')) add('ok', 'Koneksi terlihat sehat', 'Tidak ditemukan masalah dari pengukuran ini.');
  return out;
}

function showDiag(list) {
  const ul = $('diagList'); ul.innerHTML = '';
  list.forEach(d => {
    const li = document.createElement('li'); li.className = d.lvl;
    const b = document.createElement('b'); b.textContent = d.title;
    li.appendChild(b); li.appendChild(document.createTextNode(d.text)); ul.appendChild(li);
  });
  $('diag').hidden = false;
}

window.onLatencyProgress = (p) => { $('prog').style.width = (p.done / p.total * 100) + '%'; };
window.onLatency = (r) => {
  $('btnOpt').disabled = false; $('btnOpt').textContent = '⚡ Quick Optimize'; $('prog').style.width = '0';
  if (!r.error) { $('mPing').textContent = fmt(r.avgMs, ' ms'); $('mJit').textContent = fmt(r.jitterMs, ' ms'); $('mLoss').textContent = r.lossPercent.toFixed(0) + '%'; }
  showDiag(diagnose(r, readWifi()));
};

$('btnOpt').addEventListener('click', () => {
  if (!hasBridge) { showDiag([{ lvl: 'bad', title: 'Fitur butuh aplikasi Android', text: 'Pengukuran jaringan hanya tersedia di dalam aplikasi, tidak di browser biasa.' }]); return; }
  $('btnOpt').disabled = true; $('btnOpt').textContent = 'Mengukur…';
  window.Android.startLatencyTest('1.1.1.1', 443, 12);
});
$('btnPerm').addEventListener('click', () => window.Android.requestLocationPermission());
window.onPermissionResult = () => render(readWifi());

render(readWifi());
setInterval(() => render(readWifi()), 2000);
