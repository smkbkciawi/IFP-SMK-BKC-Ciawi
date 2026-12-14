#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Installer 1-Perintah Server CasaOS + Cloudflare Tunnel — IFP SMK BKC Ciawi
# Target  : Ubuntu + CasaOS (port 8788 — aman dari port 80 & 8787)
# Domain  : https://ifp.adminbkc.web.id (cadangan LAN: http://192.168.30.2:8788)
# Aman    : API_TOKEN & TOTP_SECRET dibuat acak langsung di server ini (tidak
#           pernah ditanam di GitHub atau APK publik).
# ==============================================================================

APP_DIR="/DATA/AppData/ifp-bkc"
COMPOSE_FILE="${APP_DIR}/docker-compose.yml"
SERVER_JS_FILE="${APP_DIR}/server.js"
APK_DEST="${APP_DIR}/IFP-SMK-BKC-Ciawi.apk"
APK_ARG_URL="${1:-}"

echo "=================================================================="
echo "  INSTALASI SERVER IFP SMK BHAKTI KENCANA CIAWI (PORT 8788)"
echo "=================================================================="

mkdir -p "${APP_DIR}"

read_existing_env() {
  local key="$1"
  if [ -f "${COMPOSE_FILE}" ]; then
    grep -E "^[[:space:]]+${key}:" "${COMPOSE_FILE}" | head -n 1 | sed -E 's/^[^:]+:[[:space:]]*"?([^"]*)"?[[:space:]]*$/\1/' || true
  fi
}

EXISTING_API_TOKEN="$(read_existing_env API_TOKEN)"
EXISTING_TOTP_SECRET="$(read_existing_env TOTP_SECRET)"
EXISTING_TG_TOKEN="$(read_existing_env TELEGRAM_BOT_TOKEN)"
EXISTING_ADMIN_IDS="$(read_existing_env ADMIN_CHAT_IDS)"
EXISTING_APK_URL="$(read_existing_env APK_DOWNLOAD_URL)"

if [ -n "${EXISTING_API_TOKEN}" ] && [ "${EXISTING_API_TOKEN}" != "GANTI_TOKEN_API_SEKOLAH" ]; then
  API_TOKEN="${EXISTING_API_TOKEN}"
  echo "[OK] Mempertahankan API_TOKEN yang sudah ada (IFP lama tetap tersinkron)."
else
  if command -v python3 >/dev/null 2>&1; then
    API_TOKEN="bkc-$(python3 -c 'import secrets; print(secrets.token_hex(12))')"
  else
    API_TOKEN="bkc-$(openssl rand -hex 12)"
  fi
  echo "[OK] Membuat API_TOKEN Sekolah baru secara acak di server."
fi

if [ -n "${EXISTING_TOTP_SECRET}" ] && [ "${EXISTING_TOTP_SECRET}" != "GANTI_DENGAN_SECRET_BASE32_ANDA" ]; then
  TOTP_SECRET="${EXISTING_TOTP_SECRET}"
  echo "[OK] Mempertahankan TOTP_SECRET yang sudah ada."
else
  if command -v python3 >/dev/null 2>&1; then
    TOTP_SECRET="$(python3 -c 'import secrets; a="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"; print("".join(secrets.choice(a) for _ in range(32)))')"
  else
    TOTP_SECRET="$(head -c 64 /dev/urandom | base32 | tr -dc 'A-Z2-7' | head -c 32)"
  fi
  echo "[OK] Membuat TOTP_SECRET Base32 baru secara acak di server."
fi

TELEGRAM_BOT_TOKEN="${EXISTING_TG_TOKEN:-}"
ADMIN_CHAT_IDS="${EXISTING_ADMIN_IDS:-}"
APK_DOWNLOAD_URL="${EXISTING_APK_URL:-}"

echo "=== 1/4 Menulis kode server Node.js (${SERVER_JS_FILE}) ==="
cat << 'EOF_IFP_SERVER' > "${SERVER_JS_FILE}"
const http = require('http');
const https = require('https');
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const PORT = Number(process.env.PORT || 8788);
const DATA_FILE = process.env.DATA_FILE || '/app/data/data.json';
const APK_FILE = process.env.APK_FILE || '/app/data/IFP-SMK-BKC-Ciawi.apk';
const APK_DOWNLOAD_URL = String(process.env.APK_DOWNLOAD_URL || '').trim();
const SECRET = (process.env.TOTP_SECRET || '').toUpperCase().replace(/[^A-Z2-7]/g, '');
const PERIOD = Math.max(30, Number(process.env.TOTP_PERIOD || 900));
const QR_ROTATION = 90;
const API_TOKEN = (process.env.API_TOKEN || '').trim();
const ENV_TG_TOKEN = (process.env.TELEGRAM_BOT_TOKEN || '').trim();
const ENV_ADMIN_IDS = String(process.env.ADMIN_CHAT_IDS || '').trim();
const ENV_OFFLINE_MIN = Math.max(1, Number(process.env.OFFLINE_ALERT_MINUTES || 2));
const ENV_SCHOOL_HOURS = String(process.env.SCHOOL_HOURS_WIB || '06-17').trim();

let botUsername = '';
let activePolledToken = '';
const DEFAULT_ANN = 'Selamat datang di SMK Bhakti Kencana Ciawi · Jaga kebersihan & ketertiban kelas.';
let state = {
  devices: {},
  teachers: [],
  classes: [],
  supportMessages: [],
  announcement: DEFAULT_ANN,
  offlineAlertEnabled: true,
  settings: {
    telegramBotToken: ENV_TG_TOKEN,
    adminChatIds: ENV_ADMIN_IDS,
    offlineAlertMinutes: ENV_OFFLINE_MIN,
    schoolHoursWib: ENV_SCHOOL_HOURS
  }
};
try {
  fs.mkdirSync(path.dirname(DATA_FILE), { recursive: true });
  if (fs.existsSync(DATA_FILE)) {
    const parsed = JSON.parse(fs.readFileSync(DATA_FILE, 'utf8'));
    state.devices = parsed.devices || {};
    state.teachers = Array.isArray(parsed.teachers) ? parsed.teachers : [];
    state.classes = Array.isArray(parsed.classes) ? parsed.classes : [];
    state.supportMessages = Array.isArray(parsed.supportMessages) ? parsed.supportMessages.slice(-200) : [];
    if (typeof parsed.announcement === 'string' && parsed.announcement.trim()) state.announcement = parsed.announcement.trim();
    if (typeof parsed.offlineAlertEnabled === 'boolean') state.offlineAlertEnabled = parsed.offlineAlertEnabled;
    if (parsed.settings && typeof parsed.settings === 'object') {
      if (typeof parsed.settings.telegramBotToken === 'string') state.settings.telegramBotToken = parsed.settings.telegramBotToken.trim();
      if (typeof parsed.settings.adminChatIds === 'string') state.settings.adminChatIds = parsed.settings.adminChatIds.trim();
      if (Number(parsed.settings.offlineAlertMinutes) >= 1) state.settings.offlineAlertMinutes = Math.max(1, Math.min(120, Number(parsed.settings.offlineAlertMinutes)));
      if (typeof parsed.settings.schoolHoursWib === 'string' && parsed.settings.schoolHoursWib.trim()) state.settings.schoolHoursWib = parsed.settings.schoolHoursWib.trim();
    }
  }
} catch (e) { console.error('Load error:', e.message); }

function getTgToken() {
  return String((state.settings && state.settings.telegramBotToken) || ENV_TG_TOKEN || '').trim();
}
function getAdminIdsStr() {
  return String((state.settings && state.settings.adminChatIds) || ENV_ADMIN_IDS || '').trim();
}
function getAdminIds() {
  return new Set(getAdminIdsStr().split(/[,\s]+/).map(s => s.trim()).filter(Boolean));
}
function getOfflineMin() {
  const n = Number((state.settings && state.settings.offlineAlertMinutes) || ENV_OFFLINE_MIN || 2);
  return Math.max(1, Math.min(120, isNaN(n) ? 2 : n));
}
function getOfflineMs() {
  return getOfflineMin() * 60000;
}
function getSchoolHoursWib() {
  return String((state.settings && state.settings.schoolHoursWib) || ENV_SCHOOL_HOURS || '06-17').trim();
}

function slugClassId(name) {
  return String(name || 'X-FARMASI-1').trim().toUpperCase().replace(/[^A-Z0-9]+/g, '-').replace(/^-|-$/g, '') || 'X-FARMASI-1';
}
function slugUsername(name) {
  return String(name || 'guru').trim().toLowerCase().replace(/[^a-z0-9]+/g, '').slice(0, 24) || 'guru';
}

function saveState() {
  try { fs.writeFileSync(DATA_FILE, JSON.stringify(state, null, 2)); } catch {}
}

function safeEqualStr(a, b) {
  const ba = Buffer.from(String(a || ''));
  const bb = Buffer.from(String(b || ''));
  return ba.length === bb.length && crypto.timingSafeEqual(ba, bb);
}

function decodeBase32(str) {
  const alpha = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  let bits = 0, val = 0, out = [];
  for (const ch of str) {
    const idx = alpha.indexOf(ch);
    if (idx < 0) continue;
    val = (val << 5) | idx; bits += 5;
    if (bits >= 8) { bits -= 8; out.push((val >>> bits) & 0xff); }
  }
  return Buffer.from(out);
}

function totp(counter) {
  const key = decodeBase32(SECRET);
  const buf = Buffer.alloc(8);
  buf.writeBigInt64BE(BigInt(counter));
  const h = crypto.createHmac('sha1', key).update(buf).digest();
  const off = h[h.length - 1] & 0x0f;
  const bin = ((h[off] & 0x7f) << 24) | ((h[off+1] & 0xff) << 16) | ((h[off+2] & 0xff) << 8) | (h[off+3] & 0xff);
  return String(bin % 1000000).padStart(6, '0');
}

function verifyTotp(code) {
  const clean = String(code || '').replace(/\D/g, '');
  if (clean.length !== 6 || SECRET.length < 16) return false;
  const nowStep = Math.floor(Date.now() / 1000 / PERIOD);
  for (let d = -1; d <= 1; d++) {
    if (safeEqualStr(totp(nowStep + d), clean)) return true;
  }
  return false;
}

function hashTeacherToken(saltHex, rawToken) {
  return crypto.createHash('sha256').update(saltHex + ':' + rawToken).digest('hex');
}

function verifyTeacherRoster(code) {
  const clean = String(code || '').replace(/\D/g, '');
  if (clean.length !== 6) return null;
  const now = Date.now();
  for (const t of state.teachers) {
    if (!t.active) continue;
    if (t.expiresAtMillis && t.expiresAtMillis > 0 && t.expiresAtMillis <= now) continue;
    if (safeEqualStr(hashTeacherToken(t.tokenSalt, clean), t.tokenHash)) return t;
  }
  return null;
}

function verifyQrSignature(deviceId, slot, sigHex) {
  if (SECRET.length < 16) return false;
  const nowSlot = Math.floor(Date.now() / 1000 / QR_ROTATION);
  if (Math.abs(nowSlot - Number(slot)) > 1) return false;
  const cleanId = String(deviceId || '').toUpperCase().replace(/[^A-Z0-9-]/g, '-');
  const expected = crypto.createHmac('sha256', SECRET).update(cleanId + ':' + Number(slot)).digest('hex').slice(0, 12);
  return safeEqualStr(expected, String(sigHex || '').toLowerCase());
}

function getDevice(id, roomName) {
  const cleanId = String(id || 'X-FARMASI-1').toUpperCase().replace(/[^A-Z0-9-]/g, '-');
  if (!state.devices[cleanId]) {
    state.devices[cleanId] = { deviceId: cleanId, roomName: roomName || cleanId, locked: true, expiresAtMillis: 0, updatedAtMillis: Date.now(), lastSeenAtMillis: 0, offlineAlerted: false, source: 'init', activeTeacherName: '' };
  }
  const d = state.devices[cleanId];
  if (typeof d.lastSeenAtMillis !== 'number') d.lastSeenAtMillis = 0;
  if (typeof d.offlineAlerted !== 'boolean') d.offlineAlerted = false;
  if (roomName) d.roomName = String(roomName);
  if (!d.locked && d.expiresAtMillis > 0 && Date.now() >= d.expiresAtMillis) {
    d.locked = true; d.expiresAtMillis = 0; d.activeTeacherName = ''; d.updatedAtMillis = Date.now(); d.source = 'timeout';
    saveState();
  }
  d.online = Boolean(d.lastSeenAtMillis > 0 && (Date.now() - d.lastSeenAtMillis) < getOfflineMs());
  return d;
}

function markDeviceHeartbeat(d) {
  if (!d) return;
  const wasOfflineAlerted = Boolean(d.offlineAlerted);
  d.lastSeenAtMillis = Date.now();
  d.online = true;
  if (wasOfflineAlerted) {
    d.offlineAlerted = false;
    saveState();
    notifyAdmins('🔌 PANEL IFP KEMBALI ONLINE\n🏫 Kelas: ' + (d.roomName || d.deviceId) + ' (' + d.deviceId + ')\nStatus layar: ' + (d.locked ? 'Terkunci' : 'Terbuka'));
  }
}

function isWithinSchoolHoursWib() {
  const m = getSchoolHoursWib().match(/^(\d{1,2})\s*-\s*(\d{1,2})$/);
  const startH = m ? Number(m[1]) : 6;
  const endH = m ? Number(m[2]) : 17;
  if (startH <= 0 && endH >= 24) return true;
  const wib = new Date(Date.now() + 7 * 3600000);
  const day = wib.getUTCDay();
  const hour = wib.getUTCHours();
  return day >= 1 && day <= 6 && hour >= startH && hour < endH;
}

setInterval(() => {
  if (!state.offlineAlertEnabled || !isWithinSchoolHoursWib()) return;
  const now = Date.now();
  const offMs = getOfflineMs();
  const offMin = getOfflineMin();
  let changed = false;
  for (const k of Object.keys(state.devices)) {
    const d = state.devices[k];
    if (d && d.lastSeenAtMillis > 0 && !d.offlineAlerted && (now - d.lastSeenAtMillis) >= offMs) {
      d.offlineAlerted = true;
      d.online = false;
      changed = true;
      notifyAdmins(
        '🔌 PANEL IFP OFFLINE (> ' + offMin + ' menit)\n' +
        '🏫 Kelas: ' + (d.roomName || d.deviceId) + ' (' + d.deviceId + ')\n' +
        '⚠️ Panel tidak merespons server. Periksa kabel listrik atau Wi-Fi (kemungkinan dicabut siswa / mati lampu).'
      );
    }
  }
  if (changed) saveState();
}, 30000);

function tgApi(method, payload, overrideToken) {
  const tok = String(overrideToken || getTgToken() || '').trim();
  if (!tok) return Promise.resolve(null);
  return new Promise(resolve => {
    const body = JSON.stringify(payload || {});
    const req = https.request({
      hostname: 'api.telegram.org',
      path: '/bot' + tok + '/' + method,
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(body) },
      timeout: 25000
    }, res => {
      let raw = '';
      res.on('data', c => raw += c);
      res.on('end', () => { try { resolve(JSON.parse(raw)); } catch { resolve(null); } });
    });
    req.on('error', () => resolve(null));
    req.write(body);
    req.end();
  });
}

function notifyAdmins(text) {
  for (const chatId of getAdminIds()) { tgApi('sendMessage', { chat_id: chatId, text }); }
}

function formatAlertMsg(a) {
  const icons = { WRONG_TOKEN_LIMIT: '🚨', STUDENT_TAMPER_WARNING: '⚠️', ADMIN_PIN_FAILED: '🚨', DEVICE_REBOOTED: '⚡', SCREEN_UNLOCKED: '🔓', SCREEN_LOCKED: '🔒' };
  const icon = icons[a.type] || 'ℹ️';
  const delayed = (Date.now() - Number(a.occurredAtMillis || Date.now())) > 60000 ? ' [Tertunda saat offline]' : '';
  return icon + ' [' + (a.roomName || a.deviceId) + ']' + delayed + '\n' + (a.detail || a.type) + (a.actorName ? '\nPelaku: ' + a.actorName : '');
}

function appendSupportMessage(entry) {
  state.supportMessages.push(entry);
  if (state.supportMessages.length > 200) state.supportMessages = state.supportMessages.slice(-200);
  saveState();
  return entry;
}

async function handleTelegramMessage(msg) {
  const chatId = String(msg.chat && msg.chat.id || '');
  const fromId = String(msg.from && msg.from.id || '');
  const text = String(msg.text || '').trim();
  if (!chatId || !text) return;

  const adminSet = getAdminIds();
  const isAdmin = adminSet.has(fromId) || adminSet.has(chatId);
  const regTeacher = state.teachers.find(t => t.active && t.telegramUserId && (t.telegramUserId === fromId || t.telegramUserId === chatId) && (!t.expiresAtMillis || t.expiresAtMillis > Date.now()));

  const rawCmd = text.split(/\s+/)[0].toLowerCase().split('@')[0];
  if (rawCmd === '/id' || rawCmd === '/myid') {
    return tgApi('sendMessage', { chat_id: chatId, text: '🆔 ID Telegram Anda: ' + fromId + '\nKirim angka ini ke Admin IT SMK BKC Ciawi agar akun Telegram Anda terhubung.' });
  }

  const qrMatch = text.match(/^\/start\s+u_([A-Za-z0-9-]+)_(\d+)_([0-9a-fA-F]{12})$/);
  if (qrMatch) {
    if (!isAdmin && !regTeacher) return tgApi('sendMessage', { chat_id: chatId, text: '⛔ Akun Telegram Anda belum terdaftar sebagai Guru/Admin IFP.\nKetik /id lalu kirim ID Anda ke Admin IT.' });
    const [, devId, slot, sig] = qrMatch;
    if (!verifyQrSignature(devId, slot, sig)) return tgApi('sendMessage', { chat_id: chatId, text: '❌ QR sudah kedaluwarsa atau tidak valid. Scan ulang QR terbaru di layar.' });
    const dev = getDevice(devId);
    const actor = regTeacher ? regTeacher.name : 'Admin Telegram';
    dev.locked = false; dev.expiresAtMillis = Date.now() + 90 * 60000; dev.updatedAtMillis = Date.now(); dev.source = 'telegram_qr'; dev.activeTeacherName = actor;
    saveState();
    notifyAdmins('🔓 [' + dev.roomName + '] Dibuka via Scan QR Telegram oleh ' + actor);
    return tgApi('sendMessage', { chat_id: chatId, text: '✅ Layar ' + dev.roomName + ' (' + dev.deviceId + ') dibuka untuk ' + actor + ' (90 menit).' });
  }

  if (!isAdmin && !regTeacher) {
    if (rawCmd === '/start') {
      return tgApi('sendMessage', { chat_id: chatId, text: 'Halo! Ini Bot IFP SMK Bhakti Kencana Ciawi.\nKetik /id lalu kirim angkanya ke Admin IT agar akun Anda diaktifkan.' });
    }
    return;
  }

  const parts = text.split(/\s+/);
  const cmd = parts[0].toLowerCase().split('@')[0];
  const actorName = regTeacher ? regTeacher.name : 'Admin Telegram';

  if (cmd === '/status') {
    const list = Object.keys(state.devices).map(k => getDevice(k));
    if (!list.length) return tgApi('sendMessage', { chat_id: chatId, text: 'Belum ada panel IFP terhubung.' });
    const lines = list.map(d => (d.locked ? '🔒' : '🔓') + ' ' + d.deviceId + ' (' + d.roomName + ') — ' + (d.online ? 'Online' : 'OFFLINE') + ' · ' + (d.locked ? 'Terkunci' : 'Terbuka (' + (d.activeTeacherName || 'Aktif') + ')'));
    return tgApi('sendMessage', { chat_id: chatId, text: 'Status Panel IFP (Alert Offline: ' + (state.offlineAlertEnabled ? 'AKTIF' : 'NONAKTIF') + '):\n' + lines.join('\n') });
  }
  if (cmd === '/token') {
    if (SECRET.length < 16) return tgApi('sendMessage', { chat_id: chatId, text: 'Token dinamis belum dikonfigurasi.' });
    const nowStep = Math.floor(Date.now() / 1000 / PERIOD);
    return tgApi('sendMessage', { chat_id: chatId, text: '🔑 Token Dinamis IFP saat ini: ' + totp(nowStep) + '\nBerlaku untuk semua panel kelas (tetap bisa dipakai saat Wi-Fi offline).' });
  }
  if (cmd === '/buka' && parts[1]) {
    const mins = Math.max(0, Number(parts[2] || 90));
    const dev = getDevice(parts[1]);
    dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'telegram_unlock'; dev.activeTeacherName = actorName;
    saveState();
    notifyAdmins('🔓 [' + dev.roomName + '] Dibuka via Telegram oleh ' + actorName);
    return tgApi('sendMessage', { chat_id: chatId, text: '🔓 ' + dev.deviceId + ' dibuka oleh ' + actorName + ' (' + (mins > 0 ? mins + ' menit' : 'manual') + ').' });
  }
  if (cmd === '/kunci' && parts[1]) {
    const dev = getDevice(parts[1]);
    dev.locked = true; dev.expiresAtMillis = 0; dev.activeTeacherName = ''; dev.updatedAtMillis = Date.now(); dev.source = 'telegram_lock';
    saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '🔒 ' + dev.deviceId + ' dikunci.' });
  }

  if (!isAdmin) {
    return tgApi('sendMessage', { chat_id: chatId, text: 'Perintah Guru IFP SMK BKC Ciawi:\n/status — Cek status layar kelas\n/token — Lihat token dinamis saat ini\n/buka <ID_KELAS> [menit]\n/kunci <ID_KELAS>\n/id — Lihat ID Telegram Anda' });
  }

  if (cmd === '/kunci_semua') {
    for (const k of Object.keys(state.devices)) {
      const d = state.devices[k]; d.locked = true; d.expiresAtMillis = 0; d.activeTeacherName = ''; d.updatedAtMillis = Date.now(); d.source = 'telegram_lock';
    }
    saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '🔒 Semua panel IFP berhasil dikunci.' });
  }
  if (cmd === '/tambah_guru' && parts.length >= 2) {
    const name = parts.slice(1).join(' ');
    const username = slugUsername(name);
    const rawToken = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
    const salt = crypto.randomBytes(12).toString('hex');
    const entry = { id: 't_' + crypto.randomBytes(4).toString('hex'), name, username, telegramUserId: '', tokenSalt: salt, tokenHash: hashTeacherToken(salt, rawToken), active: true, expiresAtMillis: 0 };
    state.teachers.unshift(entry); saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '✅ Guru ditambahkan: ' + name + '\nUsername: ' + username + '\nPassword/Token: ' + rawToken + '\n(Guru langsung bisa login di APK)' });
  }
  if (cmd === '/tamu') {
    const mins = Math.max(15, Number(parts[1] || 120));
    const rawToken = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
    const salt = crypto.randomBytes(12).toString('hex');
    const username = 'tamu' + rawToken.slice(-3);
    const entry = { id: 'g_' + crypto.randomBytes(4).toString('hex'), name: 'Guru Tamu', username, telegramUserId: '', tokenSalt: salt, tokenHash: hashTeacherToken(salt, rawToken), active: true, expiresAtMillis: Date.now() + mins * 60000 };
    state.teachers.unshift(entry); saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '🎟 Akun Tamu (' + mins + ' menit):\nUsername: ' + username + '\nToken: ' + rawToken });
  }
  if (cmd === '/tambah_kelas' && parts.length >= 2) {
    const name = parts.slice(1).join(' ');
    const id = slugClassId(name);
    if (!state.classes.some(c => c.id === id)) { state.classes.unshift({ id, name }); saveState(); }
    return tgApi('sendMessage', { chat_id: chatId, text: '🏫 Kelas ditambahkan: ' + name + ' (' + id + ')' });
  }
  if (cmd === '/guru') {
    if (!state.teachers.length) return tgApi('sendMessage', { chat_id: chatId, text: 'Daftar guru masih kosong.' });
    return tgApi('sendMessage', { chat_id: chatId, text: 'Daftar Guru:\n' + state.teachers.map((t, i) => (i+1) + '. ' + t.name + ' (@' + (t.username || slugUsername(t.name)) + ')' + (t.expiresAtMillis > 0 ? ' [Tamu]' : '')).join('\n') });
  }
  if (cmd === '/info' && parts.length >= 2) {
    state.announcement = parts.slice(1).join(' ').trim().slice(0, 200);
    saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '📢 Pengumuman layar kunci IFP diperbarui:\n' + state.announcement });
  }
  if (cmd === '/offline_alert') {
    const arg = String(parts[1] || '').toLowerCase();
    if (arg === 'on' || arg === 'aktif') {
      state.offlineAlertEnabled = true; saveState();
    } else if (arg === 'off' || arg === 'nonaktif') {
      state.offlineAlertEnabled = false; saveState();
    }
    return tgApi('sendMessage', { chat_id: chatId, text: '🔌 Notifikasi IFP Offline (> ' + getOfflineMin() + ' mnt, jam sekolah WIB ' + getSchoolHoursWib() + '): ' + (state.offlineAlertEnabled ? 'AKTIF' : 'NONAKTIF') + '\nGunakan /offline_alert on atau /offline_alert off.' });
  }
  if (cmd === '/balas' && parts.length >= 3) {
    const targetUser = parts[1].replace(/^@/, '').toLowerCase();
    const replyText = parts.slice(2).join(' ').trim().slice(0, 500);
    if (!replyText) return tgApi('sendMessage', { chat_id: chatId, text: 'Format: /balas <username_guru> <pesan balasan>' });
    const matchedT = state.teachers.find(t => String(t.username || slugUsername(t.name)).toLowerCase() === targetUser);
    const tName = matchedT ? matchedT.name : targetUser;
    appendSupportMessage({
      id: 'm_' + crypto.randomBytes(5).toString('hex'),
      teacherName: tName,
      teacherUsername: targetUser,
      roomName: '',
      sender: 'admin',
      senderName: 'Admin IT (Telegram)',
      text: replyText,
      createdAtMillis: Date.now()
    });
    return tgApi('sendMessage', { chat_id: chatId, text: '✅ Balasan terkirim ke aplikasi Guru ' + tName + ' (@' + targetUser + ').' });
  }
  if (!text.startsWith('/') && msg.reply_to_message && msg.reply_to_message.text) {
    const replyMatch = String(msg.reply_to_message.text).match(/\(@([a-z0-9_.]+)\)/i);
    if (replyMatch) {
      const targetUser = replyMatch[1].toLowerCase();
      const replyText = text.slice(0, 500);
      const matchedT = state.teachers.find(t => String(t.username || slugUsername(t.name)).toLowerCase() === targetUser);
      const tName = matchedT ? matchedT.name : targetUser;
      appendSupportMessage({
        id: 'm_' + crypto.randomBytes(5).toString('hex'),
        teacherName: tName,
        teacherUsername: targetUser,
        roomName: '',
        sender: 'admin',
        senderName: 'Admin IT (Telegram)',
        text: replyText,
        createdAtMillis: Date.now()
      });
      return tgApi('sendMessage', { chat_id: chatId, text: '✅ Balasan terkirim ke aplikasi Guru ' + tName + ' (@' + targetUser + ').' });
    }
  }
  tgApi('sendMessage', { chat_id: chatId, text: 'Perintah Admin IFP SMK BKC Ciawi:\n/status\n/token\n/buka <ID> [menit]\n/kunci <ID>\n/kunci_semua\n/tambah_kelas <Nama Kelas>\n/tambah_guru <Nama>\n/tamu [menit]\n/guru\n/info <pengumuman layar IFP>\n/offline_alert on|off\n/balas <username> <pesan>\n/id' });
}

let tgOffset = 0;
async function pollTelegram() {
  while (true) {
    const tok = getTgToken();
    if (!tok) {
      botUsername = '';
      activePolledToken = '';
      await new Promise(r => setTimeout(r, 2500));
      continue;
    }
    if (tok !== activePolledToken) {
      activePolledToken = tok;
      tgOffset = 0;
      const me = await tgApi('getMe', {}, tok);
      botUsername = (me && me.ok && me.result && me.result.username) ? me.result.username : '';
    }
    try {
      const upd = await tgApi('getUpdates', { offset: tgOffset, timeout: 15 }, tok);
      if (upd && upd.ok && Array.isArray(upd.result)) {
        for (const item of upd.result) {
          tgOffset = item.update_id + 1;
          if (item.message) await handleTelegramMessage(item.message);
        }
      }
    } catch {}
    await new Promise(r => setTimeout(r, 1000));
  }
}
pollTelegram();

function send(res, code, obj) {
  res.writeHead(code, { 'Content-Type': 'application/json' });
  res.end(JSON.stringify(obj));
}

function resolveApkInfo() {
  if (APK_DOWNLOAD_URL && /^https?:\/\//i.test(APK_DOWNLOAD_URL)) {
    return { available: true, externalUrl: APK_DOWNLOAD_URL, filename: 'IFP-SMK-BKC-Ciawi.apk', sizeBytes: 0 };
  }
  try {
    if (fs.existsSync(APK_FILE)) {
      const st = fs.statSync(APK_FILE);
      if (st.isFile() && st.size > 0) return { available: true, filePath: APK_FILE, filename: path.basename(APK_FILE), sizeBytes: st.size };
    }
    const dir = path.dirname(APK_FILE);
    if (fs.existsSync(dir)) {
      const found = fs.readdirSync(dir).find(f => /\.apk$/i.test(f));
      if (found) {
        const full = path.join(dir, found);
        const st = fs.statSync(full);
        if (st.isFile() && st.size > 0) return { available: true, filePath: full, filename: found, sizeBytes: st.size };
      }
    }
  } catch {}
  return { available: false, filename: 'IFP-SMK-BKC-Ciawi.apk', sizeBytes: 0 };
}

function xmlDecode(s) {
  return String(s || '')
    .replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"').replace(/&apos;/g, "'")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
    .replace(/&#x([0-9a-fA-F]+);/g, (_, h) => String.fromCharCode(parseInt(h, 16)));
}

function colLettersToIdx(ref) {
  const m = String(ref || '').match(/^([A-Z]+)/i);
  if (!m) return -1;
  let idx = 0;
  for (const ch of m[1].toUpperCase()) idx = idx * 26 + (ch.charCodeAt(0) - 64);
  return idx - 1;
}

function unzipEntries(buf) {
  const entries = new Map();
  let eocd = -1;
  const minPos = Math.max(0, buf.length - 65558);
  for (let i = buf.length - 22; i >= minPos; i--) {
    if (buf.readUInt32LE(i) === 0x06054b50) { eocd = i; break; }
  }
  if (eocd < 0) return entries;
  const cdSize = buf.readUInt32LE(eocd + 12);
  const cdOff = buf.readUInt32LE(eocd + 16);
  let p = cdOff;
  const end = Math.min(buf.length, cdOff + cdSize);
  while (p + 46 <= end && buf.readUInt32LE(p) === 0x02014b50) {
    const method = buf.readUInt16LE(p + 10);
    const compSize = buf.readUInt32LE(p + 20);
    const nameLen = buf.readUInt16LE(p + 28);
    const extraLen = buf.readUInt16LE(p + 30);
    const cmtLen = buf.readUInt16LE(p + 32);
    const locOff = buf.readUInt32LE(p + 42);
    const name = buf.subarray(p + 46, p + 46 + nameLen).toString('utf8');
    if (locOff + 30 <= buf.length && buf.readUInt32LE(locOff) === 0x04034b50) {
      const lNameLen = buf.readUInt16LE(locOff + 26);
      const lExtraLen = buf.readUInt16LE(locOff + 28);
      const dataStart = locOff + 30 + lNameLen + lExtraLen;
      if (dataStart + compSize <= buf.length) {
        const rawSlice = buf.subarray(dataStart, dataStart + compSize);
        try {
          if (method === 0) entries.set(name, rawSlice);
          else if (method === 8) entries.set(name, zlib.inflateRawSync(rawSlice));
        } catch {}
      }
    }
    p += 46 + nameLen + extraLen + cmtLen;
  }
  return entries;
}

function parseXlsxBuffer(buf) {
  const entries = unzipEntries(buf);
  const sharedStrings = [];
  const ssBuf = entries.get('xl/sharedStrings.xml');
  if (ssBuf) {
    const ssXml = ssBuf.toString('utf8');
    const siRe = /<si\b[^>]*>([\s\S]*?)<\/si>/gi;
    let sm;
    while ((sm = siRe.exec(ssXml)) !== null) {
      let combined = '';
      const tRe = /<t\b[^>]*>([\s\S]*?)<\/t>/gi;
      let tm;
      while ((tm = tRe.exec(sm[1])) !== null) combined += xmlDecode(tm[1]);
      sharedStrings.push(combined.trim());
    }
  }
  let sheetKey = entries.has('xl/worksheets/sheet1.xml') ? 'xl/worksheets/sheet1.xml' : '';
  if (!sheetKey) {
    sheetKey = Array.from(entries.keys()).filter(k => /^xl\/worksheets\/sheet\d*\.xml$/i.test(k)).sort()[0] || '';
  }
  if (!sheetKey) return [];
  const sheetXml = entries.get(sheetKey).toString('utf8');
  const rows = [];
  const rowRe = /<row\b[^>]*>([\s\S]*?)<\/row>/gi;
  let rm;
  while ((rm = rowRe.exec(sheetXml)) !== null) {
    const rowArr = [];
    const cellRe = /<c\b([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/gi;
    let cm;
    let seqCol = 0;
    while ((cm = cellRe.exec(rm[1])) !== null) {
      const attrs = cm[1] || '';
      const inner = cm[2] || '';
      const rMatch = attrs.match(/\br="([^"]+)"/i);
      const tMatch = attrs.match(/\bt="([^"]+)"/i);
      const colIdx = rMatch ? colLettersToIdx(rMatch[1]) : seqCol;
      seqCol = (colIdx >= 0 ? colIdx : seqCol) + 1;
      const cellType = tMatch ? tMatch[1] : '';
      let val = '';
      if (cellType === 'inlineStr') {
        const tRe = /<t\b[^>]*>([\s\S]*?)<\/t>/gi;
        let tm;
        while ((tm = tRe.exec(inner)) !== null) val += xmlDecode(tm[1]);
      } else {
        const vMatch = inner.match(/<v\b[^>]*>([\s\S]*?)<\/v>/i);
        if (vMatch) {
          const rawV = xmlDecode(vMatch[1]).trim();
          if (cellType === 's') val = sharedStrings[Number(rawV)] || '';
          else val = rawV;
        }
      }
      if (colIdx >= 0) rowArr[colIdx] = val.trim();
    }
    if (rowArr.some(v => v && String(v).trim())) {
      rows.push(rowArr.map(v => String(v || '').trim()));
    }
  }
  return rows;
}

function parseCsvText(text) {
  const clean = String(text || '').replace(/^\uFEFF/, '');
  const lines = clean.split(/\r?\n/).filter(l => l.trim().length > 0);
  if (!lines.length) return [];
  const first = lines[0];
  const sep = (first.split(';').length > first.split(',').length && first.includes(';')) ? ';' : (first.includes('\t') ? '\t' : ',');
  return lines.map(line => {
    const cols = [];
    let cur = '', inQ = false;
    for (let i = 0; i < line.length; i++) {
      const ch = line[i];
      if (inQ) {
        if (ch === '"' && line[i + 1] === '"') { cur += '"'; i++; }
        else if (ch === '"') inQ = false;
        else cur += ch;
      } else {
        if (ch === '"') inQ = true;
        else if (ch === sep) { cols.push(cur.trim()); cur = ''; }
        else cur += ch;
      }
    }
    cols.push(cur.trim());
    return cols;
  });
}

function parseSpreadsheetBuffer(buf) {
  if (!buf || !buf.length) return [];
  if (buf.length >= 2 && buf[0] === 0x50 && buf[1] === 0x4b) return parseXlsxBuffer(buf);
  return parseCsvText(buf.toString('utf8'));
}

const PWA_MANIFEST = JSON.stringify({
  name: 'Portal Guru IFP — SMK BKC Ciawi',
  short_name: 'IFP Guru BKC',
  start_url: '/guru',
  scope: '/',
  display: 'standalone',
  background_color: '#FFFCF3',
  theme_color: '#9A6000',
  icons: [
    { src: '/icon.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any maskable' }
  ]
});

const PWA_ICON_SVG = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">' +
  '<rect width="512" height="512" rx="96" fill="#1E1913"/>' +
  '<circle cx="256" cy="256" r="214" fill="none" stroke="#E8A800" stroke-width="18"/>' +
  '<circle cx="256" cy="256" r="186" fill="none" stroke="#B91C22" stroke-width="8"/>' +
  '<rect x="112" y="154" width="288" height="176" rx="22" fill="#1554A3" stroke="#FEF0B5" stroke-width="12"/>' +
  '<text x="256" y="274" text-anchor="middle" font-family="system-ui,sans-serif" font-weight="800" font-size="112" fill="#FEF0B5">IFP</text>' +
  '<rect x="206" y="346" width="100" height="18" rx="9" fill="#E8A800"/>' +
  '<text x="256" y="420" text-anchor="middle" font-family="system-ui,sans-serif" font-weight="700" font-size="38" fill="#FEF0B5">SMK BKC CIAWI</text>' +
  '</svg>';

const PWA_SW_JS = [
  'const CACHE="ifp-guru-offline-v1";',
  'const ASSETS=["/guru","/manifest.webmanifest","/icon.svg"];',
  'self.addEventListener("install",e=>{e.waitUntil(caches.open(CACHE).then(c=>c.addAll(ASSETS)).catch(()=>{}));self.skipWaiting();});',
  'self.addEventListener("activate",e=>{e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>k!==CACHE).map(k=>caches.delete(k)))));self.clients.claim();});',
  'self.addEventListener("fetch",e=>{',
  'if(e.request.method!=="GET")return;',
  'const u=new URL(e.request.url);',
  'if(u.origin!==self.location.origin)return;',
  'if(u.pathname==="/guru"||u.pathname==="/manifest.webmanifest"||u.pathname==="/icon.svg"){',
  'e.respondWith(fetch(e.request).then(r=>{if(r&&r.ok){const cp=r.clone();caches.open(CACHE).then(c=>c.put(e.request,cp)).catch(()=>{});}return r;}).catch(()=>caches.match(e.request).then(m=>m||caches.match("/guru"))));',
  '}',
  '});'
].join('\n');

const ADMIN_HTML = [
  '<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">',
  '<title>IFP SMK Bhakti Kencana Ciawi — AdminLTE</title><style>',
  '*{box-sizing:border-box;font-family:system-ui,-apple-system,sans-serif}body{margin:0;background:#FFFCF3;color:#17120C}',
  '.wrap{display:flex;min-height:100vh}.side{width:238px;background:#1E1913;color:#F3EBDC;display:flex;flex-direction:column;flex-shrink:0}',
  '.brand{padding:16px 18px;font-weight:700;color:#FEF0B5;background:#14100C;border-bottom:2px solid #B91C22;font-size:15px}',
  '.nav{padding:10px;display:flex;flex-direction:column;gap:4px}.nav button{background:none;border:0;color:#F3EBDC;text-align:left;padding:10px 12px;border-radius:6px;cursor:pointer;font-size:14px}',
  '.nav button.active,.nav button:hover{background:#9A6000;color:#fff}.main{flex:1;display:flex;flex-direction:column;min-width:0}',
  '.top{background:#fff;border-bottom:1px solid #DFD1AA;padding:12px 20px;display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap}',
  '.content{padding:20px;max-width:1100px;width:100%}.grid4{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:14px;margin-bottom:18px}',
  '.kpi{border-radius:10px;padding:16px;color:#fff}.kpi b{font-size:28px;display:block}.c-info{background:#1554A3}.c-ok{background:#9A6000}.c-warn{background:#E8A800;color:#17120C}.c-err{background:#B91C22}',
  '.card{background:#fff;border-radius:10px;border:1px solid #DFD1AA;border-top:3px solid #9A6000;margin-bottom:16px;overflow:hidden}',
  '.card-h{padding:12px 16px;border-bottom:1px solid #F3ECD6;font-weight:700;display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap}',
  '.card-b{padding:16px;overflow-x:auto}.row{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:12px}',
  'input,select{padding:10px 12px;border:1px solid #A88F5A;border-radius:6px;font-size:14px;flex:1;min-width:160px;color:#17120C;background:#fff}',
  'button.btn{padding:10px 14px;border:0;border-radius:6px;cursor:pointer;font-weight:600;font-size:13px;color:#fff;background:#9A6000;min-height:42px}',
  'button.btn-ok{background:#9A6000}button.btn-info{background:#1554A3}button.btn-err{background:#B91C22}button.btn-sec{background:#473C2E}',
  'table{width:100%;border-collapse:collapse;font-size:14px}th,td{padding:10px 8px;border-bottom:1px solid #F3ECD6;text-align:left}',
  '.badge{display:inline-block;padding:3px 9px;border-radius:12px;font-size:12px;font-weight:600;color:#fff}',
  '.apk-bar{background:#1E1913;color:#FEF0B5;border-bottom:2px solid #B91C22;padding:9px 18px;display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap}',
  '.apk-btn{display:inline-flex;align-items:center;gap:6px;text-decoration:none;background:#9A6000;color:#fff;padding:8px 13px;border-radius:8px;font-weight:700;font-size:13px;white-space:nowrap}',
  '.apk-btn:hover{background:#7E4F00}',
  '.login{max-width:410px;margin:7vh auto;background:#fff;border-radius:12px;border-top:4px solid #9A6000;border-bottom:3px solid #B91C22;padding:24px;box-shadow:0 8px 28px rgba(154,96,0,.12)}',
  '.hide{display:none!important}.msg{padding:10px 12px;border-radius:6px;margin-bottom:12px;background:#FEF0B5;color:#3B2300;border:1px solid #DFD1AA;font-size:13px;font-weight:600}',
  '@media(max-width:720px){.wrap{flex-direction:column}.side{width:100%}.nav{flex-direction:row;overflow-x:auto}}',
  '</style></head><body>',
  '<div id="topApkBar" class="apk-bar"><strong style="font-size:14px">SMK Bhakti Kencana Ciawi · IFP</strong><a class="apk-btn" href="/download/apk">Unduh Aplikasi APK</a></div>',
  '<div id="loginBox" class="login"><div style="display:flex;gap:8px;margin-bottom:14px"><a href="/guru" style="flex:1;text-align:center;text-decoration:none;padding:9px 10px;border-radius:8px;background:#FEF0B5;color:#3B2300;border:1px solid #A88F5A;font-weight:700;font-size:13px">Portal Guru</a><span style="flex:1;text-align:center;padding:9px 10px;border-radius:8px;background:#9A6000;color:#fff;font-weight:700;font-size:13px">Admin Sekolah</span></div>',
  '<h2 style="margin:0 0 4px">IFP SMK BKC Ciawi</h2><p style="margin:0 0 14px;color:#473C2E;font-size:13px">AdminLTE · SMK Bhakti Kencana Ciawi. Masukkan API Token Sekolah untuk masuk.</p>',
  '<div class="row"><input id="tokIn" type="password" placeholder="API Token Sekolah"><button type="button" class="btn btn-sec" id="toggleTokBtn">Lihat</button></div>',
  '<button class="btn" style="width:100%" id="loginBtn">Masuk Dashboard</button><p id="loginErr" style="color:#B91C22;font-size:13px;font-weight:600;margin:10px 0 0"></p></div>',
  '<div id="appBox" class="wrap hide"><aside class="side"><div class="brand">IFP SMK BKC Ciawi</div><div class="nav">',
  '<button data-tab="dash" class="active">Dashboard</button><button data-tab="classes">Data Kelas</button>',
  '<button data-tab="teachers">Guru & Token</button><button data-tab="devices">Panel IFP</button><button data-tab="support">Pesan Guru</button><button data-tab="settings">Pengaturan & Bot</button></div></aside>',
  '<div class="main"><header class="top"><strong id="pageTitle">Dashboard</strong><div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center">',
  '<a class="apk-btn" href="/download/apk">Unduh APK</a><button class="btn btn-sec" id="refreshBtn">Refresh</button><button class="btn btn-err" id="logoutBtn">Keluar</button></div></header>',
  '<main class="content"><div id="flash" class="msg hide"></div>',
  '<section id="tab-dash"><div class="grid4">',
  '<div class="kpi c-info"><b id="kPanels">0</b><span>Panel Terdaftar</span></div>',
  '<div class="kpi c-ok"><b id="kOpen">0</b><span>Panel Terbuka</span></div>',
  '<div class="kpi c-warn"><b id="kClasses">0</b><span>Data Kelas</span></div>',
  '<div class="kpi c-err"><b id="kTeachers">0</b><span>Guru Aktif</span></div></div>',
  '<div class="card"><div class="card-h"><span>Token Dinamis Panel IFP (TOTP)</span><div style="display:flex;gap:8px;align-items:center"><span id="dashBotBadge" class="badge" style="background:#473C2E">Bot: Cek...</span><button class="btn btn-sec" id="toggleDashTotpBtn">Tampilkan</button></div></div><div class="card-b"><div style="display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap"><strong id="dashTotpCode" style="font-family:ui-monospace,monospace;font-size:26px;letter-spacing:5px;color:#331E00">• • • • • •</strong><span id="dashTotpInfo" style="font-size:13px;color:#473C2E">Berlaku di semua panel kelas (tetap aktif meski Wi-Fi putus).</span></div></div></div>',
  '<div class="card"><div class="card-h">Pengumuman Layar Kunci IFP 75"</div><div class="card-b"><div class="row">',
  '<input id="annIn" placeholder="Info sekolah yang tampil di semua layar kunci IFP..."><button class="btn btn-ok" id="saveAnnBtn">Simpan Info</button></div></div></div>',
  '<div class="card"><div class="card-h"><span>File Aplikasi Android (APK)</span><span id="apkStatusBadge" class="badge" style="background:#473C2E">Memeriksa...</span></div><div class="card-b"><div class="row" style="align-items:center">',
  '<input id="apkFileIn" type="file" accept=".apk,application/vnd.android.package-archive"><button class="btn btn-info" id="uploadApkBtn">Unggah APK ke Server</button></div><div id="apkHint" style="font-size:12px;color:#473C2E">File APK yang diunggah langsung bisa diunduh lewat tombol "Unduh Aplikasi APK" di bagian atas web.</div></div></div>',
  '<div class="card"><div class="card-h">Status Panel IFP Terbaru</div><div class="card-b"><table><thead><tr><th>Kelas</th><th>ID</th><th>Status</th><th>Aktif</th></tr></thead><tbody id="dashRows"></tbody></table></div></div></section>',
  '<section id="tab-classes" class="hide"><div class="card"><div class="card-h"><span>Data Kelas & Import Excel</span><a class="apk-btn" style="background:#1554A3" href="/api/classes/template.csv">Unduh Template Kelas (.csv)</a></div><div class="card-b"><div class="row">',
  '<input id="clsName" placeholder="Nama Kelas (mis. X Farmasi 1 / Lab Komputer)"><button class="btn btn-ok" id="addClsBtn">Simpan Kelas</button></div>',
  '<div class="row" style="align-items:center;padding:10px;background:#FFF9E5;border:1px solid #DFD1AA;border-radius:8px"><input id="clsImportFile" type="file" accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"><button class="btn btn-info" id="importClsBtn">Import Excel Kelas (.xlsx / .csv)</button></div>',
  '<table><thead><tr><th>Nama Kelas</th><th>ID Panel</th><th>Aksi</th></tr></thead><tbody id="clsRows"></tbody></table></div></div></section>',
  '<section id="tab-teachers" class="hide"><div class="card"><div class="card-h"><span>Daftar Guru & Import Excel (.xlsx / .csv)</span><div style="display:flex;gap:8px;flex-wrap:wrap"><a class="apk-btn" style="background:#1554A3" href="/guru" target="_blank">Buka Portal Guru (/guru)</a><button class="btn btn-sec" id="copyGuruLinkBtn">Salin Link Guru</button></div></div><div class="card-b">',
  '<div class="msg" style="background:#EFF5FF;color:#0F2D5C;border-color:#BFD5F5">Halaman ini khusus <b>Admin</b> untuk membuat/mengimpor akun guru. Untuk <b>login guru</b>, guru cukup buka <b>Portal Guru (/guru)</b> di browser HP (bisa dipasang ke layar utama tanpa blokir Play Protect) atau masuk di APK memakai <b>Username + Token 6 digit</b>.</div>',
  '<div class="row" style="align-items:center;padding:10px;background:#FFF9E5;border:1px solid #DFD1AA;border-radius:8px"><input id="tImportFile" type="file" accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"><button class="btn btn-info" id="importTBtn">Import Excel Guru (.xlsx / .csv)</button><a class="apk-btn" style="background:#473C2E" href="/api/teachers/template.csv">Unduh Template (.csv)</a></div>',
  '<div class="row"><input id="tName" placeholder="Nama Guru"><input id="tUser" placeholder="Username (opsional, otomatis dari nama)"><input id="tTok" placeholder="Token 6 digit (kosong=acak)" maxlength="6"><input id="tTg" placeholder="ID Telegram (opsional)"><select id="tDur"><option value="0">Guru Tetap</option><option value="30">Darurat 30 mnt</option><option value="60">Darurat 1 jam</option><option value="120">Darurat 2 jam</option><option value="240">Darurat 4 jam</option><option value="1440">Darurat 1 hari</option><option value="10080">Darurat 7 hari</option></select><button class="btn btn-ok" id="addTBtn">Simpan / Buat Token</button></div>',
  '<div id="credWrap" class="msg hide"><div id="credBox" style="white-space:pre-line;margin-bottom:8px"></div><button class="btn btn-info" id="copyCredsBtn">Salin Daftar Akun (Untuk WhatsApp)</button></div>',
  '<table><thead><tr><th>Nama Guru</th><th>Username Login</th><th>Status</th><th>Aksi</th></tr></thead><tbody id="tRows"></tbody></table></div></div></section>',
  '<section id="tab-devices" class="hide"><div class="card"><div class="card-h"><span>Kontrol Jarak Jauh Panel IFP</span><button class="btn btn-err" id="lockAllBtn">Kunci Semua Panel</button></div><div class="card-b">',
  '<table><thead><tr><th>Kelas</th><th>Status</th><th>Pengguna</th><th>Aksi</th></tr></thead><tbody id="devRows"></tbody></table></div></div></section>',
  '<section id="tab-support" class="hide"><div class="card"><div class="card-h">Pesan Bantuan Guru (Tersinkron ke Bot Telegram)</div><div class="card-b"><div class="row">',
  '<input id="supUser" placeholder="Username Guru (mis. busiti)"><input id="supTxt" placeholder="Tulis balasan Admin IT..."><button class="btn btn-ok" id="supSendBtn">Kirim Balasan</button></div>',
  '<table><thead><tr><th>Waktu</th><th>Guru</th><th>Kelas</th><th>Pengirim</th><th>Pesan</th></tr></thead><tbody id="supRows"></tbody></table></div></div></section>',
  '<section id="tab-settings" class="hide">',
  '<div class="card"><div class="card-h"><span>Pengaturan Bot Telegram Admin IT</span><span id="tgStatusBadge" class="badge" style="background:#473C2E">Belum Diatur</span></div><div class="card-b">',
  '<div class="msg" style="background:#EFF5FF;color:#0F2D5C;border-color:#BFD5F5"><b>Cara cepat membuat Bot Telegram:</b><br>1. Buka Telegram → cari <b>@BotFather</b> → ketik <b>/newbot</b> → salin <b>HTTP API Token</b> ke kolom di bawah.<br>2. Buka bot baru Anda di Telegram → klik <b>Start</b> → ketik <b>/id</b> (atau cek via @userinfobot) untuk mendapatkan <b>Chat ID Admin</b> (angka saja).<br>3. Simpan di bawah lalu tekan <b>Tes Kirim Telegram</b> — langsung aktif tanpa restart server!</div>',
  '<div class="row"><input id="setTgTok" type="password" placeholder="Token Bot Telegram dari @BotFather (kosongkan jika tidak diubah)"><button type="button" class="btn btn-sec" id="toggleSetTgBtn">Lihat</button></div>',
  '<div id="tgTokHint" style="font-size:12px;color:#473C2E;margin:-6px 0 12px">Status token: belum diisi</div>',
  '<div class="row"><input id="setAdminIds" placeholder="Chat ID Admin Telegram (angka, pisah koma jika lebih dari satu, mis. 123456789)"></div>',
  '<div class="row"><button class="btn btn-ok" id="saveTgBtn">Simpan & Aktifkan Bot</button><button class="btn btn-info" id="testTgBtn">Tes Kirim Telegram</button><button class="btn btn-err" id="clearTgBtn">Nonaktifkan Bot</button></div>',
  '</div></div>',
  '<div class="card"><div class="card-h">Notifikasi Panel Offline & Jam Sekolah (WIB)</div><div class="card-b">',
  '<label style="display:flex;align-items:center;gap:10px;font-size:14px;font-weight:600;margin-bottom:12px;cursor:pointer"><input id="setOffAlert" type="checkbox" style="width:18px;height:18px;flex:0 0 auto;min-width:18px"> Kirim peringatan Telegram jika Panel IFP offline / kabel dicabut</label>',
  '<div class="row"><input id="setOffMin" type="number" min="1" max="120" placeholder="Batas menit offline (default 2)"><input id="setHours" placeholder="Jam Sekolah WIB (default 06-17)"><button class="btn btn-ok" id="saveAlertBtn">Simpan Pengaturan Alert</button></div>',
  '</div></div>',
  '<div class="card"><div class="card-h">Tautan Cepat & Cadangan Data Sekolah</div><div class="card-b">',
  '<div class="row"><button class="btn btn-info" id="copyPortalBtn">Salin Link Portal Guru (/guru)</button><button class="btn btn-ok" id="copyApkBtn">Salin Link Unduh APK</button><button class="btn btn-sec" id="downloadBackupBtn">Unduh Backup Data (.json)</button></div>',
  '<div style="font-size:13px;color:#473C2E;line-height:1.6"><b>Domain Utama:</b> https://ifp.adminbkc.web.id<br><b>Jalur Cadangan LAN Sekolah:</b> http://192.168.30.2:8788<br><b>Portal Guru (HP Tanpa Blokir APK):</b> https://ifp.adminbkc.web.id/guru</div>',
  '</div></div></section>',
  '</main></div></div><script>',
  'let apiToken="",lastCredText="",dashTotpRaw="",dashTotpRem=0,showDashTotp=false;const $=id=>document.getElementById(id);',
  '$("toggleTokBtn").onclick=()=>{const i=$("tokIn");const show=i.type==="password";i.type=show?"text":"password";$("toggleTokBtn").textContent=show?"Tutup":"Lihat";};',
  '$("toggleSetTgBtn").onclick=()=>{const i=$("setTgTok");const show=i.type==="password";i.type=show?"text":"password";$("toggleSetTgBtn").textContent=show?"Tutup":"Lihat";};',
  'function flash(m){const e=$("flash");e.textContent=m;e.classList.remove("hide");setTimeout(()=>e.classList.add("hide"),7000);}',
  'async function api(p,opt){const h={"Content-Type":"application/json"};if(apiToken)h["Authorization"]="Bearer "+apiToken;const r=await fetch(p,Object.assign({headers:h},opt||{}));if(r.status===401||r.status===403)throw new Error("Token API Admin salah");return r.json();}',
  'function cell(tr,txt){const td=document.createElement("td");td.textContent=txt;tr.appendChild(td);return td;}',
  'function badge(locked){const s=document.createElement("span");s.className="badge";s.style.background=locked?"#B91C22":"#1554A3";s.textContent=locked?"Terkunci":"Terbuka";return s;}',
  'function netBadge(online){const s=document.createElement("span");s.className="badge";s.style.marginLeft="6px";s.style.background=online?"#9A6000":"#473C2E";s.textContent=online?"Online":"Offline";return s;}',
  'function mkBtn(txt,cls,fn){const b=document.createElement("button");b.className="btn "+cls;b.textContent=txt;b.onclick=fn;return b;}',
  'function renderDashTotp(){$("dashTotpCode").textContent=dashTotpRaw?(showDashTotp?dashTotpRaw.split("").join(" "):"• • • • • •"):"- - - - - -";$("dashTotpInfo").textContent=dashTotpRaw?("Berganti dalam "+Math.floor(dashTotpRem/60)+" mnt "+(dashTotpRem%60)+" dtk · Berlaku di semua panel kelas"):"Token dinamis belum dikonfigurasi.";}',
  '$("toggleDashTotpBtn").onclick=()=>{showDashTotp=!showDashTotp;$("toggleDashTotpBtn").textContent=showDashTotp?"Sembunyikan":"Tampilkan";renderDashTotp();};',
  'function showCreds(list){const wrap=$("credWrap"),box=$("credBox");if(!list||!list.length){wrap.classList.add("hide");lastCredText="";return;}const lines=list.map((c,i)=>(i+1)+". "+c.name+" | Username: "+c.username+" | Token: "+c.token);lastCredText="Akun Portal Guru IFP SMK BKC Ciawi ("+location.origin+"/guru)\\n"+lines.join("\\n");box.textContent="Akun Guru Siap Dibagikan (Catat / Salin — token tersimpan terenkripsi):\\n"+lines.join("\\n");wrap.classList.remove("hide");}',
  'async function loadAll(){const [h,d,c,t,s,cfg,tok]=await Promise.all([api("/api/health"),api("/api/devices"),api("/api/classes"),api("/api/teachers"),api("/api/support/messages"),api("/api/settings"),api("/api/totp/current")]);',
  'if(h&&typeof h.announcement==="string")$("annIn").value=h.announcement;',
  'if(h){const ab=$("apkStatusBadge");const ok=Boolean(h.apkAvailable);ab.style.background=ok?"#1554A3":"#473C2E";const mb=h.apkSizeBytes>0?(" ("+(h.apkSizeBytes/1048576).toFixed(1)+" MB)"):"";ab.textContent=ok?("Siap Diunduh"+mb):"Belum Diunggah";}',
  'if(tok){dashTotpRaw=tok.code||"";dashTotpRem=Number(tok.remainingSeconds||0);renderDashTotp();}',
  'if(cfg){const tgOk=Boolean(cfg.telegramConfigured);const bTxt=tgOk?(cfg.botUsername?("Aktif: @"+cfg.botUsername):"Token Tersimpan"):"Belum Diatur";const tb=$("tgStatusBadge");tb.textContent=bTxt;tb.style.background=tgOk?"#1554A3":"#473C2E";const db=$("dashBotBadge");db.textContent="Bot: "+bTxt;db.style.background=tgOk?"#1554A3":"#473C2E";$("tgTokHint").textContent=tgOk?("Token tersimpan: "+cfg.telegramTokenPreview+(cfg.botUsername?(" (@"+cfg.botUsername+")"):"")+" — kosongkan kolom token jika hanya mengubah Chat ID."):"Status token: belum diisi.";$("setAdminIds").value=cfg.adminChatIds||"";$("setOffAlert").checked=Boolean(cfg.offlineAlertEnabled);$("setOffMin").value=String(cfg.offlineAlertMinutes||2);$("setHours").value=cfg.schoolHoursWib||"06-17";}',
  'const devs=d.devices||[],clss=c.classes||[],ts=t.teachers||[],msgs=s.messages||[];',
  '$("kPanels").textContent=devs.length;$("kOpen").textContent=devs.filter(x=>!x.locked).length;$("kClasses").textContent=clss.length;$("kTeachers").textContent=ts.filter(x=>x.active).length;',
  'const dr=$("dashRows");dr.textContent="";devs.forEach(x=>{const tr=document.createElement("tr");cell(tr,x.roomName||x.deviceId);cell(tr,x.deviceId);const td=document.createElement("td");td.appendChild(badge(x.locked));td.appendChild(netBadge(x.online));tr.appendChild(td);cell(tr,x.activeTeacherName||"-");dr.appendChild(tr);});',
  'const cr=$("clsRows");cr.textContent="";clss.forEach(x=>{const tr=document.createElement("tr");cell(tr,x.name);cell(tr,x.id);const td=document.createElement("td");td.appendChild(mkBtn("Hapus","btn-err",async()=>{await api("/api/classes/"+encodeURIComponent(x.id),{method:"DELETE"});flash("Kelas dihapus");loadAll();}));tr.appendChild(td);cr.appendChild(tr);});',
  'const trw=$("tRows");trw.textContent="";ts.forEach(x=>{const tr=document.createElement("tr");cell(tr,x.name+(x.telegramUserId?" · TG:"+x.telegramUserId:""));cell(tr,x.username||"-");const st=!x.active?"Nonaktif":(x.expiresAtMillis>0?(x.expiresAtMillis<=Date.now()?"Kedaluwarsa":"Berjangka s.d. "+new Date(x.expiresAtMillis).toLocaleString("id-ID",{day:"2-digit",month:"short",hour:"2-digit",minute:"2-digit"})):"Aktif (Tetap)");cell(tr,st);const td=document.createElement("td");td.style.display="flex";td.style.gap="6px";td.style.flexWrap="wrap";td.appendChild(mkBtn("Reset Token","btn-info",async()=>{const r=await api("/api/teachers/"+encodeURIComponent(x.id)+"/reset-token",{method:"POST"});if(r&&r.teacher){showCreds([r.teacher]);flash("Token baru untuk "+r.teacher.name+": "+r.teacher.token);}}));td.appendChild(mkBtn("Hapus","btn-err",async()=>{await api("/api/teachers/"+encodeURIComponent(x.id),{method:"DELETE"});flash("Guru dihapus");loadAll();}));tr.appendChild(td);trw.appendChild(tr);});',
  'const dvr=$("devRows");dvr.textContent="";devs.forEach(x=>{const tr=document.createElement("tr");cell(tr,x.roomName||x.deviceId);const s=document.createElement("td");s.appendChild(badge(x.locked));s.appendChild(netBadge(x.online));tr.appendChild(s);cell(tr,x.activeTeacherName||"-");const td=document.createElement("td");td.style.display="flex";td.style.gap="6px";td.style.flexWrap="wrap";td.appendChild(mkBtn("Buka 90m","btn-info",async()=>{await api("/api/devices/"+encodeURIComponent(x.deviceId)+"/unlock",{method:"POST",body:JSON.stringify({durationMinutes:90,teacherName:"Admin Web"})});flash("Panel dibuka");loadAll();}));td.appendChild(mkBtn("Kunci","btn-err",async()=>{await api("/api/devices/"+encodeURIComponent(x.deviceId)+"/lock",{method:"POST",body:JSON.stringify({reason:"web_admin"})});flash("Panel dikunci");loadAll();}));td.appendChild(mkBtn("Hapus","btn-sec",async()=>{await api("/api/devices/"+encodeURIComponent(x.deviceId),{method:"DELETE"});flash("Data panel dihapus");loadAll();}));tr.appendChild(td);dvr.appendChild(tr);});',
  'const sr=$("supRows");sr.textContent="";msgs.slice().reverse().forEach(x=>{const tr=document.createElement("tr");cell(tr,new Date(x.createdAtMillis||Date.now()).toLocaleString("id-ID",{day:"2-digit",month:"short",hour:"2-digit",minute:"2-digit"}));const tdG=cell(tr,(x.teacherName||"-")+" (@"+(x.teacherUsername||"-")+")");tdG.style.cursor="pointer";tdG.onclick=()=>{$("supUser").value=x.teacherUsername||"";};cell(tr,x.roomName||"-");cell(tr,x.sender==="admin"?"Admin IT":"Guru");cell(tr,x.text||"");sr.appendChild(tr);});}',
  'document.querySelectorAll(".nav button").forEach(b=>b.onclick=()=>{document.querySelectorAll(".nav button").forEach(x=>x.classList.remove("active"));b.classList.add("active");const id=b.dataset.tab;$("pageTitle").textContent=b.textContent;["dash","classes","teachers","devices","support","settings"].forEach(k=>$("tab-"+k).classList.toggle("hide",k!==id));});',
  '$("loginBtn").onclick=async()=>{apiToken=$("tokIn").value.trim();$("loginErr").textContent="";try{await api("/api/teachers");$("topApkBar").classList.add("hide");$("loginBox").classList.add("hide");$("appBox").classList.remove("hide");loadAll();}catch(e){apiToken="";$("loginErr").textContent=e.message;}};',
  '$("tokIn").addEventListener("keydown",e=>{if(e.key==="Enter")$("loginBtn").click();});',
  '$("logoutBtn").onclick=()=>{apiToken="";$("tokIn").value="";$("appBox").classList.add("hide");$("topApkBar").classList.remove("hide");$("loginBox").classList.remove("hide");};',
  '$("refreshBtn").onclick=()=>loadAll();',
  '$("copyGuruLinkBtn").onclick=async()=>{const u=location.origin+"/guru";try{await navigator.clipboard.writeText(u);flash("Link Portal Guru disalin: "+u);}catch{flash("Bagikan link Portal Guru: "+u);}};',
  '$("copyPortalBtn").onclick=()=>$("copyGuruLinkBtn").click();',
  '$("copyApkBtn").onclick=async()=>{const u=location.origin+"/download/apk";try{await navigator.clipboard.writeText(u);flash("Link Unduh APK disalin: "+u);}catch{flash("Link Unduh APK: "+u);}};',
  '$("copyCredsBtn").onclick=async()=>{if(!lastCredText)return;try{await navigator.clipboard.writeText(lastCredText);flash("Daftar akun guru berhasil disalin! Siap ditempel ke WhatsApp.");}catch{flash("Salin manual teks dari kotak kuning di atas.");}};',
  '$("downloadBackupBtn").onclick=async()=>{try{const h={};if(apiToken)h["Authorization"]="Bearer "+apiToken;const r=await fetch("/api/backup",{headers:h});const blob=await r.blob();const a=document.createElement("a");a.href=URL.createObjectURL(blob);a.download="backup-ifp-bkc.json";a.click();flash("File cadangan data berhasil diunduh");}catch(e){flash("Gagal mengunduh cadangan");}};',
  '$("saveTgBtn").onclick=async()=>{const telegramBotToken=$("setTgTok").value.trim();const adminChatIds=$("setAdminIds").value.trim();const payload={adminChatIds};if(telegramBotToken)payload.telegramBotToken=telegramBotToken;const r=await api("/api/settings",{method:"POST",body:JSON.stringify(payload)});$("setTgTok").value="";flash(r.botUsername?("Bot Telegram aktif: @"+r.botUsername+"! Coba tekan Tes Kirim Telegram."):(r.telegramError?("Tersimpan, tetapi cek token: "+r.telegramError):"Pengaturan Bot Telegram tersimpan."));loadAll();};',
  '$("clearTgBtn").onclick=async()=>{await api("/api/settings",{method:"POST",body:JSON.stringify({clearTelegramToken:true})});$("setTgTok").value="";flash("Token Bot Telegram dihapus / dinonaktifkan.");loadAll();};',
  '$("testTgBtn").onclick=async()=>{const r=await api("/api/settings/telegram-test",{method:"POST"});flash(r.ok?("Berhasil! Pesan tes terkirim ke "+r.sentCount+" Admin Telegram (@"+(r.botUsername||"bot")+")."):("Gagal tes Telegram: "+(r.error||"Periksa Token Bot & Chat ID Admin, pastikan sudah klik Start di bot.")));};',
  '$("saveAlertBtn").onclick=async()=>{const offlineAlertEnabled=$("setOffAlert").checked;const offlineAlertMinutes=Number($("setOffMin").value||2);const schoolHoursWib=$("setHours").value.trim()||"06-17";await api("/api/settings",{method:"POST",body:JSON.stringify({offlineAlertEnabled,offlineAlertMinutes,schoolHoursWib})});flash("Pengaturan notifikasi offline & jam sekolah tersimpan.");loadAll();};',
  '$("saveAnnBtn").onclick=async()=>{const text=$("annIn").value.trim();await api("/api/announcement",{method:"POST",body:JSON.stringify({text})});flash("Pengumuman layar IFP diperbarui");loadAll();};',
  '$("uploadApkBtn").onclick=async()=>{const f=$("apkFileIn").files&&$("apkFileIn").files[0];if(!f){flash("Pilih file .apk terlebih dahulu");return;}const btn=$("uploadApkBtn");btn.disabled=true;btn.textContent="Mengunggah...";try{const h={"Content-Type":"application/octet-stream"};if(apiToken)h["Authorization"]="Bearer "+apiToken;const r=await fetch("/api/apk/upload",{method:"POST",headers:h,body:f});const d=await r.json();if(!r.ok||!d.ok)throw new Error(d.error||"Gagal unggah APK");$("apkFileIn").value="";flash("APK berhasil diunggah ("+(d.sizeBytes/1048576).toFixed(1)+" MB). Tombol Unduh APK kini aktif!");loadAll();}catch(e){flash("Gagal unggah APK: "+e.message);}finally{btn.disabled=false;btn.textContent="Unggah APK ke Server";}};',
  '$("addClsBtn").onclick=async()=>{const name=$("clsName").value.trim();if(!name)return;await api("/api/classes",{method:"POST",body:JSON.stringify({name})});$("clsName").value="";flash("Kelas tersimpan");loadAll();};',
  '$("importClsBtn").onclick=async()=>{const f=$("clsImportFile").files&&$("clsImportFile").files[0];if(!f){flash("Pilih file Excel (.xlsx) atau .csv kelas terlebih dahulu");return;}const btn=$("importClsBtn");btn.disabled=true;btn.textContent="Mengimpor...";try{const h={"Content-Type":"application/octet-stream"};if(apiToken)h["Authorization"]="Bearer "+apiToken;const r=await fetch("/api/classes/import",{method:"POST",headers:h,body:f});const d=await r.json();if(!r.ok||!d.ok)throw new Error(d.error||"Gagal import kelas");$("clsImportFile").value="";flash("Berhasil mengimpor "+d.importedCount+" kelas dari file!");loadAll();}catch(e){flash("Gagal import kelas: "+e.message);}finally{btn.disabled=false;btn.textContent="Import Excel Kelas (.xlsx / .csv)";}};',
  '$("importTBtn").onclick=async()=>{const f=$("tImportFile").files&&$("tImportFile").files[0];if(!f){flash("Pilih file Excel (.xlsx) atau .csv daftar guru terlebih dahulu");return;}const btn=$("importTBtn");btn.disabled=true;btn.textContent="Mengimpor...";try{const h={"Content-Type":"application/octet-stream"};if(apiToken)h["Authorization"]="Bearer "+apiToken;const r=await fetch("/api/teachers/import",{method:"POST",headers:h,body:f});const d=await r.json();if(!r.ok||!d.ok)throw new Error(d.error||"Gagal import guru");$("tImportFile").value="";showCreds(d.created||[]);flash("Berhasil mengimpor "+d.importedCount+" guru! Lihat daftar Username & Token di kotak kuning.");loadAll();}catch(e){flash("Gagal import guru: "+e.message);}finally{btn.disabled=false;btn.textContent="Import Excel Guru (.xlsx / .csv)";}};',
  '$("addTBtn").onclick=async()=>{const mins=Number($("tDur").value||0);const name=$("tName").value.trim()||(mins>0?"Token Darurat ("+mins+"m)":"");if(!name)return;const username=$("tUser").value.trim().replace(/^@/,"");const rawToken=$("tTok").value.replace(/\\D/g,"").slice(0,6);const telegramUserId=$("tTg").value.replace(/\\D/g,"");const expiresAtMillis=mins>0?(Date.now()+mins*60000):0;const r=await api("/api/teachers",{method:"POST",body:JSON.stringify({name,username,rawToken,telegramUserId,expiresAtMillis})});const u=(r.teachers&&r.teachers[0]&&r.teachers[0].username)||username||"";$("tName").value="";$("tUser").value="";$("tTok").value="";$("tTg").value="";$("tDur").value="0";showCreds([{name,username:u,token:r.generatedToken||rawToken}]);flash("Tersimpan: "+name+(u?" (Username: "+u+")":"")+(r.generatedToken?" · Token: "+r.generatedToken:""));loadAll();};',
  '$("lockAllBtn").onclick=async()=>{const r=await api("/api/devices/lock-all",{method:"POST",body:JSON.stringify({reason:"web_lock_all"})});flash("Semua panel dikunci ("+(r.lockedCount||0)+" panel)");loadAll();};',
  '$("supSendBtn").onclick=async()=>{const teacherUsername=$("supUser").value.trim().replace(/^@/,"");const text=$("supTxt").value.trim();if(!teacherUsername||!text)return;await api("/api/support/reply",{method:"POST",body:JSON.stringify({teacherUsername,text})});$("supTxt").value="";flash("Balasan dikirim ke aplikasi Guru @"+teacherUsername);loadAll();};',
  '</script></body></html>'
].join('');

const TEACHER_HTML = [
  '<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">',
  '<meta name="theme-color" content="#9A6000"><meta name="apple-mobile-web-app-capable" content="yes"><meta name="apple-mobile-web-app-title" content="IFP Guru BKC">',
  '<link rel="manifest" href="/manifest.webmanifest"><link rel="icon" type="image/svg+xml" href="/icon.svg"><link rel="apple-touch-icon" href="/icon.svg">',
  '<title>Portal Guru — IFP SMK Bhakti Kencana Ciawi</title><style>',
  '*{box-sizing:border-box;font-family:system-ui,-apple-system,sans-serif}body{margin:0;background:#FFFCF3;color:#17120C}',
  '.shell{max-width:560px;margin:0 auto;padding:16px 14px 36px}',
  '.hdr{background:#fff;border:1px solid #DFD1AA;border-top:4px solid #9A6000;border-bottom:2px solid #B91C22;border-radius:14px;padding:14px 16px;display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:14px}',
  '.card{background:#fff;border:1px solid #DFD1AA;border-top:3px solid #9A6000;border-radius:14px;padding:16px;margin-bottom:14px;box-shadow:0 6px 20px rgba(154,96,0,.08)}',
  '.card-title{font-weight:700;font-size:15px;margin:0 0 10px;display:flex;justify-content:space-between;align-items:center;gap:8px}',
  '.row{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:10px}',
  'input,select{width:100%;padding:11px 12px;border:1px solid #A88F5A;border-radius:9px;font-size:15px;background:#fff;color:#17120C}',
  '.btn{padding:11px 14px;border:0;border-radius:9px;cursor:pointer;font-weight:700;font-size:14px;color:#fff;background:#9A6000;min-height:44px}',
  '.btn-gold{background:#9A6000}.btn-red{background:#B91C22}.btn-blue{background:#1554A3}.btn-sec{background:#473C2E}',
  '.badge{display:inline-block;padding:4px 10px;border-radius:999px;font-size:12px;font-weight:700;color:#fff}',
  '.msg{padding:10px 12px;border-radius:9px;margin-bottom:12px;background:#FEF0B5;color:#3B2300;border:1px solid #DFD1AA;font-size:13px;font-weight:600}',
  '.hide{display:none!important}.muted{color:#473C2E;font-size:13px}',
  '.tok-box{font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:28px;font-weight:800;letter-spacing:6px;text-align:center;padding:12px;background:#FFF9E5;border:1px solid #DFD1AA;border-radius:10px;color:#331E00;margin:8px 0}',
  '.chat-list{max-height:240px;overflow-y:auto;display:flex;flex-direction:column;gap:8px;margin-bottom:10px;padding:4px 0}',
  '.bub{padding:9px 12px;border-radius:11px;font-size:13px;max-width:88%}',
  '.bub-t{align-self:flex-end;background:#FEF0B5;border:1px solid #DFD1AA;color:#331E00}',
  '.apk-bar{background:#1E1913;color:#FEF0B5;border-bottom:2px solid #B91C22;padding:9px 14px;display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap}',
  '.apk-btn{display:inline-flex;align-items:center;gap:6px;text-decoration:none;background:#9A6000;color:#fff;padding:8px 13px;border-radius:8px;font-weight:700;font-size:13px;white-space:nowrap;border:0;cursor:pointer}',
  '.bub-a{align-self:flex-start;background:#EFF5FF;border:1px solid #BFD5F5;color:#0F2D5C}',
  '</style></head><body>',
  '<div class="apk-bar"><strong style="font-size:13px">IFP SMK BKC Ciawi · Portal Guru</strong><div style="display:flex;gap:6px;flex-wrap:wrap"><button type="button" id="pwaInstallBtn" class="apk-btn" style="background:#1554A3">Pasang di Layar HP</button><a class="apk-btn" href="/download/apk">APK Panel IFP</a></div></div>',
  '<div class="shell">',
  '<div id="pwaTip" class="msg hide"></div>',
  '<div id="gLogin" class="card" style="margin-top:2vh"><div style="display:flex;gap:8px;margin-bottom:14px"><span style="flex:1;text-align:center;padding:9px 10px;border-radius:8px;background:#9A6000;color:#fff;font-weight:700;font-size:13px">Portal Guru</span><a href="/admin" style="flex:1;text-align:center;text-decoration:none;padding:9px 10px;border-radius:8px;background:#FEF0B5;color:#3B2300;border:1px solid #A88F5A;font-weight:700;font-size:13px">Admin Sekolah</a></div>',
  '<h2 style="margin:0 0 4px">Portal Guru IFP</h2><p class="muted" style="margin:0 0 14px">SMK Bhakti Kencana Ciawi · Langsung pakai di HP Android/iPhone tanpa blokir Play Protect. Tekan <b>Pasang di Layar HP</b> agar tampil seperti aplikasi.</p>',
  '<div style="margin-bottom:10px"><input id="gUser" placeholder="Username Guru (mis. busiti)" autocomplete="username"></div>',
  '<div class="row"><input id="gPass" type="password" placeholder="Password / Token 6 digit" style="flex:1;min-width:160px" autocomplete="current-password"><button type="button" class="btn btn-sec" id="gTogglePass">Lihat</button></div>',
  '<label style="display:flex;align-items:center;gap:8px;font-size:13px;color:#473C2E;margin:4px 0 14px;cursor:pointer"><input id="gRemember" type="checkbox" checked style="width:18px;height:18px">Ingat saya di browser ini</label>',
  '<button class="btn btn-gold" style="width:100%" id="gLoginBtn">Masuk Portal Guru</button><p id="gLoginErr" style="color:#B91C22;font-size:13px;font-weight:600;margin:10px 0 0"></p></div>',
  '<div id="gApp" class="hide"><div class="hdr"><div><strong id="gName" style="font-size:16px">Guru</strong><div id="gMeta" class="muted">SMK Bhakti Kencana Ciawi</div></div>',
  '<div style="display:flex;gap:6px"><button class="btn btn-sec" id="gRefreshBtn" style="padding:8px 11px;font-size:13px">Refresh</button><button class="btn btn-red" id="gLogoutBtn" style="padding:8px 11px;font-size:13px">Keluar</button></div></div>',
  '<div id="gFlash" class="msg hide"></div>',
  '<div id="gOfflineBar" class="msg hide" style="background:#FFF3CD;color:#3B2300;border-color:#9A6000">Mode Offline: Server sedang tidak terjangkau. <b>Token Dinamis 6 digit</b> di bawah tetap aktif & berganti otomatis seperti APK — ketik langsung di layar Panel IFP!</div>',
  '<div class="card"><div class="card-title"><span>Token Dinamis Saat Ini (Aktif Offline)</span><button class="btn btn-sec" id="gToggleTotp" style="padding:6px 10px;min-height:34px;font-size:12px">Tampilkan</button></div>',
  '<div id="gTotpCode" class="tok-box">• • • • • •</div><div id="gTotpInfo" class="muted" style="text-align:center">Ketik di layar IFP bila ingin membuka langsung di papan (tetap aktif walau server offline).</div></div>',
  '<div class="card"><div class="card-title"><span>Kontrol Layar IFP Kelas (Online)</span><span id="gStatusBadges"></span></div>',
  '<label class="muted" style="display:block;margin-bottom:4px">Pilih Kelas / Panel IFP</label><select id="gRoom" style="margin-bottom:10px"></select>',
  '<div id="gRoomInfo" class="muted" style="margin-bottom:10px">Memuat status panel...</div>',
  '<label class="muted" style="display:block;margin-bottom:4px">Durasi Mengajar</label><select id="gDur" style="margin-bottom:12px"><option value="45">45 menit (1 JP)</option><option value="90" selected>90 menit (2 JP)</option><option value="120">120 menit</option><option value="0">Manual (Kunci sendiri)</option></select>',
  '<div class="row" style="margin-bottom:0"><button class="btn btn-gold" style="flex:1" id="gUnlockBtn">Buka Layar IFP</button><button class="btn btn-red" style="flex:1" id="gLockBtn">Selesai Mengajar (Kunci)</button></div></div>',
  '<div class="card"><div class="card-title"><span>Chat Bantuan Admin IT (Telegram)</span><span id="gTgBadge" class="badge" style="background:#1554A3">Tersambung</span></div>',
  '<div id="gChatList" class="chat-list"><div class="muted">Belum ada percakapan. Kirim pesan jika ada kendala IFP.</div></div>',
  '<div class="row" style="margin-bottom:0"><input id="gChatIn" placeholder="Tulis kendala untuk Admin IT..." style="flex:1;min-width:160px"><button class="btn btn-blue" id="gChatSend">Kirim</button></div></div>',
  '</div></div><script>',
  'const $=id=>document.getElementById(id);const STORE_KEY="ifp_bkc_teacher_sess";',
  'let sess=null,devs=[],clss=[],showTotp=false,rawTotp="",totpRem=0,pollTmr=null,tickTmr=null,isOffline=false;',
  'function b32Dec(str){const a="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";let bits=0,val=0,out=[];for(const ch of String(str||"").toUpperCase()){const i=a.indexOf(ch);if(i<0)continue;val=(val<<5)|i;bits+=5;if(bits>=8){bits-=8;out.push((val>>>bits)&255);}}return new Uint8Array(out);}',
  'function sha1(bytes){const l=bytes.length,bl=l*8,pad=((56-((l+1)%64))+64)%64,m=new Uint8Array(l+1+pad+8);m.set(bytes);m[l]=128;const dv=new DataView(m.buffer);dv.setUint32(m.length-8,Math.floor(bl/4294967296),false);dv.setUint32(m.length-4,bl>>>0,false);let h0=1732584193,h1=4023233417,h2=2562383102,h3=271733878,h4=3285377520;const w=new Uint32Array(80);for(let o=0;o<m.length;o+=64){for(let i=0;i<16;i++)w[i]=dv.getUint32(o+i*4,false);for(let i=16;i<80;i++){const x=w[i-3]^w[i-8]^w[i-14]^w[i-16];w[i]=(x<<1)|(x>>>31);}let a=h0,b=h1,c=h2,d=h3,e=h4;for(let i=0;i<80;i++){let f,k;if(i<20){f=(b&c)|((~b)&d);k=1518500249;}else if(i<40){f=b^c^d;k=1859775393;}else if(i<60){f=(b&c)|(b&d)|(c&d);k=2400959708;}else{f=b^c^d;k=3395469782;}const t=(((a<<5)|(a>>>27))+f+e+k+w[i])>>>0;e=d;d=c;c=((b<<30)|(b>>>2))>>>0;b=a;a=t;}h0=(h0+a)>>>0;h1=(h1+b)>>>0;h2=(h2+c)>>>0;h3=(h3+d)>>>0;h4=(h4+e)>>>0;}const out=new Uint8Array(20);const ov=new DataView(out.buffer);ov.setUint32(0,h0,false);ov.setUint32(4,h1,false);ov.setUint32(8,h2,false);ov.setUint32(12,h3,false);ov.setUint32(16,h4,false);return out;}',
  'function hmacSha1(key,msg){let k=key.length>64?sha1(key):key;const bk=new Uint8Array(64);bk.set(k);const ip=new Uint8Array(64+msg.length),op=new Uint8Array(84);for(let i=0;i<64;i++){ip[i]=bk[i]^54;op[i]=bk[i]^92;}ip.set(msg,64);op.set(sha1(ip),64);return sha1(op);}',
  'function localTotp(secret,periodSec){const clean=String(secret||"").toUpperCase().replace(/[^A-Z2-7]/g,"");if(clean.length<16)return null;const p=Math.max(30,Number(periodSec||900));const nowSec=Math.floor(Date.now()/1000);const step=Math.floor(nowSec/p);const rem=p-(nowSec%p);const msg=new Uint8Array(8);const dv=new DataView(msg.buffer);dv.setUint32(0,Math.floor(step/4294967296),false);dv.setUint32(4,step>>>0,false);const h=hmacSha1(b32Dec(clean),msg);const off=h[19]&15;const bin=((h[off]&127)<<24)|((h[off+1]&255)<<16)|((h[off+2]&255)<<8)|(h[off+3]&255);return {code:String(bin%1000000).padStart(6,"0"),rem};}',
  'function saveSess(s,rem){try{localStorage.removeItem(STORE_KEY);sessionStorage.removeItem(STORE_KEY);if(s){(rem?localStorage:sessionStorage).setItem(STORE_KEY,JSON.stringify(s));}}catch{}}',
  'function loadSess(){try{const raw=localStorage.getItem(STORE_KEY)||sessionStorage.getItem(STORE_KEY);return raw?JSON.parse(raw):null;}catch{return null;}}',
  'function gFlash(m){const e=$("gFlash");e.textContent=m;e.classList.remove("hide");setTimeout(()=>e.classList.add("hide"),5000);}',
  'async function tApi(p,opt){const h={"Content-Type":"application/json"};if(sess&&sess.token)h["Authorization"]="Bearer "+sess.token;const r=await fetch(p,Object.assign({headers:h},opt||{}));if(r.status===401||r.status===403){logoutTeacher("Sesi habis, silakan masuk lagi.");throw new Error("Sesi habis");}return r.json();}',
  '$("gTogglePass").onclick=()=>{const i=$("gPass");const s=i.type==="password";i.type=s?"text":"password";$("gTogglePass").textContent=s?"Tutup":"Lihat";};',
  '$("gPass").addEventListener("keydown",e=>{if(e.key==="Enter")$("gLoginBtn").click();});',
  '$("gChatIn").addEventListener("keydown",e=>{if(e.key==="Enter")$("gChatSend").click();});',
  '$("gToggleTotp").onclick=()=>{showTotp=!showTotp;$("gToggleTotp").textContent=showTotp?"Sembunyikan":"Tampilkan";renderTotp();};',
  'function updateLocalTotp(){if(sess&&sess.totpSecret){const lt=localTotp(sess.totpSecret,sess.totpPeriodSeconds);if(lt){rawTotp=lt.code;totpRem=lt.rem;}}renderTotp();}',
  'function renderTotp(){$("gTotpCode").textContent=rawTotp?(showTotp?rawTotp.split("").join(" "):"• • • • • •"):"- - - - - -";$("gTotpInfo").textContent=rawTotp?("Berganti dalam "+Math.floor(totpRem/60)+" mnt "+(totpRem%60)+" dtk · "+(isOffline?"Aktif Offline (sinkron dgn Panel IFP)":"Aman dari intipan siswa")):"Login sekali saat online agar Token Dinamis offline aktif.";}',
  'function mergedRooms(){const m=new Map();devs.forEach(d=>m.set(d.deviceId,{id:d.deviceId,name:d.roomName||d.deviceId,dev:d}));clss.forEach(c=>{if(!m.has(c.id))m.set(c.id,{id:c.id,name:c.name||c.id,dev:null});});return Array.from(m.values());}',
  'function renderRoomStatus(){const sel=$("gRoom").value;const rooms=mergedRooms();const item=rooms.find(r=>r.id===sel)||rooms[0];const sb=$("gStatusBadges");sb.textContent="";if(!item){$("gRoomInfo").textContent=isOffline?"Server sedang offline. Gunakan Token Dinamis 6 digit di atas langsung di layar IFP.":"Belum ada kelas terdaftar. Hubungi Admin IT.";return;}const d=item.dev;const b1=document.createElement("span");b1.className="badge";b1.style.background=(!d||d.locked)?"#B91C22":"#1554A3";b1.textContent=(!d||d.locked)?"Terkunci":"Terbuka";sb.appendChild(b1);const b2=document.createElement("span");b2.className="badge";b2.style.marginLeft="6px";b2.style.background=(d&&d.online)?"#9A6000":"#473C2E";b2.textContent=(d&&d.online)?"Online":"Offline";sb.appendChild(b2);if(!d||d.locked){$("gRoomInfo").textContent="Kelas "+item.name+" sedang terkunci. Tekan Buka Layar IFP untuk mulai mengajar.";}else{const rem=d.expiresAtMillis>0?Math.max(0,Math.ceil((d.expiresAtMillis-Date.now())/60000))+" mnt tersisa":"Mode manual";$("gRoomInfo").textContent="Terbuka oleh "+(d.activeTeacherName||"Guru")+" · "+rem;}}',
  'function renderChat(msgs,tgOk){$("gTgBadge").textContent=tgOk?"Bot Telegram Aktif":"Server Lokal";$("gTgBadge").style.background=tgOk?"#1554A3":"#473C2E";const box=$("gChatList");box.textContent="";if(!msgs.length){const d=document.createElement("div");d.className="muted";d.textContent="Belum ada percakapan. Kirim pesan jika ada kendala IFP.";box.appendChild(d);return;}msgs.forEach(m=>{const b=document.createElement("div");b.className="bub "+(m.sender==="admin"?"bub-a":"bub-t");const h=document.createElement("div");h.style.fontWeight="700";h.style.fontSize="11px";h.style.marginBottom="3px";const tm=new Date(m.createdAtMillis||Date.now()).toLocaleTimeString("id-ID",{hour:"2-digit",minute:"2-digit"});h.textContent=(m.sender==="admin"?(m.senderName||"Admin IT"):"Anda")+" · "+tm;const t=document.createElement("div");t.textContent=m.text||"";b.appendChild(h);b.appendChild(t);box.appendChild(b);});box.scrollTop=box.scrollHeight;}',
  'async function refreshTeacher(){if(!sess)return;try{const [d,c,tok,sup]=await Promise.all([tApi("/api/devices"),tApi("/api/classes"),tApi("/api/totp/current"),tApi("/api/support/messages")]);isOffline=false;$("gOfflineBar").classList.add("hide");devs=d.devices||[];clss=c.classes||[];if(!sess.totpSecret&&tok.code){rawTotp=tok.code;totpRem=Number(tok.remainingSeconds||0);}const sel=$("gRoom");const prev=sel.value;const rooms=mergedRooms();sel.textContent="";rooms.forEach(r=>{const o=document.createElement("option");o.value=r.id;o.textContent=r.name+" ("+r.id+")";sel.appendChild(o);});if(prev&&rooms.some(r=>r.id===prev))sel.value=prev;renderRoomStatus();updateLocalTotp();renderChat(sup.messages||[],Boolean(sup.telegramConnected));}catch(e){if(sess){isOffline=true;$("gOfflineBar").classList.remove("hide");renderRoomStatus();updateLocalTotp();}}}',
  'function enterPortal(s){sess=s;$("gName").textContent=s.name||s.username;$("gMeta").textContent="@"+(s.username||"guru")+" · SMK Bhakti Kencana Ciawi";$("gLogin").classList.add("hide");$("gApp").classList.remove("hide");updateLocalTotp();refreshTeacher();if(tickTmr)clearInterval(tickTmr);tickTmr=setInterval(updateLocalTotp,1000);if(pollTmr)clearInterval(pollTmr);pollTmr=setInterval(refreshTeacher,6000);}',
  'function logoutTeacher(msg){sess=null;saveSess(null,false);if(pollTmr){clearInterval(pollTmr);pollTmr=null;}if(tickTmr){clearInterval(tickTmr);tickTmr=null;}$("gApp").classList.add("hide");$("gLogin").classList.remove("hide");$("gPass").value="";if(msg)$("gLoginErr").textContent=msg;}',
  '$("gRoom").onchange=renderRoomStatus;',
  '$("gRefreshBtn").onclick=()=>{refreshTeacher();gFlash("Status diperbarui");};',
  '$("gLogoutBtn").onclick=()=>logoutTeacher("");',
  '$("gLoginBtn").onclick=async()=>{const username=$("gUser").value.trim().replace(/^@/,"");const password=$("gPass").value.trim();const rem=$("gRemember").checked;$("gLoginErr").textContent="";if(!username||!password){$("gLoginErr").textContent="Masukkan username dan password/token guru.";return;}try{const r=await fetch("/api/teachers/login",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({username,password})});if(r.status===429){$("gLoginErr").textContent="Terlalu banyak percobaan login. Tunggu 1 menit.";return;}const data=await r.json();if(!data.authenticated||!data.sessionToken){$("gLoginErr").textContent="Username atau password/token guru tidak cocok.";return;}const s={token:data.sessionToken,name:data.teacherName||username,username:data.username||username,totpSecret:data.totpSecret||"",totpPeriodSeconds:Number(data.totpPeriodSeconds||900)};saveSess(s,rem);enterPortal(s);}catch(e){$("gLoginErr").textContent="Gagal terhubung ke server sekolah.";}};',
  '$("gUnlockBtn").onclick=async()=>{const rooms=mergedRooms();const item=rooms.find(r=>r.id===$("gRoom").value);if(!item)return;const mins=Number($("gDur").value||90);try{await tApi("/api/devices/"+encodeURIComponent(item.id)+"/unlock",{method:"POST",body:JSON.stringify({durationMinutes:mins,roomName:item.name,teacherName:sess.name})});gFlash("Layar "+item.name+" berhasil dibuka!");refreshTeacher();}catch(e){gFlash("Server sedang offline — gunakan Token Dinamis 6 digit di atas langsung di layar IFP.");}};',
  '$("gLockBtn").onclick=async()=>{const rooms=mergedRooms();const item=rooms.find(r=>r.id===$("gRoom").value);if(!item)return;try{await tApi("/api/devices/"+encodeURIComponent(item.id)+"/lock",{method:"POST",body:JSON.stringify({reason:"web_teacher_lock",roomName:item.name})});gFlash("Selesai mengajar: layar "+item.name+" dikunci kembali.");refreshTeacher();}catch(e){gFlash("Server sedang offline — kunci langsung dari tombol Kunci di layar IFP.");}};',
  '$("gChatSend").onclick=async()=>{const text=$("gChatIn").value.trim();if(!text)return;const rooms=mergedRooms();const item=rooms.find(r=>r.id===$("gRoom").value);try{const r=await tApi("/api/support/messages",{method:"POST",body:JSON.stringify({text,roomName:item?item.name:""})});$("gChatIn").value="";renderChat(r.messages||[],Boolean(r.telegramDelivered));gFlash(r.telegramDelivered?"Pesan terkirim ke Telegram Admin IT":"Pesan tersimpan di Dashboard Admin");}catch(e){gFlash("Server sedang offline, pesan belum dapat dikirim.");}};',
  'if("serviceWorker" in navigator){navigator.serviceWorker.register("/sw.js").catch(()=>{});}',
  'let deferredPwa=null;window.addEventListener("beforeinstallprompt",e=>{e.preventDefault();deferredPwa=e;});',
  '$("pwaInstallBtn").onclick=async()=>{if(deferredPwa){deferredPwa.prompt();await deferredPwa.userChoice;deferredPwa=null;return;}const t=$("pwaTip");t.textContent="Cara pasang di HP (tanpa blokir Play Protect): di Chrome Android klik titik tiga (⋮) pojok kanan atas → pilih Tambahkan ke layar utama / Instal aplikasi. Di iPhone Safari tekan tombol Bagikan → Tambah ke Layar Utama.";t.classList.remove("hide");};',
  'const saved=loadSess();if(saved&&saved.token)enterPortal(saved);',
  '</script></body></html>'
].join('');

http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost');
  const cleanPath = url.pathname.replace(/\/+$/, '') || '/';
  const SESSION_SIGNING_KEY = crypto.createHash('sha256').update((API_TOKEN || 'bkc') + ':' + (SECRET || 'ifp')).digest();
  const loginFails = global.__ifpLoginFails || (global.__ifpLoginFails = new Map());
  function signTeacherSession(teacher) {
    const payload = Buffer.from(teacher.id + ':' + String(teacher.tokenHash || '').slice(0, 12)).toString('base64url');
    const sig = crypto.createHmac('sha256', SESSION_SIGNING_KEY).update(payload).digest('base64url').slice(0, 32);
    return 'bkc_t.' + payload + '.' + sig;
  }
  function verifyTeacherSession(authHeader) {
    const raw = String(authHeader || '').replace(/^Bearer\s+/i, '').trim();
    if (!raw.startsWith('bkc_t.')) return null;
    const segs = raw.split('.');
    if (segs.length !== 3) return null;
    const expected = crypto.createHmac('sha256', SESSION_SIGNING_KEY).update(segs[1]).digest('base64url').slice(0, 32);
    if (!safeEqualStr(expected, segs[2])) return null;
    const decoded = Buffer.from(segs[1], 'base64url').toString('utf8');
    const [tid, hashPref] = decoded.split(':');
    const now = Date.now();
    return state.teachers.find(t => t.id === tid && t.active && (!t.expiresAtMillis || t.expiresAtMillis > now) && safeEqualStr(String(t.tokenHash || '').slice(0, 12), hashPref || '')) || null;
  }

  if (req.method === 'GET' && (cleanPath === '/' || cleanPath === '/admin')) {
    res.writeHead(200, {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff',
      'Content-Security-Policy': "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'"
    });
    return res.end(ADMIN_HTML);
  }
  if (req.method === 'GET' && cleanPath === '/guru') {
    res.writeHead(200, {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff',
      'Content-Security-Policy': "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'"
    });
    return res.end(TEACHER_HTML);
  }
  if (req.method === 'GET' && cleanPath === '/manifest.webmanifest') {
    res.writeHead(200, { 'Content-Type': 'application/manifest+json; charset=utf-8', 'Cache-Control': 'no-cache' });
    return res.end(PWA_MANIFEST);
  }
  if (req.method === 'GET' && cleanPath === '/icon.svg') {
    res.writeHead(200, { 'Content-Type': 'image/svg+xml; charset=utf-8', 'Cache-Control': 'public, max-age=86400' });
    return res.end(PWA_ICON_SVG);
  }
  if (req.method === 'GET' && cleanPath === '/sw.js') {
    res.writeHead(200, { 'Content-Type': 'application/javascript; charset=utf-8', 'Cache-Control': 'no-cache', 'Service-Worker-Allowed': '/' });
    return res.end(PWA_SW_JS);
  }
  if (req.method === 'GET' && cleanPath === '/api/teachers/template.csv') {
    res.writeHead(200, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="template-guru-ifp-bkc.csv"' });
    return res.end('\uFEFFNama Guru;Username;Token 6 Digit;ID Telegram\r\nIbu Siti Aminah;busiti;123456;\r\nPak Budi Santoso;pakbudi;;\r\n');
  }
  if (req.method === 'GET' && cleanPath === '/api/classes/template.csv') {
    res.writeHead(200, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="template-kelas-ifp-bkc.csv"' });
    return res.end('\uFEFFNama Kelas\r\nX Farmasi 1\r\nXI Keperawatan 1\r\nLab Komputer\r\n');
  }
  if (req.method === 'GET' && (cleanPath === '/download/apk' || cleanPath === '/apk')) {
    const info = resolveApkInfo();
    if (info.externalUrl) {
      res.writeHead(302, { Location: info.externalUrl });
      return res.end();
    }
    if (info.available && info.filePath) {
      res.writeHead(200, {
        'Content-Type': 'application/vnd.android.package-archive',
        'Content-Disposition': 'attachment; filename="' + info.filename.replace(/[^A-Za-z0-9._-]/g, '_') + '"',
        'Content-Length': info.sizeBytes,
        'Cache-Control': 'no-cache'
      });
      return fs.createReadStream(info.filePath).pipe(res);
    }
    res.writeHead(404, { 'Content-Type': 'text/html; charset=utf-8' });
    return res.end('<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>APK Belum Diunggah</title></head><body style="margin:0;background:#FFFCF3;color:#17120C;font-family:system-ui,sans-serif;padding:24px"><div style="max-width:460px;margin:10vh auto;background:#fff;border:1px solid #DFD1AA;border-top:4px solid #9A6000;border-bottom:3px solid #B91C22;border-radius:14px;padding:22px"><h2 style="margin:0 0 8px">File APK Belum Tersedia</h2><p style="color:#473C2E;font-size:14px;line-height:1.5">Admin IT belum mengunggah file APK ke server sekolah. Admin bisa mengunggah langsung melalui <b>Dashboard AdminLTE → File Aplikasi Android (APK)</b> atau menyalin file ke <code>/DATA/AppData/ifp-bkc/IFP-SMK-BKC-Ciawi.apk</code>.</p><div style="display:flex;gap:8px;margin-top:14px"><a href="/guru" style="flex:1;text-align:center;text-decoration:none;background:#9A6000;color:#fff;padding:10px;border-radius:8px;font-weight:700;font-size:14px">Ke Portal Guru</a><a href="/admin" style="flex:1;text-align:center;text-decoration:none;background:#1554A3;color:#fff;padding:10px;border-radius:8px;font-weight:700;font-size:14px">Ke AdminLTE</a></div></div></body></html>');
  }
  if (req.method === 'GET' && cleanPath === '/api/health') {
    const apk = resolveApkInfo();
    return send(res, 200, { ok: true, server: 'IFP SMK BKC Ciawi', serverTimeMillis: Date.now(), botUsername, announcement: state.announcement || DEFAULT_ANN, apkAvailable: apk.available, apkFilename: apk.filename, apkSizeBytes: apk.sizeBytes });
  }

  if (req.method === 'POST' && cleanPath === '/api/teachers/login') {
    let loginRaw = '';
    req.on('data', c => { if (loginRaw.length < 4096) loginRaw += c; });
    return req.on('end', () => {
      let body = {};
      try { body = loginRaw ? JSON.parse(loginRaw) : {}; } catch {}
      const userIn = String(body.username || '').trim().replace(/^@/, '').toLowerCase();
      const passIn = String(body.password || '').trim();
      const clientIp = String(req.headers['cf-connecting-ip'] || (req.socket && req.socket.remoteAddress) || 'ip');
      const rlKey = clientIp + ':' + userIn;
      const now = Date.now();
      if (loginFails.size > 500) loginFails.clear();
      const failInfo = loginFails.get(rlKey);
      if (failInfo && failInfo.blockedUntil > now) {
        return send(res, 429, { authenticated: false, error: 'too_many_attempts' });
      }
      const matched = state.teachers.find(t => {
        if (!t.active) return false;
        if (t.expiresAtMillis && t.expiresAtMillis > 0 && t.expiresAtMillis <= now) return false;
        const u = String(t.username || slugUsername(t.name)).toLowerCase();
        const idOk = u === userIn || String(t.name || '').trim().toLowerCase() === userIn;
        return idOk && safeEqualStr(hashTeacherToken(t.tokenSalt, passIn), t.tokenHash);
      });
      if (!matched) {
        const count = (failInfo ? failInfo.count : 0) + 1;
        loginFails.set(rlKey, { count, blockedUntil: count >= 5 ? now + 60000 : 0 });
        return send(res, 200, { authenticated: false });
      }
      loginFails.delete(rlKey);
      return send(res, 200, {
        authenticated: true,
        teacherName: matched.name,
        username: matched.username || slugUsername(matched.name),
        sessionToken: signTeacherSession(matched),
        botUsername,
        totpSecret: SECRET,
        totpPeriodSeconds: PERIOD,
        classes: state.classes,
        teachers: [matched]
      });
    });
  }

  const authHdr = req.headers['authorization'] || '';
  const isAdminAuth = !API_TOKEN || safeEqualStr('Bearer ' + API_TOKEN, authHdr);
  const sessionTeacher = !isAdminAuth ? verifyTeacherSession(authHdr) : null;
  if (!isAdminAuth && !sessionTeacher) {
    return send(res, 401, { error: 'unauthorized' });
  }

  const parts = cleanPath.split('/').filter(Boolean);
  const isTeacherAllowedRoute = (
    (req.method === 'GET' && (cleanPath === '/api/devices' || cleanPath === '/api/classes' || cleanPath === '/api/support/messages' || cleanPath === '/api/totp/current')) ||
    (req.method === 'POST' && cleanPath === '/api/support/messages') ||
    (req.method === 'POST' && parts[0] === 'api' && parts[1] === 'devices' && parts[2] && (parts[3] === 'unlock' || parts[3] === 'lock' || parts[3] === 'qr-unlock'))
  );
  if (!isAdminAuth && !isTeacherAllowedRoute) {
    return send(res, 403, { error: 'admin_only' });
  }

  if (req.method === 'GET' && cleanPath === '/api/totp/current') {
    const nowSec = Math.floor(Date.now() / 1000);
    const step = Math.floor(nowSec / PERIOD);
    const rem = PERIOD - (nowSec % PERIOD);
    return send(res, 200, { code: SECRET.length >= 16 ? totp(step) : '', remainingSeconds: rem, periodSeconds: PERIOD });
  }
  if (req.method === 'GET' && cleanPath === '/api/support/messages') {
    const tgReady = Boolean(getTgToken() && getAdminIds().size > 0);
    if (sessionTeacher) {
      const myUser = String(sessionTeacher.username || slugUsername(sessionTeacher.name)).toLowerCase();
      const mine = state.supportMessages.filter(m => String(m.teacherUsername || '').toLowerCase() === myUser);
      return send(res, 200, { messages: mine, telegramConnected: tgReady });
    }
    return send(res, 200, { messages: state.supportMessages, telegramConnected: tgReady });
  }
  if (req.method === 'GET' && cleanPath === '/api/settings') {
    const tok = getTgToken();
    const preview = tok ? (tok.slice(0, 6) + '••••' + tok.slice(-4)) : '';
    return send(res, 200, {
      botUsername,
      telegramConfigured: Boolean(tok),
      telegramTokenPreview: preview,
      adminChatIds: getAdminIdsStr(),
      offlineAlertEnabled: Boolean(state.offlineAlertEnabled),
      offlineAlertMinutes: getOfflineMin(),
      schoolHoursWib: getSchoolHoursWib(),
      totpPeriodSeconds: PERIOD
    });
  }
  if (req.method === 'GET' && cleanPath === '/api/backup') {
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8', 'Content-Disposition': 'attachment; filename="backup-ifp-bkc.json"' });
    const safeState = Object.assign({}, state, { settings: Object.assign({}, state.settings, { telegramBotToken: '' }) });
    return res.end(JSON.stringify(safeState, null, 2));
  }
  if (req.method === 'GET' && cleanPath === '/api/devices') {
    return send(res, 200, { devices: Object.keys(state.devices).map(k => getDevice(k)) });
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'devices' && parts[2] && !parts[3]) {
    const key = String(parts[2]).toUpperCase().replace(/[^A-Z0-9-]/g, '-');
    delete state.devices[key];
    saveState();
    return send(res, 200, { devices: Object.keys(state.devices).map(k => getDevice(k)) });
  }
  if (req.method === 'GET' && cleanPath === '/api/classes') {
    return send(res, 200, { classes: state.classes });
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'classes' && parts[2]) {
    state.classes = state.classes.filter(c => c.id !== parts[2]); saveState();
    return send(res, 200, { classes: state.classes });
  }
  if (req.method === 'GET' && cleanPath === '/api/teachers') {
    return send(res, 200, { teachers: state.teachers });
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'teachers' && parts[2]) {
    state.teachers = state.teachers.filter(t => t.id !== parts[2]); saveState();
    return send(res, 200, { teachers: state.teachers });
  }
  if (req.method === 'POST' && parts[0] === 'api' && parts[1] === 'teachers' && parts[2] && parts[3] === 'reset-token') {
    const t = state.teachers.find(x => x.id === parts[2]);
    if (!t) return send(res, 404, { ok: false, error: 'teacher_not_found' });
    const newTok = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
    const salt = crypto.randomBytes(12).toString('hex');
    t.tokenSalt = salt;
    t.tokenHash = hashTeacherToken(salt, newTok);
    t.active = true;
    saveState();
    return send(res, 200, { ok: true, teacher: { name: t.name, username: t.username || slugUsername(t.name), token: newTok } });
  }

  if (req.method === 'POST' && cleanPath === '/api/apk/upload') {
    const MAX_APK = 80 * 1024 * 1024;
    const tmpPath = APK_FILE + '.uploading';
    let total = 0;
    let headerChecked = false;
    let aborted = false;
    try { fs.mkdirSync(path.dirname(APK_FILE), { recursive: true }); } catch {}
    const ws = fs.createWriteStream(tmpPath);
    function failUpload(code, err) {
      if (aborted) return;
      aborted = true;
      ws.destroy();
      try { fs.unlinkSync(tmpPath); } catch {}
      send(res, code, { ok: false, error: err });
    }
    req.on('data', chunk => {
      if (aborted) return;
      if (!headerChecked) {
        headerChecked = true;
        if (chunk.length < 2 || chunk[0] !== 0x50 || chunk[1] !== 0x4b) {
          return failUpload(400, 'File bukan APK Android yang valid');
        }
      }
      total += chunk.length;
      if (total > MAX_APK) return failUpload(413, 'Ukuran APK melebihi batas 80 MB');
      ws.write(chunk);
    });
    req.on('end', () => {
      if (aborted) return;
      ws.end(() => {
        if (total < 1024) return failUpload(400, 'File APK terlalu kecil / kosong');
        try {
          fs.renameSync(tmpPath, APK_FILE);
          send(res, 200, { ok: true, filename: path.basename(APK_FILE), sizeBytes: total });
        } catch {
          failUpload(500, 'Gagal menyimpan file APK di server');
        }
      });
    });
    req.on('error', () => failUpload(500, 'Koneksi unggah terputus'));
    return;
  }

  if (req.method === 'POST' && (cleanPath === '/api/teachers/import' || cleanPath === '/api/classes/import')) {
    const MAX_XLS = 10 * 1024 * 1024;
    const chunks = [];
    let total = 0;
    let over = false;
    req.on('data', chunk => {
      if (over) return;
      total += chunk.length;
      if (total > MAX_XLS) { over = true; return send(res, 413, { ok: false, error: 'Ukuran file maksimal 10 MB' }); }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (over) return;
      try {
        const rows = parseSpreadsheetBuffer(Buffer.concat(chunks));
        if (!rows.length) return send(res, 400, { ok: false, error: 'File kosong atau format tidak terbaca. Pastikan .xlsx atau .csv.' });

        if (cleanPath === '/api/classes/import') {
          let start = 0;
          let colIdx = 0;
          const h0 = rows[0].map(c => c.toLowerCase());
          const kIdx = h0.findIndex(c => c.includes('kelas') || c.includes('ruang') || c.includes('nama'));
          if (kIdx >= 0 || h0[0] === 'no') {
            start = 1;
            colIdx = kIdx >= 0 ? kIdx : (h0[0] === 'no' ? 1 : 0);
          }
          let importedCount = 0;
          for (let i = start; i < rows.length; i++) {
            const r = rows[i];
            let name = String(r[colIdx] || '').trim();
            if (!name && colIdx === 0 && r[1]) name = String(r[1]).trim();
            if (!name || /^\d+$/.test(name)) continue;
            const id = slugClassId(name);
            const idx = state.classes.findIndex(c => c.id === id);
            if (idx >= 0) state.classes[idx] = { id, name }; else state.classes.unshift({ id, name });
            importedCount++;
          }
          if (!importedCount) return send(res, 400, { ok: false, error: 'Tidak ada nama kelas valid ditemukan di file.' });
          saveState();
          return send(res, 200, { ok: true, importedCount, classes: state.classes });
        }

        let start = 0;
        let nameCol = -1, userCol = -1, tokCol = -1, tgCol = -1;
        const h0 = rows[0].map(c => c.toLowerCase());
        const isHeader = h0.some(c => c.includes('nama') || c.includes('guru') || c.includes('username') || c.includes('token') || c.includes('password') || c === 'no');
        if (isHeader) {
          start = 1;
          nameCol = h0.findIndex(c => c.includes('nama') || c.includes('guru'));
          userCol = h0.findIndex(c => c.includes('user'));
          tokCol = h0.findIndex(c => c.includes('token') || c.includes('pass') || c.includes('pin') || c.includes('kode'));
          tgCol = h0.findIndex(c => c.includes('tele') || c === 'tg');
          if (nameCol < 0) nameCol = (h0[0] === 'no' ? 1 : 0);
        }
        const created = [];
        for (let i = start; i < rows.length; i++) {
          const r = rows[i];
          if (!r.length) continue;
          let nCol = nameCol;
          if (nCol < 0) {
            nCol = (/^\d+$/.test(r[0] || '') && r[1] && /[a-zA-Z]/.test(r[1])) ? 1 : 0;
          }
          const name = String(r[nCol] || '').trim();
          if (!name || /^\d+$/.test(name)) continue;
          let rawUser = userCol >= 0 ? String(r[userCol] || '').trim() : String(r[nCol + 1] || '').trim();
          let rawTok = tokCol >= 0 ? String(r[tokCol] || '').trim() : String(r[nCol + 2] || '').trim();
          const rawTg = tgCol >= 0 ? String(r[tgCol] || '').trim() : String(r[nCol + 3] || '').trim();
          if (userCol < 0 && tokCol < 0 && /^\d{6}$/.test(rawUser) && !rawTok) {
            rawTok = rawUser;
            rawUser = '';
          }
          const cleanTok = rawTok.replace(/\D/g, '');
          const token = cleanTok.length === 6 ? cleanTok : String(crypto.randomInt(0, 1000000)).padStart(6, '0');
          const username = rawUser.replace(/^@/, '').toLowerCase().replace(/[^a-z0-9_.]/g, '') || slugUsername(name);
          const telegramUserId = rawTg.replace(/\D/g, '');
          const salt = crypto.randomBytes(12).toString('hex');
          const existingIdx = state.teachers.findIndex(t => String(t.username || '').toLowerCase() === username);
          const entry = {
            id: existingIdx >= 0 ? state.teachers[existingIdx].id : ('t_' + crypto.randomBytes(4).toString('hex')),
            name,
            username,
            telegramUserId,
            tokenSalt: salt,
            tokenHash: hashTeacherToken(salt, token),
            active: true,
            expiresAtMillis: 0
          };
          if (existingIdx >= 0) state.teachers[existingIdx] = entry; else state.teachers.unshift(entry);
          created.push({ name, username, token, telegramUserId });
        }
        if (!created.length) return send(res, 400, { ok: false, error: 'Tidak ada baris guru valid ditemukan. Pastikan ada kolom Nama Guru.' });
        saveState();
        return send(res, 200, { ok: true, importedCount: created.length, created, teachers: state.teachers });
      } catch (e) {
        return send(res, 400, { ok: false, error: 'Gagal membaca file spreadsheet: ' + (e.message || 'format tidak valid') });
      }
    });
    return;
  }

  let raw = '';
  req.on('data', c => raw += c);
  req.on('end', () => {
    let body = {};
    try { body = raw ? JSON.parse(raw) : {}; } catch {}

    if (req.method === 'POST' && cleanPath === '/api/classes') {
      const name = String(body.name || '').trim();
      if (name) {
        const id = slugClassId(body.id || name);
        const idx = state.classes.findIndex(c => c.id === id);
        if (idx >= 0) state.classes[idx] = { id, name }; else state.classes.unshift({ id, name });
        saveState();
      }
      return send(res, 200, { classes: state.classes });
    }
    if (req.method === 'POST' && cleanPath === '/api/pair') {
      const name = String(body.className || 'X Farmasi 1').trim();
      const id = slugClassId(name);
      if (!state.classes.some(c => c.id === id)) state.classes.unshift({ id, name });
      markDeviceHeartbeat(getDevice(id, name));
      saveState();
      return send(res, 200, { paired: true, deviceId: id, roomName: name, totpSecret: SECRET, totpPeriodSeconds: PERIOD, botUsername, classes: state.classes, teachers: state.teachers });
    }
    if (req.method === 'POST' && cleanPath === '/api/teachers') {
      let entry = body;
      let generatedToken = '';
      if (!entry.tokenHash) {
        const name = String(entry.name || '').trim();
        if (!name) return send(res, 400, { error: 'name_required' });
        const cleanTok = String(entry.rawToken || '').replace(/\D/g, '');
        generatedToken = cleanTok.length === 6 ? cleanTok : String(crypto.randomInt(0, 1000000)).padStart(6, '0');
        const salt = crypto.randomBytes(12).toString('hex');
        const username = String(entry.username || '').trim().toLowerCase() || slugUsername(name);
        entry = { id: entry.id || ('t_' + crypto.randomBytes(4).toString('hex')), name, username, telegramUserId: String(entry.telegramUserId || ''), tokenSalt: salt, tokenHash: hashTeacherToken(salt, generatedToken), active: true, expiresAtMillis: Number(entry.expiresAtMillis || 0) };
      }
      const idx = state.teachers.findIndex(t => t.id === entry.id);
      if (idx >= 0) state.teachers[idx] = entry; else state.teachers.unshift(entry);
      saveState();
      return send(res, 200, { teachers: state.teachers, generatedToken });
    }
    if (req.method === 'POST' && cleanPath === '/api/alerts') {
      const list = Array.isArray(body.alerts) ? body.alerts : [];
      for (const a of list) {
        if (a && a.deviceId) markDeviceHeartbeat(getDevice(a.deviceId, a.roomName));
        notifyAdmins(formatAlertMsg(a));
      }
      return send(res, 200, { accepted: list.length });
    }
    if (req.method === 'POST' && cleanPath === '/api/support/messages') {
      const msgText = String(body.text || '').trim().slice(0, 500);
      if (!msgText) return send(res, 400, { ok: false, error: 'empty_message' });
      const tName = sessionTeacher ? sessionTeacher.name : String(body.teacherName || 'Guru').trim().slice(0, 80);
      const tUser = sessionTeacher
        ? String(sessionTeacher.username || slugUsername(sessionTeacher.name)).toLowerCase()
        : slugUsername(body.teacherUsername || tName);
      const room = String(body.roomName || '').trim().slice(0, 60);
      const entry = appendSupportMessage({
        id: 'm_' + crypto.randomBytes(5).toString('hex'),
        teacherName: tName,
        teacherUsername: tUser,
        roomName: room,
        sender: 'teacher',
        senderName: tName,
        text: msgText,
        createdAtMillis: Date.now()
      });
      const telegramDelivered = Boolean(getTgToken() && getAdminIds().size > 0);
      if (telegramDelivered) {
        const tgBody =
          '📩 PESAN BANTUAN GURU\n' +
          '👤 Guru: ' + tName + ' (@' + tUser + ')\n' +
          (room ? '🏫 Kelas: ' + room + '\n' : '') +
          '💬 Pesan: ' + msgText + '\n\n' +
          '↩️ Balas langsung pesan ini (Swipe Reply) atau ketik:\n/balas ' + tUser + ' <pesan balasan>';
        notifyAdmins(tgBody);
      }
      const thread = state.supportMessages.filter(m => String(m.teacherUsername || '').toLowerCase() === tUser);
      return send(res, 200, { ok: true, telegramDelivered, message: entry, messages: thread });
    }
    if (req.method === 'POST' && cleanPath === '/api/settings') {
      if (!state.settings) state.settings = {};
      if (body.clearTelegramToken) {
        state.settings.telegramBotToken = '';
        botUsername = '';
        activePolledToken = '';
      } else if (typeof body.telegramBotToken === 'string' && body.telegramBotToken.trim()) {
        state.settings.telegramBotToken = body.telegramBotToken.trim();
        activePolledToken = '';
      }
      if (typeof body.adminChatIds === 'string') {
        state.settings.adminChatIds = body.adminChatIds.trim();
      }
      if (typeof body.offlineAlertEnabled === 'boolean') {
        state.offlineAlertEnabled = body.offlineAlertEnabled;
      }
      if (body.offlineAlertMinutes !== undefined) {
        const m = Math.max(1, Math.min(120, Number(body.offlineAlertMinutes) || 2));
        state.settings.offlineAlertMinutes = m;
      }
      if (typeof body.schoolHoursWib === 'string' && /^\d{1,2}\s*-\s*\d{1,2}$/.test(body.schoolHoursWib.trim())) {
        state.settings.schoolHoursWib = body.schoolHoursWib.trim();
      }
      saveState();
      const tok = getTgToken();
      if (!tok) {
        return send(res, 200, { ok: true, botUsername: '', telegramConfigured: false });
      }
      return tgApi('getMe', {}, tok).then(me => {
        if (me && me.ok && me.result) {
          botUsername = me.result.username || '';
          return send(res, 200, { ok: true, botUsername, telegramConfigured: true });
        }
        return send(res, 200, { ok: true, botUsername: '', telegramConfigured: true, telegramError: (me && me.description) || 'Token tidak dikenal Telegram' });
      });
    }
    if (req.method === 'POST' && cleanPath === '/api/settings/telegram-test') {
      const tok = getTgToken();
      const ids = Array.from(getAdminIds());
      if (!tok) return send(res, 200, { ok: false, error: 'Token Bot Telegram belum diisi.' });
      if (!ids.length) return send(res, 200, { ok: false, error: 'Chat ID Admin IT belum diisi.' });
      return tgApi('getMe', {}, tok).then(async me => {
        if (!me || !me.ok || !me.result) {
          return send(res, 200, { ok: false, error: (me && me.description) || 'Token Bot ditolak oleh Telegram.' });
        }
        botUsername = me.result.username || '';
        let sentCount = 0;
        let lastErr = '';
        for (const cid of ids) {
          const r = await tgApi('sendMessage', { chat_id: cid, text: '✅ Tes koneksi berhasil!\nBot IFP SMK Bhakti Kencana Ciawi (@' + botUsername + ') sudah terhubung dengan Dashboard AdminLTE CasaOS.' }, tok);
          if (r && r.ok) sentCount++;
          else lastErr = (r && r.description) || 'Chat ID tidak dapat dihubungi (pastikan sudah klik Start di bot)';
        }
        if (sentCount > 0) return send(res, 200, { ok: true, botUsername, sentCount });
        return send(res, 200, { ok: false, error: lastErr || 'Gagal mengirim pesan tes.' });
      });
    }
    if (req.method === 'POST' && cleanPath === '/api/support/reply') {
      const targetUser = String(body.teacherUsername || '').trim().replace(/^@/, '').toLowerCase();
      const replyText = String(body.text || '').trim().slice(0, 500);
      if (!targetUser || !replyText) return send(res, 400, { ok: false, error: 'invalid_reply' });
      const matchedT = state.teachers.find(t => String(t.username || slugUsername(t.name)).toLowerCase() === targetUser);
      const tName = matchedT ? matchedT.name : targetUser;
      const entry = appendSupportMessage({
        id: 'm_' + crypto.randomBytes(5).toString('hex'),
        teacherName: tName,
        teacherUsername: targetUser,
        roomName: '',
        sender: 'admin',
        senderName: 'Admin IT (Web)',
        text: replyText,
        createdAtMillis: Date.now()
      });
      return send(res, 200, { ok: true, message: entry });
    }
    if (req.method === 'POST' && cleanPath === '/api/announcement') {
      const txt = String(body.text || '').trim().slice(0, 200);
      state.announcement = txt || DEFAULT_ANN;
      saveState();
      return send(res, 200, { ok: true, announcement: state.announcement });
    }
    if (req.method === 'POST' && cleanPath === '/api/devices/lock-all') {
      const keys = Object.keys(state.devices);
      for (const k of keys) {
        const d = state.devices[k];
        d.locked = true; d.expiresAtMillis = 0; d.activeTeacherName = ''; d.updatedAtMillis = Date.now(); d.source = String(body.reason || 'remote_lock');
      }
      saveState();
      notifyAdmins('🔒 Darurat: Semua panel IFP (' + keys.length + ') berhasil dikunci.');
      return send(res, 200, { lockedCount: keys.length });
    }
    if (parts[0] === 'api' && parts[1] === 'devices' && parts[2]) {
      const dev = getDevice(parts[2], body.roomName);
      if (req.method === 'GET' && parts[3] === 'status') {
        markDeviceHeartbeat(dev);
        return send(res, 200, Object.assign({}, dev, { announcement: state.announcement || DEFAULT_ANN }));
      }
      if (req.method === 'POST' && parts[3] === 'verify') {
        markDeviceHeartbeat(dev);
        const matchedTeacher = verifyTeacherRoster(body.token);
        const validTotp = !matchedTeacher && verifyTotp(body.token);
        if (matchedTeacher || validTotp) {
          const mins = Math.max(0, Number(body.durationMinutes || 0));
          const actor = matchedTeacher ? matchedTeacher.name : 'Token Dinamis';
          dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'online_token'; dev.activeTeacherName = actor;
          saveState();
          notifyAdmins('🔓 [' + dev.roomName + '] Dibuka oleh ' + actor + (mins > 0 ? ' (' + mins + ' mnt)' : ''));
          return send(res, 200, { unlocked: true, teacherName: actor, expiresAtMillis: dev.expiresAtMillis });
        }
        return send(res, 200, { unlocked: false, reason: 'invalid_token', expiresAtMillis: 0 });
      }
      if (req.method === 'POST' && parts[3] === 'qr-unlock') {
        if (!verifyQrSignature(dev.deviceId, body.timeSlot, body.signatureHex)) {
          return send(res, 403, { error: 'invalid_or_expired_qr' });
        }
        const mins = Math.max(0, Number(body.durationMinutes || 90));
        const actor = sessionTeacher ? sessionTeacher.name : String(body.teacherName || 'Guru (Scan QR)');
        dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'qr_scan'; dev.activeTeacherName = actor;
        saveState();
        notifyAdmins('🔓 [' + dev.roomName + '] Dibuka via Scan QR oleh ' + actor);
        return send(res, 200, dev);
      }
      if (req.method === 'POST' && parts[3] === 'unlock') {
        const mins = Math.max(0, Number(body.durationMinutes || 0));
        const actor = sessionTeacher ? sessionTeacher.name : String(body.teacherName || 'Guru (Remote)');
        dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'remote_teacher'; dev.activeTeacherName = actor;
        saveState();
        notifyAdmins('🔓 [' + dev.roomName + '] Dibuka jarak jauh oleh ' + actor);
        return send(res, 200, dev);
      }
      if (req.method === 'POST' && parts[3] === 'lock') {
        const actor = sessionTeacher ? sessionTeacher.name : '';
        dev.locked = true; dev.expiresAtMillis = 0; dev.activeTeacherName = ''; dev.updatedAtMillis = Date.now(); dev.source = String(body.reason || 'remote_lock');
        saveState();
        notifyAdmins('🔒 [' + dev.roomName + '] Layar dikunci' + (actor ? ' oleh ' + actor : ' (' + dev.source + ')'));
        return send(res, 200, dev);
      }
    }
    send(res, 404, { error: 'not_found' });
  });
}).listen(PORT, '0.0.0.0', () => console.log('IFP SMK BKC Ciawi CasaOS Server listening on :' + PORT));
EOF_IFP_SERVER

echo "=== 2/4 Menulis ${COMPOSE_FILE} & menjalankan container ifp-bkc ==="
cat << EOF_IFP_COMPOSE > "${COMPOSE_FILE}"
name: ifp-bkc
services:
  ifp-bkc:
    image: node:20-alpine
    container_name: ifp-bkc
    restart: unless-stopped
    mem_limit: 192m
    ports:
      - "8788:8788"
    volumes:
      - /DATA/AppData/ifp-bkc:/app/data
    environment:
      PORT: "8788"
      DATA_FILE: "/app/data/data.json"
      TOTP_SECRET: "${TOTP_SECRET}"
      TOTP_PERIOD: "900"
      API_TOKEN: "${API_TOKEN}"
      TELEGRAM_BOT_TOKEN: "${TELEGRAM_BOT_TOKEN}"
      ADMIN_CHAT_IDS: "${ADMIN_CHAT_IDS}"
      OFFLINE_ALERT_MINUTES: "2"
      SCHOOL_HOURS_WIB: "06-17"
      APK_FILE: "/app/data/IFP-SMK-BKC-Ciawi.apk"
      APK_DOWNLOAD_URL: "${APK_DOWNLOAD_URL}"
    command:
      - node
      - /app/data/server.js
EOF_IFP_COMPOSE

# Unduh otomatis APK terbaru jika link diberikan sebagai argumen atau terdeteksi dari git remote
if [ -z "${APK_ARG_URL}" ] && git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  ORIGIN_URL="$(git remote get-url origin 2>/dev/null || true)"
  if echo "${ORIGIN_URL}" | grep -qE 'github\.com[:/][^/]+/[^/.]+'; then
    REPO_SLUG="$(echo "${ORIGIN_URL}" | sed -E 's#.*github\.com[:/]([^/]+/[^/.]+)(\.git)?$#\1#')"
    APK_ARG_URL="https://github.com/${REPO_SLUG}/releases/download/latest/IFP-SMK-BKC-Ciawi.apk"
  fi
fi

if [ -n "${APK_ARG_URL}" ]; then
  echo "[INFO] Mengunduh APK terbaru dari ${APK_ARG_URL} ..."
  if curl -fSL "${APK_ARG_URL}" -o "${APK_DEST}.tmp" 2>/dev/null; then
    if [ "$(head -c 2 "${APK_DEST}.tmp" | tr -dc 'PK')" = "PK" ]; then
      mv "${APK_DEST}.tmp" "${APK_DEST}"
      echo "[OK] File APK tersimpan di ${APK_DEST} (tombol Unduh APK di web langsung aktif!)."
    else
      rm -f "${APK_DEST}.tmp"
      echo "[INFO] Unduhan APK dilewati (bukan file APK valid — bisa diunggah manual dari Web AdminLTE)."
    fi
  else
    rm -f "${APK_DEST}.tmp"
    echo "[INFO] APK belum diunduh otomatis (bisa diunggah langsung lewat Dashboard AdminLTE -> File Aplikasi Android)."
  fi
fi

cd "${APP_DIR}"
if docker info >/dev/null 2>&1; then
  docker compose up -d --force-recreate
else
  sudo docker compose up -d --force-recreate
fi
sleep 2
curl -fsS http://127.0.0.1:8788/api/health && echo ""

echo "=== 3/4 Mengatur Cloudflare Tunnel ifp.adminbkc.web.id ==="
if command -v cloudflared >/dev/null 2>&1; then
  cloudflared tunnel route dns serverbkc ifp.adminbkc.web.id || true
fi

if [ -f /etc/cloudflared/config.yml ]; then
  sudo cp /etc/cloudflared/config.yml "/etc/cloudflared/config.yml.bak.$(date +%Y%m%d%H%M%S)"
  if ! grep -q "ifp.adminbkc.web.id" /etc/cloudflared/config.yml; then
    sudo python3 -c "
p='/etc/cloudflared/config.yml'
txt=open(p).read()
rule='  - hostname: ifp.adminbkc.web.id\n    service: http://127.0.0.1:8788\n'
needle='  - service: http_status:404'
assert needle in txt, 'Baris fallback http_status:404 tidak ditemukan'
open(p,'w').write(txt.replace(needle, rule + needle, 1))
"
  fi
  echo "=== 4/4 Validasi & restart cloudflared ==="
  sudo cloudflared tunnel ingress validate
  sudo systemctl restart cloudflared
  sleep 2
  curl -fsS https://ifp.adminbkc.web.id/api/health && echo "" || echo "[INFO] Tunnel masih propagasi DNS (tunggu 30-60 detik lalu buka https://ifp.adminbkc.web.id)."
else
  echo "[INFO] File /etc/cloudflared/config.yml tidak ditemukan (kemungkinan tunnel dikelola dari Cloudflare Zero Trust Dashboard)."
  echo "       Tambahkan Public Hostname: ifp.adminbkc.web.id -> HTTP -> 127.0.0.1:8788 di dashboard Cloudflare Anda."
fi

echo ""
echo "=================================================================="
echo "  SELESAI! SERVER IFP SMK BKC CIAWI AKTIF & SIAP SINKRON"
echo "=================================================================="
echo "  Web AdminLTE (Admin) : https://ifp.adminbkc.web.id/admin"
echo "  Web Portal Guru      : https://ifp.adminbkc.web.id/guru"
echo "  Unduh APK Langsung   : https://ifp.adminbkc.web.id/download/apk"
echo "  Cadangan LAN Lokal   : http://192.168.30.2:8788"
echo "------------------------------------------------------------------"
echo "  API TOKEN SEKOLAH (SALIN INI UNTUK LOGIN ADMIN & PASANG IFP):"
echo "  ${API_TOKEN}"
echo "------------------------------------------------------------------"
echo "  Tersimpan permanen di: ${COMPOSE_FILE}"
echo "=================================================================="
