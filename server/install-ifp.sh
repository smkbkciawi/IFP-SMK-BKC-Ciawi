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
BACKUP_DIR="/DATA/AppData/ifp-bkc-backup"
VAULT_DATA_FILE="${BACKUP_DIR}/data-latest.json"
VAULT_ENV_FILE="${BACKUP_DIR}/env-vault.env"
COMPOSE_FILE="${APP_DIR}/docker-compose.yml"
SERVER_JS_FILE="${APP_DIR}/server.js"
APK_DEST="${APP_DIR}/IFP-SMK-BKC-Ciawi.apk"
APK_ARG_URL="${1:-}"

if [ "$(id -u)" -ne 0 ] && command -v sudo >/dev/null 2>&1; then
  if [ -e "${APP_DIR}" ] && [ ! -w "${APP_DIR}" ]; then
    echo "[INFO] Memerlukan akses sudo untuk memperbarui ${APP_DIR}..."
    exec sudo bash "$0" "$@"
  fi
fi

echo "=================================================================="
echo "  INSTALASI SERVER IFP SMK BHAKTI KENCANA CIAWI (PORT 8788)"
echo "=================================================================="

mkdir -p "${APP_DIR}" "${BACKUP_DIR}"

# Amankan data.json lama ke brankas terpisah SEBELUM update/recreate container
if [ -f "${APP_DIR}/data.json" ] && [ -s "${APP_DIR}/data.json" ]; then
  HAS_REAL_DATA="$(node -e 'try{const d=JSON.parse(require("fs").readFileSync(process.argv[1],"utf8"));console.log((Array.isArray(d.teachers)&&d.teachers.length>0)||(Array.isArray(d.classes)&&d.classes.length>0)?"1":"0");}catch{console.log("0");}' "${APP_DIR}/data.json" 2>/dev/null || python3 -c 'import json,sys;d=json.load(open(sys.argv[1]));print("1" if (d.get("teachers") or d.get("classes")) else "0")' "${APP_DIR}/data.json" 2>/dev/null || echo "1")"
  if [ "${HAS_REAL_DATA}" = "1" ]; then
    cp -f "${APP_DIR}/data.json" "${VAULT_DATA_FILE}"
    cp -f "${APP_DIR}/data.json" "${BACKUP_DIR}/data-pre-update-$(date +%Y%m%d-%H%M%S).json"
    ls -1t "${BACKUP_DIR}"/data-pre-update-*.json 2>/dev/null | tail -n +21 | xargs -r rm -f || true
    echo "[OK] Cadangan data guru & kelas diamankan ke ${BACKUP_DIR}."
  fi
fi

# Jika data.json di APP_DIR hilang atau kosong (mis. habis reinstall), pulihkan otomatis dari brankas!
if [ -f "${VAULT_DATA_FILE}" ] && [ -s "${VAULT_DATA_FILE}" ]; then
  CUR_TEACHERS="$(node -e 'try{const d=JSON.parse(require("fs").readFileSync(process.argv[1],"utf8"));console.log(Array.isArray(d.teachers)?d.teachers.length:0);}catch{console.log(0);}' "${APP_DIR}/data.json" 2>/dev/null || python3 -c 'import json,sys;d=json.load(open(sys.argv[1]));print(len(d.get("teachers") or []))' "${APP_DIR}/data.json" 2>/dev/null || echo "0")"
  if [ ! -f "${APP_DIR}/data.json" ] || [ "${CUR_TEACHERS}" = "0" ]; then
    cp -f "${VAULT_DATA_FILE}" "${APP_DIR}/data.json"
    echo "[OK] Data guru & kelas dipulihkan otomatis dari brankas ${VAULT_DATA_FILE}!"
  fi
fi

read_existing_env() {
  local key="$1"
  local val=""
  if [ -f "${COMPOSE_FILE}" ]; then
    val="$(grep -E "^[[:space:]]+${key}:" "${COMPOSE_FILE}" | head -n 1 | sed -E 's/^[^:]+:[[:space:]]*"?([^"]*)"?[[:space:]]*$/\1/' || true)"
  fi
  if [ -z "${val}" ] && [ -f "${VAULT_ENV_FILE}" ]; then
    val="$(grep -E "^${key}=" "${VAULT_ENV_FILE}" | head -n 1 | cut -d'=' -f2- | sed -E 's/^"(.*)"$/\1/' || true)"
  fi
  echo "${val}"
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

# Simpan salinan kredensial env ke brankas agar reinstall bersih tetap mempertahankan API_TOKEN & TOTP_SECRET
cat << EOF_ENV_VAULT > "${VAULT_ENV_FILE}"
API_TOKEN="${API_TOKEN}"
TOTP_SECRET="${TOTP_SECRET}"
TELEGRAM_BOT_TOKEN="${TELEGRAM_BOT_TOKEN}"
ADMIN_CHAT_IDS="${ADMIN_CHAT_IDS}"
APK_DOWNLOAD_URL="${APK_DOWNLOAD_URL}"
EOF_ENV_VAULT
chmod 600 "${VAULT_ENV_FILE}" 2>/dev/null || true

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
const BACKUP_DIR = process.env.BACKUP_DIR || '/app/backup';
const VAULT_FILE = path.join(BACKUP_DIR, 'data-latest.json');
const APK_FILE = process.env.APK_FILE || '/app/data/IFP-SMK-BKC-Ciawi.apk';
const MANAGED_APPS_DIR = path.join(path.dirname(DATA_FILE), 'managed-apps');
const APK_DOWNLOAD_URL = String(process.env.APK_DOWNLOAD_URL || '').trim();
const RAW_GH_REPO = String(process.env.GITHUB_APK_REPO || 'smkbkciawi/IFP-SMK-BKC-Ciawi').trim();
const GITHUB_APK_REPO = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(RAW_GH_REPO) ? RAW_GH_REPO : '';
const GITHUB_APK_ASSET = String(process.env.GITHUB_APK_ASSET || 'IFP-SMK-BKC-Ciawi.apk').trim() || 'IFP-SMK-BKC-Ciawi.apk';
const GITHUB_APK_API_BASE = String(process.env.GITHUB_APK_API_BASE || 'https://api.github.com').trim().replace(/\/+$/, '');
const GITHUB_APK_AUTO_SYNC = String(process.env.GITHUB_APK_AUTO_SYNC || 'true').toLowerCase() !== 'false';
const GITHUB_TOKEN = String(process.env.GITHUB_TOKEN || '').trim();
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
  managedApps: [],
  teacherMaterials: {},
  supportMessages: [],
  announcement: DEFAULT_ANN,
  offlineAlertEnabled: true,
  otaTriggerId: 0,
  lastGithubApkAssetKey: '',
  lastGithubApkDirectKey: '',
  lastNotifiedApkSha256: '',
  lastNotifiedApkVerCode: 0,
  lastGithubApkSyncAt: 0,
  settings: {
    telegramBotToken: ENV_TG_TOKEN,
    adminChatIds: ENV_ADMIN_IDS,
    offlineAlertMinutes: ENV_OFFLINE_MIN,
    schoolHoursWib: ENV_SCHOOL_HOURS,
    otaAutoUpdateEnabled: true,
    otaWindowHoursWib: '15-22'
  }
};
const SERVER_VERSION = '3.9-switch';
const DATA_BAK_FILE = DATA_FILE + '.bak';
const TEACHER_MATERIALS_DIR = path.join(path.dirname(DATA_FILE), 'teacher-materials');
const MAX_TEACHER_FILE_BYTES = 50 * 1024 * 1024;
const TEACHER_QUOTA_BYTES = 500 * 1024 * 1024;
const MATERIAL_EXT_MIME = {
  '.pdf': 'application/pdf',
  '.ppt': 'application/vnd.ms-powerpoint',
  '.pptx': 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
  '.doc': 'application/msword',
  '.docx': 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  '.xls': 'application/vnd.ms-excel',
  '.xlsx': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.png': 'image/png',
  '.webp': 'image/webp',
  '.mp4': 'video/mp4',
  '.mp3': 'audio/mpeg',
  '.txt': 'text/plain',
  '.zip': 'application/zip'
};
const TOKEN_VAULT_KEY = crypto.createHash('sha256').update((API_TOKEN || 'bkc') + ':' + (SECRET || 'ifp') + ':tok-vault-v1').digest();
let saveSeq = 0;
let lastHeartbeatSaveMs = 0;
function normalizeRfidUid(raw) {
  const cleaned = String(raw || '').trim().toUpperCase().replace(/[^A-Z0-9]/g, '');
  if (cleaned.length < 4 || cleaned.length > 32) return '';
  const stripped = cleaned.replace(/^0+/, '');
  return stripped.length > 0 ? stripped : '0';
}
function cleanRfidDisplay(raw) {
  const cleaned = String(raw || '').trim().toUpperCase().replace(/[^A-Z0-9]/g, '');
  return (cleaned.length >= 4 && cleaned.length <= 32) ? cleaned : '';
}
function encryptVaultText(plain) {
  const clean = String(plain || '').trim();
  if (!clean) return '';
  try {
    const iv = crypto.randomBytes(12);
    const cipher = crypto.createCipheriv('aes-256-gcm', TOKEN_VAULT_KEY, iv);
    const ct = Buffer.concat([cipher.update(clean, 'utf8'), cipher.final()]);
    const tag = cipher.getAuthTag();
    return 'v1:' + iv.toString('hex') + ':' + tag.toString('hex') + ':' + ct.toString('hex');
  } catch {
    return '';
  }
}
function decryptVaultText(enc) {
  const raw = String(enc || '').trim();
  if (!raw.startsWith('v1:')) return '';
  const parts = raw.split(':');
  if (parts.length !== 4) return '';
  try {
    const iv = Buffer.from(parts[1], 'hex');
    const tag = Buffer.from(parts[2], 'hex');
    const ct = Buffer.from(parts[3], 'hex');
    const decipher = crypto.createDecipheriv('aes-256-gcm', TOKEN_VAULT_KEY, iv);
    decipher.setAuthTag(tag);
    return Buffer.concat([decipher.update(ct), decipher.final()]).toString('utf8');
  } catch {
    return '';
  }
}
function encryptTeacherToken(rawToken) {
  const clean = String(rawToken || '').replace(/\D/g, '');
  return clean.length === 6 ? encryptVaultText(clean) : '';
}
function decryptTeacherToken(enc) {
  const out = decryptVaultText(enc);
  return /^\d{6}$/.test(out) ? out : '';
}
function encryptRfidUid(rawUid) {
  const disp = cleanRfidDisplay(rawUid);
  return disp ? encryptVaultText(disp) : '';
}
function decryptRfidUid(enc) {
  const out = decryptVaultText(enc);
  return cleanRfidDisplay(out);
}
function sanitizeTeacherRecord(t) {
  if (!t || typeof t !== 'object') return null;
  const name = String(t.name || '').trim();
  if (!name) return null;
  const id = String(t.id || '').trim() || ('t_' + crypto.randomBytes(4).toString('hex'));
  const username = String(t.username || '').trim().toLowerCase().replace(/[^a-z0-9_.]/g, '') || name.toLowerCase().replace(/[^a-z0-9]+/g, '').slice(0, 24) || 'guru';
  const rec = {
    id,
    name,
    username,
    telegramUserId: String(t.telegramUserId || '').replace(/\D/g, ''),
    tokenSalt: String(t.tokenSalt || ''),
    tokenHash: String(t.tokenHash || ''),
    rfidUidHash: String(t.rfidUidHash || '').trim().toLowerCase(),
    active: t.active !== false,
    expiresAtMillis: Number.isFinite(Number(t.expiresAtMillis)) ? Math.max(0, Math.floor(Number(t.expiresAtMillis))) : 0
  };
  if (typeof t.tokenEnc === 'string' && t.tokenEnc.startsWith('v1:')) {
    rec.tokenEnc = t.tokenEnc;
  }
  if (typeof t.rfidUidEnc === 'string' && t.rfidUidEnc.startsWith('v1:')) {
    rec.rfidUidEnc = t.rfidUidEnc;
  }
  return rec;
}
function toPublicTeacher(t) {
  const s = sanitizeTeacherRecord(t);
  if (!s) return null;
  delete s.tokenEnc;
  delete s.rfidUidEnc;
  return s;
}
function toAdminTeacher(t) {
  const s = sanitizeTeacherRecord(t);
  if (!s) return null;
  const savedToken = decryptTeacherToken(s.tokenEnc);
  const savedRfid = decryptRfidUid(s.rfidUidEnc);
  delete s.tokenEnc;
  delete s.rfidUidEnc;
  s.savedToken = savedToken;
  s.savedRfid = savedRfid;
  return s;
}
function sanitizeClassRecord(c) {
  if (!c || typeof c !== 'object') return null;
  const name = String(c.name || '').trim();
  if (!name) return null;
  const id = String(c.id || '').trim().toUpperCase().replace(/[^A-Z0-9]+/g, '-').replace(/^-|-$/g, '') || name.toUpperCase().replace(/[^A-Z0-9]+/g, '-').replace(/^-|-$/g, '') || 'IFP-UNIT';
  return { id, name };
}
function sanitizeManagedApp(a) {
  if (!a || typeof a !== 'object') return null;
  const id = String(a.id || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
  const fileName = path.basename(String(a.fileName || '').trim());
  if (!id || !fileName) return null;
  const targetScope = String(a.targetScope || 'ALL').toUpperCase() === 'SELECTED' ? 'SELECTED' : 'ALL';
  const targetDeviceIds = Array.isArray(a.targetDeviceIds)
    ? Array.from(new Set(a.targetDeviceIds.map(x => String(x || '').trim().toUpperCase().replace(/[^A-Z0-9-]/g, '-')).filter(Boolean)))
    : [];
  return {
    id,
    name: String(a.name || fileName.replace(/\.apk$/i, '')).trim().slice(0, 80) || 'Aplikasi Sekolah',
    packageName: String(a.packageName || '').trim().slice(0, 140),
    versionCode: Number.isFinite(Number(a.versionCode)) ? Math.max(0, Math.floor(Number(a.versionCode))) : 0,
    versionName: String(a.versionName || '').trim().slice(0, 40),
    fileName,
    sizeBytes: Number.isFinite(Number(a.sizeBytes)) ? Math.max(0, Math.floor(Number(a.sizeBytes))) : 0,
    sha256: String(a.sha256 || '').trim().toLowerCase(),
    enabled: a.enabled !== false,
    targetScope,
    targetDeviceIds,
    uploadedAtMillis: Number.isFinite(Number(a.uploadedAtMillis)) ? Math.max(0, Math.floor(Number(a.uploadedAtMillis))) : Date.now()
  };
}
function sanitizeTeacherFolder(f) {
  if (!f || typeof f !== 'object') return null;
  const id = String(f.id || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
  const name = String(f.name || '').trim().slice(0, 60);
  if (!id || !name) return null;
  return {
    id,
    name,
    createdAtMillis: Number.isFinite(Number(f.createdAtMillis)) ? Math.max(0, Math.floor(Number(f.createdAtMillis))) : 0
  };
}
function sanitizeTeacherMaterialItem(m) {
  if (!m || typeof m !== 'object') return null;
  const id = String(m.id || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
  if (!id) return null;
  const kind = String(m.kind || 'file') === 'link' ? 'link' : 'file';
  const folderId = String(m.folderId || 'f_umum').trim().replace(/[^A-Za-z0-9_-]/g, '') || 'f_umum';
  const title = String(m.title || m.fileName || 'Materi').trim().slice(0, 120) || 'Materi';
  const fileName = kind === 'file' ? path.basename(String(m.fileName || title).trim()).slice(0, 140) : '';
  const storedFileName = kind === 'file' ? path.basename(String(m.storedFileName || '').trim()) : '';
  const url = kind === 'link' ? String(m.url || '').trim().slice(0, 1000) : '';
  if (kind === 'file' && !storedFileName) return null;
  if (kind === 'link' && !/^https?:\/\//i.test(url)) return null;
  return {
    id,
    folderId,
    kind,
    title,
    fileName,
    storedFileName,
    mimeType: String(m.mimeType || (kind === 'link' ? 'text/uri-list' : 'application/octet-stream')).trim().slice(0, 120),
    sizeBytes: kind === 'file' && Number.isFinite(Number(m.sizeBytes)) ? Math.max(0, Math.floor(Number(m.sizeBytes))) : 0,
    sha256: String(m.sha256 || '').trim().toLowerCase(),
    url,
    secretAutoClean: kind === 'file' && Boolean(m.secretAutoClean),
    uploadedAtMillis: Number.isFinite(Number(m.uploadedAtMillis)) ? Math.max(0, Math.floor(Number(m.uploadedAtMillis))) : Date.now()
  };
}
function sanitizeTeacherMaterialsMap(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object') return out;
  for (const tid of Object.keys(raw)) {
    const cleanTid = String(tid || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
    if (!cleanTid) continue;
    const b = raw[tid];
    if (!b || typeof b !== 'object') continue;
    const folders = Array.isArray(b.folders) ? b.folders.map(sanitizeTeacherFolder).filter(Boolean) : [];
    if (!folders.some(f => f.id === 'f_umum')) folders.unshift({ id: 'f_umum', name: 'Umum', createdAtMillis: 0 });
    const folderIds = new Set(folders.map(f => f.id));
    const items = (Array.isArray(b.items) ? b.items.map(sanitizeTeacherMaterialItem).filter(Boolean) : []).map(it => {
      if (!folderIds.has(it.folderId)) it.folderId = 'f_umum';
      return it;
    });
    out[cleanTid] = { folders, items };
  }
  return out;
}
function ensureTeacherBucket(teacherId) {
  const tid = String(teacherId || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
  if (!state.teacherMaterials || typeof state.teacherMaterials !== 'object') state.teacherMaterials = {};
  if (!state.teacherMaterials[tid]) {
    state.teacherMaterials[tid] = { folders: [{ id: 'f_umum', name: 'Umum', createdAtMillis: 0 }], items: [] };
  }
  const b = state.teacherMaterials[tid];
  if (!Array.isArray(b.folders)) b.folders = [];
  if (!b.folders.some(f => f && f.id === 'f_umum')) b.folders.unshift({ id: 'f_umum', name: 'Umum', createdAtMillis: 0 });
  if (!Array.isArray(b.items)) b.items = [];
  return b;
}
function getTeacherUsedBytes(teacherId) {
  const b = ensureTeacherBucket(teacherId);
  return b.items.reduce((acc, it) => acc + (it && it.kind === 'file' ? Math.max(0, Number(it.sizeBytes || 0)) : 0), 0);
}
function getTeacherMaterialsPayload(teacherId, forIfp) {
  const tid = String(teacherId || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
  const b = ensureTeacherBucket(tid);
  const usedBytes = getTeacherUsedBytes(tid);
  const items = b.items
    .map(it => Object.assign({}, it, {
      downloadPath: it.kind === 'file'
        ? (forIfp
          ? '/api/ifp/teacher-materials/' + encodeURIComponent(tid) + '/' + encodeURIComponent(it.id) + '/download'
          : '/api/teacher/materials/' + encodeURIComponent(it.id) + '/download')
        : ''
    }))
    .sort((a, z) => Number(z.uploadedAtMillis || 0) - Number(a.uploadedAtMillis || 0));
  return {
    ok: true,
    teacherId: tid,
    usedBytes,
    quotaBytes: TEACHER_QUOTA_BYTES,
    maxFileBytes: MAX_TEACHER_FILE_BYTES,
    folders: b.folders,
    items
  };
}
function deleteTeacherMaterialDiskFile(teacherId, storedFileName) {
  if (!teacherId || !storedFileName) return;
  try {
    const safeTid = String(teacherId).replace(/[^A-Za-z0-9_-]/g, '');
    const safeFile = path.basename(String(storedFileName));
    const fp = path.join(TEACHER_MATERIALS_DIR, safeTid, safeFile);
    if (fs.existsSync(fp)) fs.unlinkSync(fp);
  } catch {}
}
function loadStateFromFile(fp) {
  if (!fs.existsSync(fp)) return false;
  const raw = fs.readFileSync(fp, 'utf8');
  if (!raw || !raw.trim()) return false;
  const parsed = JSON.parse(raw);
  if (!parsed || typeof parsed !== 'object') return false;
  state.devices = parsed.devices && typeof parsed.devices === 'object' ? parsed.devices : {};
  state.teachers = Array.isArray(parsed.teachers) ? parsed.teachers.map(sanitizeTeacherRecord).filter(Boolean) : [];
  state.classes = Array.isArray(parsed.classes) ? parsed.classes.map(sanitizeClassRecord).filter(Boolean) : [];
  state.managedApps = Array.isArray(parsed.managedApps) ? parsed.managedApps.map(sanitizeManagedApp).filter(Boolean) : [];
  state.teacherMaterials = sanitizeTeacherMaterialsMap(parsed.teacherMaterials);
  state.supportMessages = Array.isArray(parsed.supportMessages) ? parsed.supportMessages.slice(-200) : [];
  if (typeof parsed.announcement === 'string' && parsed.announcement.trim()) state.announcement = parsed.announcement.trim();
  if (typeof parsed.offlineAlertEnabled === 'boolean') state.offlineAlertEnabled = parsed.offlineAlertEnabled;
  if (Number(parsed.otaTriggerId) > 0) state.otaTriggerId = Math.floor(Number(parsed.otaTriggerId));
  if (typeof parsed.lastGithubApkAssetKey === 'string') state.lastGithubApkAssetKey = parsed.lastGithubApkAssetKey;
  if (typeof parsed.lastGithubApkDirectKey === 'string') state.lastGithubApkDirectKey = parsed.lastGithubApkDirectKey;
  if (typeof parsed.lastNotifiedApkSha256 === 'string') state.lastNotifiedApkSha256 = parsed.lastNotifiedApkSha256;
  if (Number(parsed.lastNotifiedApkVerCode) > 0) state.lastNotifiedApkVerCode = Math.floor(Number(parsed.lastNotifiedApkVerCode));
  if (Number(parsed.lastGithubApkSyncAt) > 0) state.lastGithubApkSyncAt = Math.floor(Number(parsed.lastGithubApkSyncAt));
  if (parsed.settings && typeof parsed.settings === 'object') {
    if (typeof parsed.settings.telegramBotToken === 'string' && parsed.settings.telegramBotToken.trim()) state.settings.telegramBotToken = parsed.settings.telegramBotToken.trim();
    if (typeof parsed.settings.adminChatIds === 'string' && parsed.settings.adminChatIds.trim()) state.settings.adminChatIds = parsed.settings.adminChatIds.trim();
    if (Number(parsed.settings.offlineAlertMinutes) >= 1) state.settings.offlineAlertMinutes = Math.max(1, Math.min(120, Number(parsed.settings.offlineAlertMinutes)));
    if (typeof parsed.settings.schoolHoursWib === 'string' && parsed.settings.schoolHoursWib.trim()) state.settings.schoolHoursWib = parsed.settings.schoolHoursWib.trim();
    if (typeof parsed.settings.otaAutoUpdateEnabled === 'boolean') state.settings.otaAutoUpdateEnabled = parsed.settings.otaAutoUpdateEnabled;
    if (typeof parsed.settings.otaWindowHoursWib === 'string' && parsed.settings.otaWindowHoursWib.trim()) state.settings.otaWindowHoursWib = parsed.settings.otaWindowHoursWib.trim();
  }
  return true;
}
try {
  fs.mkdirSync(path.dirname(DATA_FILE), { recursive: true });
  let loaded = false;
  try {
    loaded = loadStateFromFile(DATA_FILE);
  } catch (e) {
    console.error('[WARN] data.json rusak saat dibaca, mencoba pemulihan dari cadangan (.bak):', e.message);
    try { fs.copyFileSync(DATA_FILE, DATA_FILE + '.corrupt.' + Date.now()); } catch {}
  }
  if (!loaded && fs.existsSync(DATA_BAK_FILE)) {
    try {
      loaded = loadStateFromFile(DATA_BAK_FILE);
      if (loaded) console.log('[OK] Data berhasil dipulihkan dari ' + DATA_BAK_FILE + ' (' + state.teachers.length + ' guru, ' + state.classes.length + ' kelas).');
    } catch (e2) {
      console.error('[ERR] Cadangan .bak juga gagal dibaca:', e2.message);
    }
  }
  if ((!loaded || state.teachers.length === 0) && fs.existsSync(VAULT_FILE)) {
    try {
      const vaultRaw = JSON.parse(fs.readFileSync(VAULT_FILE, 'utf8'));
      const vaultHasMoreTeachers = Array.isArray(vaultRaw.teachers) && vaultRaw.teachers.length > state.teachers.length;
      if (!loaded || vaultHasMoreTeachers) {
        if (loadStateFromFile(VAULT_FILE)) {
          console.log('[OK] Data guru & kelas dipulihkan otomatis dari brankas ' + VAULT_FILE + ' (' + state.teachers.length + ' guru, ' + state.classes.length + ' kelas).');
        }
      }
    } catch (e3) {
      console.error('[ERR] Brankas vault gagal dibaca:', e3.message);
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
  return String(name || 'IFP-UNIT').trim().toUpperCase().replace(/[^A-Z0-9]+/g, '-').replace(/^-|-$/g, '') || 'IFP-UNIT';
}
function slugUsername(name) {
  return String(name || 'guru').trim().toLowerCase().replace(/[^a-z0-9]+/g, '').slice(0, 24) || 'guru';
}
function ensureUniqueUsername(base, excludeId) {
  const clean = String(base || 'guru').trim().toLowerCase().replace(/[^a-z0-9_.]/g, '').slice(0, 24) || 'guru';
  const taken = u => state.teachers.some(t => t.id !== excludeId && String(t.username || '').toLowerCase() === u);
  if (!taken(clean)) return clean;
  for (let n = 2; n <= 999; n++) {
    const suffix = String(n);
    const cand = clean.slice(0, Math.max(1, 24 - suffix.length)) + suffix;
    if (!taken(cand)) return cand;
  }
  return clean.slice(0, 18) + crypto.randomBytes(2).toString('hex');
}

function writeFileAtomic(targetPath, payload, backupPath) {
  const tmpFile = targetPath + '.tmp.' + process.pid + '.' + (++saveSeq);
  fs.mkdirSync(path.dirname(targetPath), { recursive: true });
  const fd = fs.openSync(tmpFile, 'w', 0o644);
  try {
    fs.writeSync(fd, payload, 0, 'utf8');
    fs.fsyncSync(fd);
  } finally {
    fs.closeSync(fd);
  }
  if (backupPath) {
    try {
      if (fs.existsSync(targetPath) && fs.statSync(targetPath).size > 2) {
        fs.copyFileSync(targetPath, backupPath);
      }
    } catch {}
  }
  fs.renameSync(tmpFile, targetPath);
}

function saveState(allowEmptyVault) {
  const payload = JSON.stringify(state, null, 2);
  try {
    writeFileAtomic(DATA_FILE, payload, DATA_BAK_FILE);
    // Mirror ke brankas terpisah (/app/backup/data-latest.json); jangan pernah menimpa brankas berisi guru dengan daftar kosong kecuali sengaja dihapus admin
    if (state.teachers.length > 0 || state.classes.length > 0 || allowEmptyVault === true) {
      try {
        writeFileAtomic(VAULT_FILE, payload, null);
      } catch (ve) {
        console.warn('[WARN] Mirror brankas vault dilewati:', ve.message);
      }
    }
    return true;
  } catch (e) {
    console.error('[CRITICAL] saveState gagal menulis ke ' + DATA_FILE + ':', e.message);
    return false;
  }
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

function hashRfidUid(saltHex, rawUid) {
  const norm = normalizeRfidUid(rawUid);
  if (!norm || !saltHex) return '';
  return crypto.createHash('sha256').update('rfid:' + saltHex + ':' + norm).digest('hex');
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

function verifyTeacherRfid(rawUid) {
  const norm = normalizeRfidUid(rawUid);
  if (!norm) return null;
  const now = Date.now();
  for (const t of state.teachers) {
    if (!t.active || !t.rfidUidHash || !t.tokenSalt) continue;
    if (t.expiresAtMillis && t.expiresAtMillis > 0 && t.expiresAtMillis <= now) continue;
    if (safeEqualStr(hashRfidUid(t.tokenSalt, norm), t.rfidUidHash)) return t;
  }
  return null;
}

function findRfidConflict(rawUid, excludeTeacherId) {
  const norm = normalizeRfidUid(rawUid);
  if (!norm) return null;
  for (const t of state.teachers) {
    if (!t || t.id === excludeTeacherId || !t.rfidUidHash || !t.tokenSalt) continue;
    if (safeEqualStr(hashRfidUid(t.tokenSalt, norm), t.rfidUidHash)) return t;
  }
  return null;
}

function verifyQrSignature(deviceId, slot, sigHex) {
  if (SECRET.length < 16) return false;
  const nowSlot = Math.floor(Date.now() / 1000 / QR_ROTATION);
  if (Math.abs(nowSlot - Number(slot)) > 2) return false;
  const cleanId = String(deviceId || '').toUpperCase().replace(/[^A-Z0-9-]/g, '-');
  const expected = crypto.createHmac('sha256', SECRET).update(cleanId + ':' + Number(slot)).digest('hex').slice(0, 12);
  return safeEqualStr(expected, String(sigHex || '').toLowerCase());
}

function resolveDeviceForAction(rawId, roomName) {
  let decodedId = String(rawId || '');
  try { decodedId = decodeURIComponent(decodedId); } catch {}
  const cleanId = decodedId.trim().toUpperCase().replace(/[^A-Z0-9-]/g, '-');
  if (cleanId && state.devices[cleanId] && Number(state.devices[cleanId].lastSeenAtMillis || 0) > 0) {
    return getDevice(cleanId, roomName);
  }
  const wantRoomSlug = slugClassId(roomName || decodedId);
  const wantRoomNorm = String(roomName || decodedId || '').trim().toLowerCase();
  const candidates = Object.keys(state.devices)
    .map(k => state.devices[k])
    .filter(Boolean)
    .sort((a, b) => Number(b.lastSeenAtMillis || 0) - Number(a.lastSeenAtMillis || 0));
  const byRoom = candidates.find(d => {
    const rSlug = slugClassId(d.roomName || '');
    const rNorm = String(d.roomName || '').trim().toLowerCase();
    return (wantRoomSlug && (rSlug === wantRoomSlug || rSlug === cleanId)) || (wantRoomNorm && rNorm === wantRoomNorm);
  });
  if (byRoom) {
    return getDevice(byRoom.deviceId, '');
  }
  return getDevice(cleanId || decodedId, roomName);
}

function getDevice(id, roomName) {
  let decoded = String(id || 'IFP-UNIT');
  try { decoded = decodeURIComponent(decoded); } catch {}
  const cleanId = decoded.trim().toUpperCase().replace(/[^A-Z0-9-]/g, '-') || 'IFP-UNIT';
  if (!state.devices[cleanId]) {
    state.devices[cleanId] = { deviceId: cleanId, roomName: roomName || cleanId, locked: true, guardEnabled: true, guardUpdatedAtMillis: 0, expiresAtMillis: 0, updatedAtMillis: Date.now(), lastSeenAtMillis: 0, offlineAlerted: false, source: 'init', activeTeacherName: '', appVersionCode: 0, appVersionName: '', isDeviceOwner: false, otaTriggerId: 0 };
  }
  const d = state.devices[cleanId];
  if (typeof d.lastSeenAtMillis !== 'number') d.lastSeenAtMillis = 0;
  if (typeof d.offlineAlerted !== 'boolean') d.offlineAlerted = false;
  if (typeof d.appVersionCode !== 'number') d.appVersionCode = 0;
  if (typeof d.appVersionName !== 'string') d.appVersionName = '';
  if (typeof d.isDeviceOwner !== 'boolean') d.isDeviceOwner = false;
  if (typeof d.otaTriggerId !== 'number') d.otaTriggerId = 0;
  if (typeof d.guardEnabled !== 'boolean') d.guardEnabled = true;
  if (typeof d.guardUpdatedAtMillis !== 'number') d.guardUpdatedAtMillis = 0;
  if (roomName) d.roomName = String(roomName);
  if (d.guardEnabled && !d.locked && d.expiresAtMillis > 0 && Date.now() >= d.expiresAtMillis) {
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

function notifyAdmins(text, extraPayload) {
  const extra = (extraPayload && typeof extraPayload === 'object') ? extraPayload : {};
  for (const chatId of getAdminIds()) { tgApi('sendMessage', Object.assign({ chat_id: chatId, text }, extra)); }
}

function fmtApkVerLabel(vName, vCode) {
  const c = Number(vCode || 0);
  if (vName && c > 0) return 'v' + String(vName).replace(/^v/i, '') + ' (b' + c + ')';
  if (vName) return 'v' + String(vName).replace(/^v/i, '');
  if (c > 0) return 'b' + c;
  return 'belum lapor versi';
}

function getApkUpdateSummary() {
  const apk = resolveApkInfo();
  const serverVc = Number(apk.versionCode || 0);
  const all = Object.keys(state.devices).map(k => getDevice(k));
  const outdated = [];
  const upToDate = [];
  for (const d of all) {
    const devVc = Number(d.appVersionCode || 0);
    if (serverVc > 0 && devVc < serverVc) outdated.push(d);
    else upToDate.push(d);
  }
  return {
    apk,
    verTag: apk.available ? fmtApkVerLabel(apk.versionName, apk.versionCode) : 'Belum ada APK',
    total: all.length,
    outdated,
    upToDate
  };
}

function formatAlertMsg(a) {
  const icons = { WRONG_TOKEN_LIMIT: '🚨', STUDENT_TAMPER_WARNING: '⚠️', ADMIN_PIN_FAILED: '🚨', DEVICE_REBOOTED: '⚡', SCREEN_UNLOCKED: '🔓', SCREEN_LOCKED: '🔒', MAINTENANCE_PAUSED: '⏸️', MAINTENANCE_RESUMED: '🔒' };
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

const PUBLIC_ADMIN_URL = (process.env.PUBLIC_ADMIN_URL || 'https://ifp.adminbkc.web.id/admin').replace(/\/+$/, '');
const adminOtpStore = new Map();
let pairingCodeState = { code: '', expiresAtMillis: 0 };
let lastOtpRequestMillis = 0;

function cleanupExpiredAdminOtps() {
  const now = Date.now();
  for (const [k, v] of adminOtpStore.entries()) {
    if (!v || v.expiresAtMillis <= now) adminOtpStore.delete(k);
  }
}

function createAdminOtpEntry() {
  cleanupExpiredAdminOtps();
  const code = String(crypto.randomInt(100000, 1000000));
  const magicToken = crypto.randomBytes(24).toString('base64url');
  const expiresAtMillis = Date.now() + 3 * 60 * 1000;
  const id = crypto.randomBytes(8).toString('hex');
  const entry = { id, code, magicToken, expiresAtMillis };
  adminOtpStore.set(id, entry);
  if (adminOtpStore.size > 20) {
    const oldest = adminOtpStore.keys().next().value;
    if (oldest) adminOtpStore.delete(oldest);
  }
  return entry;
}

function consumeAdminOtp(rawCode, rawMagic) {
  cleanupExpiredAdminOtps();
  const now = Date.now();
  const cleanCode = String(rawCode || '').replace(/\D/g, '');
  const cleanMagic = String(rawMagic || '').trim();
  for (const [id, entry] of adminOtpStore.entries()) {
    if (!entry || entry.expiresAtMillis <= now) {
      adminOtpStore.delete(id);
      continue;
    }
    const magicOk = cleanMagic.length >= 20 && safeEqualStr(entry.magicToken, cleanMagic);
    const codeOk = cleanCode.length === 6 && safeEqualStr(entry.code, cleanCode);
    if (magicOk || codeOk) {
      adminOtpStore.delete(id);
      return true;
    }
  }
  return false;
}

function createIfpPairingCode() {
  const code = String(crypto.randomInt(100000, 1000000));
  const expiresAtMillis = Date.now() + 10 * 60 * 1000;
  pairingCodeState = { code, expiresAtMillis };
  return pairingCodeState;
}

function getActivePairingCode() {
  if (!pairingCodeState.code || pairingCodeState.expiresAtMillis <= Date.now()) {
    pairingCodeState = { code: '', expiresAtMillis: 0 };
    return null;
  }
  return pairingCodeState;
}

function revokeIfpPairingCode() {
  pairingCodeState = { code: '', expiresAtMillis: 0 };
}

async function sendAdminOtpViaTelegram(targetChatIds) {
  const tok = getTgToken();
  const targets = Array.isArray(targetChatIds) && targetChatIds.length ? targetChatIds : Array.from(getAdminIds());
  if (!tok || !targets.length) return { ok: false, error: 'Bot Telegram atau Chat ID Admin belum diatur.' };
  const entry = createAdminOtpEntry();
  const magicUrl = PUBLIC_ADMIN_URL + '?tg=' + encodeURIComponent(entry.magicToken);
  const msgText = '🔐 Masuk Web Admin IFP SMK BKC Ciawi\n\n' +
    'Kode OTP (3 menit, sekali pakai):\n' + entry.code + '\n\n' +
    'Atau klik link masuk langsung (1-klik):\n' + magicUrl + '\n\n' +
    '⚠️ Jangan bagikan kode/link ini kepada siapa pun.';
  let sentCount = 0;
  let lastErr = '';
  for (const cid of targets) {
    const r = await tgApi('sendMessage', {
      chat_id: cid,
      text: msgText,
      disable_web_page_preview: true,
      reply_markup: { inline_keyboard: [[{ text: '🌐 Buka Web Admin (1-Klik)', url: magicUrl }]] }
    }, tok);
    if (r && r.ok) sentCount++; else lastErr = (r && r.description) || 'Gagal kirim ke chat ' + cid;
  }
  return { ok: sentCount > 0, sentCount, expiresAtMillis: entry.expiresAtMillis, error: sentCount > 0 ? '' : lastErr };
}

function getAdminReplyKeyboard() {
  return {
    keyboard: [
      [{ text: '🔑 Token Dinamis' }, { text: '📺 Kontrol Panel' }],
      [{ text: '🔐 Login Web Admin' }, { text: '🔗 Pairing IFP' }],
      [{ text: '📦 Status Update APK' }, { text: '🔒 Kunci Semua' }],
      [{ text: '🎟 Buat Akun Tamu' }, { text: '📊 Status Semua' }]
    ],
    resize_keyboard: true,
    is_persistent: true
  };
}

function getTeacherReplyKeyboard() {
  return {
    keyboard: [
      [{ text: '🔑 Token Dinamis' }, { text: '📺 Kontrol Kelas' }],
      [{ text: '📊 Status Kelas' }, { text: 'ℹ️ Bantuan' }]
    ],
    resize_keyboard: true,
    is_persistent: true
  };
}

function syncTelegramBotCommands(tok) {
  tgApi('setMyCommands', {
    commands: [
      { command: 'menu', description: 'Tampilkan tombol menu utama' },
      { command: 'token', description: 'Lihat token dinamis 6 digit saat ini' },
      { command: 'panel', description: 'Pilih kelas untuk buka/kunci layar' },
      { command: 'status', description: 'Cek status & versi semua panel IFP' },
      { command: 'apk', description: 'Cek versi APK & panel belum update' },
      { command: 'login', description: 'Link 1-klik & OTP masuk Web Admin' },
      { command: 'pair', description: 'Buat kode pairing 6 digit panel baru' },
      { command: 'kunci_semua', description: 'Kunci semua panel IFP sekarang' },
      { command: 'tamu', description: 'Buat akun token tamu sementara' },
      { command: 'id', description: 'Lihat Chat ID Telegram Anda' }
    ]
  }, tok).catch(() => {});
}

function buildTokenView() {
  if (SECRET.length < 16) {
    return { text: '⚠️ Token dinamis belum dikonfigurasi di server.', reply_markup: { inline_keyboard: [[{ text: '🔄 Cek Ulang', callback_data: 'cb:refresh_token' }]] } };
  }
  const nowSec = Math.floor(Date.now() / 1000);
  const nowStep = Math.floor(nowSec / PERIOD);
  const remSec = PERIOD - (nowSec % PERIOD);
  const remMin = Math.floor(remSec / 60);
  const remS = remSec % 60;
  const code = totp(nowStep);
  const text = '🔑 Token Dinamis IFP SMK BKC Ciawi\n\n' +
    'Kode saat ini: ' + code.split('').join(' ') + '\n' +
    '⏱ Berlaku sisa: ' + remMin + ' menit ' + remS + ' detik\n' +
    'ℹ️ Berlaku untuk semua panel kelas (tetap bisa dipakai meski Wi-Fi offline).';
  return {
    text,
    reply_markup: {
      inline_keyboard: [
        [{ text: '🔄 Refresh Token', callback_data: 'cb:refresh_token' }, { text: '📺 Kontrol Panel', callback_data: 'cb:panels' }]
      ]
    }
  };
}

function buildPanelPickerView(isAdmin) {
  const sum = getApkUpdateSummary();
  const list = Object.keys(state.devices).map(k => getDevice(k));
  if (!list.length) {
    return {
      text: '📺 Belum ada panel IFP yang melapor ke server.\nGunakan tombol 🔗 Pairing IFP untuk menghubungkan panel pertama.',
      reply_markup: { inline_keyboard: isAdmin ? [[{ text: '🔗 Buat Kode Pairing', callback_data: 'cb:pair_new' }]] : [] }
    };
  }
  const serverVc = Number(sum.apk.versionCode || 0);
  const rows = [];
  for (let i = 0; i < list.length; i += 2) {
    const pair = [];
    for (let j = i; j < Math.min(i + 2, list.length); j++) {
      const d = list[j];
      const needUpd = isAdmin && serverVc > 0 && Number(d.appVersionCode || 0) < serverVc;
      const icon = d.locked ? '🔒' : '🔓';
      const label = icon + ' ' + String(d.roomName || d.deviceId).slice(0, 18) + (needUpd ? ' ⬆️' : '');
      pair.push({ text: label, callback_data: 'cb:dev:' + d.deviceId });
    }
    rows.push(pair);
  }
  const foot = [{ text: '🔄 Muat Ulang Daftar', callback_data: 'cb:panels' }];
  if (isAdmin && sum.outdated.length > 0) foot.push({ text: '📦 Panel Belum Update (' + sum.outdated.length + ')', callback_data: 'cb:apk_status' });
  rows.push(foot);
  return {
    text: '📺 Pilih Panel IFP yang ingin dikontrol:\n(🔒 Terkunci · 🔓 Terbuka' + (isAdmin ? ' · ⬆️ Belum Update APK' : '') + ')',
    reply_markup: { inline_keyboard: rows }
  };
}

function buildSinglePanelView(devId, isAdmin) {
  const dev = getDevice(devId);
  const sum = getApkUpdateSummary();
  const serverVc = Number(sum.apk.versionCode || 0);
  const devVc = Number(dev.appVersionCode || 0);
  const needUpd = serverVc > 0 && devVc < serverVc;
  const text = '📺 Panel IFP: ' + (dev.roomName || dev.deviceId) + ' (' + dev.deviceId + ')\n' +
    '• Layar: ' + (dev.locked ? '🔒 Terkunci' : '🔓 Terbuka (' + (dev.activeTeacherName || 'Aktif') + ')') + '\n' +
    '• Koneksi: ' + (dev.online ? '🔵 Online' : '🔴 Offline') + '\n' +
    '• Versi APK: ' + fmtApkVerLabel(dev.appVersionName, dev.appVersionCode) + (needUpd ? (' ⚠️ Tertinggal dari ' + sum.verTag) : (serverVc > 0 ? ' ✅ Terbaru' : ''));
  const kb = [
    [
      { text: '🔓 Buka 90 Mnt', callback_data: 'cb:open90:' + dev.deviceId },
      { text: '🔓 Tanpa Batas', callback_data: 'cb:open0:' + dev.deviceId }
    ],
    [
      { text: '🔒 Kunci Sekarang', callback_data: 'cb:lock:' + dev.deviceId },
      { text: '🔄 Refresh', callback_data: 'cb:dev:' + dev.deviceId }
    ]
  ];
  if (isAdmin && needUpd) {
    kb.push([{ text: '🚀 Kirim Update APK ke Panel Ini', callback_data: 'cb:ota_dev:' + dev.deviceId }]);
  }
  kb.push([{ text: '⬅️ Kembali ke Daftar Panel', callback_data: 'cb:panels' }]);
  return { text, reply_markup: { inline_keyboard: kb } };
}

function buildStatusView(isAdmin) {
  const sum = getApkUpdateSummary();
  const list = Object.keys(state.devices).map(k => getDevice(k));
  if (!list.length) {
    return {
      text: '📊 Belum ada panel IFP terhubung ke server.',
      reply_markup: { inline_keyboard: isAdmin ? [[{ text: '🔗 Buat Kode Pairing', callback_data: 'cb:pair_new' }]] : [] }
    };
  }
  const serverVc = Number(sum.apk.versionCode || 0);
  const lines = list.map(d => {
    const devVc = Number(d.appVersionCode || 0);
    const verPart = isAdmin ? (' · ' + fmtApkVerLabel(d.appVersionName, d.appVersionCode) + (serverVc > 0 && devVc < serverVc ? ' ⚠️' : '')) : '';
    return (d.locked ? '🔒' : '🔓') + ' ' + (d.roomName || d.deviceId) + ' (' + d.deviceId + ') — ' +
      (d.online ? 'Online' : 'OFFLINE') + ' · ' +
      (d.locked ? 'Terkunci' : 'Terbuka (' + (d.activeTeacherName || 'Aktif') + ')') + verPart;
  });
  const header = '📊 Status Panel IFP SMK BKC Ciawi\n' +
    'APK Server: ' + sum.verTag + (sum.outdated.length > 0 ? (' · ⚠️ ' + sum.outdated.length + ' panel belum update') : '') + '\n' +
    'Alert Offline: ' + (state.offlineAlertEnabled ? 'AKTIF' : 'NONAKTIF') + '\n\n';
  const kb = [
    [{ text: '📺 Buka / Kunci Panel', callback_data: 'cb:panels' }, { text: '🔄 Refresh Status', callback_data: 'cb:status' }]
  ];
  if (isAdmin && sum.outdated.length > 0) {
    kb.push([{ text: '🚀 Update ' + sum.outdated.length + ' Panel Belum Update', callback_data: 'cb:ota_all' }]);
  }
  return { text: header + lines.join('\n'), reply_markup: { inline_keyboard: kb } };
}

function buildApkStatusView() {
  const sum = getApkUpdateSummary();
  const mb = sum.apk.sizeBytes > 0 ? (' (' + (sum.apk.sizeBytes / 1048576).toFixed(2) + ' MB)') : '';
  const syncTxt = state.lastGithubApkSyncAt > 0
    ? new Date(state.lastGithubApkSyncAt + 7 * 3600000).toISOString().replace('T', ' ').slice(0, 16) + ' WIB'
    : 'Belum pernah cek';
  let text = '📦 Status APK Panel IFP di CasaOS\n' +
    '• Versi Server: ' + sum.verTag + mb + '\n' +
    '• Cek GitHub Terakhir: ' + syncTxt + ' (auto-cek tiap 1 jam, anti-duplikat)\n' +
    '• Panel Terdaftar: ' + sum.total + ' panel (' + sum.upToDate.length + ' terbaru, ' + sum.outdated.length + ' belum update)\n';
  if (sum.outdated.length > 0) {
    text += '\n⚠️ Daftar IFP Belum Update:\n' + sum.outdated.map((d, idx) =>
      (idx + 1) + '. ' + (d.roomName || d.deviceId) + ' (' + d.deviceId + ') — ' +
      fmtApkVerLabel(d.appVersionName, d.appVersionCode) + ' · ' + (d.online ? 'Online' : 'Offline')
    ).join('\n');
  } else if (sum.total > 0) {
    text += '\n✅ Semua panel IFP sudah memakai APK versi terbaru!';
  }
  const kb = [];
  if (sum.apk.available && sum.outdated.length > 0) {
    kb.push([{ text: '🚀 Kirim Perintah Update ke ' + sum.outdated.length + ' Panel', callback_data: 'cb:ota_all' }]);
  }
  kb.push([
    { text: '🔄 Cek & Tarik APK dari GitHub', callback_data: 'cb:apk_sync' },
    { text: '🔁 Refresh', callback_data: 'cb:apk_status' }
  ]);
  return { text, reply_markup: { inline_keyboard: kb } };
}

function triggerOtaUpdateFromTelegram(targetId) {
  const apk = resolveApkInfo();
  if (!apk.available || !apk.filePath) {
    return { ok: false, text: '❌ File APK belum tersedia di server. Klik "Cek & Tarik APK dari GitHub" terlebih dahulu.' };
  }
  const verTag = fmtApkVerLabel(apk.versionName, apk.versionCode);
  if (!targetId || targetId === 'ALL') {
    const sum = getApkUpdateSummary();
    state.otaTriggerId = Math.max(Number(state.otaTriggerId || 0) + 1, Math.floor(Date.now() / 1000));
    saveState();
    const listTxt = sum.outdated.length
      ? ('\n\nTarget panel tertinggal (' + sum.outdated.length + '):\n' + sum.outdated.map((d, i) => (i + 1) + '. ' + (d.roomName || d.deviceId) + ' (' + fmtApkVerLabel(d.appVersionName, d.appVersionCode) + ')').join('\n'))
      : '\nSemua panel sudah terbaru (perintah tetap dikirim untuk sinkron ulang).';
    return {
      ok: true,
      text: '🚀 Perintah Update OTA ' + verTag + ' berhasil dikirim!\nPanel yang sedang terkunci akan otomatis mengunduh & memperbarui dirinya sendiri.' + listTxt
    };
  }
  const dev = getDevice(targetId);
  dev.otaTriggerId = Math.max(Number(dev.otaTriggerId || 0) + 1, Math.floor(Date.now() / 1000));
  saveState();
  return {
    ok: true,
    text: '🚀 Perintah Update OTA ' + verTag + ' dikirim ke panel ' + (dev.roomName || dev.deviceId) + ' (' + dev.deviceId + ').\nPanel akan memperbarui dirinya secara otomatis saat layar terkunci.'
  };
}

async function handleTelegramCallback(cb) {
  const cbId = String(cb && cb.id || '');
  const fromId = String(cb && cb.from && cb.from.id || '');
  const msg = cb && cb.message;
  const chatId = String(msg && msg.chat && msg.chat.id || '');
  const msgId = msg && msg.message_id;
  const data = String(cb && cb.data || '').trim();
  if (!cbId || !chatId || !data) return;

  const adminSet = getAdminIds();
  const isAdmin = adminSet.has(fromId) || adminSet.has(chatId);
  const regTeacher = state.teachers.find(t => t.active && t.telegramUserId && (t.telegramUserId === fromId || t.telegramUserId === chatId) && (!t.expiresAtMillis || t.expiresAtMillis > Date.now()));
  if (!isAdmin && !regTeacher) {
    return tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Akun Telegram Anda belum terdaftar.', show_alert: true });
  }
  const actorName = regTeacher ? regTeacher.name : 'Admin Telegram';

  const editOrSend = async (view) => {
    if (msgId) {
      const r = await tgApi('editMessageText', {
        chat_id: chatId,
        message_id: msgId,
        text: view.text,
        reply_markup: view.reply_markup
      });
      if (r && r.ok) return;
      if (r && /message is not modified/i.test(String(r.description || ''))) return;
    }
    await tgApi('sendMessage', { chat_id: chatId, text: view.text, reply_markup: view.reply_markup });
  };

  if (data === 'cb:cancel') {
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Dibatalkan' });
    return editOrSend({ text: '❌ Aksi dibatalkan.', reply_markup: { inline_keyboard: [] } });
  }
  if (data === 'cb:refresh_token') {
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Token diperbarui' });
    return editOrSend(buildTokenView());
  }
  if (data === 'cb:panels') {
    await tgApi('answerCallbackQuery', { callback_query_id: cbId });
    return editOrSend(buildPanelPickerView(isAdmin));
  }
  if (data === 'cb:status') {
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Status diperbarui' });
    return editOrSend(buildStatusView(isAdmin));
  }
  if (data.startsWith('cb:dev:')) {
    const devId = data.slice(7);
    await tgApi('answerCallbackQuery', { callback_query_id: cbId });
    return editOrSend(buildSinglePanelView(devId, isAdmin));
  }
  if (data.startsWith('cb:open90:') || data.startsWith('cb:open0:')) {
    const isUnlimited = data.startsWith('cb:open0:');
    const devId = data.slice(isUnlimited ? 9 : 10);
    const mins = isUnlimited ? 0 : 90;
    const dev = getDevice(devId);
    dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'telegram_unlock'; dev.activeTeacherName = actorName;
    saveState();
    notifyAdmins('🔓 [' + dev.roomName + '] Dibuka via Tombol Telegram oleh ' + actorName + (mins > 0 ? ' (90 mnt)' : ' (Tanpa batas)'));
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Layar ' + dev.roomName + ' dibuka!' });
    return editOrSend(buildSinglePanelView(dev.deviceId, isAdmin));
  }
  if (data.startsWith('cb:lock:')) {
    const devId = data.slice(8);
    const dev = getDevice(devId);
    dev.locked = true; dev.expiresAtMillis = 0; dev.activeTeacherName = ''; dev.updatedAtMillis = Date.now(); dev.source = 'telegram_lock';
    saveState();
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Layar ' + dev.roomName + ' dikunci!' });
    return editOrSend(buildSinglePanelView(dev.deviceId, isAdmin));
  }

  // Callback khusus Admin IT
  if (!isAdmin) {
    return tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Khusus Admin IT SMK BKC Ciawi.', show_alert: true });
  }
  if (data === 'cb:apk_status') {
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Status APK diperbarui' });
    return editOrSend(buildApkStatusView());
  }
  if (data === 'cb:apk_sync') {
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Mengecek APK terbaru di GitHub...' });
    const res = await syncApkFromGithub('manual', false);
    const view = buildApkStatusView();
    const note = res && res.ok ? ('\n\nℹ️ ' + (res.message || 'Sinkronisasi GitHub selesai.')) : ('\n\n⚠️ ' + ((res && res.error) || 'Gagal menghubungi GitHub.'));
    return editOrSend({ text: view.text + note, reply_markup: view.reply_markup });
  }
  if (data === 'cb:ota_all') {
    const r = triggerOtaUpdateFromTelegram('ALL');
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: r.ok ? 'Perintah update dikirim!' : 'Gagal', show_alert: !r.ok });
    return editOrSend({
      text: r.text,
      reply_markup: { inline_keyboard: [[{ text: '📦 Cek Status Update APK', callback_data: 'cb:apk_status' }]] }
    });
  }
  if (data.startsWith('cb:ota_dev:')) {
    const devId = data.slice(11);
    const r = triggerOtaUpdateFromTelegram(devId);
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: r.ok ? 'Update dikirim ke panel!' : 'Gagal', show_alert: !r.ok });
    return editOrSend({
      text: r.text,
      reply_markup: { inline_keyboard: [[{ text: '⬅️ Kembali ke Panel', callback_data: 'cb:dev:' + devId }]] }
    });
  }
  if (data === 'cb:pair_new') {
    const p = createIfpPairingCode();
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Kode pairing baru dibuat!' });
    return editOrSend({
      text: '🔗 Kode Pairing Panel IFP Baru:\n\n' + p.code.split('').join(' ') + '\n\n⏱ Berlaku 10 menit.\nKetik 6 angka ini di aplikasi APK Panel IFP kelas (tanpa ketik API Token panjang).',
      reply_markup: { inline_keyboard: [[{ text: '🔄 Buat Kode Baru', callback_data: 'cb:pair_new' }]] }
    });
  }
  if (data === 'cb:lock_all_ok') {
    const keys = Object.keys(state.devices);
    for (const k of keys) {
      const d = state.devices[k]; d.locked = true; d.expiresAtMillis = 0; d.activeTeacherName = ''; d.updatedAtMillis = Date.now(); d.source = 'telegram_lock';
    }
    saveState();
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Semua panel dikunci (' + keys.length + ')' });
    return editOrSend({ text: '🔒 Semua panel IFP (' + keys.length + ' panel) berhasil dikunci.', reply_markup: { inline_keyboard: [[{ text: '📊 Lihat Status', callback_data: 'cb:status' }]] } });
  }
  if (data.startsWith('cb:guest:')) {
    const mins = Math.max(15, Math.min(1440, Number(data.slice(9) || 120)));
    const rawToken = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
    const salt = crypto.randomBytes(12).toString('hex');
    const id = 'g_' + crypto.randomBytes(4).toString('hex');
    const username = ensureUniqueUsername('tamu' + rawToken.slice(-3), id);
    const entry = { id, name: 'Guru Tamu', username, telegramUserId: '', tokenSalt: salt, tokenHash: hashTeacherToken(salt, rawToken), tokenEnc: encryptTeacherToken(rawToken), rfidUidHash: '', rfidUidEnc: '', active: true, expiresAtMillis: Date.now() + mins * 60000 };
    state.teachers.unshift(entry);
    saveState();
    await tgApi('answerCallbackQuery', { callback_query_id: cbId, text: 'Akun tamu dibuat!' });
    return editOrSend({
      text: '🎟 Akun Guru Tamu (' + mins + ' menit)\n• Username: ' + username + '\n• Token 6 digit: ' + rawToken + '\n(Langsung aktif di layar IFP & Portal /guru)',
      reply_markup: { inline_keyboard: [[{ text: '🎟 Buat Tamu 120 Mnt Lagi', callback_data: 'cb:guest:120' }]] }
    });
  }
  await tgApi('answerCallbackQuery', { callback_query_id: cbId });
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
    return tgApi('sendMessage', { chat_id: chatId, text: '✅ Layar ' + dev.roomName + ' (' + dev.deviceId + ') dibuka untuk ' + actor + ' (90 menit).', reply_markup: isAdmin ? getAdminReplyKeyboard() : getTeacherReplyKeyboard() });
  }

  if (!isAdmin && !regTeacher) {
    if (rawCmd === '/start') {
      return tgApi('sendMessage', { chat_id: chatId, text: 'Halo! Ini Bot IFP SMK Bhakti Kencana Ciawi.\nKetik /id lalu kirim angkanya ke Admin IT agar akun Anda diaktifkan.' });
    }
    return;
  }

  const menuKb = isAdmin ? getAdminReplyKeyboard() : getTeacherReplyKeyboard();
  const parts = text.split(/\s+/);
  const cmd = parts[0].toLowerCase().split('@')[0];
  const actorName = regTeacher ? regTeacher.name : 'Admin Telegram';

  // Petakan tombol Reply Keyboard ke aksi langsung
  if (text === '🔑 Token Dinamis' || cmd === '/token') {
    const v = buildTokenView();
    return tgApi('sendMessage', { chat_id: chatId, text: v.text, reply_markup: v.reply_markup });
  }
  if (text === '📺 Kontrol Panel' || text === '📺 Kontrol Kelas' || cmd === '/panel') {
    const v = buildPanelPickerView(isAdmin);
    return tgApi('sendMessage', { chat_id: chatId, text: v.text, reply_markup: v.reply_markup });
  }
  if (text === '📊 Status Semua' || text === '📊 Status Kelas' || cmd === '/status') {
    const v = buildStatusView(isAdmin);
    return tgApi('sendMessage', { chat_id: chatId, text: v.text, reply_markup: v.reply_markup });
  }
  if (cmd === '/start' || cmd === '/menu' || text === 'ℹ️ Bantuan') {
    const welcome = isAdmin
      ? '👋 Halo Admin IT SMK BKC Ciawi!\nPilih tombol cepat di bawah ini (tidak perlu hafal perintah):'
      : '👋 Halo ' + actorName + '!\nPilih tombol di bawah untuk melihat Token Dinamis atau membuka/mengunci layar kelas:';
    return tgApi('sendMessage', { chat_id: chatId, text: welcome, reply_markup: menuKb });
  }
  if (cmd === '/buka' && parts[1]) {
    const mins = Math.max(0, Number(parts[2] || 90));
    const dev = getDevice(parts[1]);
    dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'telegram_unlock'; dev.activeTeacherName = actorName;
    saveState();
    notifyAdmins('🔓 [' + dev.roomName + '] Dibuka via Telegram oleh ' + actorName);
    return tgApi('sendMessage', { chat_id: chatId, text: '🔓 ' + dev.deviceId + ' dibuka oleh ' + actorName + ' (' + (mins > 0 ? mins + ' menit' : 'manual') + ').', reply_markup: menuKb });
  }
  if (cmd === '/kunci' && parts[1]) {
    const dev = getDevice(parts[1]);
    dev.locked = true; dev.expiresAtMillis = 0; dev.activeTeacherName = ''; dev.updatedAtMillis = Date.now(); dev.source = 'telegram_lock';
    saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '🔒 ' + dev.deviceId + ' dikunci.', reply_markup: menuKb });
  }

  if (!isAdmin) {
    return tgApi('sendMessage', { chat_id: chatId, text: 'Gunakan tombol menu di bawah layar:\n• 🔑 Token Dinamis\n• 📺 Kontrol Kelas\n• 📊 Status Kelas', reply_markup: menuKb });
  }

  if (text === '📦 Status Update APK' || cmd === '/apk') {
    const v = buildApkStatusView();
    return tgApi('sendMessage', { chat_id: chatId, text: v.text, reply_markup: v.reply_markup });
  }
  if (text === '🔐 Login Web Admin' || cmd === '/login' || cmd === '/masuk') {
    const entry = createAdminOtpEntry();
    const magicUrl = PUBLIC_ADMIN_URL + '?tg=' + encodeURIComponent(entry.magicToken);
    return tgApi('sendMessage', {
      chat_id: chatId,
      disable_web_page_preview: true,
      text: '🔐 Login Web Admin IFP SMK BKC Ciawi\n\nKode OTP (3 menit, sekali pakai):\n' + entry.code + '\n\nAtau tekan tombol di bawah untuk langsung masuk 1-klik:',
      reply_markup: { inline_keyboard: [[{ text: '🌐 Buka Web Admin (1-Klik)', url: magicUrl }]] }
    });
  }
  if (text === '🔗 Pairing IFP' || cmd === '/pair' || cmd === '/pairing') {
    const p = createIfpPairingCode();
    return tgApi('sendMessage', {
      chat_id: chatId,
      text: '🔗 Kode Pairing Panel IFP Baru:\n\n' + p.code.split('').join(' ') + '\n\n⏱ Berlaku 10 menit.\nKetik 6 angka ini di kolom "Kode Pairing 6 Digit" pada APK Panel IFP kelas.',
      reply_markup: { inline_keyboard: [[{ text: '🔄 Buat Kode Baru', callback_data: 'cb:pair_new' }]] }
    });
  }
  if (text === '🔒 Kunci Semua') {
    const count = Object.keys(state.devices).length;
    return tgApi('sendMessage', {
      chat_id: chatId,
      text: '⚠️ Yakin ingin mengunci SEMUA panel IFP (' + count + ' panel) sekarang?',
      reply_markup: {
        inline_keyboard: [[
          { text: '✅ Ya, Kunci Semua', callback_data: 'cb:lock_all_ok' },
          { text: '❌ Batal', callback_data: 'cb:cancel' }
        ]]
      }
    });
  }
  if (text === '🎟 Buat Akun Tamu') {
    return tgApi('sendMessage', {
      chat_id: chatId,
      text: '🎟 Pilih masa berlaku Akun Guru Tamu:',
      reply_markup: {
        inline_keyboard: [[
          { text: '60 Menit', callback_data: 'cb:guest:60' },
          { text: '2 Jam', callback_data: 'cb:guest:120' },
          { text: '4 Jam', callback_data: 'cb:guest:240' }
        ]]
      }
    });
  }
  if (cmd === '/kunci_semua') {
    for (const k of Object.keys(state.devices)) {
      const d = state.devices[k]; d.locked = true; d.expiresAtMillis = 0; d.activeTeacherName = ''; d.updatedAtMillis = Date.now(); d.source = 'telegram_lock';
    }
    saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '🔒 Semua panel IFP berhasil dikunci.', reply_markup: menuKb });
  }
  if (cmd === '/tambah_guru' && parts.length >= 2) {
    const name = parts.slice(1).join(' ').trim();
    const id = 't_' + crypto.randomBytes(4).toString('hex');
    const username = ensureUniqueUsername(slugUsername(name), id);
    const rawToken = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
    const salt = crypto.randomBytes(12).toString('hex');
    const entry = { id, name, username, telegramUserId: '', tokenSalt: salt, tokenHash: hashTeacherToken(salt, rawToken), tokenEnc: encryptTeacherToken(rawToken), rfidUidHash: '', rfidUidEnc: '', active: true, expiresAtMillis: 0 };
    state.teachers.unshift(entry);
    if (!saveState()) return tgApi('sendMessage', { chat_id: chatId, text: '❌ Gagal menyimpan guru ke penyimpanan server (data.json).' });
    return tgApi('sendMessage', { chat_id: chatId, text: '✅ Guru ditambahkan: ' + name + '\nUsername: ' + username + '\nPassword/Token: ' + rawToken + '\n(Tersimpan permanen di server — langsung aktif di Portal Web Guru & Panel IFP)', reply_markup: menuKb });
  }
  if (cmd === '/tamu') {
    const mins = Math.max(15, Number(parts[1] || 120));
    const rawToken = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
    const salt = crypto.randomBytes(12).toString('hex');
    const id = 'g_' + crypto.randomBytes(4).toString('hex');
    const username = ensureUniqueUsername('tamu' + rawToken.slice(-3), id);
    const entry = { id, name: 'Guru Tamu', username, telegramUserId: '', tokenSalt: salt, tokenHash: hashTeacherToken(salt, rawToken), tokenEnc: encryptTeacherToken(rawToken), rfidUidHash: '', rfidUidEnc: '', active: true, expiresAtMillis: Date.now() + mins * 60000 };
    state.teachers.unshift(entry);
    if (!saveState()) return tgApi('sendMessage', { chat_id: chatId, text: '❌ Gagal menyimpan akun tamu ke penyimpanan server (data.json).' });
    return tgApi('sendMessage', { chat_id: chatId, text: '🎟 Akun Tamu (' + mins + ' menit):\nUsername: ' + username + '\nToken: ' + rawToken, reply_markup: menuKb });
  }
  if (cmd === '/tambah_kelas' && parts.length >= 2) {
    const name = parts.slice(1).join(' ');
    const id = slugClassId(name);
    if (!state.classes.some(c => c.id === id)) { state.classes.unshift({ id, name }); saveState(); }
    return tgApi('sendMessage', { chat_id: chatId, text: '🏫 Kelas ditambahkan: ' + name + ' (' + id + ')', reply_markup: menuKb });
  }
  if (cmd === '/guru') {
    if (!state.teachers.length) return tgApi('sendMessage', { chat_id: chatId, text: 'Daftar guru masih kosong.', reply_markup: menuKb });
    return tgApi('sendMessage', { chat_id: chatId, text: 'Daftar Guru:\n' + state.teachers.map((t, i) => (i+1) + '. ' + t.name + ' (@' + (t.username || slugUsername(t.name)) + ')' + (t.rfidUidHash ? ' [RFID]' : '') + (t.expiresAtMillis > 0 ? ' [Tamu]' : '')).join('\n'), reply_markup: menuKb });
  }
  if (cmd === '/info' && parts.length >= 2) {
    state.announcement = parts.slice(1).join(' ').trim().slice(0, 200);
    saveState();
    return tgApi('sendMessage', { chat_id: chatId, text: '📢 Pengumuman layar kunci IFP diperbarui:\n' + state.announcement, reply_markup: menuKb });
  }
  if (cmd === '/offline_alert') {
    const arg = String(parts[1] || '').toLowerCase();
    if (arg === 'on' || arg === 'aktif') {
      state.offlineAlertEnabled = true; saveState();
    } else if (arg === 'off' || arg === 'nonaktif') {
      state.offlineAlertEnabled = false; saveState();
    }
    return tgApi('sendMessage', { chat_id: chatId, text: '🔌 Notifikasi IFP Offline (> ' + getOfflineMin() + ' mnt, jam sekolah WIB ' + getSchoolHoursWib() + '): ' + (state.offlineAlertEnabled ? 'AKTIF' : 'NONAKTIF') + '\nGunakan /offline_alert on atau /offline_alert off.', reply_markup: menuKb });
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
    return tgApi('sendMessage', { chat_id: chatId, text: '✅ Balasan terkirim ke aplikasi Guru ' + tName + ' (@' + targetUser + ').', reply_markup: menuKb });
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
      return tgApi('sendMessage', { chat_id: chatId, text: '✅ Balasan terkirim ke aplikasi Guru ' + tName + ' (@' + targetUser + ').', reply_markup: menuKb });
    }
  }
  tgApi('sendMessage', {
    chat_id: chatId,
    text: '👇 Pilih tombol cepat di bawah layar (atau ketik /menu kapan saja).\n\nPerintah tambahan:\n/tambah_kelas <Nama Kelas>\n/tambah_guru <Nama>\n/info <pengumuman layar IFP>\n/offline_alert on|off\n/balas <username> <pesan>',
    reply_markup: menuKb
  });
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
      syncTelegramBotCommands(tok);
    }
    try {
      const upd = await tgApi('getUpdates', { offset: tgOffset, timeout: 15, allowed_updates: ['message', 'callback_query'] }, tok);
      if (upd && upd.ok && Array.isArray(upd.result)) {
        for (const item of upd.result) {
          tgOffset = item.update_id + 1;
          if (item.callback_query) await handleTelegramCallback(item.callback_query);
          else if (item.message) await handleTelegramMessage(item.message);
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

let apkMetaCache = { key: '', versionCode: 0, versionName: '', sha256: '' };

function parseAxmlManifestVersion(buf) {
  let versionCode = 0;
  let versionName = '';
  let packageName = '';
  try {
    if (!buf || buf.length < 16 || buf.readUInt16LE(0) !== 0x0003) return { versionCode, versionName, packageName };
    const strings = [];
    const resIds = [];
    let pos = buf.readUInt16LE(2);
    while (pos + 8 <= buf.length) {
      const type = buf.readUInt16LE(pos);
      const hdrSize = buf.readUInt16LE(pos + 2);
      const chunkSize = buf.readUInt32LE(pos + 4);
      if (chunkSize < 8 || pos + chunkSize > buf.length) break;
      if (type === 0x0001 && pos + 28 <= buf.length) {
        const strCount = buf.readUInt32LE(pos + 8);
        const flags = buf.readUInt32LE(pos + 16);
        const isUtf8 = (flags & 0x00000100) !== 0;
        const stringsStart = pos + buf.readUInt32LE(pos + 20);
        for (let i = 0; i < strCount; i++) {
          const offPos = pos + hdrSize + i * 4;
          if (offPos + 4 > buf.length) break;
          let sOff = stringsStart + buf.readUInt32LE(offPos);
          if (sOff >= buf.length) { strings.push(''); continue; }
          if (isUtf8) {
            let b0 = buf[sOff++]; if (b0 & 0x80) sOff++;
            let len = buf[sOff++]; if (len & 0x80) len = ((len & 0x7f) << 8) | buf[sOff++];
            strings.push(buf.subarray(sOff, Math.min(buf.length, sOff + len)).toString('utf8'));
          } else {
            let len = buf.readUInt16LE(sOff); sOff += 2;
            if (len & 0x8000) { len = ((len & 0x7fff) << 16) | buf.readUInt16LE(sOff); sOff += 2; }
            strings.push(buf.subarray(sOff, Math.min(buf.length, sOff + len * 2)).toString('utf16le'));
          }
        }
      } else if (type === 0x0180) {
        for (let p = pos + hdrSize; p + 4 <= pos + chunkSize; p += 4) resIds.push(buf.readUInt32LE(p));
      } else if (type === 0x0102 && pos + 36 <= buf.length) {
        const nameIdx = buf.readInt32LE(pos + 20);
        const tagName = (nameIdx >= 0 && nameIdx < strings.length) ? strings[nameIdx] : '';
        if (tagName === 'manifest') {
          const attrStart = buf.readUInt16LE(pos + 24);
          const attrSize = buf.readUInt16LE(pos + 26) || 20;
          const attrCount = buf.readUInt16LE(pos + 28);
          let aPos = pos + hdrSize + attrStart;
          for (let i = 0; i < attrCount && aPos + 20 <= pos + chunkSize; i++, aPos += attrSize) {
            const aNameIdx = buf.readInt32LE(aPos + 4);
            const aRawValIdx = buf.readInt32LE(aPos + 8);
            const valType = buf[aPos + 15];
            const valData = buf.readInt32LE(aPos + 16);
            const resId = (aNameIdx >= 0 && aNameIdx < resIds.length) ? resIds[aNameIdx] : 0;
            const aName = (aNameIdx >= 0 && aNameIdx < strings.length) ? strings[aNameIdx] : '';
            if (resId === 0x0101021b || aName === 'versionCode') {
              if (valType === 0x10 || valType === 0x11) versionCode = valData;
            } else if (resId === 0x0101021c || aName === 'versionName') {
              if (valType === 0x03 && valData >= 0 && valData < strings.length) versionName = strings[valData];
              else if (aRawValIdx >= 0 && aRawValIdx < strings.length) versionName = strings[aRawValIdx];
            } else if (aName === 'package') {
              if (valType === 0x03 && valData >= 0 && valData < strings.length) packageName = strings[valData];
              else if (aRawValIdx >= 0 && aRawValIdx < strings.length) packageName = strings[aRawValIdx];
            }
          }
          break;
        }
      }
      pos += chunkSize;
    }
  } catch {}
  return { versionCode, versionName, packageName };
}

function getManagedAppsForDevice(deviceId) {
  const cleanDevId = String(deviceId || '').trim().toUpperCase().replace(/[^A-Z0-9-]/g, '-');
  const list = Array.isArray(state.managedApps) ? state.managedApps : [];
  const out = [];
  for (const raw of list) {
    const a = sanitizeManagedApp(raw);
    if (!a || !a.enabled) continue;
    if (a.targetScope === 'SELECTED' && (!cleanDevId || !a.targetDeviceIds.includes(cleanDevId))) continue;
    const fp = path.join(MANAGED_APPS_DIR, a.fileName);
    if (!fs.existsSync(fp)) continue;
    out.push({
      id: a.id,
      name: a.name,
      packageName: a.packageName || '',
      versionCode: a.versionCode || 0,
      versionName: a.versionName || '',
      sizeBytes: a.sizeBytes || 0,
      sha256: a.sha256 || '',
      downloadPath: '/api/managed-apps/' + encodeURIComponent(a.id) + '/download',
      uploadedAtMillis: a.uploadedAtMillis || 0
    });
  }
  return out;
}

function summarizeManagedAppsForAdmin() {
  const devs = Object.keys(state.devices || {}).map(k => getDevice(k));
  const list = Array.isArray(state.managedApps) ? state.managedApps : [];
  return list.map(raw => {
    const a = sanitizeManagedApp(raw);
    if (!a) return null;
    const fp = path.join(MANAGED_APPS_DIR, a.fileName);
    const fileExists = fs.existsSync(fp);
    const targetedDevs = a.targetScope === 'SELECTED'
      ? devs.filter(d => a.targetDeviceIds.includes(d.deviceId))
      : devs;
    let installedCount = 0;
    let failedCount = 0;
    const panelStates = targetedDevs.map(d => {
      const rep = (d.managedApps && typeof d.managedApps === 'object') ? d.managedApps[a.id] : null;
      const isOk = Boolean(rep && (rep.status === 'INSTALLED' || rep.status === 'SKIPPED_ALREADY_INSTALLED') && (!a.sha256 || !rep.sha256 || rep.sha256 === a.sha256));
      const isFail = Boolean(rep && rep.status === 'FAILED');
      if (isOk) installedCount++;
      else if (isFail) failedCount++;
      return {
        deviceId: d.deviceId,
        roomName: d.roomName || d.deviceId,
        online: Boolean(d.online),
        isDeviceOwner: Boolean(d.isDeviceOwner),
        status: isOk ? 'INSTALLED' : (isFail ? 'FAILED' : 'PENDING'),
        message: rep ? String(rep.message || '') : ''
      };
    });
    return Object.assign({}, a, {
      fileExists,
      targetPanelsCount: targetedDevs.length,
      installedCount,
      failedCount,
      pendingCount: Math.max(0, targetedDevs.length - installedCount - failedCount),
      panelStates
    });
  }).filter(Boolean);
}

function readApkMetadata(filePath, sizeBytes, updatedAtMillis) {
  const key = filePath + '|' + sizeBytes + '|' + updatedAtMillis;
  if (apkMetaCache.key === key) return apkMetaCache;
  let versionCode = 0;
  let versionName = '';
  let sha256 = '';
  try {
    const fileBuf = fs.readFileSync(filePath);
    sha256 = crypto.createHash('sha256').update(fileBuf).digest('hex');
    const entries = unzipEntries(fileBuf);
    const manifestBuf = entries.get('AndroidManifest.xml');
    if (manifestBuf) {
      const parsed = parseAxmlManifestVersion(manifestBuf);
      versionCode = Number(parsed.versionCode || 0);
      versionName = String(parsed.versionName || '');
    }
  } catch {}
  apkMetaCache = { key, versionCode, versionName, sha256 };
  return apkMetaCache;
}

function getOtaAutoEnabled() {
  return !(state.settings && state.settings.otaAutoUpdateEnabled === false);
}
function getOtaWindowHoursWib() {
  return String((state.settings && state.settings.otaWindowHoursWib) || '15-22').trim() || '15-22';
}

function resolveApkInfo() {
  try {
    if (fs.existsSync(APK_FILE)) {
      const st = fs.statSync(APK_FILE);
      if (st.isFile() && st.size > 0) {
        const mtime = Math.floor(st.mtimeMs || Date.now());
        const meta = readApkMetadata(APK_FILE, st.size, mtime);
        return {
          available: true,
          filePath: APK_FILE,
          filename: path.basename(APK_FILE),
          sizeBytes: st.size,
          updatedAtMillis: mtime,
          versionCode: meta.versionCode,
          versionName: meta.versionName,
          sha256: meta.sha256
        };
      }
    }
    const dir = path.dirname(APK_FILE);
    if (fs.existsSync(dir)) {
      const candidates = fs.readdirSync(dir)
        .filter(f => /\.apk$/i.test(f))
        .map(f => {
          const full = path.join(dir, f);
          try {
            const st = fs.statSync(full);
            return st.isFile() && st.size > 0 ? { full, f, size: st.size, mtime: Math.floor(st.mtimeMs || 0) } : null;
          } catch { return null; }
        })
        .filter(Boolean)
        .sort((a, b) => b.mtime - a.mtime);
      if (candidates.length > 0) {
        const best = candidates[0];
        const meta = readApkMetadata(best.full, best.size, best.mtime);
        return { available: true, filePath: best.full, filename: best.f, sizeBytes: best.size, updatedAtMillis: best.mtime, versionCode: meta.versionCode, versionName: meta.versionName, sha256: meta.sha256 };
      }
    }
  } catch {}
  if (APK_DOWNLOAD_URL && /^https?:\/\//i.test(APK_DOWNLOAD_URL)) {
    return { available: true, externalUrl: APK_DOWNLOAD_URL, filename: 'IFP-SMK-BKC-Ciawi.apk', sizeBytes: 0, updatedAtMillis: 0, versionCode: 0, versionName: '', sha256: '' };
  }
  return { available: false, filename: 'IFP-SMK-BKC-Ciawi.apk', sizeBytes: 0, updatedAtMillis: 0, versionCode: 0, versionName: '', sha256: '' };
}

let ghApkSyncInFlight = null;
function getGithubDirectApkUrl() {
  if (!GITHUB_APK_REPO) return '';
  return 'https://github.com/' + GITHUB_APK_REPO + '/releases/download/latest/' + encodeURIComponent(GITHUB_APK_ASSET);
}
async function syncApkFromGithub(triggerSource, forceDownload) {
  if (!GITHUB_APK_REPO) {
    return { ok: false, updated: false, error: 'Repository GitHub APK belum dikonfigurasi' };
  }
  if (ghApkSyncInFlight) return ghApkSyncInFlight;
  ghApkSyncInFlight = (async () => {
    try {
      const ghHeaders = {
        'User-Agent': 'IFP-SMK-BKC-Server/' + SERVER_VERSION,
        'Accept': 'application/vnd.github+json'
      };
      if (GITHUB_TOKEN) ghHeaders['Authorization'] = 'Bearer ' + GITHUB_TOKEN;

      let dlUrl = '';
      let assetKey = '';
      let isDirectFallback = false;
      let expectedSize = 0;

      // 1) Coba GitHub Releases API dulu (paling hemat kuota untuk deteksi perubahan)
      try {
        let relRes = await fetch(GITHUB_APK_API_BASE + '/repos/' + GITHUB_APK_REPO + '/releases/tags/latest', {
          headers: ghHeaders,
          signal: AbortSignal.timeout(15000)
        });
        if (relRes.status === 404) {
          relRes = await fetch(GITHUB_APK_API_BASE + '/repos/' + GITHUB_APK_REPO + '/releases/latest', {
            headers: ghHeaders,
            signal: AbortSignal.timeout(15000)
          });
        }
        if (relRes.ok) {
          const rel = await relRes.json();
          const assets = Array.isArray(rel && rel.assets) ? rel.assets : [];
          const asset = assets.find(a => String(a && a.name || '').toLowerCase() === GITHUB_APK_ASSET.toLowerCase()) ||
            assets.find(a => /\.apk$/i.test(String(a && a.name || '')));
          if (asset && asset.browser_download_url) {
            dlUrl = String(asset.browser_download_url);
            expectedSize = Number(asset.size || 0);
            assetKey = String(asset.id || '') + ':' + String(asset.updated_at || '') + ':' + String(expectedSize);
          }
        }
      } catch {}

      // 2) Fallback langsung ke URL publik GitHub Release (bebas rate-limit 60/jam API GitHub!)
      if (!dlUrl) {
        const directUrl = getGithubDirectApkUrl();
        try {
          const headRes = await fetch(directUrl, {
            method: 'HEAD',
            headers: { 'User-Agent': 'IFP-SMK-BKC-Server/' + SERVER_VERSION },
            redirect: 'follow',
            signal: AbortSignal.timeout(15000)
          });
          if (headRes.ok) {
            dlUrl = directUrl;
            isDirectFallback = true;
            expectedSize = Number(headRes.headers.get('content-length') || 0);
            const lm = String(headRes.headers.get('last-modified') || headRes.headers.get('etag') || '');
            assetKey = 'direct:' + lm + ':' + String(expectedSize);
          }
        } catch {}
        if (!dlUrl && forceDownload) {
          dlUrl = directUrl;
          isDirectFallback = true;
          assetKey = 'direct-force:' + Date.now();
        }
      }

      if (!dlUrl || !/^https?:\/\//i.test(dlUrl)) {
        return { ok: false, updated: false, error: 'APK belum tersedia di GitHub Release latest. Pastikan proses GitHub Actions Build APK sudah selesai.' };
      }

      const prevInfo = resolveApkInfo();
      const localExists = Boolean(prevInfo.available && prevInfo.sizeBytes > 1024);
      const localSize = localExists ? Number(prevInfo.sizeBytes || 0) : 0;
      const prevSha256 = localExists ? String(prevInfo.sha256 || '') : '';

      // Cek anti-unduh ulang (mendukung perpindahan mulus antara jalur API & Direct HEAD tanpa unduh ulang file 22 MB yang sama)
      const knownKeyMatch = Boolean(
        assetKey && (
          (!isDirectFallback && state.lastGithubApkAssetKey === assetKey) ||
          (isDirectFallback && state.lastGithubApkDirectKey === assetKey) ||
          (isDirectFallback && expectedSize > 0 && localSize === expectedSize && Boolean(state.lastGithubApkAssetKey))
        )
      );
      if (!forceDownload && localExists && knownKeyMatch && (expectedSize <= 0 || localSize === expectedSize)) {
        state.lastGithubApkSyncAt = Date.now();
        if (isDirectFallback && assetKey) state.lastGithubApkDirectKey = assetKey;
        else if (!isDirectFallback && assetKey) state.lastGithubApkAssetKey = assetKey;
        saveState();
        return {
          ok: true,
          updated: false,
          message: 'APK di server sudah versi terbaru dari GitHub (' + fmtApkVerLabel(prevInfo.versionName, prevInfo.versionCode) + ').',
          versionCode: prevInfo.versionCode || 0,
          versionName: prevInfo.versionName || '',
          sizeBytes: prevInfo.sizeBytes || 0,
          updatedAtMillis: prevInfo.updatedAtMillis || 0,
          sha256: prevInfo.sha256 || ''
        };
      }

      const dlHeaders = { 'User-Agent': 'IFP-SMK-BKC-Server/' + SERVER_VERSION };
      if (GITHUB_TOKEN) dlHeaders['Authorization'] = 'Bearer ' + GITHUB_TOKEN;
      const dlRes = await fetch(dlUrl, {
        headers: dlHeaders,
        redirect: 'follow',
        signal: AbortSignal.timeout(90000)
      });
      if (!dlRes.ok) {
        return { ok: false, updated: false, error: 'Gagal mengunduh APK dari GitHub (HTTP ' + dlRes.status + ').' };
      }
      const MAX_APK = 80 * 1024 * 1024;
      const ab = await dlRes.arrayBuffer();
      const buf = Buffer.from(ab);
      if (buf.length < 1024 || buf.length > MAX_APK || buf[0] !== 0x50 || buf[1] !== 0x4b) {
        return { ok: false, updated: false, error: 'File unduhan dari GitHub bukan APK Android yang valid.' };
      }

      const newSha256 = crypto.createHash('sha256').update(buf).digest('hex');
      if (isDirectFallback && assetKey) state.lastGithubApkDirectKey = assetKey;
      else if (!isDirectFallback && assetKey) state.lastGithubApkAssetKey = assetKey;
      state.lastGithubApkSyncAt = Date.now();

      // Anti-spam mutlak: jika sidik jari SHA-256 persis sama dengan file di server, JANGAN kirim notif ulang!
      if (localExists && prevSha256 && newSha256 === prevSha256) {
        if (!state.lastNotifiedApkSha256) state.lastNotifiedApkSha256 = newSha256;
        if (!state.lastNotifiedApkVerCode && prevInfo.versionCode > 0) state.lastNotifiedApkVerCode = prevInfo.versionCode;
        saveState();
        return {
          ok: true,
          updated: false,
          message: 'APK di server sudah sama persis dengan versi terbaru di GitHub (' + fmtApkVerLabel(prevInfo.versionName, prevInfo.versionCode) + ').',
          filename: prevInfo.filename,
          versionCode: prevInfo.versionCode || 0,
          versionName: prevInfo.versionName || '',
          sizeBytes: prevInfo.sizeBytes || 0,
          updatedAtMillis: prevInfo.updatedAtMillis || 0,
          sha256: prevInfo.sha256 || ''
        };
      }

      fs.mkdirSync(path.dirname(APK_FILE), { recursive: true });
      const tmpPath = APK_FILE + '.ghsync.' + Date.now();
      fs.writeFileSync(tmpPath, buf);
      try { if (fs.existsSync(APK_FILE)) fs.unlinkSync(APK_FILE); } catch {}
      fs.renameSync(tmpPath, APK_FILE);
      apkMetaCache = { key: '', versionCode: 0, versionName: '', sha256: '' };
      const info = resolveApkInfo();
      const newVerCode = Number(info.versionCode || 0);
      const alreadyNotified = Boolean(
        (info.sha256 && state.lastNotifiedApkSha256 === info.sha256) ||
        (newVerCode > 0 && state.lastNotifiedApkVerCode === newVerCode && newSha256 === prevSha256)
      );

      const sum = getApkUpdateSummary();
      const verTag = fmtApkVerLabel(info.versionName, info.versionCode);
      let autoOtaSent = false;
      if (!alreadyNotified) {
        state.lastNotifiedApkSha256 = info.sha256 || newSha256;
        if (newVerCode > 0) state.lastNotifiedApkVerCode = newVerCode;
        // Jika ada panel IFP yang tertinggal & Auto-Update aktif, kirim perintah update OTA otomatis 1x!
        if (sum.outdated.length > 0 && getOtaAutoEnabled()) {
          state.otaTriggerId = Math.max(Number(state.otaTriggerId || 0) + 1, Math.floor(Date.now() / 1000));
          autoOtaSent = true;
        }
      }
      saveState();

      if (triggerSource === 'auto' && !alreadyNotified) {
        console.log('[OK] Auto-sync APK baru dari GitHub berhasil:', verTag, (info.sizeBytes / 1048576).toFixed(2), 'MB');
        let msg = '📦 APK IFP Baru Tersedia: ' + verTag + ' (' + (info.sizeBytes / 1048576).toFixed(2) + ' MB)\n' +
          'Sudah masuk ke server CasaOS & siap di menu Unduh APK.';
        if (sum.outdated.length > 0) {
          msg += '\n' + (autoOtaSent ? '🚀 Perintah update otomatis sudah dikirim ke panel (berjalan saat layar terkunci).' : 'ℹ️ Tekan tombol di bawah untuk mengirim perintah update OTA.');
          msg += '\n\n⚠️ Panel IFP Belum Update (' + sum.outdated.length + '/' + sum.total + '):\n' +
            sum.outdated.map((d, idx) => (idx + 1) + '. ' + (d.roomName || d.deviceId) + ' (' + fmtApkVerLabel(d.appVersionName, d.appVersionCode) + ' · ' + (d.online ? 'Online' : 'Offline') + ')').join('\n');
        } else if (sum.total > 0) {
          msg += '\n✅ Semua ' + sum.total + ' panel IFP sudah memakai versi terbaru.';
        }
        const kb = [];
        if (sum.outdated.length > 0) kb.push([{ text: '🚀 Kirim Update ke ' + sum.outdated.length + ' Panel Tertinggal', callback_data: 'cb:ota_all' }]);
        kb.push([{ text: '📦 Cek Status Update APK', callback_data: 'cb:apk_status' }]);
        notifyAdmins(msg, { reply_markup: { inline_keyboard: kb } });
      }
      return {
        ok: true,
        updated: true,
        autoOtaSent,
        outdatedCount: sum.outdated.length,
        message: 'APK baru ' + verTag + ' berhasil ditarik dari GitHub' + (sum.outdated.length > 0 ? (' · ' + sum.outdated.length + ' panel IFP belum update.') : ' & siap di menu Unduh APK!'),
        filename: info.filename,
        versionCode: info.versionCode || 0,
        versionName: info.versionName || '',
        sizeBytes: info.sizeBytes || 0,
        updatedAtMillis: info.updatedAtMillis || 0,
        sha256: info.sha256 || ''
      };
    } catch (e) {
      return { ok: false, updated: false, error: 'Gagal sinkron GitHub: ' + (e && e.message ? e.message : 'jaringan terputus') };
    } finally {
      ghApkSyncInFlight = null;
    }
  })();
  return ghApkSyncInFlight;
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
  'const CACHE="ifp-guru-offline-v2";',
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
  '<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">',
  '<meta name="theme-color" content="#0F172A"><link rel="icon" type="image/svg+xml" href="/icon.svg">',
  '<title>Admin Smart Classroom — IFP SMK Bhakti Kencana Ciawi</title><style>',
  ':root{--canvas:#F4F7FB;--card:#FFFFFF;--border:#E2E8F0;--outline:#CBD5E1;--ink:#0F172A;--muted:#64748B;--primary:#2563EB;--primary-dk:#1D4ED8;--primary-soft:#DBEAFE;--primary-ink:#1E3A8A;--gold:#B47408;--gold-dark:#92400E;--gold-soft:#FEF3C7;--gold-ink:#78350F;--amber:#F59E0B;--red:#DC2626;--red-soft:#FEE2E2;--red-ink:#991B1B;--blue:#2563EB;--blue-soft:#DBEAFE;--blue-ink:#1E3A8A;--indigo:#4F46E5;--indigo-soft:#E0E7FF;--sky:#0284C7;--sky-soft:#E0F2FE;--side:#0B1220;--side-brand:#070D19;--side-border:rgba(148,163,184,.16);--side-txt:#CBD5E1;--pill-bg:#F1F5F9;--radius:16px;--shadow:0 6px 22px rgba(15,23,42,.06);--side-w:268px}',
  '*{box-sizing:border-box;-webkit-tap-highlight-color:transparent;font-family:system-ui,-apple-system,"Segoe UI",Roboto,Helvetica,Arial,sans-serif}',
  'body{margin:0;background:var(--canvas);color:var(--ink);-webkit-font-smoothing:antialiased}',
  'button,input,select{font-family:inherit}',
  '.ic{width:18px;height:18px;flex-shrink:0;display:inline-block;vertical-align:middle}',
  '.ic-sm{width:15px;height:15px;flex-shrink:0;display:inline-block;vertical-align:middle}',
  '.ic-lg{width:22px;height:22px;flex-shrink:0;display:inline-block}',
  '.glass-bg{min-height:100vh;display:flex;align-items:center;justify-content:center;background:radial-gradient(circle at 12% 10%,rgba(37,99,235,.15),transparent 42%),radial-gradient(circle at 88% 84%,rgba(180,116,8,.14),transparent 46%),linear-gradient(160deg,#F8FAFC 0%,#EFF6FF 55%,#F4F7FB 100%);padding:24px 14px 44px}',
  '.wrap{display:flex;min-height:100vh;background:var(--canvas)}',
  '.sb-backdrop{position:fixed;inset:0;background:rgba(11,18,32,.56);backdrop-filter:blur(3px);z-index:40}',
  '.side{width:var(--side-w);background:var(--side);color:var(--side-txt);display:flex;flex-direction:column;flex-shrink:0;position:sticky;top:0;height:100vh;border-right:1px solid var(--side-border);transition:width .24s ease,transform .24s ease;z-index:45;overflow-x:hidden}',
  '.side.collapsed{width:76px}',
  '.side.collapsed .sb-hide{display:none!important}',
  '.side.collapsed .brand{justify-content:center;padding:15px 10px}',
  '.side.collapsed .side-status{padding:10px 8px;display:flex;justify-content:center}',
  '.side.collapsed .nav{padding:12px 10px}',
  '.side.collapsed .nav button{justify-content:center;padding:12px}',
  '.side.collapsed .side-foot button{justify-content:center;padding:12px}',
  '.brand{padding:16px;background:var(--side-brand);border-bottom:1px solid var(--side-border);display:flex;align-items:center;gap:11px;min-height:70px}',
  '.brand img{border-radius:11px;box-shadow:0 4px 12px rgba(37,99,235,.28);flex-shrink:0}',
  '.brand-title{font-weight:800;font-size:15px;color:#F8FAFC;line-height:1.2;white-space:nowrap}',
  '.brand-sub{font-size:11.5px;color:#F59E0B;font-weight:700;margin-top:2px;white-space:nowrap}',
  '.side-status{padding:12px 14px;border-bottom:1px solid var(--side-border)}',
  '.side-status-pill{background:rgba(37,99,235,.15);border:1px solid rgba(59,130,246,.32);border-radius:11px;padding:9px 11px}',
  '.side-status-k{font-size:10px;letter-spacing:.9px;text-transform:uppercase;color:#93C5FD;margin-bottom:3px;font-weight:800}',
  '.side-status-v{font-size:13px;font-weight:700;color:#F8FAFC;display:flex;align-items:center;gap:7px;white-space:nowrap}',
  '.dot{width:8px;height:8px;border-radius:999px;display:inline-block;background:#3B82F6;box-shadow:0 0 0 3px rgba(59,130,246,.28);flex-shrink:0}',
  '.sb-sec{padding:12px 16px 4px;font-size:10.5px;font-weight:800;color:#64748B;text-transform:uppercase;letter-spacing:.9px}',
  '.nav{padding:8px 10px 12px;display:flex;flex-direction:column;gap:4px;flex:1;overflow-y:auto}',
  '.nav button{background:transparent;border:0;color:var(--side-txt);text-align:left;padding:11px 13px;border-radius:12px;cursor:pointer;font-size:13.5px;font-weight:600;display:flex;align-items:center;gap:11px;transition:background .15s,color .15s,transform .08s;min-height:46px;white-space:nowrap}',
  '.nav button svg{width:19px;height:19px;flex-shrink:0;opacity:.88}',
  '.nav button:hover{background:rgba(255,255,255,.08);color:#F8FAFC}',
  '.nav button.active{background:linear-gradient(135deg,#2563EB 0%,#3B82F6 100%);color:#fff;font-weight:800;box-shadow:0 6px 16px rgba(37,99,235,.35)}',
  '.nav button.active svg{opacity:1}',
  '.side-foot{padding:12px 10px;border-top:1px solid var(--side-border)}',
  '.side-foot button{width:100%;background:rgba(220,38,38,.12);border:1px solid rgba(239,68,68,.26);color:#FCA5A5;text-align:left;padding:11px 13px;border-radius:12px;cursor:pointer;font-size:13.5px;font-weight:700;display:flex;align-items:center;gap:10px;min-height:46px;transition:background .15s,color .15s;white-space:nowrap}',
  '.side-foot button:hover{background:#DC2626;color:#fff;border-color:#DC2626}',
  '.main{flex:1;display:flex;flex-direction:column;min-width:0}',
  '.top{background:rgba(255,255,255,.92);backdrop-filter:blur(12px);border-bottom:1px solid var(--border);padding:12px 20px;display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;position:sticky;top:0;z-index:25;box-shadow:0 2px 10px rgba(15,23,42,.04)}',
  '.top-l{display:flex;align-items:center;gap:12px;min-width:0}',
  '.icon-btn{width:42px;height:42px;border-radius:11px;border:1px solid var(--border);background:#fff;color:var(--ink);display:inline-flex;align-items:center;justify-content:center;cursor:pointer;flex-shrink:0;transition:background .15s,border-color .15s}',
  '.icon-btn:hover{background:#F1F5F9;border-color:#CBD5E1}',
  '.top-t{font-size:18px;font-weight:800;color:var(--ink);line-height:1.15}',
  '.top-sub{font-size:12px;color:var(--muted);margin-top:2px;font-weight:500}',
  '.top-acts{display:flex;gap:8px;flex-wrap:wrap;align-items:center}',
  '.sync-pill{display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:999px;background:var(--primary-soft);border:1px solid #BFDBFE;color:var(--primary-ink);font-size:12px;font-weight:800}',
  '.content{padding:20px 22px 40px;max-width:1180px;width:100%;margin:0 auto}',
  '.hero-banner{background:linear-gradient(135deg,#0F172A 0%,#1E3A8A 55%,#2563EB 100%);color:#fff;border-radius:18px;padding:20px 22px;margin-bottom:18px;box-shadow:0 12px 28px rgba(37,99,235,.22);display:flex;align-items:center;justify-content:space-between;gap:16px;flex-wrap:wrap;position:relative;overflow:hidden}',
  '.hero-banner::after{content:"";position:absolute;right:-36px;top:-42px;width:168px;height:168px;border-radius:999px;background:rgba(255,255,255,.07);pointer-events:none}',
  '.hero-kicker{display:inline-flex;align-items:center;gap:6px;background:rgba(245,158,11,.2);border:1px solid rgba(251,191,36,.4);color:#FDE68A;padding:4px 10px;border-radius:999px;font-size:11px;font-weight:800;letter-spacing:.3px}',
  '.hero-h{margin:8px 0 3px;font-size:20px;font-weight:800;line-height:1.25}',
  '.hero-p{margin:0;font-size:13px;color:rgba(226,232,240,.9);line-height:1.45}',
  '.hero-acts{display:flex;gap:8px;flex-wrap:wrap;position:relative;z-index:2}',
  '.grid4{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px;margin-bottom:18px}',
  '.kpi{background:var(--card);border:1px solid var(--border);border-radius:16px;padding:16px;display:flex;align-items:center;gap:14px;box-shadow:var(--shadow);transition:transform .15s,box-shadow .15s;min-height:86px;position:relative;overflow:hidden}',
  '.kpi:hover{transform:translateY(-2px);box-shadow:0 10px 26px rgba(15,23,42,.09)}',
  '.kpi-ic{width:48px;height:48px;border-radius:13px;display:flex;align-items:center;justify-content:center;flex-shrink:0}',
  '.kpi-ic svg{width:24px;height:24px}',
  '.kpi-meta{min-width:0}',
  '.kpi b{font-size:27px;line-height:1.1;display:block;font-weight:800;color:var(--ink);font-variant-numeric:tabular-nums}',
  '.kpi span{font-size:12.5px;font-weight:700;margin-top:3px;display:block;color:var(--muted)}',
  '.c-info .kpi-ic{background:var(--primary-soft);color:var(--primary)}',
  '.c-ok .kpi-ic{background:var(--gold-soft);color:var(--gold)}',
  '.c-warn .kpi-ic{background:var(--indigo-soft);color:var(--indigo)}',
  '.c-err .kpi-ic{background:var(--red-soft);color:var(--red)}',
  '.card{background:var(--card);border-radius:var(--radius);border:1px solid var(--border);margin-bottom:16px;overflow:hidden;box-shadow:var(--shadow)}',
  '.card-accent{height:3px;background:linear-gradient(90deg,var(--primary),#60A5FA)}.card.acc-blue .card-accent{background:linear-gradient(90deg,#2563EB,#0284C7)}.card.acc-amber .card-accent,.card.acc-gold .card-accent{background:linear-gradient(90deg,#B47408,#F59E0B)}.card.acc-red .card-accent{background:linear-gradient(90deg,#DC2626,#F43F5E)}',
  '.card-h{padding:14px 18px;border-bottom:1px solid var(--border);background:#FAFBFD;font-weight:800;font-size:15px;color:var(--ink);display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap}',
  '.card-ht{display:inline-flex;align-items:center;gap:9px}',
  '.h-ic{width:30px;height:30px;border-radius:9px;display:inline-flex;align-items:center;justify-content:center;background:var(--primary-soft);color:var(--primary);flex-shrink:0}',
  '.card.acc-amber .h-ic,.card.acc-gold .h-ic{background:var(--gold-soft);color:var(--gold)}',
  '.card.acc-red .h-ic{background:var(--red-soft);color:var(--red)}',
  '.card.acc-blue .h-ic{background:var(--sky-soft);color:var(--sky)}',
  '.card-b{padding:18px}',
  '.muted{color:var(--muted);font-size:13px;line-height:1.55}',
  '.row{display:flex;gap:9px;flex-wrap:wrap;margin-bottom:12px;align-items:center}',
  'input,select{padding:11px 13px;border:1.5px solid var(--outline);border-radius:11px;font-size:14px;flex:1;min-width:160px;color:var(--ink);background:#fff;outline:none;transition:border-color .15s,box-shadow .15s}',
  'input:focus,select:focus{border-color:var(--primary);box-shadow:0 0 0 3px rgba(37,99,235,.15)}',
  'button.btn,a.btn{display:inline-flex;align-items:center;justify-content:center;gap:7px;padding:10px 15px;border:0;border-radius:11px;cursor:pointer;font-weight:700;font-size:13px;color:#fff;background:var(--primary);min-height:44px;text-decoration:none;white-space:nowrap;transition:background .15s,opacity .15s,transform .08s,box-shadow .15s;box-shadow:0 2px 8px rgba(15,23,42,.08)}',
  'button.btn:hover,a.btn:hover{opacity:.94}button.btn:active,a.btn:active{transform:scale(.98)}button.btn:disabled{opacity:.55;cursor:not-allowed}',
  'button.btn-ok,a.btn-ok{background:var(--primary);box-shadow:0 4px 12px rgba(37,99,235,.24)}button.btn-ok:hover,a.btn-ok:hover{background:var(--primary-dk)}',
  'button.btn-gold,a.btn-gold{background:var(--gold);box-shadow:0 4px 12px rgba(180,116,8,.22)}',
  'button.btn-white,a.btn-white{background:#fff;color:var(--primary-dk);box-shadow:0 4px 12px rgba(15,23,42,.15)}',
  'button.btn-info,a.btn-info{background:var(--sky);box-shadow:0 4px 12px rgba(2,132,199,.22)}',
  'button.btn-err,a.btn-err{background:var(--red);box-shadow:0 4px 12px rgba(220,38,38,.22)}',
  'button.btn-sec,a.btn-sec{background:#475569}',
  'button.btn-out,a.btn-out{background:#fff;color:var(--primary-dk);border:1.5px solid #93C5FD;box-shadow:none}button.btn-out:hover,a.btn-out:hover{background:#EFF6FF}',
  'button.btn-out-red{background:#fff;color:var(--red);border:1.5px solid #FCA5A5;box-shadow:none}button.btn-out-red:hover{background:#FEF2F2}',
  'button.btn-sm,a.btn-sm{padding:7px 12px;min-height:38px;font-size:12px;border-radius:9px}',
  '.chips{display:flex;gap:8px;flex-wrap:wrap;margin:10px 0 14px}',
  '.chip{padding:7px 13px;border-radius:999px;border:1.5px solid var(--border);background:#F8FAFC;color:var(--ink);font-size:12.5px;font-weight:700;cursor:pointer;min-height:38px;transition:all .15s}',
  '.chip:hover{border-color:#93C5FD;background:#EFF6FF}',
  '.chip.active{background:var(--primary);border-color:var(--primary);color:#fff;box-shadow:0 3px 10px rgba(37,99,235,.22)}',
  '.list-item{display:flex;justify-content:space-between;align-items:center;gap:12px;padding:12px 10px;border-bottom:1px solid #EEF2F7;border-radius:10px;flex-wrap:wrap;transition:background .12s}',
  '.list-item:hover{background:#F8FAFC}',
  '.list-item:last-child{border-bottom:0}',
  '.item-title{font-weight:800;font-size:14.5px;color:var(--ink)}',
  '.item-sub{font-size:12px;color:var(--muted);font-family:ui-monospace,SFMono-Regular,Menlo,monospace;margin-top:3px}',
  '.item-acts{display:flex;gap:6px;flex-wrap:wrap;align-items:center}',
  '.badge{display:inline-flex;align-items:center;gap:5px;padding:4px 10px;border-radius:999px;font-size:11.5px;font-weight:800;border:1px solid transparent}',
  '.b-gold{background:var(--gold-soft);color:var(--gold-ink);border-color:#FCD34D}',
  '.b-blue{background:var(--primary-soft);color:var(--primary-ink);border-color:#93C5FD}',
  '.b-red{background:var(--red-soft);color:var(--red-ink);border-color:#FCA5A5}',
  '.b-neu{background:var(--pill-bg);color:#334155;border-color:var(--border)}',
  '.sw-wrap{display:inline-flex;align-items:center;gap:8px;padding:4px 10px 4px 12px;border-radius:999px;border:1.5px solid var(--border);background:#F8FAFC;cursor:pointer;user-select:none;min-height:38px;transition:all .15s}',
  '.sw-wrap.is-on{background:#EFF6FF;border-color:#93C5FD}',
  '.sw-lbl{font-size:11.5px;font-weight:800;letter-spacing:.25px;color:#475569;white-space:nowrap}',
  '.sw-wrap.is-on .sw-lbl{color:var(--primary-dk)}',
  '.sw{position:relative;display:inline-block;width:44px;height:24px;flex-shrink:0}',
  '.sw input{opacity:0;width:0;height:0;min-width:0;padding:0;margin:0;position:absolute}',
  '.sw-slider{position:absolute;inset:0;background:#CBD5E1;border-radius:999px;transition:.2s;box-shadow:inset 0 1px 3px rgba(15,23,42,.18)}',
  '.sw-slider:before{content:"";position:absolute;height:18px;width:18px;left:3px;top:3px;background:#fff;border-radius:50%;transition:.2s;box-shadow:0 1px 4px rgba(15,23,42,.25)}',
  '.sw input:checked+.sw-slider{background:var(--primary)}',
  '.sw input:checked+.sw-slider:before{transform:translateX(20px)}',
  '.sw input:disabled+.sw-slider{opacity:.6}',
  '.msg{padding:12px 14px;border-radius:12px;margin-bottom:12px;background:var(--gold-soft);color:var(--gold-ink);border:1px solid #FCD34D;font-size:13px;font-weight:600;line-height:1.55}',
  '.msg-blue{background:#EFF6FF;color:var(--primary-ink);border-color:#BFDBFE}',
  '.imp-box{display:flex;gap:10px;flex-wrap:wrap;align-items:center;padding:13px 14px;background:#F8FAFC;border:1.5px dashed #93C5FD;border-radius:12px;margin-bottom:12px}',
  '.totp-val{font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:30px;font-weight:900;letter-spacing:6px;color:var(--ink)}',
  '.apk-bar{background:var(--side);color:#E2E8F0;border-bottom:1px solid var(--side-border);padding:10px 20px;display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap}',
  '.login-card{width:100%;max-width:450px;background:#fff;border-radius:22px;border:1px solid var(--border);padding:26px 24px;box-shadow:0 22px 52px rgba(15,23,42,.1)}',
  '.seg{display:flex;gap:6px;margin-bottom:18px;background:#F1F5F9;padding:4px;border-radius:12px;border:1px solid var(--border)}',
  '.seg a,.seg span{flex:1;text-align:center;text-decoration:none;padding:9px 10px;border-radius:9px;font-weight:800;font-size:13px}',
  '.seg .on{background:var(--primary);color:#fff;box-shadow:0 3px 10px rgba(37,99,235,.24)}',
  '.seg .off{color:var(--muted)}',
  '.mob-bar{display:none}',
  '.mob-close{display:none}',
  '.hide{display:none!important}',
  'table{width:100%;border-collapse:collapse;font-size:13px}th,td{padding:11px 10px;border-bottom:1px solid #EEF2F7;text-align:left}th{color:var(--muted);font-size:11.5px;font-weight:800;text-transform:uppercase;letter-spacing:.45px;background:#F8FAFC}tbody tr:hover{background:#F8FAFC}',
  '@media(max-width:960px){.grid4{grid-template-columns:repeat(2,minmax(0,1fr))}}',
  '@media(max-width:860px){.side{position:fixed;top:0;bottom:0;left:0;transform:translateX(-100%);width:276px!important;box-shadow:0 20px 50px rgba(0,0,0,.45)}.side.open{transform:translateX(0)}.side.collapsed .sb-hide{display:block!important}.mob-close{display:inline-flex;margin-left:auto}.content{padding:14px 12px 92px}.mob-bar{display:flex;position:fixed;left:0;right:0;bottom:0;background:rgba(255,255,255,.96);backdrop-filter:blur(12px);border-top:1px solid var(--border);z-index:30;padding:6px 4px calc(6px + env(safe-area-inset-bottom));justify-content:space-around;box-shadow:0 -4px 16px rgba(15,23,42,.06)}.mob-bar button{background:none;border:0;flex:1;display:flex;flex-direction:column;align-items:center;gap:3px;padding:6px 2px;border-radius:10px;color:var(--muted);font-size:10.5px;font-weight:700;cursor:pointer}.mob-bar button svg{width:20px;height:20px}.mob-bar button.active{background:var(--primary-soft);color:var(--primary-dk);font-weight:800}}',
  '.modal-bg{position:fixed;inset:0;background:rgba(15,23,42,.62);backdrop-filter:blur(3px);z-index:80;display:flex;align-items:center;justify-content:center;padding:14px;overflow-y:auto}',
  '.modal-box{background:var(--card);border-radius:18px;border:1px solid var(--border);border-top:4px solid var(--primary);max-width:900px;width:100%;max-height:92vh;display:flex;flex-direction:column;overflow:hidden;box-shadow:0 24px 60px rgba(15,23,42,.3)}',
  '.modal-h{padding:15px 18px;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;background:#FAFBFD}',
  '.modal-b{padding:16px 18px;overflow-y:auto;flex:1;background:var(--canvas)}',
  '.modal-f{padding:12px 18px;border-top:1px solid var(--border);display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;background:#fff}',
  '.card-edit-row{display:flex;gap:8px;align-items:center;flex-wrap:wrap;padding:9px 11px;background:#fff;border:1px solid var(--border);border-radius:11px;margin-bottom:8px}',
  '.card-grid{display:flex;flex-wrap:wrap;gap:12px;justify-content:center;padding:8px 0}',
  '.id-card{width:85.6mm;height:54mm;background:#FFFFFF;border:1px solid #CBD5E1;border-radius:3.2mm;overflow:hidden;display:flex;flex-direction:column;position:relative;box-shadow:0 4px 14px rgba(15,23,42,.14);-webkit-print-color-adjust:exact;print-color-adjust:exact;flex-shrink:0;page-break-inside:avoid;break-inside:avoid}',
  '.id-hdr{background:#0F172A;color:#fff;padding:2.3mm 3.2mm;display:flex;align-items:center;justify-content:space-between;gap:2mm;border-bottom:0.9mm solid #2563EB}',
  '.id-hdr-l{display:flex;align-items:center;gap:2.2mm;min-width:0}',
  '.id-hdr-l img{width:7.2mm;height:7.2mm;border-radius:1.6mm;border:0.35mm solid #F59E0B;flex-shrink:0}',
  '.id-school{font-size:2.75mm;font-weight:800;letter-spacing:.25px;color:#F8FAFC;line-height:1.12;white-space:nowrap}',
  '.id-sub{font-size:2.05mm;color:#FDE68A;opacity:.95;line-height:1.15}',
  '.id-tag{background:#2563EB;color:#fff;font-size:1.9mm;font-weight:800;padding:0.8mm 1.8mm;border-radius:1.2mm;letter-spacing:.3px;white-space:nowrap;border:0.25mm solid #93C5FD}',
  '.id-body{flex:1;display:flex;align-items:stretch;justify-content:space-between;padding:2.6mm 3.2mm 2.2mm;gap:2.5mm;background:linear-gradient(135deg,#FFFFFF 0%,#F8FAFC 100%)}',
  '.id-left{flex:1;min-width:0;display:flex;flex-direction:column;justify-content:space-between}',
  '.id-lbl{font-size:1.85mm;font-weight:800;text-transform:uppercase;letter-spacing:.4px;color:#2563EB}',
  '.id-name{font-size:3.65mm;font-weight:800;color:#0F172A;line-height:1.15;overflow:hidden;text-overflow:ellipsis;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical}',
  '.id-user{font-size:2.35mm;color:#475569;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-weight:700;margin-top:0.4mm}',
  '.id-tok-box{background:#EFF6FF;border:0.45mm solid #2563EB;border-radius:1.8mm;padding:1.4mm 2.2mm;margin-top:1.4mm}',
  '.id-tok-k{font-size:1.75mm;font-weight:800;color:#1E3A8A;letter-spacing:.35px;text-transform:uppercase}',
  '.id-tok-v{font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:4.6mm;font-weight:900;letter-spacing:1.1mm;color:#0F172A;line-height:1.15;margin-top:0.3mm}',
  '.id-tok-v.empty{font-size:2.4mm;letter-spacing:.2px;color:#92400E;font-weight:700}',
  '.id-foot{font-size:1.8mm;color:#64748B;line-height:1.25;margin-top:1mm}',
  '.id-right{width:21mm;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:1mm;border-left:0.3mm dashed #CBD5E1;padding-left:2.2mm;flex-shrink:0}',
  '.id-qr{width:17.5mm;height:17.5mm;background:#fff;padding:0.9mm;border:0.35mm solid #CBD5E1;border-radius:1.4mm;display:flex;align-items:center;justify-content:center}',
  '.id-qr svg{width:100%;height:100%;display:block}',
  '.id-qr-cap{font-size:1.75mm;font-weight:800;color:#2563EB;text-align:center;line-height:1.15}',
  '.id-stripe{height:1.2mm;background:linear-gradient(90deg,#2563EB 0%,#F59E0B 55%,#DC2626 100%)}',
  '#printSheet{display:none}',
  '@media print{body.printing-cards>*:not(#printSheet){display:none!important}body.printing-cards{background:#fff!important;margin:0!important;padding:0!important}body.printing-cards #printSheet{display:block!important}.print-a4-grid{display:grid;grid-template-columns:repeat(2,85.6mm);gap:6mm 8mm;justify-content:center;padding:8mm 0}.print-a4-grid .id-card{box-shadow:none;outline:0.25mm dashed #94A3B8;outline-offset:1.2mm}.print-cr80 .id-card{box-shadow:none;border-radius:0;border:0;page-break-after:always;break-after:page}.print-cr80 .id-card:last-child{page-break-after:auto;break-after:auto}}',
  '</style><style id="printPageStyle"></style></head><body>',
  '<div id="topApkBar" class="apk-bar"><div style="display:flex;align-items:center;gap:11px"><img src="/icon.svg" alt="SMK BKC" width="38" height="38" style="border-radius:10px;display:block;flex-shrink:0"><div><div style="font-weight:800;font-size:14px;color:#fff">IFP SMK BKC Ciawi</div><div style="font-size:11.5px;color:#FDE68A;font-weight:600">Smart Classroom Admin · SMK Bhakti Kencana Ciawi</div></div></div><a class="btn btn-ok btn-sm" href="/download/apk"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/></svg>Unduh Aplikasi APK</a></div>',
  '<div id="loginWrap" class="glass-bg"><div id="loginBox" class="login-card">',
  '<div style="display:flex;align-items:center;gap:13px;margin-bottom:16px"><img src="/icon.svg" alt="SMK BKC" width="54" height="54" style="border-radius:14px;display:block;box-shadow:0 6px 18px rgba(37,99,235,.22)"><div><h2 style="margin:0;font-size:19px;font-weight:800;color:var(--ink)">Admin Smart Classroom</h2><div style="color:var(--gold);font-weight:700;font-size:12.5px;margin-top:2px">SMK Bhakti Kencana Ciawi · v' + SERVER_VERSION + '</div></div></div>',
  '<div class="seg"><a class="off" href="/guru">Portal Guru</a><span class="on">Admin Sekolah</span></div>',
  '<div id="tgLoginPanel" style="background:#EFF6FF;border:1px solid #BFDBFE;border-radius:14px;padding:14px;margin-bottom:12px">',
  '<div style="display:flex;align-items:center;gap:8px;font-weight:800;font-size:14px;color:var(--primary-ink);margin-bottom:4px"><svg class="ic" viewBox="0 0 24 24" fill="currentColor"><path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z"/></svg>Masuk Cepat via Bot Telegram Admin</div>',
  '<div id="tgLoginHint" class="muted" style="font-size:12px;margin-bottom:10px;color:#334155">Tanpa ketik token panjang: tekan tombol di bawah atau ketik <b>/login</b> di Bot Telegram untuk kode 6 digit & link 1-klik.</div>',
  '<button type="button" class="btn btn-info" style="width:100%;margin-bottom:10px" id="reqOtpBtn"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z"/></svg>Kirim Kode OTP ke Telegram Admin</button>',
  '<div class="row" style="margin-bottom:0"><input id="otpIn" type="text" inputmode="numeric" maxlength="6" placeholder="Kode OTP 6 digit dari Telegram" autocomplete="one-time-code"><button type="button" class="btn btn-ok" id="otpLoginBtn">Masuk OTP</button></div>',
  '</div>',
  '<label style="display:flex;align-items:center;gap:8px;font-size:13px;color:var(--muted);margin:0 0 12px;cursor:pointer;font-weight:600"><input id="admRemember" type="checkbox" checked style="width:18px;height:18px;flex:0 0 auto;min-width:18px;accent-color:var(--primary)">Ingat saya di perangkat ini (30 hari · aman)</label>',
  '<details id="tokFallbackBox" style="border:1.5px dashed var(--outline);border-radius:12px;padding:10px 12px;background:#F8FAFC"><summary style="cursor:pointer;font-weight:700;font-size:13px;color:#475569">Cadangan: Masuk dengan API Token Sekolah</summary>',
  '<div style="margin-top:10px"><div class="row" style="margin-bottom:8px"><input id="tokIn" type="password" placeholder="Tempel API Token Sekolah" autocomplete="current-password"><button type="button" class="btn btn-sec btn-sm" id="toggleTokBtn">Lihat</button></div>',
  '<button type="button" class="btn btn-ok" style="width:100%;min-height:44px;font-size:14px" id="loginBtn">Masuk dengan API Token</button></div></details>',
  '<p id="loginErr" style="color:var(--red);font-size:13px;font-weight:700;margin:10px 0 0;text-align:center"></p></div></div>',
  '<div id="appBox" class="wrap hide">',
  '<div id="sbBackdrop" class="sb-backdrop hide"></div>',
  '<aside id="adminSide" class="side"><div class="brand"><img src="/icon.svg" alt="SMK BKC" width="38" height="38" style="display:block"><div class="sb-hide"><div class="brand-title">IFP SMK BKC</div><div class="brand-sub">Ciawi · Smart Admin</div></div><button type="button" id="sideCloseMobBtn" class="icon-btn mob-close" style="background:rgba(255,255,255,.08);border-color:rgba(255,255,255,.15);color:#fff;width:36px;height:36px" aria-label="Tutup Menu"><svg class="ic" viewBox="0 0 24 24" fill="currentColor"><path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg></button></div>',
  '<div class="side-status"><div class="side-status-pill"><div class="side-status-k sb-hide">SERVER CASAOS</div><div class="side-status-v"><span class="dot"></span><span id="sideSyncTxt" class="sb-hide">v' + SERVER_VERSION + ' · Aktif</span></div></div></div>',
  '<div class="sb-sec sb-hide">Menu Utama</div>',
  '<div class="nav">',
  '<button data-tab="dash" class="active" title="Dashboard"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M3 13h8V3H3v10zm0 8h8v-6H3v6zm10 0h8V11h-8v10zm0-18v6h8V3h-8z"/></svg><span class="sb-hide">Dashboard</span></button>',
  '<button data-tab="classes" title="Data Kelas"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M18 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM6 4h5v8l-2.5-1.5L6 12V4z"/></svg><span class="sb-hide">Data Kelas</span></button>',
  '<button data-tab="teachers" title="Guru & Token"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg><span class="sb-hide">Guru & Token</span></button>',
  '<button data-tab="devices" title="Panel IFP"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"/></svg><span class="sb-hide">Panel IFP</span></button>',
  '<button data-tab="apk" title="Unduh & APK"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/></svg><span class="sb-hide">Unduh & APK</span></button>',
  '<button data-tab="support" title="Pesan Guru"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z"/></svg><span class="sb-hide">Pesan Guru</span></button>',
  '<button data-tab="settings" title="Server & Bot"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M19.14 12.94c.04-.31.06-.63.06-.94s-.02-.63-.06-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.04.31-.06.63-.06.94s.02.63.06.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z"/></svg><span class="sb-hide">Server & Bot</span></button>',
  '</div><div class="side-foot"><button id="sideLogoutBtn" title="Keluar Dashboard"><svg width="19" height="19" viewBox="0 0 24 24" fill="currentColor"><path d="M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z"/></svg><span class="sb-hide">Keluar Dashboard</span></button></div></aside>',
  '<div class="main"><header class="top"><div class="top-l"><button type="button" id="sideToggleBtn" class="icon-btn" title="Lipat / Buka Sidebar"><svg class="ic" viewBox="0 0 24 24" fill="currentColor"><path d="M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z"/></svg></button><div><div id="pageTitle" class="top-t">Dashboard</div><div id="pageSub" class="top-sub">Smart Classroom Admin · Sinkron 2 arah otomatis dengan Panel IFP 75"</div></div></div>',
  '<div class="top-acts"><span class="sync-pill" id="liveSyncPill">● Live Sync</span><button class="btn btn-info btn-sm" id="topSyncGhBtn"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M12 4V1L8 5l4 4V6c3.31 0 6 2.69 6 6 0 1.01-.25 1.97-.7 2.8l1.46 1.46A7.93 7.93 0 0 0 20 12c0-4.42-3.58-8-8-8zm0 14c-3.31 0-6-2.69-6-6 0-1.01.25-1.97.7-2.8L5.24 7.74A7.93 7.93 0 0 0 4 12c0 4.42 3.58 8 8 8v3l4-4-4-4v3z"/></svg>Tarik APK GitHub</button><a class="btn btn-ok btn-sm" href="/download/apk"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/></svg>Unduh APK</a><button class="btn btn-out btn-sm" id="refreshBtn"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"/></svg>Refresh</button><button class="btn btn-err btn-sm" id="logoutBtn"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z"/></svg>Keluar</button></div></header>',
  '<main class="content"><div id="flash" class="msg hide"></div>',
  '<section id="tab-dash">',
  '<div class="hero-banner"><div><span class="hero-kicker"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z"/></svg>SMK Bhakti Kencana Ciawi · Smart Classroom</span><h2 class="hero-h">Pusat Kendali Panel IFP 75" & Akun Guru</h2><p class="hero-p">Kelola kelas, kartu RFID 125 kHz, token guru, update OTA GitHub, dan distribusi APK sekolah dalam 1 layar modern.</p></div><div class="hero-acts"><button type="button" class="btn btn-white btn-sm" id="heroPairBtn"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M3 11h8V3H3v8zm2-6h4v4H5V5zm8-2v8h8V3h-8zm6 6h-4V5h4v4zM3 21h8v-8H3v8zm2-6h4v4H5v-4zm13 2h-2v2h2v-2zm0-4h-2v2h2v-2zm2 2h-2v2h2v-2zm-4 0h-2v2h2v-2zm2 4h-2v2h2v-2zm2-2h-2v2h2v-2z"/></svg>QR Pairing APK</button><a class="btn btn-gold btn-sm" href="/guru" target="_blank"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z"/></svg>Buka Portal Guru</a></div></div>',
  '<div class="grid4">',
  '<div class="kpi c-info"><div class="kpi-ic"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M18 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM6 4h5v8l-2.5-1.5L6 12V4z"/></svg></div><div class="kpi-meta"><b id="kClasses">0</b><span>Total Kelas</span></div></div>',
  '<div class="kpi c-ok"><div class="kpi-ic"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 17c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm6-9h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6h1.9c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2z"/></svg></div><div class="kpi-meta"><b id="kOpen">0</b><span>Panel Terbuka</span></div></div>',
  '<div class="kpi c-warn"><div class="kpi-ic"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg></div><div class="kpi-meta"><b id="kTeachers">0</b><span>Guru Aktif</span></div></div>',
  '<div class="kpi c-err"><div class="kpi-ic"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"/></svg></div><div class="kpi-meta"><b id="kPanels">0</b><span>Panel Terdaftar</span></div></div></div>',
  '<div class="card acc-red"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M12 2L1 21h22L12 2zm1 14h-2v-2h2v2zm0-4h-2V8h2v4z"/></svg></span>Aksi Darurat & Token Berjangka</span><span class="badge b-red">Kontrol Cepat</span></div><div class="card-b">',
  '<div class="muted">Buat token darurat sementara untuk guru pengganti/tamu (otomatis hangus setelah masa berlaku habis), atau kunci semua panel kelas sekaligus.</div>',
  '<div class="chips" id="emDurChips"><button type="button" class="chip" data-min="30">30 mnt</button><button type="button" class="chip" data-min="60">1 jam</button><button type="button" class="chip active" data-min="120">2 jam</button><button type="button" class="chip" data-min="240">4 jam</button><button type="button" class="chip" data-min="1440">1 hari</button><button type="button" class="chip" data-min="10080">7 hari</button></div>',
  '<div id="dashEmBox" class="msg hide"><div id="dashEmTxt" style="white-space:pre-line;margin-bottom:8px"></div><div class="row" style="margin:0"><button class="btn btn-info btn-sm" id="copyDashEmBtn">Salin Token Darurat</button><button class="btn btn-sec btn-sm" id="closeDashEmBtn">Tutup</button></div></div>',
  '<div class="row" style="margin-bottom:0"><button class="btn btn-ok" style="flex:1" id="dashEmBtn"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M12.65 10A5.99 5.99 0 0 0 7 6c-3.31 0-6 2.69-6 6s2.69 6 6 6a5.99 5.99 0 0 0 5.65-4H17v4h4v-4h2v-4H12.65zM7 14c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z"/></svg>Buat Token Darurat</button><button class="btn btn-out-red" style="flex:1" id="dashLockAllBtn"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"/></svg>Kunci Semua Panel</button></div></div></div>',
  '<div class="card"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm0 10.99h7c-.53 4.12-3.28 7.79-7 8.94V12H5V6.3l7-3.11v8.8z"/></svg></span>Token Dinamis Panel IFP (TOTP Offline)</span><div class="item-acts"><span id="dashBotBadge" class="badge b-neu">Bot: Cek...</span><button class="btn btn-out btn-sm" id="toggleDashTotpBtn">Tampilkan</button></div></div><div class="card-b"><div style="display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap"><strong id="dashTotpCode" class="totp-val">• • • • • •</strong><span id="dashTotpInfo" class="muted">Berlaku di semua panel kelas (tetap aktif meski Wi-Fi putus).</span></div></div></div>',
  '<div class="card acc-amber"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M18 11v2h4v-2h-4zm-2 6.61c.96.71 2.21 1.65 3.2 2.39.4-.53.8-1.07 1.2-1.6-.99-.74-2.24-1.68-3.2-2.4-.4.54-.8 1.08-1.2 1.61zM20.4 5.6c-.4-.53-.8-1.07-1.2-1.6-.99.74-2.24 1.68-3.2 2.4.4.53.8 1.07 1.2 1.6.96-.72 2.21-1.65 3.2-2.4zM4 9c-1.1 0-2 .9-2 2v2c0 1.1.9 2 2 2h1v4h2v-4h1l5 3V6L8 9H4z"/></svg></span>Pengumuman Layar Kunci IFP 75"</span></div><div class="card-b"><div class="row" style="margin-bottom:0"><input id="annIn" placeholder="Info sekolah yang tampil di semua layar kunci IFP..."><button class="btn btn-ok" id="saveAnnBtn">Simpan Info</button></div></div></div>',
  '<div class="card acc-blue"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"/></svg></span>Status Panel Kelas &amp; Saklar ON/OFF (CasaOS Live)</span><div class="item-acts"><button class="btn btn-ok btn-sm" id="dashGuardAllOnBtn">Saklar Semua ON</button><button class="btn btn-sec btn-sm" id="dashGuardAllOffBtn">Saklar Semua OFF</button><button class="btn btn-out btn-sm" id="goDevicesBtn">Kelola Semua</button></div></div><div class="card-b" id="dashRows"></div></div>',
  '<div id="pairCard" class="card acc-amber"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M3 11h8V3H3v8zm2-6h4v4H5V5zm8-2v8h8V3h-8zm6 6h-4V5h4v4zM3 21h8v-8H3v8zm2-6h4v4H5v-4zm13 2h-2v2h2v-2zm0-4h-2v2h2v-2zm2 2h-2v2h2v-2zm-4 0h-2v2h2v-2zm2 4h-2v2h2v-2zm2-2h-2v2h2v-2z"/></svg></span>Hubungkan APK Panel IFP (QR 1-Detik / Kode 6 Digit)</span><span id="pairStatusBadge" class="badge b-neu">Belum Aktif</span></div><div class="card-b">',
  '<div class="muted" style="margin-bottom:10px">Agar APK langsung sinkron daftar guru, kelas, dan token tanpa ketik API Token panjang: tekan tombol di bawah lalu <b>Scan QR</b> dari APK (atau ketik 6 angka / ketik <b>/pair</b> di Bot Telegram).</div>',
  '<div id="pairCodeBox" class="msg msg-blue hide" style="display:flex;align-items:center;justify-content:space-between;gap:14px;flex-wrap:wrap"><div style="display:flex;align-items:center;gap:14px;flex-wrap:wrap"><div id="pairQrWrap" style="width:116px;height:116px;background:#fff;padding:6px;border:2px solid var(--primary);border-radius:12px;flex-shrink:0"></div><div><div style="font-size:11px;font-weight:800;color:var(--primary-ink);text-transform:uppercase;letter-spacing:.4px">Scan QR ini dari APK atau ketik 6 angka:</div><strong id="pairCodeVal" class="totp-val">- - - - - -</strong><div id="pairCodeMeta" class="muted" style="margin-top:2px"></div></div></div><div class="item-acts"><button type="button" class="btn btn-info btn-sm" id="copyPairCodeBtn">Salin Kode</button><button type="button" class="btn btn-out-red btn-sm" id="revokePairCodeBtn">Batalkan</button></div></div>',
  '<div class="row" style="margin-bottom:0"><button type="button" class="btn btn-ok" id="genPairCodeBtn">Buat QR & Kode Pairing 6 Digit (10 Menit)</button></div></div></div>',
  '<div class="card"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/></svg></span>APK Panel IFP & Auto-Sinkron GitHub</span><span id="dashApkBadge" class="badge b-neu">Memeriksa...</span></div><div class="card-b"><div id="dashOutdatedBox" class="msg hide" style="margin-bottom:10px"></div><div class="row" style="margin-bottom:0"><a class="btn btn-ok" href="/download/apk">Unduh APK</a><button class="btn btn-info" id="dashSyncGhBtn">Tarik APK dari GitHub</button><button class="btn btn-out" id="goApkTabBtn">Buka Menu Unduh & APK</button></div></div></div>',
  '</section>',
  '<section id="tab-classes" class="hide">',
  '<div class="card"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M18 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM6 4h5v8l-2.5-1.5L6 12V4z"/></svg></span>Tambah / Impor Identitas Kelas</span><a class="btn btn-info btn-sm" href="/api/classes/template.csv">Unduh Template (.csv)</a></div><div class="card-b">',
  '<div class="muted" style="margin-bottom:10px">Kelas yang ditambahkan di sini <b>otomatis sinkron 2 arah</b> ke semua APK Panel IFP & Portal Guru.</div>',
  '<div class="row"><input id="clsName" placeholder="Masukkan nama kelas atau ruangan"><button class="btn btn-ok" id="addClsBtn">+ Tambah Kelas</button></div>',
  '<div class="imp-box"><input id="clsImportFile" type="file" accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"><button class="btn btn-info" id="importClsBtn">Import Excel Kelas (.xlsx / .csv)</button></div></div></div>',
  '<div class="card acc-blue"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6zm16-4H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z"/></svg></span><span id="clsCountHdr">Daftar Kelas (0)</span></span></div><div class="card-b" id="clsRows"></div></div>',
  '</section>',
  '<section id="tab-teachers" class="hide">',
  '<div class="card"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg></span>Daftar Guru & Token (Sinkron APK & Portal Guru)</span><div class="item-acts"><button class="btn btn-ok btn-sm" id="goPairFromTeachersBtn">Hubungkan APK (QR)</button><a class="btn btn-gold btn-sm" href="/guru" target="_blank">Buka Portal Guru</a><button class="btn btn-out btn-sm" id="copyGuruLinkBtn">Salin Link Guru</button></div></div><div class="card-b">',
  '<div class="msg msg-blue">Akun guru di sini langsung bisa dipakai untuk <b>Tap Kartu RFID 125 kHz</b> di panel IFP (jalan online & offline), <b>Portal Guru (/guru)</b>, maupun <b>Keypad 6 Digit</b>. Import Excel/CSV dari mesin absensi otomatis mengenali kolom <b>UID RFID / No Kartu</b> tanpa mengubah token guru yang sudah ada.</div>',
  '<div class="imp-box"><input id="tImportFile" type="file" accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"><button class="btn btn-info" id="importTBtn">Import Excel Guru & RFID (.xlsx / .csv)</button><a class="btn btn-sec btn-sm" href="/api/teachers/template.csv">Template (.csv)</a></div>',
  '<div class="row"><input id="tName" placeholder="Nama Guru"><input id="tUser" placeholder="Username (opsional, otomatis)"><input id="tTok" placeholder="Token 6 digit (kosong=acak)" maxlength="6"><input id="tRfid" placeholder="UID Kartu RFID 125 kHz (opsional · bisa tap USB Reader)"><input id="tTg" placeholder="ID Telegram (opsional)"><select id="tDur"><option value="0">Guru Tetap</option><option value="30">Darurat 30 mnt</option><option value="60">Darurat 1 jam</option><option value="120">Darurat 2 jam</option><option value="240">Darurat 4 jam</option><option value="1440">Darurat 1 hari</option><option value="10080">Darurat 7 hari</option></select><button class="btn btn-ok" id="addTBtn">Simpan / Buat Token</button></div>',
  '<div id="credWrap" class="msg hide"><div id="credBox" style="white-space:pre-line;margin-bottom:8px"></div><div class="row" style="margin:0"><button class="btn btn-info btn-sm" id="copyCredsBtn">Salin Daftar Akun (WhatsApp)</button><button class="btn btn-ok btn-sm" id="printCredsBtn">Cetak Kartu Akses PDF (ID Card)</button></div></div></div></div>',
  '<div class="card acc-amber"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M20 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 14H4V6h16v12zM6 10h2v2H6zm0 4h8v2H6zm10 0h2v2h-2zm-6-4h8v2h-8z"/></svg></span><span id="tCountHdr">Guru Terdaftar (0)</span></span><div class="item-acts"><button class="btn btn-out btn-sm" id="toggleAllTokBtn">Tampilkan Semua Token</button><button class="btn btn-info btn-sm" id="copyAllTeachersBtn">Salin Semua (WA)</button><button class="btn btn-sec btn-sm" id="exportTeachersCsvBtn">Unduh CSV</button><button class="btn btn-ok btn-sm" id="printAllCardsBtn">Cetak Semua Kartu PDF</button></div></div><div class="card-b" id="tRows"></div></div>',
  '</section>',
  '<section id="tab-devices" class="hide"><div class="card acc-blue"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"/></svg></span>Kontrol Jarak Jauh &amp; Saklar ON/OFF Panel IFP</span><div class="item-acts"><button class="btn btn-ok btn-sm" id="devGuardAllOnBtn">Saklar Semua ON</button><button class="btn btn-sec btn-sm" id="devGuardAllOffBtn">Saklar Semua OFF</button><button class="btn btn-err btn-sm" id="lockAllBtn">Kunci Semua Panel</button></div></div><div class="card-b" id="devRows"></div></div></section>',
  '<section id="tab-apk" class="hide">',
  '<div class="card acc-amber"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/></svg></span>Unduh APK Panel IFP & Sinkron Otomatis GitHub</span><span id="apkStatusBadge" class="badge b-neu">Memeriksa...</span></div><div class="card-b">',
  '<div class="msg msg-blue"><b>Otomatis & Anti-Spam dari GitHub:</b> Server CasaOS mengecek APK baru tiap <b>1 jam</b>. Notifikasi & perintah update otomatis hanya dikirim <b>sekali</b> jika file APK benar-benar berubah (sidik jari SHA-256 berbeda). Klik <b>Tarik APK Terbaru dari GitHub</b> jika ingin cek langsung sekarang.</div>',
  '<div class="row"><a class="btn btn-ok" href="/download/apk">Unduh APK Panel IFP</a><button class="btn btn-info" id="syncGhApkBtn">Tarik APK Terbaru dari GitHub</button><button class="btn btn-sec" id="copyApkTabBtn">Salin Link Unduh</button><button class="btn btn-out" id="otaTriggerAllBtn">Update Semua Panel IFP Sekarang</button></div>',
  '<div id="otaHintTxt" class="muted">Memeriksa status sinkronisasi GitHub...</div></div></div>',
  '<div class="card acc-red"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-2h2v2zm0-4h-2V7h2v6z"/></svg></span><span id="apkOutdatedHdr">Status Update APK per Panel IFP</span></span><span id="apkOutdatedBadge" class="badge b-neu">Memeriksa...</span></div><div class="card-b" id="apkOutdatedRows"></div></div>',
  '<div class="card acc-blue"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3a4.237 4.237 0 0 0-6 0zm-4-4l2 2a7.074 7.074 0 0 1 10 0l2-2C15.14 9.14 8.87 9.14 5 13z"/></svg></span>Pasang Massal Kiosk 1-Wi-Fi (Hisense 75WM61FE · Android 13)</span><span class="badge b-gold">Batch Wi-Fi · Wireless Pairing · USB</span></div><div class="card-b">',
  '<div class="msg msg-blue"><b>Cara Pasang Massal Tercepat untuk Unit Baru (1 Wi-Fi Sekolah):</b><br>1. Unduh <b>Installer Windows (.bat)</b> + <b>Template daftar_ifp.csv</b> (otomatis terisi semua kelas sekolah), lalu taruh di 1 folder.<br>2. <i>(Opsional)</i> Taruh semua file <b>.apk tambahan</b> sekolah (WPS Office, Chrome, dll.) ke dalam folder <b>apk_tambahan/</b> — otomatis ikut terpasang di semua IFP!<br>3. Di tiap Hisense baru: konek ke <b>Wi-Fi sekolah</b> & nyalakan <b>Wireless Debugging / Network ADB</b>.<br>4. Klik 2x <b>PASANG_KIOSK_IFP.bat</b> → pilih <b>[1] Batch Massal 1-Wi-Fi</b> (atau <b>[2] Android 13 Wireless Pairing Code</b> / <b>[3] IP:5555</b> / <b>[4] USB</b>) → semua IFP otomatis terpasang APK + Device Owner + Zero-Touch!</div>',
  '<div class="row"><button class="btn btn-ok" id="dlKioskBatBtn">Unduh Installer Windows (.bat)</button><button class="btn btn-info" id="dlKioskShBtn">Unduh Installer Linux / Mac (.sh)</button><button class="btn btn-out" id="dlKioskCsvBtn">Unduh Template daftar_ifp.csv</button><button class="btn btn-sec" id="copyBugjaegerBtn">Salin Perintah Bugjaeger (HP Android)</button></div>',
  '<div class="row" style="margin-bottom:0"><input id="kioskRoomIn" placeholder="Masukkan nama kelas atau ruangan untuk Bugjaeger"></div>',
  '<div class="muted" style="margin-top:8px"><b>Tip Saklar ON/OFF:</b> Setelah aktif Kiosk, Admin tetap bisa mematikan atau menyalakan kunci IFP kapan saja lewat <b>Saklar ON/OFF</b> di Menu Admin layar IFP maupun dari Web Admin ini.</div></div></div>',
  '<div class="card acc-gold"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M4 8h4V4H4v4zm6 12h4v-4h-4v4zm-6 0h4v-4H4v4zm0-6h4v-4H4v4zm6 0h4v-4h-4v4zm6-10v4h4V4h-4zm-6 4h4V4h-4v4zm6 6h4v-4h-4v4zm0 6h4v-4h-4v4z"/></svg></span>Distribusi APK Sekolah (Silent-Install Otomatis via Wi-Fi)</span><span id="mAppCountBadge" class="badge b-blue">0 Aplikasi</span></div><div class="card-b">',
  '<div class="msg"><b>App Store Internal Sekolah (Khusus Panel Device Owner):</b> Unggah APK pendukung belajar di sini. Semua panel IFP yang sudah <b>Device Owner</b> akan otomatis mengunduh & <b>Silent-Install diam-diam lewat Wi-Fi</b> tanpa laptop, tanpa flashdisk, dan tanpa klik OK di kelas.</div>',
  '<div class="row"><input id="mAppNameIn" placeholder="Nama aplikasi (opsional, otomatis dari nama file)"><select id="mAppTargetSel" style="max-width:260px"><option value="ALL">Target: Semua Panel IFP</option></select></div>',
  '<div class="row"><input id="mAppFileIn" type="file" accept=".apk,application/vnd.android.package-archive"><button class="btn btn-ok" id="uploadMAppBtn">Unggah & Sebarkan ke IFP</button></div>',
  '<div id="mAppUploadProg" class="muted hide" style="margin-bottom:10px;font-weight:700;color:var(--blue)"></div>',
  '<div id="mAppRows"></div></div></div>',
  '<div class="card"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M9 16h6v-6h4l-7-7-7 7h4v6zm-4 2h14v2H5v-2z"/></svg></span>Unggah APK Utama IFP Manual (Cadangan Offline)</span></div><div class="card-b"><div class="row" style="margin-bottom:0"><input id="apkFileIn" type="file" accept=".apk,application/vnd.android.package-archive"><button class="btn btn-out" id="uploadApkBtn">Unggah APK Manual</button></div></div></div>',
  '</section>',
  '<section id="tab-support" class="hide"><div class="card acc-blue"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z"/></svg></span>Pesan Bantuan Guru (Tersinkron ke Bot Telegram)</span></div><div class="card-b"><div class="row">',
  '<input id="supUser" placeholder="Username guru tujuan"><input id="supTxt" placeholder="Tulis balasan Admin IT..."><button class="btn btn-ok" id="supSendBtn">Kirim Balasan</button></div>',
  '<div style="overflow-x:auto"><table><thead><tr><th>Waktu</th><th>Guru</th><th>Kelas</th><th>Pengirim</th><th>Pesan</th></tr></thead><tbody id="supRows"></tbody></table></div></div></div></section>',
  '<section id="tab-settings" class="hide">',
  '<div class="card"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z"/></svg></span>Pengaturan Bot Telegram Admin IT</span><span id="tgStatusBadge" class="badge b-neu">Belum Diatur</span></div><div class="card-b">',
  '<div class="msg msg-blue"><b>Cara cepat menghubungkan Bot Telegram:</b><br>1. Buka Telegram → cari <b>@BotFather</b> → ketik <b>/newbot</b> → salin <b>HTTP API Token</b> ke kolom di bawah.<br>2. Buka bot baru Anda di Telegram → klik <b>Start</b> → ketik <b>/id</b> (atau cek via @userinfobot) untuk mendapatkan <b>Chat ID Admin</b> (angka saja).<br>3. Tekan <b>Simpan & Aktifkan Bot</b> lalu <b>Tes Kirim Telegram</b> — langsung aktif tanpa restart server!</div>',
  '<div class="row"><input id="setTgTok" type="password" placeholder="Token Bot Telegram dari @BotFather (kosongkan jika tidak diubah)"><button type="button" class="btn btn-sec" id="toggleSetTgBtn">Lihat</button></div>',
  '<div id="tgTokHint" class="muted" style="margin:-6px 0 12px">Status token: belum diisi</div>',
  '<div class="row"><input id="setAdminIds" placeholder="Chat ID Admin Telegram (angka, pisahkan koma jika lebih dari satu)"></div>',
  '<div class="row" style="margin-bottom:0"><button class="btn btn-ok" id="saveTgBtn">Simpan & Aktifkan Bot</button><button class="btn btn-info" id="testTgBtn">Tes Kirim Telegram</button><button class="btn btn-out-red" id="clearTgBtn">Nonaktifkan Bot</button></div></div></div>',
  '<div class="card acc-amber"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M12 22c1.1 0 2-.9 2-2h-4a2 2 0 0 0 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z"/></svg></span>Notifikasi Panel Offline, Jam Sekolah & Auto-Update OTA (WIB)</span></div><div class="card-b">',
  '<label style="display:flex;align-items:center;gap:10px;font-size:14px;font-weight:600;margin-bottom:10px;cursor:pointer"><input id="setOffAlert" type="checkbox" style="width:18px;height:18px;flex:0 0 auto;min-width:18px;accent-color:var(--primary)"> Kirim peringatan Telegram jika Panel IFP offline / kabel dicabut</label>',
  '<label style="display:flex;align-items:center;gap:10px;font-size:14px;font-weight:600;margin-bottom:12px;cursor:pointer"><input id="setOtaAuto" type="checkbox" style="width:18px;height:18px;flex:0 0 auto;min-width:18px;accent-color:var(--primary)"> Aktifkan Auto-Update APK otomatis di Panel IFP (saat layar terkunci)</label>',
  '<div class="row" style="margin-bottom:0"><input id="setOffMin" type="number" min="1" max="120" placeholder="Batas menit offline (default 2)"><input id="setHours" placeholder="Jam Sekolah WIB (default 06-17)"><input id="setOtaHours" placeholder="Jam Update Sore WIB (default 15-22)"><button class="btn btn-ok" id="saveAlertBtn">Simpan Pengaturan</button></div></div></div>',
  '<div class="card acc-blue"><div class="card-accent"></div><div class="card-h"><span class="card-ht"><span class="h-ic"><svg class="ic-sm" viewBox="0 0 24 24" fill="currentColor"><path d="M19.35 10.04A7.49 7.49 0 0 0 12 4C9.11 4 6.6 5.64 5.35 8.04A5.994 5.994 0 0 0 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96z"/></svg></span>Sinkronisasi APK, Tautan Cepat & Cadangan Data</span></div><div class="card-b">',
  '<div class="row"><button class="btn btn-info" id="copyPortalBtn">Salin Link Portal Guru (/guru)</button><button class="btn btn-ok" id="copyApkBtn">Salin Link Unduh APK</button><button class="btn btn-sec" id="downloadBackupBtn">Unduh Backup Data (.json)</button></div>',
  '<div class="imp-box" style="margin-bottom:10px"><input id="restoreBackupFile" type="file" accept=".json,application/json"><button class="btn btn-ok" id="restoreBackupBtn">Pulihkan Backup (.json)</button></div>',
  '<div class="muted"><b>Brankas Otomatis:</b> Setiap data guru & kelas otomatis digandakan ke <code>/DATA/AppData/ifp-bkc-backup/data-latest.json</code> agar aman saat update GitHub / restart container.<br><b>Domain Utama:</b> https://ifp.adminbkc.web.id · <b>Cadangan LAN:</b> http://192.168.30.2:8788<br><b>Portal Guru:</b> https://ifp.adminbkc.web.id/guru</div></div></div>',
  '</section></main></div>',
  '<nav class="mob-bar" id="mobBar">',
  '<button data-tab="dash" class="active"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M3 13h8V3H3v10zm0 8h8v-6H3v6zm10 0h8V11h-8v10zm0-18v6h8V3h-8z"/></svg>Beranda</button>',
  '<button data-tab="classes"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M18 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z"/></svg>Kelas</button>',
  '<button data-tab="teachers"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg>Guru</button>',
  '<button data-tab="devices"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z"/></svg>Panel</button>',
  '<button data-tab="apk"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/></svg>APK</button>',
  '<button data-tab="support"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z"/></svg>Pesan</button>',
  '<button data-tab="settings"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M19.14 12.94c.04-.31.06-.63.06-.94s-.02-.63-.06-.94l2.03-1.58-.92-1.6-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54h-3.84l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96-.92 1.6 2.03 1.58c-.04.31-.06.63-.06.94s.02.63.06.94l-2.03 1.58.92 1.6 2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54h3.84l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96.92-1.6-2.01-1.58z"/></svg>Server</button>',
  '</nav></div>',
  '<div id="cardModal" class="modal-bg hide"><div class="modal-box">',
  '<div class="modal-h"><div><strong style="font-size:16px">Cetak Kartu Akses Guru (PDF · ID Card Menyamping 85.6 × 54 mm)</strong><div class="muted">Ukuran standar kartu ID/KTP landscape · Pilih "Simpan sebagai PDF" pada jendela cetak.</div></div><button class="btn btn-sec btn-sm" id="closeCardModalBtn">Tutup</button></div>',
  '<div class="modal-b">',
  '<div class="row" style="margin-bottom:10px"><select id="cardLayoutSel" style="max-width:340px"><option value="a4">Kertas A4 (8 Kartu / Lembar + Garis Potong)</option><option value="cr80">Ukuran Kartu ID Pas (85.6 × 54 mm · Printer PVC)</option></select><button class="btn btn-info btn-sm" id="fillMissingTokBtn">Reset & Isi Token Otomatis yg Kosong</button></div>',
  '<div id="cardEditList"></div>',
  '<div class="muted" style="font-weight:700;margin:8px 0 4px">Pratinjau Kartu ID Menyamping (85.6 mm × 54 mm):</div>',
  '<div id="cardPreviewGrid" class="card-grid"></div></div>',
  '<div class="modal-f"><span class="muted">Tip: Aktifkan opsi <b>Grafis Latar Belakang (Background graphics)</b> saat Simpan ke PDF agar warna kartu tercetak penuh.</span><div class="item-acts"><button class="btn btn-sec" id="cancelCardModalBtn">Batal</button><button class="btn btn-ok" id="doPrintCardsBtn">Cetak / Simpan PDF</button></div></div></div></div>',
  '<div id="rfidModal" class="modal-bg hide"><div class="modal-box" style="max-width:480px">',
  '<div class="modal-h"><div><strong style="font-size:16px">Atur Kartu RFID 125 kHz Guru</strong><div id="rfidModalSub" class="muted">Tempelkan kartu RFID ke USB Reader atau ketik nomor UID kartu.</div></div><button class="btn btn-sec btn-sm" id="closeRfidModalBtn">Tutup</button></div>',
  '<div class="modal-b"><div class="msg msg-blue" style="margin-bottom:10px"><b>Cara Cepat:</b> Colok USB RFID Reader 125 kHz ke laptop, pastikan kursor aktif di kotak di bawah, lalu <b>tempelkan kartu guru</b> — langsung tersimpan otomatis!</div>',
  '<input id="rfidModalIn" placeholder="Tempel kartu RFID sekarang atau ketik UID..." autocomplete="off" style="font-family:ui-monospace,monospace;font-size:16px;font-weight:700;letter-spacing:1px">',
  '<div id="rfidModalErr" style="color:var(--red);font-size:12px;font-weight:700;margin-top:8px"></div></div>',
  '<div class="modal-f"><button class="btn btn-out-red btn-sm" id="clearRfidModalBtn">Hapus Kartu</button><div class="item-acts"><button class="btn btn-sec btn-sm" id="cancelRfidModalBtn">Batal</button><button class="btn btn-ok btn-sm" id="saveRfidModalBtn">Simpan RFID</button></div></div></div></div>',
  '<div id="printSheet"></div><script>',
  'let apiToken="",isAdminLoggedIn=false,lastCredText="",lastCredList=[],allTeachersCache=[],knownTokens={},showAllSavedTokens=false,revealedTokIds={},cardDrafts=[],rfidTargetTeacher=null,dashEmText="",dashTotpRaw="",dashTotpRem=0,showDashTotp=false,emDurMin=120,pairCodeRaw="",pairExpMs=0,autoTmr=null,totpTick=null;const $=id=>document.getElementById(id);',
  'function closeMobSide(){const s=$("adminSide"),b=$("sbBackdrop");if(s)s.classList.remove("open");if(b)b.classList.add("hide");}',
  'if($("sideToggleBtn"))$("sideToggleBtn").onclick=()=>{const s=$("adminSide"),b=$("sbBackdrop");if(!s)return;if(window.innerWidth<=860){const open=!s.classList.contains("open");s.classList.toggle("open",open);if(b)b.classList.toggle("hide",!open);}else{s.classList.toggle("collapsed");}};',
  'if($("sbBackdrop"))$("sbBackdrop").onclick=closeMobSide;if($("sideCloseMobBtn"))$("sideCloseMobBtn").onclick=closeMobSide;',
  'if($("heroPairBtn"))$("heroPairBtn").onclick=()=>{const el=$("pairCard");if(el)el.scrollIntoView({behavior:"smooth",block:"center"});if(!pairCodeRaw&&$("genPairCodeBtn"))$("genPairCodeBtn").click();};',
  '$("toggleTokBtn").onclick=()=>{const i=$("tokIn");const show=i.type==="password";i.type=show?"text":"password";$("toggleTokBtn").textContent=show?"Tutup":"Lihat";};',
  '$("toggleSetTgBtn").onclick=()=>{const i=$("setTgTok");const show=i.type==="password";i.type=show?"text":"password";$("toggleSetTgBtn").textContent=show?"Tutup":"Lihat";};',
  'function flash(m){const e=$("flash");e.textContent=m;e.classList.remove("hide");setTimeout(()=>e.classList.add("hide"),7000);}',
  'function adminHeaders(ct){const h={"X-Requested-With":"ifp-admin"};if(ct)h["Content-Type"]=ct;if(apiToken)h["Authorization"]="Bearer "+apiToken;return h;}',
  'async function api(p,opt){const o=Object.assign({credentials:"same-origin",headers:adminHeaders("application/json")},opt||{});if(opt&&opt.headers)o.headers=Object.assign(adminHeaders("application/json"),opt.headers);const r=await fetch(p,o);let d={};try{d=await r.json();}catch{}if(r.status===401||r.status===403)throw new Error((d&&d.error==="csrf_check_failed")?"Pemeriksaan keamanan browser ditolak — muat ulang halaman lalu coba lagi.":"Sesi Admin berakhir atau token salah — silakan muat ulang & masuk kembali.");if(!r.ok)throw new Error((d&&d.error)||("Server menolak permintaan (HTTP "+r.status+")"));return d;}',
  'function cell(tr,txt){const td=document.createElement("td");td.textContent=txt;tr.appendChild(td);return td;}',
  'function mkBadge(txt,cls){const s=document.createElement("span");s.className="badge "+cls;s.textContent=txt;return s;}',
  'function mkBtn(txt,cls,fn){const b=document.createElement("button");b.className="btn "+cls;b.textContent=txt;b.onclick=fn;return b;}',
  'function switchTab(id){const titles={dash:"Dashboard",classes:"Data Kelas",teachers:"Guru & Token",devices:"Panel IFP",apk:"Unduh & Update APK",support:"Pesan Guru",settings:"Server & Bot"};document.querySelectorAll(".nav button,.mob-bar button").forEach(x=>x.classList.toggle("active",x.dataset.tab===id));$("pageTitle").textContent=titles[id]||"Dashboard";["dash","classes","teachers","devices","apk","support","settings"].forEach(k=>$("tab-"+k).classList.toggle("hide",k!==id));closeMobSide();}',
  'document.querySelectorAll(".nav button,.mob-bar button").forEach(b=>b.onclick=()=>switchTab(b.dataset.tab));',
  '$("goDevicesBtn").onclick=()=>switchTab("devices");',
  '$("goApkTabBtn").onclick=()=>switchTab("apk");',
  'document.querySelectorAll("#emDurChips .chip").forEach(c=>c.onclick=()=>{document.querySelectorAll("#emDurChips .chip").forEach(x=>x.classList.remove("active"));c.classList.add("active");emDurMin=Number(c.dataset.min||120);});',
  'function renderDashTotp(){$("dashTotpCode").textContent=dashTotpRaw?(showDashTotp?dashTotpRaw.split("").join(" "):"• • • • • •"):"- - - - - -";$("dashTotpInfo").textContent=dashTotpRaw?("Berganti dalam "+Math.floor(dashTotpRem/60)+" mnt "+(dashTotpRem%60)+" dtk · Berlaku di semua panel kelas (aktif offline)"):"Token dinamis belum dikonfigurasi.";}',
  'let lastRenderedPairQr="";',
  'function renderPairCode(){const rem=pairExpMs>Date.now()?Math.ceil((pairExpMs-Date.now())/1000):0;const box=$("pairCodeBox"),badge=$("pairStatusBadge"),qrWrap=$("pairQrWrap");if(pairCodeRaw&&rem>0){$("pairCodeVal").textContent=pairCodeRaw.split("").join(" ");$("pairCodeMeta").textContent="Berlaku "+Math.floor(rem/60)+" mnt "+(rem%60)+" dtk lagi · Scan QR dari APK atau ketik 6 angka ini";const cand="IFPPAIR|"+location.origin+"|"+pairCodeRaw;const qrPayload=cand.length<=53?cand:("IFPPAIR||"+pairCodeRaw);if(qrWrap&&lastRenderedPairQr!==qrPayload){qrWrap.textContent="";qrWrap.appendChild(makeQrSvg(qrPayload));lastRenderedPairQr=qrPayload;}box.classList.remove("hide");badge.className="badge b-gold";badge.textContent="Aktif ("+Math.ceil(rem/60)+" mnt)";}else{pairCodeRaw="";pairExpMs=0;lastRenderedPairQr="";if(qrWrap)qrWrap.textContent="";box.classList.add("hide");badge.className="badge b-neu";badge.textContent="Belum Aktif";}}',
  '$("goPairFromTeachersBtn").onclick=()=>{switchTab("dash");const el=$("pairCard");if(el)el.scrollIntoView({behavior:"smooth",block:"center"});if(!pairCodeRaw)$("genPairCodeBtn").click();};',
  '$("toggleDashTotpBtn").onclick=()=>{showDashTotp=!showDashTotp;$("toggleDashTotpBtn").textContent=showDashTotp?"Sembunyikan":"Tampilkan";renderDashTotp();};',
  'function showCreds(list){const wrap=$("credWrap"),box=$("credBox");if(!list||!list.length){wrap.classList.add("hide");lastCredText="";lastCredList=[];return;}lastCredList=list.map(c=>{const u=String(c.username||"").toLowerCase();if(c.token&&u)knownTokens[u]=String(c.token);if(c.token&&c.id)knownTokens[c.id]=String(c.token);return Object.assign({},c,{username:u});});const lines=lastCredList.map((c,i)=>(i+1)+". "+c.name+" | Username: "+c.username+" | Token: "+c.token);lastCredText="Akun Portal Guru IFP SMK BKC Ciawi ("+location.origin+"/guru)\\n"+lines.join("\\n");box.textContent="Akun Guru Siap Dibagikan (Catat / Salin atau Cetak Kartu ID PDF):\\n"+lines.join("\\n");wrap.classList.remove("hide");}',
  'function qrV3LMatrix(text){const bytes=[];for(let i=0;i<text.length;i++){const c=text.charCodeAt(i);if(c<128)bytes.push(c);else if(c<2048){bytes.push(192|(c>>6),128|(c&63));}else{bytes.push(224|(c>>12),128|((c>>6)&63),128|(c&63));}}const data=bytes.slice(0,53);const bits=[];const pushB=(v,n)=>{for(let i=n-1;i>=0;i--)bits.push((v>>i)&1);};pushB(4,4);pushB(data.length,8);data.forEach(b=>pushB(b,8));pushB(0,Math.min(4,55*8-bits.length));while(bits.length%8)bits.push(0);const cw=[];for(let i=0;i<bits.length;i+=8){let b=0;for(let j=0;j<8;j++)b=(b<<1)|bits[i+j];cw.push(b);}const pads=[0xEC,0x11];for(let p=0;cw.length<55;p++)cw.push(pads[p&1]);const exp=new Uint8Array(512),log=new Uint8Array(256);let x=1;for(let i=0;i<255;i++){exp[i]=x;log[x]=i;x<<=1;if(x&256)x^=0x11D;}for(let i=255;i<512;i++)exp[i]=exp[i-255];const mul=(a,b)=>a&&b?exp[log[a]+log[b]]:0;let gen=[1];for(let i=0;i<15;i++){const ng=new Array(gen.length+1).fill(0);for(let j=0;j<gen.length;j++){ng[j]^=gen[j];ng[j+1]^=mul(gen[j],exp[i]);}gen=ng;}const ec=new Array(15).fill(0);for(const b of cw){const f=b^ec.shift();ec.push(0);if(f)for(let i=0;i<15;i++)ec[i]^=mul(gen[i+1],f);}const all=cw.concat(ec);const sz=29;const m=Array.from({length:sz},()=>new Int8Array(sz));const set=(r,c,v)=>{if(r>=0&&r<sz&&c>=0&&c<sz)m[r][c]=v?1:-1;};const finder=(r,c)=>{for(let dr=-1;dr<=7;dr++)for(let dc=-1;dc<=7;dc++){const rr=r+dr,cc=c+dc;if(rr<0||rr>=sz||cc<0||cc>=sz)continue;const on=dr>=0&&dr<=6&&dc>=0&&dc<=6&&(dr===0||dr===6||dc===0||dc===6||(dr>=2&&dr<=4&&dc>=2&&dc<=4));set(rr,cc,on);}};finder(0,0);finder(0,sz-7);finder(sz-7,0);for(let dr=-2;dr<=2;dr++)for(let dc=-2;dc<=2;dc++){const on=Math.max(Math.abs(dr),Math.abs(dc))!==1;set(22+dr,22+dc,on);}for(let i=8;i<sz-8;i++){set(6,i,(i&1)===0);set(i,6,(i&1)===0);}set(sz-8,8,true);const fmt=0x77C4;for(let i=0;i<15;i++){const v=((fmt>>i)&1)===1;if(i<6)set(i,8,v);else if(i<8)set(i+1,8,v);else if(i===8)set(8,7,v);else set(8,14-i,v);if(i<8)set(8,sz-1-i,v);else set(sz-15+i,8,v);}const stream=[];all.forEach(b=>{for(let i=7;i>=0;i--)stream.push((b>>i)&1);});let bi=0,up=true;for(let col=sz-1;col>0;col-=2){if(col===6)col--;for(let k=0;k<sz;k++){const r=up?sz-1-k:k;for(let dc=0;dc<2;dc++){const c=col-dc;if(m[r][c]===0){const bit=bi<stream.length?stream[bi++]:0;const masked=bit^(((r+c)&1)===0?1:0);m[r][c]=masked?1:-1;}}}up=!up;}return m;}',
  'function makeQrSvg(text){const m=qrV3LMatrix(text),sz=m.length,q=2,tot=sz+q*2;const ns="http://www.w3.org/2000/svg";const svg=document.createElementNS(ns,"svg");svg.setAttribute("viewBox","0 0 "+tot+" "+tot);svg.setAttribute("shape-rendering","crispEdges");const bg=document.createElementNS(ns,"rect");bg.setAttribute("width",String(tot));bg.setAttribute("height",String(tot));bg.setAttribute("fill","#FFFFFF");svg.appendChild(bg);let d="";for(let r=0;r<sz;r++)for(let c=0;c<sz;c++)if(m[r][c]===1)d+="M"+(c+q)+","+(r+q)+"h1v1h-1z";const p=document.createElementNS(ns,"path");p.setAttribute("d",d);p.setAttribute("fill","#17120C");svg.appendChild(p);return svg;}',
  'function buildIdCardEl(item){const card=document.createElement("div");card.className="id-card";const hdr=document.createElement("div");hdr.className="id-hdr";const hl=document.createElement("div");hl.className="id-hdr-l";const img=document.createElement("img");img.src="/icon.svg";img.alt="SMK BKC";const htxt=document.createElement("div");const sch=document.createElement("div");sch.className="id-school";sch.textContent="SMK BHAKTI KENCANA CIAWI";const sub=document.createElement("div");sub.className="id-sub";sub.textContent="KARTU AKSES PANEL IFP 75\\"";htxt.appendChild(sch);htxt.appendChild(sub);hl.appendChild(img);hl.appendChild(htxt);const tag=document.createElement("div");tag.className="id-tag";tag.textContent=item.badge||"GURU TETAP";hdr.appendChild(hl);hdr.appendChild(tag);card.appendChild(hdr);const body=document.createElement("div");body.className="id-body";const left=document.createElement("div");left.className="id-left";const topL=document.createElement("div");const lbl=document.createElement("div");lbl.className="id-lbl";lbl.textContent="Identitas Pengajar";const nm=document.createElement("div");nm.className="id-name";nm.textContent=item.name||"Guru SMK BKC";const usr=document.createElement("div");usr.className="id-user";usr.textContent="@"+(item.username||"-");topL.appendChild(lbl);topL.appendChild(nm);topL.appendChild(usr);const tb=document.createElement("div");tb.className="id-tok-box";const tk=document.createElement("div");tk.className="id-tok-k";tk.textContent="Token Akses 6 Digit (Online & Offline)";const tv=document.createElement("div");const cleanTok=String(item.token||"").replace(/\\D/g,"").slice(0,6);tv.className="id-tok-v"+(cleanTok.length===6?"":" empty");tv.textContent=cleanTok.length===6?cleanTok.split("").join(" "):"____ ____ ____ (Isi / Reset)";tb.appendChild(tk);tb.appendChild(tv);const ft=document.createElement("div");ft.className="id-foot";ft.textContent=location.host+"/guru · Jaga kerahasiaan token";left.appendChild(topL);left.appendChild(tb);left.appendChild(ft);const right=document.createElement("div");right.className="id-right";const qrBox=document.createElement("div");qrBox.className="id-qr";qrBox.appendChild(makeQrSvg(location.origin+"/guru"));const qcap=document.createElement("div");qcap.className="id-qr-cap";qcap.textContent="Scan Portal Guru";right.appendChild(qrBox);right.appendChild(qcap);body.appendChild(left);body.appendChild(right);card.appendChild(body);const st=document.createElement("div");st.className="id-stripe";card.appendChild(st);return card;}',
  'function renderCardModal(){const ed=$("cardEditList"),prev=$("cardPreviewGrid");ed.textContent="";prev.textContent="";cardDrafts.forEach((item,idx)=>{const row=document.createElement("div");row.className="card-edit-row";const nm=document.createElement("strong");nm.style.minWidth="170px";nm.style.flex="1";nm.textContent=item.name+" (@"+(item.username||"-")+")";const inp=document.createElement("input");inp.placeholder="Token 6 digit (opsional)";inp.maxLength=6;inp.style.maxWidth="185px";inp.style.minWidth="140px";inp.value=item.token||"";inp.oninput=()=>{item.token=inp.value.replace(/\\D/g,"").slice(0,6);inp.value=item.token;if(item.token.length===6){if(item.username)knownTokens[item.username]=item.token;if(item.id)knownTokens[item.id]=item.token;}renderCardPreviewOnly();};row.appendChild(nm);row.appendChild(inp);if(item.id){row.appendChild(mkBtn("Reset Token","btn-info btn-sm",async()=>{const r=await api("/api/teachers/"+encodeURIComponent(item.id)+"/reset-token",{method:"POST"});if(r&&r.teacher&&r.teacher.token){item.token=String(r.teacher.token);knownTokens[item.id]=item.token;if(item.username)knownTokens[item.username]=item.token;renderCardModal();flash("Token baru untuk "+item.name+" siap dicetak: "+item.token);}}));}ed.appendChild(row);});renderCardPreviewOnly();}',
  'function renderCardPreviewOnly(){const prev=$("cardPreviewGrid");prev.textContent="";cardDrafts.forEach(item=>prev.appendChild(buildIdCardEl(item)));}',
  'function openCardModal(items){if(!items||!items.length){flash("Belum ada guru untuk dicetak kartunya.");return;}cardDrafts=items.map(x=>{const u=String(x.username||"").toLowerCase();const exp=x.expiresAtMillis>0;return{id:x.id||"",name:x.name||"Guru",username:u,token:String(x.savedToken||x.token||knownTokens[x.id]||knownTokens[u]||""),badge:exp?"BERJANGKA":"GURU TETAP"};});renderCardModal();$("cardModal").classList.remove("hide");}',
  'let serverApkVerCode=0;',
  'function fmtVerTag(vn,vc){const c=Number(vc||0);if(!c)return "";const n=String(vn||("1."+c)).trim().replace(/^v/i,"");return "v"+n+" · BKC-"+c;}',
  'function mkGuardSwitch(dev){const isOn=dev.guardEnabled!==false;const wrap=document.createElement("label");wrap.className="sw-wrap"+(isOn?" is-on":"");wrap.title=isOn?"Saklar Kunci IFP ON — klik untuk matikan (mode bebas Android)":"Saklar Kunci IFP OFF (bebas Android) — klik untuk aktifkan kembali";const lbl=document.createElement("span");lbl.className="sw-lbl";lbl.textContent=isOn?"Saklar ON":"Saklar OFF";const sw=document.createElement("span");sw.className="sw";const cb=document.createElement("input");cb.type="checkbox";cb.checked=isOn;const sl=document.createElement("span");sl.className="sw-slider";sw.appendChild(cb);sw.appendChild(sl);wrap.appendChild(lbl);wrap.appendChild(sw);cb.onchange=async()=>{const nextOn=cb.checked;cb.disabled=true;try{await api("/api/devices/"+encodeURIComponent(dev.deviceId)+"/guard-toggle",{method:"POST",body:JSON.stringify({enabled:nextOn,roomName:dev.roomName||dev.deviceId,reason:nextOn?"web_guard_on":"web_guard_off"})});flash("Saklar Kunci IFP "+(dev.roomName||dev.deviceId)+": "+(nextOn?"ON (Terkunci)":"OFF (Mode Bebas Android)"));loadAll(false);}catch(e){cb.checked=!nextOn;flash("Gagal mengubah saklar: "+e.message);}finally{cb.disabled=false;}};return wrap;}',
  'function renderPanelList(box,devs,withDelete){box.textContent="";if(!devs.length){const p=document.createElement("div");p.className="muted";p.textContent="Belum ada panel IFP yang melapor. Buat Kode Pairing 6 Digit di Dashboard lalu masukkan di APK Panel IFP agar otomatis tampil di sini.";box.appendChild(p);return;}devs.forEach(x=>{const row=document.createElement("div");row.className="list-item";const left=document.createElement("div");const t=document.createElement("div");t.className="item-title";t.textContent=x.roomName||x.deviceId;const s=document.createElement("div");s.className="item-sub";const vTag=fmtVerTag(x.appVersionName,x.appVersionCode);const vLabel=vTag?(" · "+vTag):"";s.textContent=x.deviceId+(x.activeTeacherName?(" · "+x.activeTeacherName):"")+vLabel;left.appendChild(t);left.appendChild(s);if(x.lastOtaError){const oe=document.createElement("div");oe.className="muted";oe.style.color="var(--red)";oe.style.fontWeight="700";oe.style.marginTop="3px";oe.textContent="OTA Gagal: "+x.lastOtaError;left.appendChild(oe);}const acts=document.createElement("div");acts.className="item-acts";const guardOn=x.guardEnabled!==false;acts.appendChild(mkGuardSwitch(x));acts.appendChild(mkBadge(!guardOn?"Bebas Android":(x.locked?"Terkunci":("Terbuka"+(x.activeTeacherName?(" · "+x.activeTeacherName):""))),!guardOn?"b-neu":(x.locked?"b-neu":"b-gold")));acts.appendChild(mkBadge(x.online?"Online":"Offline",x.online?"b-blue":"b-red"));if(x.isDeviceOwner)acts.appendChild(mkBadge("Kiosk","b-blue"));if(x.lastOtaError)acts.appendChild(mkBadge("OTA Gagal","b-red"));const needsOta=serverApkVerCode>0&&Number(x.appVersionCode||0)<serverApkVerCode;if(needsOta){acts.appendChild(mkBtn("Update APK","btn-ok btn-sm",async()=>{await api("/api/ota/trigger",{method:"POST",body:JSON.stringify({deviceId:x.deviceId})});flash("Perintah update OTA dikirim ke "+(x.roomName||x.deviceId)+" (otomatis jalan saat terkunci).");loadAll(false);}));}if(guardOn){acts.appendChild(mkBtn("Buka","btn-info btn-sm",async()=>{await api("/api/devices/"+encodeURIComponent(x.deviceId)+"/unlock",{method:"POST",body:JSON.stringify({durationMinutes:0,teacherName:"Admin Web"})});flash("Panel "+(x.roomName||x.deviceId)+" dibuka (tanpa batas sampai dikunci)");loadAll();}));acts.appendChild(mkBtn("Kunci","btn-err btn-sm",async()=>{await api("/api/devices/"+encodeURIComponent(x.deviceId)+"/lock",{method:"POST",body:JSON.stringify({reason:"web_admin"})});flash("Panel "+(x.roomName||x.deviceId)+" dikunci");loadAll();}));}if(withDelete){acts.appendChild(mkBtn("Hapus","btn-sec btn-sm",async()=>{await api("/api/devices/"+encodeURIComponent(x.deviceId),{method:"DELETE"});flash("Data panel dihapus");loadAll();}));}row.appendChild(left);row.appendChild(acts);box.appendChild(row);});}',
  'function openRfidModal(t){rfidTargetTeacher=t;$("rfidModalSub").textContent="Guru: "+t.name+" (@"+(t.username||"-")+")";$("rfidModalIn").value=t.savedRfid||"";$("rfidModalErr").textContent="";$("rfidModal").classList.remove("hide");setTimeout(()=>{const i=$("rfidModalIn");i.focus();i.select();},60);}',
  'function closeRfidModal(){rfidTargetTeacher=null;$("rfidModal").classList.add("hide");}',
  'function renderTeachersList(ts){const trw=$("tRows");trw.textContent="";if(!ts.length){const p=document.createElement("div");p.className="muted";p.textContent="Belum ada data guru. Tambahkan guru manual atau impor Excel (.xlsx/.csv).";trw.appendChild(p);return;}ts.forEach(x=>{const u=String(x.username||"").toLowerCase();const tok=String(x.savedToken||knownTokens[x.id]||knownTokens[u]||"");if(tok){knownTokens[x.id]=tok;if(u)knownTokens[u]=tok;}const rfid=String(x.savedRfid||"");const hasRfid=Boolean(rfid||x.rfidUidHash);const row=document.createElement("div");row.className="list-item";const left=document.createElement("div");const nm=document.createElement("div");nm.className="item-title";nm.textContent=x.name;const sub=document.createElement("div");sub.className="item-sub";const showTok=Boolean(tok&&(showAllSavedTokens||revealedTokIds[x.id]));const rfidTxt=hasRfid?(" · RFID: "+(rfid?(showTok?rfid:("••••"+rfid.slice(-4))):"Terdaftar")):"";sub.textContent="@"+(x.username||"-")+(x.telegramUserId?(" · TG: "+x.telegramUserId):"")+(tok?(" · Token: "+(showTok?tok:"••••••")):" · Token lama (tetap bisa login · klik Reset agar tampil permanen)")+rfidTxt;left.appendChild(nm);left.appendChild(sub);const acts=document.createElement("div");acts.className="item-acts";const exp=x.expiresAtMillis>0;const isExp=exp&&x.expiresAtMillis<=Date.now();const stTxt=!x.active?"Nonaktif":(exp?(isExp?"Kedaluwarsa":"Berjangka s.d. "+new Date(x.expiresAtMillis).toLocaleString("id-ID",{day:"2-digit",month:"short",hour:"2-digit",minute:"2-digit"})):"Guru Tetap");acts.appendChild(mkBadge(stTxt,!x.active||isExp?"b-red":(exp?"b-gold":"b-blue")));if(hasRfid)acts.appendChild(mkBadge("RFID Aktif","b-gold"));if(tok){acts.appendChild(mkBtn(showTok?"Tutup":"Lihat","btn-out btn-sm",()=>{revealedTokIds[x.id]=!revealedTokIds[x.id];renderTeachersList(allTeachersCache);}));acts.appendChild(mkBtn("Salin","btn-sec btn-sm",async()=>{const txt="Portal Guru IFP SMK BKC ("+location.origin+"/guru)\\nNama: "+x.name+"\\nUsername: "+(x.username||"-")+"\\nToken: "+tok+(rfid?("\\nUID RFID: "+rfid):"");try{await navigator.clipboard.writeText(txt);flash("Token "+x.name+" ("+tok+") disalin!");}catch{flash(x.name+" | @"+x.username+" | Token: "+tok);}}));}acts.appendChild(mkBtn(hasRfid?"Ubah RFID":"Tap RFID","btn-out btn-sm",()=>openRfidModal(x)));acts.appendChild(mkBtn("Kartu PDF","btn-ok btn-sm",()=>openCardModal([x])));acts.appendChild(mkBtn("Reset Token","btn-info btn-sm",async()=>{const r=await api("/api/teachers/"+encodeURIComponent(x.id)+"/reset-token",{method:"POST"});if(r&&r.teacher){showCreds([Object.assign({id:x.id},r.teacher)]);flash("Token baru untuk "+r.teacher.name+" tersimpan permanen: "+r.teacher.token);loadAll(false);}}));acts.appendChild(mkBtn("Hapus","btn-out-red btn-sm",async()=>{await api("/api/teachers/"+encodeURIComponent(x.id),{method:"DELETE"});flash("Guru "+x.name+" dihapus");loadAll();}));row.appendChild(left);row.appendChild(acts);trw.appendChild(row);});}',
  'async function loadAll(isAuto){const [h,d,c,t,s,cfg,tok,pc,ma]=await Promise.all([api("/api/health"),api("/api/devices"),api("/api/classes"),api("/api/teachers"),api("/api/support/messages"),api("/api/settings"),api("/api/totp/current"),api("/api/pairing/code"),api("/api/managed-apps").catch(()=>({apps:[]}))]);',
  'const activeEl=document.activeElement;',
  'if(h&&typeof h.announcement==="string"&&activeEl!==$("annIn"))$("annIn").value=h.announcement;',
  'if(h){if(h.serverVersion&&$("sideSyncTxt"))$("sideSyncTxt").textContent="v"+h.serverVersion+" · Aktif";serverApkVerCode=Number(h.apkVersionCode||0);const ok=Boolean(h.apkAvailable);const vTag=fmtVerTag(h.apkVersionName,h.apkVersionCode);const verTxt=vTag?(vTag+" · "):"";const mb=h.apkSizeBytes>0?(" · "+(h.apkSizeBytes/1048576).toFixed(2)+" MB"):"";const dt=h.apkUpdatedAtMillis>0?(" · "+new Date(h.apkUpdatedAtMillis).toLocaleString("id-ID",{day:"2-digit",month:"short",hour:"2-digit",minute:"2-digit"})):"";const statusTxt=ok?(verTxt+"Siap"+mb+dt):"Menunggu Build GitHub";["apkStatusBadge","dashApkBadge"].forEach(id=>{const el=$(id);if(el){el.className="badge "+(ok?"b-blue":"b-neu");el.textContent=statusTxt;}});const vq=h.apkUpdatedAtMillis>0?("?v="+h.apkUpdatedAtMillis):"";document.querySelectorAll("a[href^=\\"/download/apk\\"]").forEach(a=>{a.href="/download/apk"+vq;});const ow=String(h.otaWindowHoursWib||"15-22").replace(/[^0-9-]/g,"")||"15-22";const ghTxt=h.apkGithubRepo?("Auto-sinkron GitHub ("+h.apkGithubRepo+") cek tiap 1 jam (anti-duplikat) · "):"";const otaHint=$("otaHintTxt");if(otaHint)otaHint.textContent=ghTxt+(h.otaAutoUpdateEnabled!==false?("Semua Panel IFP otomatis update saat layar terkunci pada jam "+ow+" WIB, atau langsung via tombol Update Semua Panel."):("Auto-update terjadwal nonaktif. Gunakan tombol Update Semua Panel IFP Sekarang."));} ',
  'if(tok){dashTotpRaw=tok.code||"";dashTotpRem=Number(tok.remainingSeconds||0);renderDashTotp();}',
  'if(pc&&pc.active&&pc.code){pairCodeRaw=String(pc.code);pairExpMs=Number(pc.expiresAtMillis||0);}else{pairCodeRaw="";pairExpMs=0;}renderPairCode();',
  'if(cfg){const tgOk=Boolean(cfg.telegramConfigured);const bTxt=tgOk?(cfg.botUsername?("Aktif: @"+cfg.botUsername):"Token Tersimpan"):"Belum Diatur";const tb=$("tgStatusBadge");tb.textContent=bTxt;tb.className="badge "+(tgOk?"b-blue":"b-neu");const db=$("dashBotBadge");db.textContent="Bot: "+bTxt;db.className="badge "+(tgOk?"b-blue":"b-neu");$("tgTokHint").textContent=tgOk?("Token tersimpan: "+cfg.telegramTokenPreview+(cfg.botUsername?(" (@"+cfg.botUsername+")"):"")+" — kosongkan kolom token jika hanya mengubah Chat ID."):"Status token: belum diisi.";if(!isAuto||(activeEl!==$("setAdminIds")&&activeEl!==$("setOffMin")&&activeEl!==$("setHours")&&activeEl!==$("setOtaHours"))){$("setAdminIds").value=cfg.adminChatIds||"";$("setOffAlert").checked=Boolean(cfg.offlineAlertEnabled);$("setOffMin").value=String(cfg.offlineAlertMinutes||2);$("setHours").value=cfg.schoolHoursWib||"06-17";$("setOtaAuto").checked=cfg.otaAutoUpdateEnabled!==false;$("setOtaHours").value=cfg.otaWindowHoursWib||"15-22";}}',
  'const devs=d.devices||[],clss=c.classes||[],ts=t.teachers||[],msgs=s.messages||[],mApps=(ma&&ma.apps)||[];allTeachersCache=ts;',
  '$("kPanels").textContent=devs.length;$("kOpen").textContent=devs.filter(x=>!x.locked).length;$("kClasses").textContent=clss.length;$("kTeachers").textContent=ts.filter(x=>x.active).length;',
  '$("clsCountHdr").textContent="Daftar Kelas ("+clss.length+")";$("tCountHdr").textContent="Guru Terdaftar ("+ts.length+")";',
  '$("liveSyncPill").textContent="● Sync "+new Date().toLocaleTimeString("id-ID",{hour:"2-digit",minute:"2-digit",second:"2-digit"});',
  'renderPanelList($("dashRows"),devs,false);renderPanelList($("devRows"),devs,true);',
  'function renderManagedApps(apps,devsList,clsList){const sel=$("mAppTargetSel");if(sel&&document.activeElement!==sel){const prev=sel.value||"ALL";sel.textContent="";const o0=document.createElement("option");o0.value="ALL";o0.textContent="Target: Semua Panel IFP";sel.appendChild(o0);const seen=new Set();devsList.forEach(dv=>{seen.add(dv.deviceId);const op=document.createElement("option");op.value=dv.deviceId;op.textContent="Khusus: "+(dv.roomName||dv.deviceId);sel.appendChild(op);});clsList.forEach(cl=>{if(!seen.has(cl.id)){const op=document.createElement("option");op.value=cl.id;op.textContent="Khusus: "+cl.name;sel.appendChild(op);}});sel.value=Array.from(sel.options).some(o=>o.value===prev)?prev:"ALL";}const badge=$("mAppCountBadge");if(badge)badge.textContent=apps.length+" Aplikasi";const box=$("mAppRows");if(!box)return;box.textContent="";if(!apps.length){const p=document.createElement("div");p.className="muted";p.textContent="Belum ada APK tambahan sekolah yang diunggah. Unggah file .apk di atas agar semua panel IFP Device Owner otomatis memasangnya lewat Wi-Fi.";box.appendChild(p);return;}apps.forEach(a=>{const row=document.createElement("div");row.className="list-item";const lf=document.createElement("div");const tt=document.createElement("div");tt.className="item-title";tt.textContent=a.name+(a.versionName?(" v"+a.versionName):"");const mb=(Number(a.sizeBytes||0)/1048576).toFixed(1)+" MB";const tgt=a.targetScope==="SELECTED"?("Khusus "+(a.targetDeviceIds||[]).join(", ")):"Semua Panel IFP";const pkgTxt=a.packageName?(" · "+a.packageName):"";const sb=document.createElement("div");sb.className="item-sub";sb.textContent=mb+pkgTxt+" · "+tgt+" · "+Number(a.installedCount||0)+"/"+Number(a.targetPanelsCount||0)+" IFP terpasang";lf.appendChild(tt);lf.appendChild(sb);if(a.failedCount>0&&Array.isArray(a.panelStates)){const fails=a.panelStates.filter(p=>p.status==="FAILED");if(fails.length){const fe=document.createElement("div");fe.className="muted";fe.style.color="var(--red)";fe.style.marginTop="2px";fe.textContent="Gagal di: "+fails.map(f=>f.roomName+(f.message?(" ("+f.message+")"):"")).join(", ");lf.appendChild(fe);}}const ac=document.createElement("div");ac.className="item-acts";ac.appendChild(mkBadge(a.enabled?"Aktif · Auto-Install":"Dijeda",a.enabled?"b-blue":"b-neu"));if(a.targetPanelsCount>0)ac.appendChild(mkBadge(a.installedCount+"/"+a.targetPanelsCount+" Terpasang",a.installedCount>=a.targetPanelsCount?"b-gold":(a.failedCount>0?"b-red":"b-neu")));ac.appendChild(mkBtn(a.enabled?"Jeda":"Aktifkan","btn-out btn-sm",async()=>{await api("/api/managed-apps/"+encodeURIComponent(a.id),{method:"PATCH",body:JSON.stringify({enabled:!a.enabled})});flash((!a.enabled?"Distribusi diaktifkan kembali: ":"Distribusi dijeda: ")+a.name);loadAll(false);}));ac.appendChild(mkBtn("Hapus","btn-out-red btn-sm",async()=>{await api("/api/managed-apps/"+encodeURIComponent(a.id),{method:"DELETE"});flash("APK sekolah "+a.name+" dihapus dari daftar distribusi.");loadAll(false);}));row.appendChild(lf);row.appendChild(ac);box.appendChild(row);});}renderManagedApps(mApps,devs,clss);',
  'function renderOutdatedPanels(devs,h){const srvVc=Number((h&&h.apkVersionCode)||0);const srvTag=fmtVerTag(h&&h.apkVersionName,srvVc)||"APK Server";const outdated=srvVc>0?devs.filter(x=>Number(x.appVersionCode||0)<srvVc):[];const dashBox=$("dashOutdatedBox"),rows=$("apkOutdatedRows"),hdr=$("apkOutdatedHdr"),badge=$("apkOutdatedBadge");if(dashBox){dashBox.textContent="";if(!srvVc||!devs.length){dashBox.classList.add("hide");}else if(outdated.length>0){dashBox.className="msg";dashBox.style.marginBottom="10px";const title=document.createElement("div");title.style.fontWeight="800";title.style.marginBottom="4px";title.textContent="Panel IFP Belum Update ("+outdated.length+" dari "+devs.length+" panel · target "+srvTag+"):";const names=document.createElement("div");names.style.marginBottom="8px";names.textContent=outdated.map(x=>(x.roomName||x.deviceId)+" ("+(fmtVerTag(x.appVersionName,x.appVersionCode)||"versi lama")+(x.online?"":" · Offline")+(x.lastOtaError?" · Gagal OTA":"")+")").join(" · ");const actRow=document.createElement("div");actRow.className="row";actRow.style.margin="0";actRow.appendChild(mkBtn("Kirim Perintah Update ke "+outdated.length+" Panel","btn-ok btn-sm",()=>{$("otaTriggerAllBtn").click();}));dashBox.appendChild(title);dashBox.appendChild(names);dashBox.appendChild(actRow);}else{dashBox.className="msg msg-blue";dashBox.style.marginBottom="10px";dashBox.textContent="Semua "+devs.length+" panel IFP sudah memakai APK terbaru ("+srvTag+").";}}if(rows){rows.textContent="";if(hdr)hdr.textContent="Status Update APK per Panel IFP ("+outdated.length+" belum update dari "+devs.length+")";if(badge){badge.className="badge "+(outdated.length>0?"b-red":(devs.length?"b-blue":"b-neu"));badge.textContent=outdated.length>0?(outdated.length+" Panel Belum Update"):(devs.length?"Semua Terbaru":"Belum Ada Panel");}if(!devs.length){const p=document.createElement("div");p.className="muted";p.textContent="Belum ada panel IFP yang melapor ke server.";rows.appendChild(p);}else if(!srvVc){const p=document.createElement("div");p.className="muted";p.textContent="APK belum tersedia di server. Klik Tarik APK Terbaru dari GitHub terlebih dahulu.";rows.appendChild(p);}else if(!outdated.length){const p=document.createElement("div");p.className="msg msg-blue";p.style.marginBottom="0";p.textContent="Semua "+devs.length+" panel IFP sudah menggunakan versi terbaru ("+srvTag+").";rows.appendChild(p);}else{outdated.forEach(x=>{const r=document.createElement("div");r.className="list-item";const lf=document.createElement("div");const tt=document.createElement("div");tt.className="item-title";tt.textContent=x.roomName||x.deviceId;const sb=document.createElement("div");sb.className="item-sub";sb.textContent=x.deviceId+" · Terpasang: "+(fmtVerTag(x.appVersionName,x.appVersionCode)||"Belum lapor versi")+" → Target: "+srvTag;lf.appendChild(tt);lf.appendChild(sb);if(x.lastOtaError){const oe=document.createElement("div");oe.className="muted";oe.style.color="var(--red)";oe.style.fontWeight="700";oe.style.marginTop="3px";oe.textContent="Penyebab Gagal OTA: "+x.lastOtaError;lf.appendChild(oe);}const ac=document.createElement("div");ac.className="item-acts";ac.appendChild(mkBadge(x.lastOtaError?"OTA Gagal":"Belum Update","b-red"));ac.appendChild(mkBadge(x.online?"Online":"Offline",x.online?"b-blue":"b-neu"));ac.appendChild(mkBtn("Update Sekarang","btn-ok btn-sm",async()=>{await api("/api/ota/trigger",{method:"POST",body:JSON.stringify({deviceId:x.deviceId})});flash("Perintah update OTA dikirim ke "+(x.roomName||x.deviceId)+" (otomatis jalan saat layar terkunci).");loadAll(false);}));r.appendChild(lf);r.appendChild(ac);rows.appendChild(r);});}}}renderOutdatedPanels(devs,h);',
  'const cr=$("clsRows");cr.textContent="";if(!clss.length){const p=document.createElement("div");p.className="muted";p.textContent="Belum ada data kelas. Tambahkan kelas di form atas atau impor file Excel (.xlsx/.csv).";cr.appendChild(p);}else{clss.forEach(x=>{const row=document.createElement("div");row.className="list-item";const left=document.createElement("div");const nm=document.createElement("div");nm.className="item-title";nm.textContent=x.name;const idEl=document.createElement("div");idEl.className="item-sub";idEl.textContent=x.id;left.appendChild(nm);left.appendChild(idEl);const acts=document.createElement("div");acts.className="item-acts";acts.appendChild(mkBtn("Hapus","btn-out-red btn-sm",async()=>{await api("/api/classes/"+encodeURIComponent(x.id),{method:"DELETE"});flash("Kelas "+x.name+" dihapus (otomatis sinkron ke APK)");loadAll();}));row.appendChild(left);row.appendChild(acts);cr.appendChild(row);});}',
  'renderTeachersList(ts);',
  'const sr=$("supRows");sr.textContent="";msgs.slice().reverse().forEach(x=>{const tr=document.createElement("tr");cell(tr,new Date(x.createdAtMillis||Date.now()).toLocaleString("id-ID",{day:"2-digit",month:"short",hour:"2-digit",minute:"2-digit"}));const tdG=cell(tr,(x.teacherName||"-")+" (@"+(x.teacherUsername||"-")+")");tdG.style.cursor="pointer";tdG.style.fontWeight="700";tdG.onclick=()=>{$("supUser").value=x.teacherUsername||"";};cell(tr,x.roomName||"-");const tdS=document.createElement("td");tdS.appendChild(mkBadge(x.sender==="admin"?"Admin IT":"Guru",x.sender==="admin"?"b-blue":"b-gold"));tr.appendChild(tdS);cell(tr,x.text||"");sr.appendChild(tr);});}',
  'function startAdminLoops(){if(autoTmr)clearInterval(autoTmr);autoTmr=setInterval(()=>{if(isAdminLoggedIn)loadAll(true).catch(()=>{});},10000);if(totpTick)clearInterval(totpTick);totpTick=setInterval(()=>{if(dashTotpRem>0){dashTotpRem--;renderDashTotp();}if(pairCodeRaw)renderPairCode();},1000);}',
  'async function enterAdminDash(){isAdminLoggedIn=true;$("loginErr").textContent="";$("topApkBar").classList.add("hide");$("loginWrap").classList.add("hide");$("appBox").classList.remove("hide");await loadAll(false);startAdminLoops();}',
  'async function doLogout(){isAdminLoggedIn=false;apiToken="";if(autoTmr){clearInterval(autoTmr);autoTmr=null;}if(totpTick){clearInterval(totpTick);totpTick=null;}try{await fetch("/api/admin/logout",{method:"POST",credentials:"same-origin",headers:adminHeaders("application/json")});}catch{}$("tokIn").value="";$("otpIn").value="";$("appBox").classList.add("hide");$("topApkBar").classList.remove("hide");$("loginWrap").classList.remove("hide");}',
  '$("reqOtpBtn").onclick=async()=>{const btn=$("reqOtpBtn");btn.disabled=true;$("loginErr").textContent="";try{const r=await fetch("/api/admin/request-otp",{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-Requested-With":"ifp-admin"},body:"{}"});const d=await r.json();if(!r.ok||!d.ok){$("loginErr").textContent=d.error||"Gagal kirim kode OTP ke Telegram";if(d.needsTokenSetup)$("tokFallbackBox").open=true;}else{$("loginErr").style.color="var(--blue)";$("loginErr").textContent="Kode OTP 6 digit & link 1-klik terkirim ke Telegram Admin"+(d.botUsername?(" (@"+d.botUsername+")"):"")+"! Berlaku 3 menit.";$("otpIn").focus();}}catch(e){$("loginErr").style.color="var(--red)";$("loginErr").textContent="Server tidak terjangkau";}finally{btn.disabled=false;}};',
  '$("otpLoginBtn").onclick=async()=>{const code=$("otpIn").value.replace(/\\D/g,"").slice(0,6);$("loginErr").style.color="var(--red)";$("loginErr").textContent="";if(code.length!==6){$("loginErr").textContent="Masukkan 6 digit kode OTP dari Telegram Admin";return;}try{const r=await fetch("/api/admin/telegram-login",{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-Requested-With":"ifp-admin"},body:JSON.stringify({code,rememberMe:$("admRemember").checked})});const d=await r.json();if(!r.ok||!d.ok){$("loginErr").textContent=d.error||"Kode OTP salah atau kedaluwarsa";return;}apiToken=d.sessionToken||"";$("otpIn").value="";await enterAdminDash();}catch(e){apiToken="";$("loginErr").textContent=e.message||"Gagal masuk dengan OTP";}};',
  '$("otpIn").addEventListener("keydown",e=>{if(e.key==="Enter")$("otpLoginBtn").click();});',
  '$("loginBtn").onclick=async()=>{const rawTok=$("tokIn").value.trim();$("loginErr").style.color="var(--red)";$("loginErr").textContent="";if(!rawTok){$("loginErr").textContent="Masukkan API Token Sekolah";return;}try{const r=await fetch("/api/admin/token-login",{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-Requested-With":"ifp-admin"},body:JSON.stringify({apiToken:rawTok,rememberMe:$("admRemember").checked})});const d=await r.json();if(!r.ok||!d.ok){$("loginErr").textContent=d.error||"Token API Admin salah";return;}apiToken=d.sessionToken||"";$("tokIn").value="";await enterAdminDash();}catch(e){apiToken="";$("loginErr").textContent=e.message||"Token API Admin salah";}};',
  '$("tokIn").addEventListener("keydown",e=>{if(e.key==="Enter")$("loginBtn").click();});',
  '$("logoutBtn").onclick=doLogout;$("sideLogoutBtn").onclick=doLogout;',
  '$("refreshBtn").onclick=()=>loadAll(false);',
  '$("genPairCodeBtn").onclick=async()=>{try{const r=await api("/api/pairing/code",{method:"POST",body:"{}"});if(r&&r.code){pairCodeRaw=String(r.code);pairExpMs=Number(r.expiresAtMillis||0);renderPairCode();flash("Kode Pairing 6 digit dibuat: "+pairCodeRaw+" (berlaku 10 menit). Ketik di APK Panel IFP kelas!");}}catch(e){flash("Gagal membuat kode pairing: "+e.message);}};',
  '$("copyPairCodeBtn").onclick=async()=>{if(!pairCodeRaw)return;try{await navigator.clipboard.writeText(pairCodeRaw);flash("Kode Pairing disalin: "+pairCodeRaw);}catch{flash("Kode Pairing: "+pairCodeRaw);}};',
  '$("revokePairCodeBtn").onclick=async()=>{try{await api("/api/pairing/code",{method:"POST",body:JSON.stringify({revoke:true})});pairCodeRaw="";pairExpMs=0;renderPairCode();flash("Kode Pairing dibatalkan.");}catch(e){flash("Gagal membatalkan kode: "+e.message);}};',
  '$("dashEmBtn").onclick=async()=>{const btn=$("dashEmBtn");btn.disabled=true;try{const mins=emDurMin||120;const label=mins<60?("Darurat "+mins+"m"):(mins===60?"Darurat 1 Jam":(mins<1440?("Darurat "+(mins/60)+" Jam"):("Darurat "+(mins/1440)+" Hari")));const suffix=String(Math.floor(100+Math.random()*900));const username="darurat"+suffix;const expiresAtMillis=Date.now()+mins*60000;const r=await api("/api/teachers",{method:"POST",body:JSON.stringify({name:label,username,expiresAtMillis})});if(!r||!r.teacher)throw new Error("Server tidak mengonfirmasi penyimpanan token darurat.");dashEmText="Token Darurat IFP SMK BKC Ciawi\\n"+r.teacher.name+" | Username: "+r.teacher.username+"\\nToken 6 digit: "+(r.generatedToken||"");$("dashEmTxt").textContent=dashEmText;$("dashEmBox").classList.remove("hide");flash("Token darurat dibuat & tersimpan permanen di server!");await loadAll(false);}catch(e){flash("Gagal membuat token darurat: "+e.message);}finally{btn.disabled=false;}};',
  '$("copyDashEmBtn").onclick=async()=>{if(!dashEmText)return;try{await navigator.clipboard.writeText(dashEmText);flash("Token darurat disalin!");}catch{flash("Salin manual dari kotak kuning.");}};',
  '$("closeDashEmBtn").onclick=()=>$("dashEmBox").classList.add("hide");',
  '$("dashLockAllBtn").onclick=async()=>{try{const r=await api("/api/devices/lock-all",{method:"POST",body:JSON.stringify({reason:"web_lock_all"})});flash("Semua panel dikunci ("+(r.lockedCount||0)+" panel)");loadAll(false);}catch(e){flash("Gagal mengunci semua panel: "+e.message);}};',
  '$("lockAllBtn").onclick=()=>$("dashLockAllBtn").click();',
  'async function toggleAllGuards(enabled){try{const r=await api("/api/devices/guard-all",{method:"POST",body:JSON.stringify({enabled:Boolean(enabled),reason:enabled?"web_guard_all_on":"web_guard_all_off"})});flash("Saklar semua panel ("+(r.updatedCount||0)+" unit): "+(enabled?"ON (Terkunci)":"OFF (Bebas Android)"));loadAll(false);}catch(e){flash("Gagal mengubah saklar semua panel: "+e.message);}}',
  'if($("dashGuardAllOnBtn"))$("dashGuardAllOnBtn").onclick=()=>toggleAllGuards(true);',
  'if($("dashGuardAllOffBtn"))$("dashGuardAllOffBtn").onclick=()=>toggleAllGuards(false);',
  'if($("devGuardAllOnBtn"))$("devGuardAllOnBtn").onclick=()=>toggleAllGuards(true);',
  'if($("devGuardAllOffBtn"))$("devGuardAllOffBtn").onclick=()=>toggleAllGuards(false);',
  '$("copyGuruLinkBtn").onclick=async()=>{const u=location.origin+"/guru";try{await navigator.clipboard.writeText(u);flash("Link Portal Guru disalin: "+u);}catch{flash("Bagikan link Portal Guru: "+u);}};',
  '$("copyPortalBtn").onclick=()=>$("copyGuruLinkBtn").click();',
  '$("copyApkBtn").onclick=async()=>{const u=location.origin+"/download/apk";try{await navigator.clipboard.writeText(u);flash("Link Unduh APK disalin: "+u);}catch{flash("Link Unduh APK: "+u);}};',
  '$("copyApkTabBtn").onclick=()=>$("copyApkBtn").click();',
  '$("copyCredsBtn").onclick=async()=>{if(!lastCredText)return;try{await navigator.clipboard.writeText(lastCredText);flash("Daftar akun guru berhasil disalin! Siap ditempel ke WhatsApp.");}catch{flash("Salin manual teks dari kotak kuning di atas.");}};',
  '$("downloadBackupBtn").onclick=async()=>{try{const r=await fetch("/api/backup",{credentials:"same-origin",headers:adminHeaders()});const blob=await r.blob();const a=document.createElement("a");a.href=URL.createObjectURL(blob);a.download="backup-ifp-bkc.json";a.click();flash("File cadangan data berhasil diunduh");}catch(e){flash("Gagal mengunduh cadangan");}};',
  'async function downloadAdminFile(url,fname,okMsg){try{const r=await fetch(url,{credentials:"same-origin",headers:adminHeaders()});if(!r.ok)throw new Error("HTTP "+r.status);const blob=await r.blob();const a=document.createElement("a");a.href=URL.createObjectURL(blob);a.download=fname;a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1500);flash(okMsg);}catch(e){flash("Gagal mengunduh "+fname+": "+e.message);}}',
  '$("dlKioskBatBtn").onclick=()=>downloadAdminFile("/api/kiosk/installer.bat","PASANG_KIOSK_IFP.bat","PASANG_KIOSK_IFP.bat (Mode Batch 1-Wi-Fi + apk_tambahan) berhasil diunduh!");',
  '$("dlKioskShBtn").onclick=()=>downloadAdminFile("/api/kiosk/installer.sh","PASANG_KIOSK_IFP.sh","PASANG_KIOSK_IFP.sh (Mode Batch 1-Wi-Fi + apk_tambahan) berhasil diunduh!");',
  '$("dlKioskCsvBtn").onclick=()=>downloadAdminFile("/api/kiosk/daftar-ifp.csv","daftar_ifp.csv","Template daftar_ifp.csv berhasil diunduh! Isi IP Hisense tiap kelas lalu jalankan Mode Batch 1-Wi-Fi.");',
  '$("copyBugjaegerBtn").onclick=async()=>{try{const rm=$("kioskRoomIn").value.trim()||"Ruang IFP";const r=await api("/api/kiosk/bugjaeger?room="+encodeURIComponent(rm));const cmd=String(r.command||"");if(!cmd)throw new Error("Perintah kosong");try{await navigator.clipboard.writeText(cmd);flash("Perintah Bugjaeger 1-baris disalin untuk "+rm+"! Tempel di tab Command Bugjaeger.");}catch{flash(cmd);}}catch(e){flash("Gagal membuat perintah Bugjaeger: "+e.message);}};',
  '$("uploadMAppBtn").onclick=()=>{const f=$("mAppFileIn").files&&$("mAppFileIn").files[0];if(!f){flash("Pilih file .apk aplikasi sekolah terlebih dahulu.");return;}const nm=$("mAppNameIn").value.trim()||f.name.replace(/\\.apk$/i,"");const tgt=$("mAppTargetSel").value||"ALL";const btn=$("uploadMAppBtn"),prog=$("mAppUploadProg");btn.disabled=true;btn.textContent="Mengunggah...";prog.classList.remove("hide");prog.textContent="Mengunggah "+f.name+" (0%)...";const qs="?name="+encodeURIComponent(nm)+"&targetScope="+encodeURIComponent(tgt==="ALL"?"ALL":"SELECTED")+(tgt!=="ALL"?("&targetDeviceIds="+encodeURIComponent(tgt)):"");const xhr=new XMLHttpRequest();xhr.open("POST","/api/managed-apps/upload"+qs,true);xhr.withCredentials=true;const hdrs=adminHeaders("application/octet-stream");Object.keys(hdrs).forEach(k=>xhr.setRequestHeader(k,hdrs[k]));xhr.upload.onprogress=e=>{if(e.lengthComputable){const p=Math.min(99,Math.round(e.loaded*100/e.total));prog.textContent="Mengunggah "+f.name+" ("+p+"% · "+(e.loaded/1048576).toFixed(1)+"/"+(e.total/1048576).toFixed(1)+" MB)...";}};xhr.onload=()=>{btn.disabled=false;btn.textContent="Unggah & Sebarkan ke IFP";prog.classList.add("hide");let d={};try{d=JSON.parse(xhr.responseText||"{}");}catch{}if(xhr.status>=200&&xhr.status<300&&d.ok){$("mAppFileIn").value="";$("mAppNameIn").value="";flash("APK "+(d.app&&d.app.name||nm)+" siap disebarkan! Semua panel IFP Device Owner akan otomatis Silent-Install lewat Wi-Fi.");loadAll(false);}else{flash("Gagal mengunggah APK sekolah: "+(d.error||("HTTP "+xhr.status)));}};xhr.onerror=()=>{btn.disabled=false;btn.textContent="Unggah & Sebarkan ke IFP";prog.classList.add("hide");flash("Koneksi terputus saat mengunggah APK sekolah.");};xhr.send(f);};',
  '$("restoreBackupBtn").onclick=async()=>{const f=$("restoreBackupFile").files&&$("restoreBackupFile").files[0];if(!f){flash("Pilih file backup-ifp-bkc.json terlebih dahulu");return;}const btn=$("restoreBackupBtn");btn.disabled=true;btn.textContent="Memulihkan...";try{const txt=await f.text();JSON.parse(txt);const r=await api("/api/restore",{method:"POST",body:txt});$("restoreBackupFile").value="";flash("Berhasil memulihkan "+r.teachersCount+" guru & "+r.classesCount+" kelas dari file backup! Otomatis tersinkron ke semua APK.");await loadAll(false);}catch(e){flash("Gagal memulihkan backup: "+e.message);}finally{btn.disabled=false;btn.textContent="Pulihkan Backup (.json)";}};',
  '$("saveTgBtn").onclick=async()=>{try{const telegramBotToken=$("setTgTok").value.trim();const adminChatIds=$("setAdminIds").value.trim();const payload={adminChatIds};if(telegramBotToken)payload.telegramBotToken=telegramBotToken;const r=await api("/api/settings",{method:"POST",body:JSON.stringify(payload)});$("setTgTok").value="";flash(r.botUsername?("Bot Telegram aktif: @"+r.botUsername+"! Coba tekan Tes Kirim Telegram."):(r.telegramError?("Tersimpan, tetapi cek token: "+r.telegramError):"Pengaturan Bot Telegram tersimpan."));loadAll(false);}catch(e){flash("Gagal menyimpan Bot Telegram: "+e.message);}};',
  '$("clearTgBtn").onclick=async()=>{try{await api("/api/settings",{method:"POST",body:JSON.stringify({clearTelegramToken:true})});$("setTgTok").value="";flash("Token Bot Telegram dihapus / dinonaktifkan.");loadAll(false);}catch(e){flash("Gagal menonaktifkan Bot: "+e.message);}};',
  '$("testTgBtn").onclick=async()=>{try{const r=await api("/api/settings/telegram-test",{method:"POST"});flash(r.ok?("Berhasil! Pesan tes terkirim ke "+r.sentCount+" Admin Telegram (@"+(r.botUsername||"bot")+")."):("Gagal tes Telegram: "+(r.error||"Periksa Token Bot & Chat ID Admin, pastikan sudah klik Start di bot.")));}catch(e){flash("Gagal tes Telegram: "+e.message);}};',
  '$("saveAlertBtn").onclick=async()=>{try{const offlineAlertEnabled=$("setOffAlert").checked;const offlineAlertMinutes=Number($("setOffMin").value||2);const schoolHoursWib=$("setHours").value.trim()||"06-17";const otaAutoUpdateEnabled=$("setOtaAuto").checked;const otaWindowHoursWib=$("setOtaHours").value.trim()||"15-22";await api("/api/settings",{method:"POST",body:JSON.stringify({offlineAlertEnabled,offlineAlertMinutes,schoolHoursWib,otaAutoUpdateEnabled,otaWindowHoursWib})});flash("Pengaturan notifikasi offline, jam sekolah & Auto-Update OTA tersimpan.");loadAll(false);}catch(e){flash("Gagal menyimpan pengaturan: "+e.message);}};',
  '$("saveAnnBtn").onclick=async()=>{try{const text=$("annIn").value.trim();await api("/api/announcement",{method:"POST",body:JSON.stringify({text})});flash("Pengumuman layar IFP diperbarui & tersinkron ke semua panel");loadAll(false);}catch(e){flash("Gagal menyimpan pengumuman: "+e.message);}};',
  'async function triggerGithubApkSync(btn,idleTxt){btn.disabled=true;btn.textContent="Menarik dari GitHub...";try{const r=await api("/api/apk/sync-github",{method:"POST",body:"{}"});const vTag=fmtVerTag(r.versionName,r.versionCode);const vInfo=vTag?(" "+vTag):"";const mb=r.sizeBytes>0?(" ("+(r.sizeBytes/1048576).toFixed(2)+" MB)"):"";flash(r.message||("APK"+vInfo+mb+" siap di menu Unduh APK!"));loadAll(false);}catch(e){flash("Gagal menarik APK dari GitHub: "+e.message);}finally{btn.disabled=false;btn.textContent=idleTxt;}}',
  '$("syncGhApkBtn").onclick=()=>triggerGithubApkSync($("syncGhApkBtn"),"Tarik APK Terbaru dari GitHub");',
  '$("topSyncGhBtn").onclick=()=>triggerGithubApkSync($("topSyncGhBtn"),"Tarik APK GitHub");',
  '$("dashSyncGhBtn").onclick=()=>triggerGithubApkSync($("dashSyncGhBtn"),"Tarik APK dari GitHub");',
  '$("uploadApkBtn").onclick=async()=>{const f=$("apkFileIn").files&&$("apkFileIn").files[0];if(!f){flash("Pilih file .apk terlebih dahulu");return;}const btn=$("uploadApkBtn");btn.disabled=true;btn.textContent="Mengunggah...";try{const r=await fetch("/api/apk/upload",{method:"POST",credentials:"same-origin",headers:adminHeaders("application/octet-stream"),body:f});const d=await r.json();if(!r.ok||!d.ok)throw new Error(d.error||"Gagal unggah APK");$("apkFileIn").value="";const vTag=fmtVerTag(d.versionName,d.versionCode);const vInfo=vTag?(" "+vTag):"";flash("APK terbaru"+vInfo+" berhasil diunggah ("+(d.sizeBytes/1048576).toFixed(2)+" MB)! Panel IFP akan otomatis update saat jam sore terkunci, atau klik Update Semua Panel Sekarang.");loadAll(false);}catch(e){flash("Gagal unggah APK: "+e.message);}finally{btn.disabled=false;btn.textContent="Unggah APK Manual";}};',
  '$("otaTriggerAllBtn").onclick=async()=>{try{const r=await api("/api/ota/trigger",{method:"POST",body:JSON.stringify({deviceId:"ALL"})});flash(r.ok?("Perintah update otomatis terkirim ke semua Panel IFP! Panel yang sedang terkunci akan mengunduh & memperbarui dirinya sendiri secara diam-diam."):("Gagal memicu update: "+(r.error||"APK belum diunggah.")));loadAll(false);}catch(e){flash("Gagal memicu update OTA: "+e.message);}};',
  '$("addClsBtn").onclick=async()=>{const name=$("clsName").value.trim();if(!name)return;const btn=$("addClsBtn");btn.disabled=true;try{await api("/api/classes",{method:"POST",body:JSON.stringify({name})});$("clsName").value="";flash("Kelas "+name+" tersimpan permanen & otomatis sinkron ke APK!");await loadAll(false);}catch(e){flash("Gagal menyimpan kelas: "+e.message);}finally{btn.disabled=false;}};',
  '$("clsName").addEventListener("keydown",e=>{if(e.key==="Enter")$("addClsBtn").click();});',
  '$("importClsBtn").onclick=async()=>{const f=$("clsImportFile").files&&$("clsImportFile").files[0];if(!f){flash("Pilih file Excel (.xlsx) atau .csv kelas terlebih dahulu");return;}const btn=$("importClsBtn");btn.disabled=true;btn.textContent="Mengimpor...";try{const r=await fetch("/api/classes/import",{method:"POST",credentials:"same-origin",headers:adminHeaders("application/octet-stream"),body:f});const d=await r.json();if(!r.ok||!d.ok)throw new Error(d.error||"Gagal import kelas");$("clsImportFile").value="";flash("Berhasil mengimpor "+d.importedCount+" kelas dari file! Otomatis sinkron ke APK.");loadAll(false);}catch(e){flash("Gagal import kelas: "+e.message);}finally{btn.disabled=false;btn.textContent="Import Excel Kelas (.xlsx / .csv)";}};',
  '$("importTBtn").onclick=async()=>{const f=$("tImportFile").files&&$("tImportFile").files[0];if(!f){flash("Pilih file Excel (.xlsx) atau .csv daftar guru terlebih dahulu");return;}const btn=$("importTBtn");btn.disabled=true;btn.textContent="Mengimpor...";try{const r=await fetch("/api/teachers/import",{method:"POST",credentials:"same-origin",headers:adminHeaders("application/octet-stream"),body:f});const d=await r.json();if(!r.ok||!d.ok)throw new Error(d.error||"Gagal import guru");$("tImportFile").value="";showCreds(d.created||[]);flash("Berhasil mengimpor "+d.importedCount+" guru"+(d.rfidCount?(" ("+d.rfidCount+" kartu RFID terhubung)"):"")+"! Tersimpan permanen & sinkron ke Panel IFP.");loadAll(false);}catch(e){flash("Gagal import guru: "+e.message);}finally{btn.disabled=false;btn.textContent="Import Excel Guru & RFID (.xlsx / .csv)";}};',
  '$("tRfid").addEventListener("keydown",e=>{if(e.key==="Enter"){e.preventDefault();const v=$("tRfid").value.trim();if(v)flash("Kartu RFID terbaca ("+v+"). Klik Simpan / Buat Token untuk menyimpan.");if(!$("tName").value.trim())$("tName").focus();else $("addTBtn").focus();}});',
  '$("addTBtn").onclick=async()=>{const mins=Number($("tDur").value||0);const name=$("tName").value.trim()||(mins>0?"Token Darurat ("+mins+"m)":"");if(!name){flash("Isi Nama Guru terlebih dahulu.");return;}const rawTokIn=$("tTok").value.replace(/\\D/g,"");if(rawTokIn.length>0&&rawTokIn.length!==6){flash("Token manual harus tepat 6 angka (atau kosongkan agar dibuat acak otomatis).");return;}const btn=$("addTBtn");btn.disabled=true;try{const username=$("tUser").value.trim().replace(/^@/,"");const rawToken=rawTokIn.slice(0,6);const rfidUid=$("tRfid").value.trim();const telegramUserId=$("tTg").value.replace(/\\D/g,"");const expiresAtMillis=mins>0?(Date.now()+mins*60000):0;const r=await api("/api/teachers",{method:"POST",body:JSON.stringify({name,username,rawToken,rfidUid,telegramUserId,expiresAtMillis})});if(!r||!r.teacher)throw new Error("Server tidak mengonfirmasi penyimpanan akun guru.");const saved=r.teacher;const u=saved.username||username||"";$("tName").value="";$("tUser").value="";$("tTok").value="";$("tRfid").value="";$("tTg").value="";$("tDur").value="0";showCreds([{id:saved.id,name:saved.name,username:u,token:r.generatedToken||rawToken}]);flash("Tersimpan permanen di server & sinkron ke APK: "+saved.name+(u?" (@"+u+")":"")+(r.generatedToken?" · Token: "+r.generatedToken:"")+(saved.savedRfid?" · RFID: "+saved.savedRfid:""));await loadAll(false);}catch(e){flash("GAGAL menyimpan guru: "+e.message);}finally{btn.disabled=false;}};',
  'async function submitRfidModal(uidVal){if(!rfidTargetTeacher)return;const btn=$("saveRfidModalBtn");btn.disabled=true;$("rfidModalErr").textContent="";try{const r=await api("/api/teachers/"+encodeURIComponent(rfidTargetTeacher.id)+"/rfid",{method:"POST",body:JSON.stringify({rfidUid:uidVal})});const nm=rfidTargetTeacher.name;closeRfidModal();flash(uidVal?("Kartu RFID ("+(r.savedRfid||uidVal)+") tersimpan untuk "+nm+" & sinkron ke semua Panel IFP!"):("Kartu RFID "+nm+" dihapus."));await loadAll(false);}catch(e){$("rfidModalErr").textContent=e.message||"Gagal menyimpan kartu RFID";}finally{btn.disabled=false;}}',
  '$("closeRfidModalBtn").onclick=closeRfidModal;$("cancelRfidModalBtn").onclick=closeRfidModal;',
  '$("saveRfidModalBtn").onclick=()=>submitRfidModal($("rfidModalIn").value.trim());',
  '$("clearRfidModalBtn").onclick=()=>submitRfidModal("");',
  '$("rfidModalIn").addEventListener("keydown",e=>{if(e.key==="Enter"){e.preventDefault();submitRfidModal($("rfidModalIn").value.trim());}});',
  '$("supSendBtn").onclick=async()=>{const teacherUsername=$("supUser").value.trim().replace(/^@/,"");const text=$("supTxt").value.trim();if(!teacherUsername||!text)return;try{await api("/api/support/reply",{method:"POST",body:JSON.stringify({teacherUsername,text})});$("supTxt").value="";flash("Balasan dikirim ke aplikasi Guru @"+teacherUsername);loadAll(false);}catch(e){flash("Gagal mengirim balasan: "+e.message);}};',
  '$("toggleAllTokBtn").onclick=()=>{showAllSavedTokens=!showAllSavedTokens;$("toggleAllTokBtn").textContent=showAllSavedTokens?"Sembunyikan Token":"Tampilkan Semua Token";renderTeachersList(allTeachersCache);};',
  '$("copyAllTeachersBtn").onclick=async()=>{const list=allTeachersCache.filter(x=>x.active!==false);if(!list.length){flash("Belum ada guru terdaftar.");return;}const lines=list.map((x,i)=>(i+1)+". "+x.name+" | Username: "+(x.username||"-")+" | Token: "+(x.savedToken||"(reset untuk tampil)")+(x.savedRfid?(" | RFID: "+x.savedRfid):""));const txt="Daftar Akun Portal Guru IFP SMK BKC ("+location.origin+"/guru)\\n"+lines.join("\\n");try{await navigator.clipboard.writeText(txt);flash("Semua daftar akun & token guru ("+list.length+" guru) disalin!");}catch{flash("Gagal menyalin otomatis — gunakan tombol Unduh CSV.");}};',
  '$("exportTeachersCsvBtn").onclick=()=>{const list=allTeachersCache;if(!list.length){flash("Belum ada guru terdaftar.");return;}const q=String.fromCharCode(34);const esc=v=>q+String(v||"").replace(/"/g,q+q)+q;const rows=["Nama Guru,Username,Token 6 Digit,UID Kartu RFID,ID Telegram"].concat(list.map(x=>[esc(x.name),esc(x.username),esc(x.savedToken||""),esc(x.savedRfid||""),esc(x.telegramUserId||"")].join(",")));const blob=new Blob(["\\uFEFF"+rows.join("\\n")],{type:"text/csv;charset=utf-8"});const a=document.createElement("a");a.href=URL.createObjectURL(blob);a.download="daftar-guru-token-rfid-ifp-bkc.csv";a.click();flash("Daftar guru, token & UID RFID ("+list.length+" guru) diunduh sebagai CSV.");};',
  '$("printCredsBtn").onclick=()=>openCardModal(lastCredList);',
  '$("printAllCardsBtn").onclick=()=>openCardModal(allTeachersCache.filter(x=>x.active!==false));',
  '$("closeCardModalBtn").onclick=()=>$("cardModal").classList.add("hide");',
  '$("cancelCardModalBtn").onclick=()=>$("cardModal").classList.add("hide");',
  '$("fillMissingTokBtn").onclick=async()=>{const btn=$("fillMissingTokBtn");btn.disabled=true;btn.textContent="Mengisi token...";let cnt=0;try{for(const item of cardDrafts){if(String(item.token||"").length===6||!item.id)continue;const r=await api("/api/teachers/"+encodeURIComponent(item.id)+"/reset-token",{method:"POST"});if(r&&r.teacher&&r.teacher.token){item.token=String(r.teacher.token);knownTokens[item.id]=item.token;if(item.username)knownTokens[item.username]=item.token;cnt++;}}renderCardModal();flash(cnt>0?(cnt+" token baru dibuat & siap dicetak ke PDF!"):("Semua kartu sudah memiliki token 6 digit."));}catch(e){flash("Gagal mengisi token: "+e.message);}finally{btn.disabled=false;btn.textContent="Reset & Isi Token Otomatis yg Kosong";}};',
  '$("doPrintCardsBtn").onclick=()=>{const mode=$("cardLayoutSel").value;const sheet=$("printSheet");sheet.textContent="";const wrap=document.createElement("div");wrap.className=mode==="cr80"?"print-cr80":"print-a4-grid";cardDrafts.forEach(item=>wrap.appendChild(buildIdCardEl(item)));sheet.appendChild(wrap);$("printPageStyle").textContent=mode==="cr80"?"@page{size:85.6mm 54mm;margin:0;}":"@page{size:A4 portrait;margin:10mm;}";document.body.classList.add("printing-cards");const cleanup=()=>document.body.classList.remove("printing-cards");window.addEventListener("afterprint",cleanup,{once:true});setTimeout(()=>{window.print();setTimeout(cleanup,1500);},120);};',
  '(async function bootAdmin(){try{const sp=new URLSearchParams(location.search);const magic=sp.get("tg");if(magic){try{history.replaceState(null,"",location.pathname);}catch{}const r=await fetch("/api/admin/telegram-login",{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-Requested-With":"ifp-admin"},body:JSON.stringify({magicToken:magic,rememberMe:true})});const d=await r.json();if(r.ok&&d.ok){apiToken=d.sessionToken||"";await enterAdminDash();flash("Berhasil masuk otomatis lewat link Telegram Admin!");return;}$("loginErr").textContent=d.error||"Link Telegram sudah kedaluwarsa atau sudah dipakai. Ketik /login lagi di Bot Telegram.";}const sr=await fetch("/api/admin/session",{credentials:"same-origin"});const sd=await sr.json();if(sr.ok&&sd&&sd.authenticated){await enterAdminDash();return;}const hr=await fetch("/api/health");const hd=await hr.json();if(hd&&!hd.telegramAdminReady){$("tgLoginHint").textContent="Bot Telegram Admin belum diatur. Masuk dulu 1x pakai API Token di bawah (centang Ingat saya), lalu aktifkan Bot di menu Server & Bot.";$("tokFallbackBox").open=true;}}catch{}})();',
  '</script></body></html>'
].join('');

const TEACHER_HTML = [
  '<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">',
  '<meta name="theme-color" content="#2563EB"><meta name="apple-mobile-web-app-capable" content="yes"><meta name="apple-mobile-web-app-title" content="Portal Guru BKC">',
  '<link rel="manifest" href="/manifest.webmanifest"><link rel="icon" type="image/svg+xml" href="/icon.svg"><link rel="apple-touch-icon" href="/icon.svg">',
  '<title>Portal Guru — IFP SMK Bhakti Kencana Ciawi</title><style>',
  ':root{--bg:#F4F7FB;--card:#FFFFFF;--ink:#0F172A;--muted:#64748B;--border:#E2E8F0;--primary:#2563EB;--primary-dk:#1D4ED8;--primary-soft:#DBEAFE;--gold:#B47408;--gold-soft:#FEF3C7;--danger:#DC2626;--danger-soft:#FEE2E2;--indigo:#4F46E5;--indigo-soft:#E0E7FF;--sky:#0284C7;--sky-soft:#E0F2FE;--violet:#7C3AED;--violet-soft:#EDE9FE;--rose:#E11D48;--rose-soft:#FFE4E6;--sidebar-w:276px;--radius:14px;--shadow:0 6px 22px rgba(15,23,42,.06)}',
  '*{box-sizing:border-box;-webkit-tap-highlight-color:transparent;font-family:system-ui,-apple-system,"Segoe UI",Roboto,Helvetica,Arial,sans-serif}',
  'html,body{margin:0;padding:0;min-height:100vh;background:var(--bg);color:var(--ink)}',
  'button,input,select{font-family:inherit}',
  '.hide{display:none!important}',
  '.svg-ic{width:18px;height:18px;flex-shrink:0;display:inline-block;vertical-align:middle}',
  '.svg-ic-lg{width:22px;height:22px;flex-shrink:0}',
  '.login-shell{min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px;background:radial-gradient(circle at 12% 10%,rgba(37,99,235,.14),transparent 42%),radial-gradient(circle at 88% 85%,rgba(180,116,8,.14),transparent 45%),linear-gradient(160deg,#F8FAFC 0%,#EFF6FF 55%,#F4F7FB 100%)}',
  '.login-card{width:100%;max-width:440px;background:#fff;border:1px solid var(--border);border-radius:22px;padding:26px 24px;box-shadow:0 20px 50px rgba(15,23,42,.09)}',
  '.login-brand{display:flex;align-items:center;gap:12px;margin-bottom:16px}',
  '.login-brand img{width:52px;height:52px;border-radius:14px;box-shadow:0 6px 16px rgba(37,99,235,.18)}',
  '.login-brand h1{margin:0;font-size:19px;font-weight:800;color:var(--ink)}',
  '.login-brand p{margin:3px 0 0;font-size:12.5px;color:var(--gold);font-weight:700}',
  '.seg{display:flex;gap:6px;margin-bottom:16px;background:#F1F5F9;padding:4px;border-radius:12px;border:1px solid var(--border)}',
  '.seg a,.seg span{flex:1;text-align:center;text-decoration:none;padding:9px;border-radius:9px;font-weight:800;font-size:13px}',
  '.seg .on{background:var(--primary);color:#fff;box-shadow:0 3px 10px rgba(37,99,235,.22)}.seg .off{color:var(--muted)}',
  '.app-shell{display:flex;min-height:100vh}',
  '.sidebar{width:var(--sidebar-w);background:#fff;border-right:1px solid var(--border);display:flex;flex-direction:column;position:fixed;top:0;bottom:0;left:0;z-index:45;transition:transform .24s ease,width .24s ease;overflow-y:auto}',
  '.sidebar.collapsed{width:0;border-right:none;overflow:hidden}',
  '.sb-backdrop{position:fixed;inset:0;background:rgba(15,23,42,.48);backdrop-filter:blur(3px);z-index:40}',
  '.sb-head{padding:15px 16px 13px;border-bottom:1px solid var(--border);display:flex;align-items:center;justify-content:space-between;gap:10px}',
  '.sb-brand{display:flex;align-items:center;gap:10px;min-width:0}',
  '.sb-brand img{width:38px;height:38px;border-radius:11px;box-shadow:0 3px 10px rgba(37,99,235,.16);flex-shrink:0}',
  '.sb-brand-t{font-size:14px;font-weight:800;color:var(--ink);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}',
  '.sb-brand-s{font-size:11px;font-weight:700;color:var(--gold)}',
  '.sb-profile{margin:12px 14px 6px;padding:12px;border-radius:14px;background:linear-gradient(135deg,#EFF6FF 0%,#F8FAFC 100%);border:1px solid #BFDBFE;display:flex;align-items:center;gap:11px}',
  '.avatar-c{width:42px;height:42px;border-radius:12px;background:linear-gradient(135deg,var(--primary),var(--indigo));color:#fff;font-weight:800;font-size:15px;display:flex;align-items:center;justify-content:center;flex-shrink:0;box-shadow:0 4px 10px rgba(37,99,235,.25)}',
  '.sb-sec{padding:10px 16px 5px;font-size:11px;font-weight:800;color:var(--muted);text-transform:uppercase;letter-spacing:.7px;display:flex;align-items:center;justify-content:space-between}',
  '.sb-nav{padding:0 10px;display:flex;flex-direction:column;gap:3px}',
  '.sb-item{width:100%;display:flex;align-items:center;gap:10px;padding:10px 12px;border:none;border-radius:11px;background:transparent;color:#334155;font-size:13.5px;font-weight:700;cursor:pointer;text-align:left;transition:background .15s,color .15s;min-height:44px}',
  '.sb-item:hover{background:#F1F5F9;color:var(--ink)}',
  '.sb-item.active{background:var(--primary-soft);color:var(--primary-dk)}',
  '.sb-badge{margin-left:auto;font-size:11px;font-weight:800;padding:2px 8px;border-radius:999px;background:#F1F5F9;color:#475569}',
  '.sb-item.active .sb-badge{background:#fff;color:var(--primary-dk)}',
  '.sb-add-btn{border:none;background:var(--primary-soft);color:var(--primary-dk);border-radius:8px;padding:4px 9px;font-size:11px;font-weight:800;cursor:pointer;display:inline-flex;align-items:center;gap:4px}',
  '.sb-quota{margin:auto 14px 12px;padding:12px 13px;border-radius:13px;background:#F8FAFC;border:1px solid var(--border)}',
  '.sb-q-top{display:flex;justify-content:space-between;align-items:center;font-size:12px;font-weight:800;color:var(--ink);margin-bottom:6px}',
  '.prog{height:8px;border-radius:999px;background:#E2E8F0;overflow:hidden}',
  '.prog-fill{height:100%;border-radius:999px;background:linear-gradient(90deg,var(--primary),var(--indigo));transition:width .35s ease}',
  '.prog-fill.warn{background:linear-gradient(90deg,#D97706,#DC2626)}',
  '.sb-foot{padding:10px 14px 16px;border-top:1px solid var(--border);display:flex;gap:8px}',
  '.main-area{flex:1;min-width:0;margin-left:var(--sidebar-w);transition:margin-left .24s ease;display:flex;flex-direction:column;min-height:100vh}',
  '.main-area.expanded{margin-left:0}',
  '.topbar{position:sticky;top:0;z-index:25;background:rgba(255,255,255,.92);backdrop-filter:blur(12px);border-bottom:1px solid var(--border);padding:10px 18px;display:flex;align-items:center;justify-content:space-between;gap:12px}',
  '.tb-left{display:flex;align-items:center;gap:10px;min-width:0}',
  '.icon-btn{width:42px;height:42px;border-radius:11px;border:1px solid var(--border);background:#fff;color:var(--ink);display:inline-flex;align-items:center;justify-content:center;cursor:pointer;flex-shrink:0}',
  '.icon-btn:hover{background:#F1F5F9}',
  '.tb-title{font-size:16px;font-weight:800;color:var(--ink);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}',
  '.tb-sub{font-size:12px;color:var(--muted);font-weight:600}',
  '.content{width:100%;max-width:1120px;margin:0 auto;padding:18px 18px 88px}',
  '.card{background:var(--card);border:1px solid var(--border);border-radius:var(--radius);padding:18px;box-shadow:var(--shadow);margin-bottom:16px}',
  '.hero-card{background:linear-gradient(135deg,#1E3A8A 0%,#2563EB 60%,#3B82F6 100%);color:#fff;border:none;border-radius:18px;padding:22px;box-shadow:0 12px 30px rgba(37,99,235,.22);margin-bottom:16px;position:relative;overflow:hidden}',
  '.hero-card::after{content:"";position:absolute;right:-35px;top:-35px;width:150px;height:150px;border-radius:999px;background:rgba(255,255,255,.09);pointer-events:none}',
  '.hero-kicker{display:inline-flex;align-items:center;gap:6px;background:rgba(255,255,255,.16);padding:4px 10px;border-radius:999px;font-size:11.5px;font-weight:800;letter-spacing:.3px}',
  '.hero-h{margin:10px 0 4px;font-size:21px;font-weight:800;line-height:1.25}',
  '.hero-p{margin:0;font-size:13px;color:rgba(255,255,255,.88);line-height:1.45}',
  '.hero-actions{display:flex;flex-wrap:wrap;gap:10px;margin-top:16px}',
  '.grid-2{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}',
  '.grid-3{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:14px}',
  '.stat-box{background:#fff;border:1px solid var(--border);border-radius:14px;padding:14px 15px;display:flex;align-items:center;gap:12px;box-shadow:var(--shadow)}',
  '.stat-ic{width:44px;height:44px;border-radius:12px;display:flex;align-items:center;justify-content:center;flex-shrink:0}',
  '.lbl{display:block;font-size:12px;font-weight:700;color:#475569;margin-bottom:6px}',
  '.form-ctrl{width:100%;padding:11px 13px;border-radius:11px;border:1.5px solid #CBD5E1;background:#fff;color:var(--ink);font-size:14px;outline:none;transition:border-color .15s,box-shadow .15s}',
  '.form-ctrl:focus{border-color:var(--primary);box-shadow:0 0 0 3px rgba(37,99,235,.14)}',
  '.btn{display:inline-flex;align-items:center;justify-content:center;gap:8px;border:none;border-radius:11px;padding:11px 16px;font-size:13.5px;font-weight:800;cursor:pointer;min-height:44px;transition:transform .1s,opacity .15s,background .15s;text-decoration:none}',
  '.btn:active{transform:scale(.98)}',
  '.btn:disabled{opacity:.55;cursor:not-allowed}',
  '.btn-primary{background:var(--primary);color:#fff;box-shadow:0 4px 12px rgba(37,99,235,.24)}',
  '.btn-primary:hover{background:var(--primary-dk)}',
  '.btn-white{background:#fff;color:var(--primary-dk);box-shadow:0 4px 12px rgba(15,23,42,.12)}',
  '.btn-gold{background:var(--gold);color:#fff;box-shadow:0 4px 12px rgba(180,116,8,.22)}',
  '.btn-danger{background:var(--danger);color:#fff}',
  '.btn-soft{background:var(--primary-soft);color:var(--primary-dk)}',
  '.btn-outline{background:#fff;color:var(--ink);border:1.5px solid #CBD5E1}',
  '.btn-outline:hover{background:#F8FAFC}',
  '.btn-danger-soft{background:var(--danger-soft);color:var(--danger)}',
  '.btn-sm{padding:7px 11px;font-size:12px;min-height:36px;border-radius:9px}',
  '.btn-block{width:100%}',
  '.pill{display:inline-flex;align-items:center;gap:5px;padding:4px 10px;border-radius:999px;font-size:11.5px;font-weight:800}',
  '.pill-blue{background:var(--primary-soft);color:var(--primary-dk)}',
  '.pill-gold{background:var(--gold-soft);color:#92400E}',
  '.pill-danger{background:var(--danger-soft);color:var(--danger)}',
  '.pill-slate{background:#F1F5F9;color:#475569}',
  '.toolbar{display:flex;flex-wrap:wrap;gap:10px;align-items:center;margin-bottom:14px}',
  '.search-wrap{flex:1;min-width:210px;position:relative}',
  '.search-wrap input{padding-left:38px}',
  '.search-ic{position:absolute;left:12px;top:50%;transform:translateY(-50%);color:var(--muted);pointer-events:none}',
  '.chip-row{display:flex;gap:8px;overflow-x:auto;padding-bottom:6px;margin-bottom:12px}',
  '.chip{display:inline-flex;align-items:center;gap:6px;padding:8px 13px;border-radius:999px;border:1.5px solid var(--border);background:#fff;color:#334155;font-size:12.5px;font-weight:700;cursor:pointer;white-space:nowrap;min-height:38px}',
  '.chip.active{background:var(--primary);border-color:var(--primary);color:#fff}',
  '.mat-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(275px,1fr));gap:14px}',
  '.mat-card{background:#fff;border:1px solid var(--border);border-radius:15px;padding:15px;display:flex;flex-direction:column;gap:11px;box-shadow:0 4px 14px rgba(15,23,42,.04);transition:border-color .15s,transform .15s}',
  '.mat-card:hover{border-color:#93C5FD;transform:translateY(-1px)}',
  '.mat-top{display:flex;align-items:flex-start;gap:12px}',
  '.mat-ic{width:46px;height:46px;border-radius:12px;display:flex;align-items:center;justify-content:center;font-weight:900;font-size:12px;flex-shrink:0}',
  '.mat-title{font-size:14.5px;font-weight:800;color:var(--ink);line-height:1.3;word-break:break-word}',
  '.mat-meta{font-size:12px;color:var(--muted);margin-top:3px;word-break:break-word}',
  '.mat-tags{display:flex;flex-wrap:wrap;gap:6px}',
  '.mat-acts{display:flex;flex-wrap:wrap;gap:7px;margin-top:auto;padding-top:6px;border-top:1px dashed var(--border)}',
  '.totp-card{background:linear-gradient(135deg,#0F172A 0%,#1E293B 100%);color:#fff;border-radius:18px;padding:24px;text-align:center;box-shadow:0 12px 28px rgba(15,23,42,.18)}',
  '.totp-code{font-family:ui-monospace,SFMono-Regular,Consolas,monospace;font-size:40px;font-weight:900;letter-spacing:8px;color:#FBBF24;margin:10px 0}',
  '.chat-box{background:#F8FAFC;border:1px solid var(--border);border-radius:14px;padding:12px;max-height:360px;overflow-y:auto;display:flex;flex-direction:column;gap:9px}',
  '.bubble{max-width:84%;padding:10px 13px;border-radius:13px;font-size:13px;line-height:1.42}',
  '.b-me{align-self:flex-end;background:var(--primary);color:#fff;border-bottom-right-radius:4px}',
  '.b-adm{align-self:flex-start;background:#fff;color:var(--ink);border:1px solid var(--border);border-bottom-left-radius:4px}',
  '.b-meta{font-size:10.5px;opacity:.78;margin-bottom:3px;font-weight:700}',
  '.modal{position:fixed;inset:0;z-index:60;background:rgba(15,23,42,.62);backdrop-filter:blur(4px);display:flex;align-items:center;justify-content:center;padding:16px}',
  '.modal-card{width:100%;max-width:460px;background:#fff;border-radius:18px;padding:20px;box-shadow:0 24px 60px rgba(15,23,42,.28);max-height:92vh;overflow-y:auto}',
  '.modal-hd{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:14px}',
  '.modal-hd h3{margin:0;font-size:16.5px;font-weight:800;display:flex;align-items:center;gap:8px}',
  '.qr-view{position:relative;width:100%;aspect-ratio:1/1;border-radius:16px;overflow:hidden;background:#0F172A;border:2px solid var(--primary)}',
  '.qr-view video{width:100%;height:100%;object-fit:cover;display:block}',
  '.qr-frame{position:absolute;inset:14%;border:2px solid #60A5FA;border-radius:16px;box-shadow:0 0 0 999px rgba(15,23,42,.42);pointer-events:none}',
  '.qr-laser{position:absolute;left:8%;right:8%;height:3px;background:linear-gradient(90deg,transparent,#60A5FA,transparent);border-radius:999px;animation:qscan 2s ease-in-out infinite}',
  '@keyframes qscan{0%,100%{top:12%}50%{top:86%}}',
  '.toast{position:fixed;left:50%;bottom:84px;transform:translateX(-50%);background:#0F172A;color:#fff;padding:11px 18px;border-radius:999px;font-size:13px;font-weight:700;z-index:80;box-shadow:0 10px 28px rgba(15,23,42,.3);max-width:92vw;text-align:center}',
  '.empty-box{text-align:center;padding:34px 18px;border:2px dashed #CBD5E1;border-radius:16px;background:#fff;color:var(--muted)}',
  '.bnav{display:none;position:fixed;left:0;right:0;bottom:0;z-index:35;background:#fff;border-top:1px solid var(--border);padding:6px 8px calc(6px + env(safe-area-inset-bottom,0px));box-shadow:0 -6px 20px rgba(15,23,42,.06)}',
  '.bnav-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:4px;max-width:560px;margin:0 auto}',
  '.bnav-btn{border:none;background:transparent;color:var(--muted);padding:7px 4px;border-radius:11px;display:flex;flex-direction:column;align-items:center;gap:3px;font-size:11px;font-weight:700;cursor:pointer;min-height:48px}',
  '.bnav-btn.active{background:var(--primary-soft);color:var(--primary-dk)}',
  '@media(max-width:859px){.sidebar{transform:translateX(-100%);width:280px!important}.sidebar.open{transform:translateX(0)}.main-area{margin-left:0!important}.bnav{display:block}.grid-2,.grid-3{grid-template-columns:1fr}.content{padding:14px 13px 92px}}',
  '</style></head><body>',
  '<div id="gLogin" class="login-shell"><div class="login-card">',
  '<div class="login-brand"><img src="/icon.svg" alt="SMK BKC"><div><h1>Portal Guru IFP</h1><p>SMK Bhakti Kencana Ciawi · v' + SERVER_VERSION + '</p></div></div>',
  '<div class="seg"><span class="on">Portal Guru</span><a class="off" href="/admin">Admin Sekolah</a></div>',
  '<p style="margin:0 0 14px;font-size:13px;color:#475569;line-height:1.5">Masuk dengan akun guru Anda untuk mengunggah materi ajar pribadi, scan QR layar kelas, dan mengontrol Panel IFP 75".</p>',
  '<div style="margin-bottom:12px"><label class="lbl" for="gUser">Username atau Nama Guru</label><input id="gUser" class="form-ctrl" autocomplete="username" placeholder="Masukkan username atau nama guru"></div>',
  '<div style="margin-bottom:10px"><label class="lbl" for="gPass">Token / Password Guru (6 digit)</label><div style="display:flex;gap:8px"><input id="gPass" class="form-ctrl" type="password" inputmode="numeric" autocomplete="current-password" placeholder="Masukkan 6 angka token guru" style="flex:1"><button type="button" class="btn btn-outline btn-sm" id="gTogglePass">Lihat</button></div></div>',
  '<label style="display:flex;align-items:center;gap:8px;font-size:13px;font-weight:700;color:#334155;margin:10px 0 16px;cursor:pointer"><input id="gRemember" type="checkbox" checked style="width:18px;height:18px;accent-color:#2563EB"> Ingat login saya di perangkat ini</label>',
  '<button class="btn btn-primary btn-block" id="gLoginBtn" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"/><polyline points="10 17 15 12 10 7"/><line x1="15" y1="12" x2="3" y2="12"/></svg> Masuk Portal Guru</button>',
  '<div id="gLoginErr" style="margin-top:10px;font-size:12.5px;font-weight:700;color:var(--danger);min-height:18px"></div>',
  '<div style="margin-top:12px;padding-top:12px;border-top:1px solid var(--border);display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap"><span style="font-size:12px;color:var(--muted)">Akses cepat di HP tanpa install APK</span><button class="btn btn-soft btn-sm" id="pwaInstallBtn" type="button">Pasang Ikon HP</button></div>',
  '<div id="pwaTip" class="hide" style="margin-top:10px;padding:10px 12px;border-radius:10px;background:#EFF6FF;color:#1E40AF;font-size:12px;line-height:1.45"></div>',
  '</div></div>',
  '<div id="gApp" class="app-shell hide">',
  '<div id="sbBackdrop" class="sb-backdrop hide"></div>',
  '<aside id="gSidebar" class="sidebar">',
  '<div class="sb-head"><div class="sb-brand"><img src="/icon.svg" alt="BKC"><div><div class="sb-brand-t">Portal Guru IFP</div><div class="sb-brand-s">SMK BKC Ciawi</div></div></div><button class="icon-btn" id="sbCloseMobBtn" type="button" title="Tutup Sidebar" style="width:36px;height:36px"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg></button></div>',
  '<div class="sb-profile"><div class="avatar-c" id="gAvatar">GR</div><div style="min-width:0"><div id="gName" style="font-size:14px;font-weight:800;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">Guru</div><div id="gMeta" style="font-size:11.5px;color:var(--muted);font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">@guru</div></div></div>',
  '<div class="sb-sec">Menu Utama</div>',
  '<nav class="sb-nav">',
  '<button class="sb-item active" data-tab="home" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 10.5L12 3l9 7.5"/><path d="M5 9.5V20h14V9.5"/></svg> Beranda &amp; Kontrol IFP</button>',
  '<button class="sb-item" data-tab="materials" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg> Materi Saya <span class="sb-badge" id="sbTotalMat">0</span></button>',
  '<button class="sb-item" data-tab="token" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg> Token &amp; RFID</button>',
  '<button class="sb-item" data-tab="help" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg> Bantuan Admin IT</button>',
  '</nav>',
  '<div class="sb-sec"><span>Folder Materi</span><button class="sb-add-btn" id="sbNewFolderBtn" type="button">+ Baru</button></div>',
  '<div class="sb-nav" id="sbFolderList"></div>',
  '<div class="sb-quota"><div class="sb-q-top"><span>Penyimpanan Pribadi</span><span id="sbQuotaPct" style="color:var(--primary)">0%</span></div><div class="prog"><div id="sbQuotaFill" class="prog-fill" style="width:0%"></div></div><div id="sbQuotaText" style="font-size:11.5px;color:var(--muted);margin-top:6px;font-weight:600">0 MB / 500 MB terpakai</div></div>',
  '<div class="sb-foot"><button class="btn btn-soft btn-sm" id="pwaInstallBtn2" type="button" style="flex:1">Pasang HP</button><button class="btn btn-danger-soft btn-sm" id="gLogoutBtn" type="button" style="flex:1">Keluar</button></div>',
  '</aside>',
  '<div id="gMain" class="main-area">',
  '<header class="topbar"><div class="tb-left"><button class="icon-btn" id="sbToggleBtn" type="button" title="Buka/Tutup Sidebar"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><line x1="3" y1="6" x2="21" y2="6"/><line x1="3" y1="12" x2="21" y2="12"/><line x1="3" y1="18" x2="21" y2="18"/></svg></button><div style="min-width:0"><div class="tb-title" id="tbTitle">Beranda &amp; Kontrol IFP</div><div class="tb-sub" id="tbSub">SMK Bhakti Kencana Ciawi</div></div></div><div style="display:flex;align-items:center;gap:8px"><span id="gNetPill" class="pill pill-blue">Online</span><button class="btn btn-primary btn-sm" id="tbQuickUploadBtn" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><line x1="12" y1="3" x2="12" y2="15"/></svg> Unggah</button><button class="icon-btn" id="gRefreshBtn" type="button" title="Muat Ulang Data"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><polyline points="23 4 23 10 17 10"/><path d="M20.49 15a9 9 0 1 1-2.12-9.36L23 10"/></svg></button></div></header>',
  '<main class="content">',
  '<div id="gOfflineBar" class="hide" style="padding:11px 14px;border-radius:12px;margin-bottom:14px;background:var(--gold-soft);border:1px solid #F59E0B;color:#78350F;font-size:12.5px;font-weight:700">Mode Offline: Server tidak terjangkau. Buka tab <b>Token &amp; RFID</b> untuk melihat Token Dinamis 6 digit offline!</div>',
  '<section id="tabHome">',
  '<div class="hero-card"><span class="hero-kicker"><svg class="svg-ic" style="width:14px;height:14px" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3"><rect x="2" y="3" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/></svg> Smart Classroom · Panel IFP 75"</span>',
  '<h2 class="hero-h" id="heroGreet">Selamat Mengajar!</h2>',
  '<p class="hero-p">Scan QR di layar IFP kelas untuk langsung membuka layar &amp; menampilkan folder materi pribadi Anda otomatis di papan tulis pintar.</p>',
  '<div class="hero-actions"><button class="btn btn-white" id="gOpenQrBtn" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/><path d="M14 14h3v3h-3zM18 18h3v3h-3z"/></svg> Scan QR Layar IFP</button><button class="btn" id="heroGoMatBtn" type="button" style="background:rgba(255,255,255,.16);color:#fff;border:1px solid rgba(255,255,255,.32)"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg> Kelola Materi Saya</button></div></div>',
  '<div class="grid-3" style="margin-bottom:16px">',
  '<div class="stat-box"><div class="stat-ic" style="background:var(--primary-soft);color:var(--primary)"><svg class="svg-ic-lg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg></div><div><div style="font-size:11.5px;font-weight:700;color:var(--muted)">Total Materi Pribadi</div><div id="stMatCount" style="font-size:20px;font-weight:900">0</div></div></div>',
  '<div class="stat-box"><div class="stat-ic" style="background:var(--gold-soft);color:var(--gold)"><svg class="svg-ic-lg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg></div><div><div style="font-size:11.5px;font-weight:700;color:var(--muted)">Folder Materi</div><div id="stFldCount" style="font-size:20px;font-weight:900">1</div></div></div>',
  '<div class="stat-box"><div class="stat-ic" style="background:var(--indigo-soft);color:var(--indigo)"><svg class="svg-ic-lg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><ellipse cx="12" cy="5" rx="9" ry="3"/><path d="M21 12c0 1.66-4 3-9 3s-9-1.34-9-3"/><path d="M3 5v14c0 1.66 4 3 9 3s9-1.34 9-3V5"/></svg></div><div><div style="font-size:11.5px;font-weight:700;color:var(--muted)">Kuota Terpakai</div><div id="stQuotaShort" style="font-size:20px;font-weight:900">0 MB</div></div></div>',
  '</div>',
  '<div class="card"><div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-bottom:14px"><h3 style="margin:0;font-size:16px;font-weight:800;display:flex;align-items:center;gap:8px"><svg class="svg-ic" style="color:var(--primary)" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="2" y="3" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/></svg> Kontrol Layar IFP Kelas</h3><span id="gRoomBadge" class="pill pill-slate">Memuat status...</span></div>',
  '<div class="grid-2" style="margin-bottom:14px"><div><label class="lbl" for="gRoom">Pilih Kelas / Ruangan</label><select id="gRoom" class="form-ctrl"></select></div><div><label class="lbl" for="gDur">Durasi Sesi Mengajar</label><select id="gDur" class="form-ctrl"><option value="0" selected>Tanpa Batas (kunci manual saat selesai)</option><option value="45">45 Menit (1 Jam Pelajaran)</option><option value="90">90 Menit (2 Jam Pelajaran)</option><option value="120">120 Menit</option><option value="180">180 Menit (3 Jam)</option></select></div></div>',
  '<div style="display:flex;flex-wrap:wrap;gap:10px"><button class="btn btn-primary" id="gUnlockBtn" type="button" style="flex:1;min-width:170px"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 9.9-1"/></svg> Buka Layar IFP</button><button class="btn btn-danger" id="gLockBtn" type="button" style="flex:1;min-width:170px"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg> Selesai &amp; Kunci</button></div>',
  '<div id="gRoomNote" style="margin-top:10px;font-size:12.5px;color:var(--muted)"></div></div>',
  '<div class="card"><div style="display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:12px"><h3 style="margin:0;font-size:15.5px;font-weight:800">Materi Terbaru Anda</h3><button class="btn btn-soft btn-sm" id="seeAllMatBtn" type="button">Lihat Semua</button></div><div id="homeRecentMat"></div></div>',
  '</section>',
  '<section id="tabMaterials" class="hide">',
  '<div class="card" style="padding:15px 16px"><div style="display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:10px;margin-bottom:12px"><div><h3 id="matHeadTitle" style="margin:0;font-size:17px;font-weight:800;display:flex;align-items:center;gap:8px">Semua Materi Saya</h3><div style="font-size:12px;color:var(--muted);margin-top:2px">File Anda tampil otomatis di IFP saat Anda membuka kunci dengan akun pribadi</div></div>',
  '<div style="display:flex;flex-wrap:wrap;gap:8px"><button class="btn btn-primary btn-sm" id="openUploadBtn" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><line x1="12" y1="3" x2="12" y2="15"/></svg> Unggah File</button><button class="btn btn-outline btn-sm" id="openLinkBtn" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg> Tambah Link</button><button class="btn btn-soft btn-sm" id="newFolderBtn2" type="button">+ Folder</button></div></div>',
  '<div class="chip-row" id="matFolderChips"></div>',
  '<div class="toolbar"><div class="search-wrap"><svg class="svg-ic search-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/></svg><input id="matSearch" class="form-ctrl" placeholder="Cari judul materi, nama file, atau link..."></div><div id="folderActionsWrap" class="hide" style="display:flex;gap:6px"><button class="btn btn-outline btn-sm" id="renameFolderBtn" type="button">Ubah Nama</button><button class="btn btn-danger-soft btn-sm" id="delFolderBtn" type="button">Hapus Folder</button></div></div></div>',
  '<div id="matGridWrap"></div>',
  '</section>',
  '<section id="tabToken" class="hide">',
  '<div class="totp-card"><div style="font-size:12px;font-weight:800;letter-spacing:1.2px;text-transform:uppercase;color:#93C5FD">Token Dinamis Offline (Cadangan Wi-Fi Mati)</div><div class="totp-code" id="gTotpCode">• • • • • •</div><div id="gTotpInfo" style="font-size:13px;color:#CBD5E1;font-weight:600">Menunggu sinkronisasi...</div><div class="prog" style="max-width:300px;margin:12px auto 16px;background:rgba(255,255,255,.16)"><div id="gTotpBar" class="prog-fill" style="width:100%;background:linear-gradient(90deg,#F59E0B,#FBBF24)"></div></div><div style="display:flex;justify-content:center;gap:8px;flex-wrap:wrap"><button class="btn btn-white btn-sm" id="gToggleTotp" type="button">Tampilkan Token</button><button class="btn btn-gold btn-sm" id="gCopyTotp" type="button">Salin 6 Digit</button></div></div>',
  '<div class="card" style="margin-top:16px"><h3 style="margin:0 0 8px;font-size:15.5px;font-weight:800">Tips Membuka IFP Agar Materi Pribadi Muncul</h3><ul style="margin:0;padding-left:18px;font-size:13px;color:#475569;line-height:1.7"><li><b>Scan QR Layar IFP</b>, <b>Tap Kartu RFID</b>, atau ketik <b>Token Pribadi Guru</b> → folder &amp; materi pribadi Anda langsung tampil di papan tulis IFP.</li><li><b>Token Dinamis Offline</b> di atas tetap bisa membuka layar saat Wi-Fi mati (berjalan 100% offline di HP), namun bersifat umum tanpa menampilkan materi pribadi.</li><li>File yang dicentang <b>Rahasia</b> otomatis terhapus dari memori IFP begitu Anda menekan <b>Selesai &amp; Kunci</b>.</li></ul></div>',
  '</section>',
  '<section id="tabHelp" class="hide">',
  '<div class="card"><div style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:12px"><h3 style="margin:0;font-size:16px;font-weight:800">Bantuan &amp; Chat Admin IT</h3><span id="gTgBadge" class="pill pill-blue">Terhubung</span></div>',
  '<div class="chat-box" id="gChatList"><div style="font-size:12.5px;color:var(--muted);text-align:center;padding:20px">Belum ada percakapan. Kirim laporan kendala IFP di bawah.</div></div>',
  '<div style="display:flex;gap:8px;margin-top:12px"><input id="gChatIn" class="form-ctrl" placeholder="Tulis pesan atau kendala kelas ke Admin IT..." style="flex:1"><button class="btn btn-primary" id="gChatSend" type="button">Kirim</button></div></div>',
  '</section>',
  '</main></div>',
  '<nav class="bnav"><div class="bnav-grid">',
  '<button class="bnav-btn active" data-tab="home" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 10.5L12 3l9 7.5"/><path d="M5 9.5V20h14V9.5"/></svg><span>Beranda</span></button>',
  '<button class="bnav-btn" data-tab="materials" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg><span>Materi</span></button>',
  '<button class="bnav-btn" data-tab="token" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg><span>Token</span></button>',
  '<button class="bnav-btn" data-tab="help" type="button"><svg class="svg-ic" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg><span>Bantuan</span></button>',
  '</div></nav></div>',
  '<div id="upModal" class="modal hide"><div class="modal-card"><div class="modal-hd"><h3><svg class="svg-ic" style="color:var(--primary)" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><line x1="12" y1="3" x2="12" y2="15"/></svg> Unggah File Materi</h3><button class="icon-btn" id="closeUpModal" type="button" style="width:36px;height:36px">✕</button></div>',
  '<div style="margin-bottom:12px"><label class="lbl" for="upFile">Pilih File (Maks. 50 MB: PDF, PPT, DOC, XLS, JPG, PNG, MP4, MP3, ZIP)</label><input id="upFile" type="file" class="form-ctrl" accept=".pdf,.ppt,.pptx,.doc,.docx,.xls,.xlsx,.jpg,.jpeg,.png,.webp,.mp4,.mp3,.txt,.zip"></div>',
  '<div style="margin-bottom:12px"><label class="lbl" for="upTitle">Judul Materi (opsional, otomatis dari nama file)</label><input id="upTitle" class="form-ctrl" placeholder="Masukkan judul materi (opsional)"></div>',
  '<div style="margin-bottom:12px"><label class="lbl" for="upFolder">Simpan ke Folder</label><select id="upFolder" class="form-ctrl"></select></div>',
  '<label style="display:flex;align-items:flex-start;gap:10px;padding:11px 12px;border-radius:12px;background:var(--gold-soft);border:1px solid #FDE68A;margin-bottom:14px;cursor:pointer"><input id="upSecret" type="checkbox" style="width:18px;height:18px;margin-top:2px;accent-color:#B47408"><div><div style="font-size:13px;font-weight:800;color:#78350F">File Rahasia (Hapus Otomatis di IFP)</div><div style="font-size:11.5px;color:#92400E;margin-top:2px">Cocok untuk soal ujian/UTS/UAS. Cache file di IFP langsung dihapus begitu Anda mengunci layar.</div></div></label>',
  '<div id="upProgWrap" class="hide" style="margin-bottom:12px"><div style="display:flex;justify-content:space-between;font-size:12px;font-weight:700;margin-bottom:5px"><span id="upProgLbl">Mengunggah...</span><span id="upProgPct">0%</span></div><div class="prog"><div id="upProgBar" class="prog-fill" style="width:0%"></div></div></div>',
  '<div id="upErr" style="font-size:12.5px;font-weight:700;color:var(--danger);margin-bottom:10px"></div>',
  '<button class="btn btn-primary btn-block" id="doUploadBtn" type="button">Mulai Unggah ke Server Sekolah</button></div></div>',
  '<div id="lnkModal" class="modal hide"><div class="modal-card"><div class="modal-hd"><h3><svg class="svg-ic" style="color:var(--sky)" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg> Tambah Tautan Web (0 MB)</h3><button class="icon-btn" id="closeLnkModal" type="button" style="width:36px;height:36px">✕</button></div>',
  '<div style="margin-bottom:12px"><label class="lbl" for="lnkTitle">Judul Tautan</label><input id="lnkTitle" class="form-ctrl" placeholder="Masukkan judul tautan materi"></div>',
  '<div style="margin-bottom:12px"><label class="lbl" for="lnkUrl">URL / Alamat Web (https://...)</label><input id="lnkUrl" class="form-ctrl" type="url" placeholder="https://"></div>',
  '<div style="margin-bottom:14px"><label class="lbl" for="lnkFolder">Simpan ke Folder</label><select id="lnkFolder" class="form-ctrl"></select></div>',
  '<div id="lnkErr" style="font-size:12.5px;font-weight:700;color:var(--danger);margin-bottom:10px"></div>',
  '<button class="btn btn-primary btn-block" id="doAddLinkBtn" type="button">Simpan Tautan</button></div></div>',
  '<div id="gQrModal" class="modal hide"><div class="modal-card"><div class="modal-hd"><h3>Scan QR Layar Kunci IFP</h3><button class="icon-btn" id="gCloseQrBtn" type="button" style="width:36px;height:36px">✕</button></div>',
  '<div class="qr-view"><video id="gQrVideo" playsinline muted autoplay></video><div class="qr-frame"><div class="qr-laser"></div></div></div><canvas id="gQrCanvas" class="hide"></canvas>',
  '<p id="gQrHint" style="font-size:12.5px;color:#475569;margin:10px 0 0;line-height:1.45;text-align:center">Arahkan kamera ke kotak QR di layar kunci Panel IFP kelas.</p></div></div>',
  '<div id="gToast" class="toast hide"></div>',
  '<script>',
  'const $=id=>document.getElementById(id);const STORE_KEY="ifp_bkc_teacher_sess";',
  'let sess=null,devs=[],clss=[],showTotp=false,rawTotp="",totpRem=0,totpPeriod=900,pollTmr=null,tickTmr=null,isOffline=false;',
  'let qrStream=null,qrScanActive=false,qrRafId=0,qrDetector=null,jsQrLoading=null;',
  'let curTab="home",selectedFolder="ALL",matData={folders:[{id:"f_umum",name:"Umum"}],items:[],usedBytes:0,quotaBytes:524288000,maxFileBytes:52428800};',
  'function b32Dec(str){const a="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";let bits=0,val=0,out=[];for(const ch of String(str||"").toUpperCase()){const i=a.indexOf(ch);if(i<0)continue;val=(val<<5)|i;bits+=5;if(bits>=8){bits-=8;out.push((val>>>bits)&255);}}return new Uint8Array(out);}',
  'function sha1(bytes){const l=bytes.length,bl=l*8,pad=((56-((l+1)%64))+64)%64,m=new Uint8Array(l+1+pad+8);m.set(bytes);m[l]=128;const dv=new DataView(m.buffer);dv.setUint32(m.length-8,Math.floor(bl/4294967296),false);dv.setUint32(m.length-4,bl>>>0,false);let h0=1732584193,h1=4023233417,h2=2562383102,h3=271733878,h4=3285377520;const w=new Uint32Array(80);for(let o=0;o<m.length;o+=64){for(let i=0;i<16;i++)w[i]=dv.getUint32(o+i*4,false);for(let i=16;i<80;i++){const x=w[i-3]^w[i-8]^w[i-14]^w[i-16];w[i]=(x<<1)|(x>>>31);}let a=h0,b=h1,c=h2,d=h3,e=h4;for(let i=0;i<80;i++){let f,k;if(i<20){f=(b&c)|((~b)&d);k=1518500249;}else if(i<40){f=b^c^d;k=1859775393;}else if(i<60){f=(b&c)|(b&d)|(c&d);k=2400959708;}else{f=b^c^d;k=3395469782;}const t=(((a<<5)|(a>>>27))+f+e+k+w[i])>>>0;e=d;d=c;c=((b<<30)|(b>>>2))>>>0;b=a;a=t;}h0=(h0+a)>>>0;h1=(h1+b)>>>0;h2=(h2+c)>>>0;h3=(h3+d)>>>0;h4=(h4+e)>>>0;}const out=new Uint8Array(20);const ov=new DataView(out.buffer);ov.setUint32(0,h0,false);ov.setUint32(4,h1,false);ov.setUint32(8,h2,false);ov.setUint32(12,h3,false);ov.setUint32(16,h4,false);return out;}',
  'function hmacSha1(key,msg){let k=key.length>64?sha1(key):key;const bk=new Uint8Array(64);bk.set(k);const ip=new Uint8Array(64+msg.length),op=new Uint8Array(84);for(let i=0;i<64;i++){ip[i]=bk[i]^54;op[i]=bk[i]^92;}ip.set(msg,64);op.set(sha1(ip),64);return sha1(op);}',
  'function localTotp(secret,periodSec){const clean=String(secret||"").toUpperCase().replace(/[^A-Z2-7]/g,"");if(clean.length<16)return null;const p=Math.max(30,Number(periodSec||900));const nowSec=Math.floor(Date.now()/1000);const step=Math.floor(nowSec/p);const rem=p-(nowSec%p);const msg=new Uint8Array(8);const dv=new DataView(msg.buffer);dv.setUint32(0,Math.floor(step/4294967296),false);dv.setUint32(4,step>>>0,false);const h=hmacSha1(b32Dec(clean),msg);const off=h[19]&15;const bin=((h[off]&127)<<24)|((h[off+1]&255)<<16)|((h[off+2]&255)<<8)|(h[off+3]&255);return {code:String(bin%1000000).padStart(6,"0"),rem,period:p};}',
  'function gFlash(m){const t=$("gToast");t.textContent=m;t.classList.remove("hide");clearTimeout(t._tm);t._tm=setTimeout(()=>t.classList.add("hide"),3800);}',
  'function esc(s){return String(s||"").replace(/&/g,"&amp;").replace(/</g,"&lt;").replace(/>/g,"&gt;").replace(/"/g,"&quot;");}',
  'function fmtBytes(b){const n=Number(b||0);if(n<1024)return n+" B";if(n<1048576)return (n/1024).toFixed(1)+" KB";return (n/1048576).toFixed(1)+" MB";}',
  'function saveSess(s,rem){try{localStorage.removeItem(STORE_KEY);sessionStorage.removeItem(STORE_KEY);if(s){(rem?localStorage:sessionStorage).setItem(STORE_KEY,JSON.stringify(s));}}catch{}}',
  'function loadSess(){try{const raw=localStorage.getItem(STORE_KEY)||sessionStorage.getItem(STORE_KEY);return raw?JSON.parse(raw):null;}catch{return null;}}',
  'function selectedDurationMins(){const raw=$("gDur").value;if(raw===""||raw===null||raw===undefined)return 0;const n=Number(raw);return Number.isFinite(n)&&n>0?n:0;}',
  'function parseIfpQrPayload(raw){const t=String(raw||"").trim();if(!t)return null;const m1=t.match(/[?&]start=u_([A-Za-z0-9-]+)_(\\d+)_([0-9a-fA-F]{12,16})/);if(m1)return {deviceId:m1[1],timeSlot:Number(m1[2]),signatureHex:m1[3].toLowerCase()};const m2=t.match(/ifpguard:\\/\\/unlock\\?d=([A-Za-z0-9-]+)&s=(\\d+)&k=([0-9a-fA-F]{12,16})/);if(m2)return {deviceId:m2[1],timeSlot:Number(m2[2]),signatureHex:m2[3].toLowerCase()};return null;}',
  'async function tApi(p,opt){const h={"Content-Type":"application/json","X-Requested-With":"ifp-guru"};if(sess&&sess.token)h["Authorization"]="Bearer "+sess.token;const r=await fetch(p,Object.assign({headers:h},opt||{}));if(!r.ok){const body=await r.json().catch(()=>({}));if(r.status===401){logoutTeacher("Sesi guru habis atau token sudah diganti Admin. Silakan masuk lagi.");}const err=new Error(body.error||("HTTP "+r.status));err.status=r.status;throw err;}return r.json();}',
  'function updateLocalTotp(){if(sess&&sess.totpSecret){const lt=localTotp(sess.totpSecret,sess.totpPeriodSeconds);if(lt){rawTotp=lt.code;totpRem=lt.rem;totpPeriod=lt.period;}}renderTotp();}',
  'function renderTotp(){$("gTotpCode").textContent=rawTotp?(showTotp?rawTotp.split("").join(" "):"• • • • • •"):"- - - - - -";const pct=totpPeriod>0?Math.max(4,Math.min(100,Math.round((totpRem/totpPeriod)*100))):100;$("gTotpBar").style.width=pct+"%";$("gTotpInfo").textContent=rawTotp?("Berganti dalam "+Math.floor(totpRem/60)+" mnt "+(totpRem%60)+" dtk · "+(isOffline?"Aktif Offline":"Aman dari intipan siswa")):"Login sekali saat online agar Token Dinamis offline aktif.";}',
  'function normRoomKey(s){return String(s||"").trim().toUpperCase().replace(/[^A-Z0-9]+/g,"-").replace(/^-+|-+$/g,"");}',
  'function mergedRooms(){const m=new Map();const seen=new Set();const sorted=[...devs].sort((a,b)=>(b.online?1:0)-(a.online?1:0)||(Number(b.lastSeenAtMillis||0)-Number(a.lastSeenAtMillis||0)));sorted.forEach(d=>{m.set(d.deviceId,{id:d.deviceId,name:d.roomName||d.deviceId,dev:d});const k1=normRoomKey(d.deviceId);const k2=normRoomKey(d.roomName);if(k1)seen.add(k1);if(k2)seen.add(k2);});clss.forEach(c=>{const c1=normRoomKey(c.id);const c2=normRoomKey(c.name);if(!m.has(c.id)&&!seen.has(c1)&&(!c2||!seen.has(c2))){m.set(c.id,{id:c.id,name:c.name||c.id,dev:null});}});return Array.from(m.values());}',
  'function renderRoomStatus(){const np=$("gNetPill");np.textContent=isOffline?"Offline":"Online";np.className="pill "+(isOffline?"pill-danger":"pill-blue");const rooms=mergedRooms();const sel=$("gRoom").value;const item=rooms.find(r=>r.id===sel)||rooms[0];const b=$("gRoomBadge"),n=$("gRoomNote");if(!item){b.textContent="Pilih kelas";b.className="pill pill-slate";n.textContent=isOffline?"Server offline — gunakan Token Dinamis di tab Token.":"Belum ada kelas terdaftar.";return;}const d=item.dev;if(!d){b.textContent="Belum Pairing";b.className="pill pill-gold";n.textContent="Panel "+item.name+" belum melapor ke server CasaOS.";return;}if(d.locked){b.textContent="Terkunci";b.className="pill pill-danger";n.textContent="Layar IFP "+item.name+" dalam mode kunci siswa.";}else{b.textContent="Terbuka · "+(d.activeTeacherName||"Aktif");b.className="pill pill-blue";n.textContent=d.expiresAtMillis>0?("Aktif hingga "+new Date(d.expiresAtMillis).toLocaleTimeString("id-ID",{hour:"2-digit",minute:"2-digit"})+" WIB"):"Mode Tanpa Batas (kunci manual saat selesai mengajar).";}}',
  'function renderRooms(){const prev=$("gRoom").value;const rooms=mergedRooms();$("gRoom").innerHTML=rooms.length?rooms.map(r=>"<option value=\\""+esc(r.id)+"\\">"+esc(r.name)+(r.dev?(r.dev.locked?" (Terkunci)":" (Aktif)"):"")+"</option>").join(""):"<option value=\\"\\">Belum ada daftar kelas</option>";if(prev&&rooms.some(r=>r.id===prev))$("gRoom").value=prev;renderRoomStatus();}',
  'function renderChat(msgs,tgOk){const b=$("gTgBadge");if(tgOk){b.textContent="Telegram Admin Aktif";b.className="pill pill-blue";}else{b.textContent="Tersimpan di Web Admin";b.className="pill pill-gold";}const box=$("gChatList");if(!msgs||!msgs.length){box.innerHTML="<div style=\\"font-size:12.5px;color:#64748B;text-align:center;padding:20px\\">Belum ada percakapan. Kirim pesan kendala IFP ke Admin IT di bawah.</div>";return;}box.innerHTML=msgs.map(m=>{const isMe=m.sender==="teacher";const tm=new Date(m.createdAtMillis||Date.now()).toLocaleTimeString("id-ID",{hour:"2-digit",minute:"2-digit"});return "<div class=\\"bubble "+(isMe?"b-me":"b-adm")+"\\"><div class=\\"b-meta\\">"+esc(isMe?"Anda":(m.senderName||"Admin IT"))+" · "+tm+(m.roomName?" · "+esc(m.roomName):"")+"</div><div>"+esc(m.text)+"</div></div>";}).join("");box.scrollTop=box.scrollHeight;}',
  'function fileBadgeInfo(it){if(it.kind==="link")return {lbl:"LINK",bg:"var(--sky-soft)",fg:"var(--sky)"};const fn=String(it.fileName||"").toLowerCase();if(fn.endsWith(".pdf"))return {lbl:"PDF",bg:"var(--danger-soft)",fg:"var(--danger)"};if(fn.endsWith(".ppt")||fn.endsWith(".pptx"))return {lbl:"PPT",bg:"var(--gold-soft)",fg:"var(--gold)"};if(fn.endsWith(".doc")||fn.endsWith(".docx"))return {lbl:"DOC",bg:"var(--primary-soft)",fg:"var(--primary)"};if(fn.endsWith(".xls")||fn.endsWith(".xlsx"))return {lbl:"XLS",bg:"var(--indigo-soft)",fg:"var(--indigo)"};if(/\\.(jpg|jpeg|png|webp)$/.test(fn))return {lbl:"IMG",bg:"var(--violet-soft)",fg:"var(--violet)"};if(fn.endsWith(".mp4"))return {lbl:"VID",bg:"var(--rose-soft)",fg:"var(--rose)"};if(fn.endsWith(".mp3"))return {lbl:"AUD",bg:"var(--violet-soft)",fg:"var(--violet)"};return {lbl:"FILE",bg:"#F1F5F9",fg:"#475569"};}',
  'function folderNameById(fid){const f=(matData.folders||[]).find(x=>x.id===fid);return f?f.name:"Umum";}',
  'function renderMaterialsUI(){const flds=matData.folders||[{id:"f_umum",name:"Umum"}];const items=matData.items||[];const used=Number(matData.usedBytes||0),quota=Number(matData.quotaBytes||524288000);const pct=Math.min(100,Math.round((used/Math.max(1,quota))*100));$("sbTotalMat").textContent=String(items.length);$("stMatCount").textContent=String(items.length);$("stFldCount").textContent=String(flds.length);$("stQuotaShort").textContent=fmtBytes(used);$("sbQuotaPct").textContent=pct+"%";$("sbQuotaText").textContent=fmtBytes(used)+" / "+fmtBytes(quota)+" terpakai";const qf=$("sbQuotaFill");qf.style.width=pct+"%";qf.className="prog-fill"+(pct>=85?" warn":"");',
  'const cntByFld={};for(const it of items){cntByFld[it.folderId]=(cntByFld[it.folderId]||0)+1;}',
  '$("sbFolderList").innerHTML="<button class=\\"sb-item"+(curTab==="materials"&&selectedFolder==="ALL"?" active":"")+"\\" data-fld=\\"ALL\\" type=\\"button\\"><svg class=\\"svg-ic\\" viewBox=\\"0 0 24 24\\" fill=\\"none\\" stroke=\\"currentColor\\" stroke-width=\\"2\\"><rect x=\\"3\\" y=\\"3\\" width=\\"7\\" height=\\"7\\"/><rect x=\\"14\\" y=\\"3\\" width=\\"7\\" height=\\"7\\"/><rect x=\\"14\\" y=\\"14\\" width=\\"7\\" height=\\"7\\"/><rect x=\\"3\\" y=\\"14\\" width=\\"7\\" height=\\"7\\"/></svg> Semua Folder <span class=\\"sb-badge\\">"+items.length+"</span></button>"+flds.map(f=>"<button class=\\"sb-item"+(curTab==="materials"&&selectedFolder===f.id?" active":"")+"\\" data-fld=\\""+esc(f.id)+"\\" type=\\"button\\"><svg class=\\"svg-ic\\" viewBox=\\"0 0 24 24\\" fill=\\"none\\" stroke=\\"currentColor\\" stroke-width=\\"2\\"><path d=\\"M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z\\"/></svg> <span style=\\"overflow:hidden;text-overflow:ellipsis;white-space:nowrap\\">"+esc(f.name)+"</span> <span class=\\"sb-badge\\">"+(cntByFld[f.id]||0)+"</span></button>").join("");',
  '$("sbFolderList").querySelectorAll("[data-fld]").forEach(btn=>{btn.onclick=()=>{selectedFolder=btn.getAttribute("data-fld")||"ALL";switchTab("materials");closeMobileSidebar();};});',
  'const fOpts=flds.map(f=>"<option value=\\""+esc(f.id)+"\\">"+esc(f.name)+"</option>").join("");$("upFolder").innerHTML=fOpts;$("lnkFolder").innerHTML=fOpts;if(selectedFolder!=="ALL"&&flds.some(f=>f.id===selectedFolder)){$("upFolder").value=selectedFolder;$("lnkFolder").value=selectedFolder;}',
  '$("matFolderChips").innerHTML="<button class=\\"chip"+(selectedFolder==="ALL"?" active":"")+"\\" data-cfld=\\"ALL\\" type=\\"button\\">Semua ("+items.length+")</button>"+flds.map(f=>"<button class=\\"chip"+(selectedFolder===f.id?" active":"")+"\\" data-cfld=\\""+esc(f.id)+"\\" type=\\"button\\">"+esc(f.name)+" ("+(cntByFld[f.id]||0)+")</button>").join("");',
  '$("matFolderChips").querySelectorAll("[data-cfld]").forEach(b=>{b.onclick=()=>{selectedFolder=b.getAttribute("data-cfld")||"ALL";renderMaterialsUI();};});',
  'const isCustomFld=selectedFolder!=="ALL"&&selectedFolder!=="f_umum"&&flds.some(f=>f.id===selectedFolder);$("folderActionsWrap").classList.toggle("hide",!isCustomFld);',
  '$("matHeadTitle").textContent=selectedFolder==="ALL"?"Semua Materi Saya":"Folder: "+folderNameById(selectedFolder);',
  'const q=($("matSearch").value||"").trim().toLowerCase();',
  'const filtered=items.filter(it=>{if(selectedFolder!=="ALL"&&it.folderId!==selectedFolder)return false;if(!q)return true;return (it.title||"").toLowerCase().includes(q)||(it.fileName||"").toLowerCase().includes(q)||(it.url||"").toLowerCase().includes(q)||folderNameById(it.folderId).toLowerCase().includes(q);});',
  'const renderCard=it=>{const bi=fileBadgeInfo(it);const dt=new Date(it.uploadedAtMillis||Date.now()).toLocaleDateString("id-ID",{day:"2-digit",month:"short",year:"numeric"});const sub=it.kind==="link"?it.url:(fmtBytes(it.sizeBytes)+" · "+dt);return "<div class=\\"mat-card\\"><div class=\\"mat-top\\"><div class=\\"mat-ic\\" style=\\"background:"+bi.bg+";color:"+bi.fg+"\\">"+bi.lbl+"</div><div style=\\"min-width:0;flex:1\\"><div class=\\"mat-title\\">"+esc(it.title)+"</div><div class=\\"mat-meta\\">"+esc(sub)+"</div></div></div><div class=\\"mat-tags\\"><span class=\\"pill pill-slate\\">"+esc(folderNameById(it.folderId))+"</span>"+(it.secretAutoClean?"<span class=\\"pill pill-gold\\">Rahasia · Auto-Hapus IFP</span>":"")+"</div><div class=\\"mat-acts\\">"+(it.kind==="link"?"<a class=\\"btn btn-soft btn-sm\\" href=\\""+esc(it.url)+"\\" target=\\"_blank\\" rel=\\"noopener\\">Buka Link</a>":"<button class=\\"btn btn-soft btn-sm\\" data-dl=\\""+esc(it.id)+"\\" type=\\"button\\">Unduh</button>")+(it.kind==="file"?"<button class=\\"btn btn-outline btn-sm\\" data-sec=\\""+esc(it.id)+"\\" type=\\"button\\">"+(it.secretAutoClean?"Jadikan Normal":"Tandai Rahasia")+"</button>":"")+"<button class=\\"btn btn-outline btn-sm\\" data-mv=\\""+esc(it.id)+"\\" type=\\"button\\">Pindah</button><button class=\\"btn btn-danger-soft btn-sm\\" data-del=\\""+esc(it.id)+"\\" type=\\"button\\">Hapus</button></div></div>";};',
  '$("matGridWrap").innerHTML=filtered.length?("<div class=\\"mat-grid\\">"+filtered.map(renderCard).join("")+"</div>"):"<div class=\\"empty-box\\"><div style=\\"font-size:15px;font-weight:800;color:#334155;margin-bottom:5px\\">Belum ada materi di sini</div><div style=\\"font-size:13px\\">Klik tombol <b>Unggah File</b> atau <b>Tambah Link</b> untuk menyiapkan bahan ajar yang langsung tampil di IFP kelas.</div></div>";',
  'const recWrap=$("homeRecentMat");recWrap.innerHTML=items.length?("<div class=\\"mat-grid\\">"+items.slice(0,3).map(renderCard).join("")+"</div>"):"<div style=\\"font-size:13px;color:#64748B\\">Anda belum mengunggah materi. Buka menu <b>Materi Saya</b> untuk mulai mengunggah PDF, PPT, gambar, video, atau link YouTube/Canva.</div>";',
  'document.querySelectorAll("[data-dl]").forEach(b=>{b.onclick=()=>downloadTeacherFile(b.getAttribute("data-dl"));});',
  'document.querySelectorAll("[data-del]").forEach(b=>{b.onclick=()=>deleteMaterial(b.getAttribute("data-del"));});',
  'document.querySelectorAll("[data-sec]").forEach(b=>{b.onclick=()=>toggleSecretMaterial(b.getAttribute("data-sec"));});',
  'document.querySelectorAll("[data-mv]").forEach(b=>{b.onclick=()=>moveMaterialFolder(b.getAttribute("data-mv"));});}',
  'async function downloadTeacherFile(mid){const it=(matData.items||[]).find(x=>x.id===mid);if(!it)return;try{const r=await fetch("/api/teacher/materials/"+encodeURIComponent(mid)+"/download",{headers:{"Authorization":"Bearer "+sess.token}});if(!r.ok)throw new Error("HTTP "+r.status);const blob=await r.blob();const u=URL.createObjectURL(blob);const a=document.createElement("a");a.href=u;a.download=it.fileName||"materi";document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(u),4000);}catch(e){gFlash("Gagal mengunduh file: "+(e.message||""));}}',
  'async function deleteMaterial(mid){const it=(matData.items||[]).find(x=>x.id===mid);if(!it||!confirm("Hapus materi \\""+it.title+"\\"?"))return;try{matData=await tApi("/api/teacher/materials/"+encodeURIComponent(mid),{method:"DELETE"});renderMaterialsUI();gFlash("Materi dihapus.");}catch(e){gFlash("Gagal menghapus: "+e.message);}}',
  'async function toggleSecretMaterial(mid){const it=(matData.items||[]).find(x=>x.id===mid);if(!it)return;try{matData=await tApi("/api/teacher/materials/"+encodeURIComponent(mid),{method:"PATCH",body:JSON.stringify({secretAutoClean:!it.secretAutoClean})});renderMaterialsUI();gFlash(it.secretAutoClean?"Status Rahasia dimatikan.":"Ditandai Rahasia (otomatis dibersihkan saat IFP dikunci).");}catch(e){gFlash("Gagal mengubah status: "+e.message);}}',
  'async function moveMaterialFolder(mid){const it=(matData.items||[]).find(x=>x.id===mid);if(!it)return;const flds=matData.folders||[];const listTxt=flds.map((f,i)=>(i+1)+". "+f.name).join("\\n");const pick=prompt("Pindahkan \\""+it.title+"\\" ke folder nomor berapa?\\n"+listTxt,"1");if(!pick)return;const idx=parseInt(pick,10)-1;if(isNaN(idx)||!flds[idx]){gFlash("Nomor folder tidak valid.");return;}try{matData=await tApi("/api/teacher/materials/"+encodeURIComponent(mid),{method:"PATCH",body:JSON.stringify({folderId:flds[idx].id})});renderMaterialsUI();gFlash("Dipindahkan ke folder "+flds[idx].name);}catch(e){gFlash("Gagal memindahkan: "+e.message);}}',
  'async function createNewFolder(){const name=prompt("Masukkan nama folder baru:","");if(!name||!name.trim())return;try{const res=await tApi("/api/teacher/folders",{method:"POST",body:JSON.stringify({name:name.trim()})});matData=res;if(res.folder&&res.folder.id)selectedFolder=res.folder.id;switchTab("materials");renderMaterialsUI();gFlash("Folder \\""+name.trim()+"\\" dibuat.");}catch(e){gFlash(e.message||"Gagal membuat folder.");}}',
  'async function renameCurrentFolder(){if(selectedFolder==="ALL"||selectedFolder==="f_umum")return;const cur=folderNameById(selectedFolder);const next=prompt("Ubah nama folder:",cur);if(!next||!next.trim()||next.trim()===cur)return;try{matData=await tApi("/api/teacher/folders/"+encodeURIComponent(selectedFolder),{method:"PATCH",body:JSON.stringify({name:next.trim()})});renderMaterialsUI();gFlash("Nama folder diperbarui.");}catch(e){gFlash(e.message||"Gagal mengubah nama folder.");}}',
  'async function deleteCurrentFolder(){if(selectedFolder==="ALL"||selectedFolder==="f_umum")return;const cur=folderNameById(selectedFolder);if(!confirm("Hapus folder \\""+cur+"\\"? Semua file di dalamnya akan dipindahkan ke folder Umum."))return;try{matData=await tApi("/api/teacher/folders/"+encodeURIComponent(selectedFolder),{method:"DELETE"});selectedFolder="ALL";renderMaterialsUI();gFlash("Folder dihapus, isi dipindahkan ke Umum.");}catch(e){gFlash(e.message||"Gagal menghapus folder.");}}',
  'function openUploadModal(){$("upFile").value="";$("upTitle").value="";$("upSecret").checked=false;$("upErr").textContent="";$("upProgWrap").classList.add("hide");$("doUploadBtn").disabled=false;$("upModal").classList.remove("hide");}',
  'function openLinkModal(){$("lnkTitle").value="";$("lnkUrl").value="";$("lnkErr").textContent="";$("lnkModal").classList.remove("hide");}',
  'function doUploadFile(){const f=$("upFile").files&&$("upFile").files[0];$("upErr").textContent="";if(!f){$("upErr").textContent="Pilih file terlebih dahulu.";return;}if(f.size>(matData.maxFileBytes||52428800)){$("upErr").textContent="Ukuran file melebihi batas 50 MB.";return;}const btn=$("doUploadBtn");btn.disabled=true;$("upProgWrap").classList.remove("hide");$("upProgBar").style.width="0%";$("upProgPct").textContent="0%";$("upProgLbl").textContent="Mengunggah "+f.name+"...";const xhr=new XMLHttpRequest();xhr.open("POST","/api/teacher/materials/upload",true);xhr.setRequestHeader("Authorization","Bearer "+sess.token);xhr.setRequestHeader("Content-Type","application/octet-stream");xhr.setRequestHeader("X-File-Name",encodeURIComponent(f.name));xhr.setRequestHeader("X-Title",encodeURIComponent(($("upTitle").value||"").trim()));xhr.setRequestHeader("X-Folder-Id",$("upFolder").value||"f_umum");xhr.setRequestHeader("X-Secret-Clean",$("upSecret").checked?"1":"0");xhr.upload.onprogress=ev=>{if(ev.lengthComputable){const p=Math.min(100,Math.round((ev.loaded/ev.total)*100));$("upProgBar").style.width=p+"%";$("upProgPct").textContent=p+"%";}};xhr.onload=()=>{btn.disabled=false;let d=null;try{d=JSON.parse(xhr.responseText);}catch{}if(xhr.status>=200&&xhr.status<300&&d&&d.ok){matData=d;$("upModal").classList.add("hide");switchTab("materials");renderMaterialsUI();gFlash("File berhasil diunggah & siap tampil di IFP!");}else{$("upErr").textContent=(d&&d.error)||("Gagal unggah (HTTP "+xhr.status+")");}};xhr.onerror=()=>{btn.disabled=false;$("upErr").textContent="Koneksi terputus saat mengunggah file.";};xhr.send(f);}',
  'async function doAddLink(){const title=$("lnkTitle").value.trim(),url=$("lnkUrl").value.trim(),folderId=$("lnkFolder").value||"f_umum";$("lnkErr").textContent="";if(!/^https?:\\/\\/\\S+/i.test(url)){$("lnkErr").textContent="Masukkan URL lengkap yang diawali https:// atau http://";return;}try{matData=await tApi("/api/teacher/materials/link",{method:"POST",body:JSON.stringify({title,url,folderId})});$("lnkModal").classList.add("hide");switchTab("materials");renderMaterialsUI();gFlash("Tautan materi tersimpan!");}catch(e){$("lnkErr").textContent=e.message||"Gagal menyimpan tautan.";}}',
  'const TAB_TITLES={home:"Beranda & Kontrol IFP",materials:"Materi Ajar Pribadi",token:"Token Offline & RFID",help:"Bantuan Admin IT"};',
  'function switchTab(tab){curTab=tab;["home","materials","token","help"].forEach(k=>{const sec=$("tab"+k[0].toUpperCase()+k.slice(1));if(sec)sec.classList.toggle("hide",k!==tab);});document.querySelectorAll("[data-tab]").forEach(el=>el.classList.toggle("active",el.getAttribute("data-tab")===tab));$("tbTitle").textContent=TAB_TITLES[tab]||"Portal Guru";if(tab==="materials")renderMaterialsUI();}',
  'function closeMobileSidebar(){$("gSidebar").classList.remove("open");$("sbBackdrop").classList.add("hide");}',
  'function toggleSidebar(){if(window.innerWidth<860){const open=$("gSidebar").classList.toggle("open");$("sbBackdrop").classList.toggle("hide",!open);}else{const col=$("gSidebar").classList.toggle("collapsed");$("gMain").classList.toggle("expanded",col);}}',
  'async function refreshTeacher(){if(!sess)return;try{const [syncData,sup,mData]=await Promise.all([tApi("/api/teacher/sync"),tApi("/api/support/messages"),tApi("/api/teacher/materials")]);isOffline=false;$("gOfflineBar").classList.add("hide");devs=syncData.devices||[];clss=syncData.classes||[];if(syncData.totpSecret&&syncData.totpSecret!==sess.totpSecret){sess.totpSecret=syncData.totpSecret;sess.totpPeriodSeconds=Number(syncData.totpPeriodSeconds||sess.totpPeriodSeconds||900);saveSess(sess,true);}renderRooms();renderChat(sup.messages||[],Boolean(sup.telegramConnected));if(mData&&mData.ok){matData=mData;renderMaterialsUI();}updateLocalTotp();}catch(e){if(sess&&!(e&&e.status===401)){isOffline=!(e&&e.status);if(isOffline)$("gOfflineBar").classList.remove("hide");renderRoomStatus();updateLocalTotp();}}}',
  'function enterPortal(s){sess=s;const nm=s.name||s.username||"Guru";$("gName").textContent=nm;$("gMeta").textContent="@"+(s.username||"guru");$("heroGreet").textContent="Halo, "+nm;$("tbSub").textContent="@"+(s.username||"guru")+" · SMK Bhakti Kencana Ciawi";const ini=nm.split(/\\s+/).filter(Boolean).slice(0,2).map(w=>w[0].toUpperCase()).join("")||"GR";$("gAvatar").textContent=ini;$("gLogin").classList.add("hide");$("gApp").classList.remove("hide");switchTab("home");updateLocalTotp();refreshTeacher();if(tickTmr)clearInterval(tickTmr);tickTmr=setInterval(updateLocalTotp,1000);if(pollTmr)clearInterval(pollTmr);pollTmr=setInterval(refreshTeacher,10000);}',
  'function stopQrScanner(){qrScanActive=false;if(qrRafId){cancelAnimationFrame(qrRafId);qrRafId=0;}if(qrStream){qrStream.getTracks().forEach(t=>{try{t.stop();}catch{}});qrStream=null;}const v=$("gQrVideo");if(v)v.srcObject=null;$("gQrModal").classList.add("hide");}',
  'function loadScriptUrl(src){return new Promise(resolve=>{const s=document.createElement("script");s.src=src;s.async=true;s.onload=()=>resolve(Boolean(window.jsQR));s.onerror=()=>resolve(false);document.head.appendChild(s);});}',
  'function ensureJsQr(){if(window.jsQR)return Promise.resolve(true);if(jsQrLoading)return jsQrLoading;jsQrLoading=(async()=>{if(await loadScriptUrl("https://cdn.jsdelivr.net/npm/jsqr@1.4.0/dist/jsQR.min.js"))return true;return await loadScriptUrl("https://unpkg.com/jsqr@1.4.0/dist/jsQR.js");})().then(ok=>{if(!ok)jsQrLoading=null;return ok;});return jsQrLoading;}',
  'async function submitScannedQr(rawText){const parsed=parseIfpQrPayload(rawText);if(!parsed){$("gQrHint").textContent="QR tidak dikenali. Pindai QR resmi di layar kunci Panel IFP SMK BKC.";return false;}stopQrScanner();const mins=selectedDurationMins();try{const res=await tApi("/api/devices/"+encodeURIComponent(parsed.deviceId)+"/qr-unlock",{method:"POST",body:JSON.stringify({timeSlot:parsed.timeSlot,signatureHex:parsed.signatureHex,durationMinutes:mins,teacherName:sess?sess.name:"Guru"})});if(navigator.vibrate)navigator.vibrate(80);const rName=(res&&res.roomName)||parsed.deviceId;gFlash("Berhasil! Layar "+rName+" terbuka & materi pribadi Anda tampil di IFP.");const targetId=(res&&res.deviceId)||parsed.deviceId;if($("gRoom").querySelector("option[value=\\""+targetId+"\\"]"))$("gRoom").value=targetId;refreshTeacher();return true;}catch(e){const em=String(e&&e.message||"");gFlash(em.includes("invalid_or_expired_qr")?"QR sudah berganti — pindai ulang QR terbaru di layar IFP.":(e&&e.status?"Gagal membuka via QR ("+em+").":"Server tidak terjangkau — gunakan Token Offline di tab Token."));return true;}}',
  'async function openQrScanner(){if(!navigator.mediaDevices||!navigator.mediaDevices.getUserMedia){gFlash("Kamera butuh koneksi HTTPS (https://ifp.adminbkc.web.id/guru) atau gunakan tombol Buka Layar IFP.");return;}$("gQrModal").classList.remove("hide");$("gQrHint").textContent="Membuka kamera belakang...";try{qrStream=await navigator.mediaDevices.getUserMedia({video:{facingMode:{ideal:"environment"},width:{ideal:1280},height:{ideal:720}},audio:false});const video=$("gQrVideo");video.setAttribute("playsinline","");video.muted=true;video.srcObject=qrStream;await video.play();qrScanActive=true;let useNative=false;if("BarcodeDetector" in window){try{const fmts=typeof BarcodeDetector.getSupportedFormats==="function"?await BarcodeDetector.getSupportedFormats():["qr_code"];if(!fmts||!fmts.length||fmts.includes("qr_code")){qrDetector=new BarcodeDetector({formats:["qr_code"]});useNative=true;}}catch{}}let hasFallback=false;if(!useNative){$("gQrHint").textContent="Menyiapkan pemindai QR browser...";hasFallback=await ensureJsQr();}if(!useNative&&!hasFallback){$("gQrHint").textContent="Pemindai QR browser belum tersedia saat offline. Gunakan tombol Buka Layar IFP.";return;}$("gQrHint").textContent="Arahkan kamera ke kotak QR di layar kunci Panel IFP...";const canvas=$("gQrCanvas");const ctx=canvas.getContext("2d",{willReadFrequently:true});let busy=false,nativeErrs=0;const loop=async()=>{if(!qrScanActive)return;if(!busy&&video.readyState>=2&&video.videoWidth>0){busy=true;try{let found="";if(useNative&&qrDetector){try{const codes=await qrDetector.detect(video);if(codes&&codes.length&&codes[0].rawValue)found=codes[0].rawValue;}catch{nativeErrs++;if(nativeErrs>=3){useNative=false;await ensureJsQr();}}}if(!found&&!useNative&&window.jsQR){const scale=Math.min(1,640/video.videoWidth);canvas.width=Math.max(160,Math.round(video.videoWidth*scale));canvas.height=Math.max(160,Math.round(video.videoHeight*scale));ctx.drawImage(video,0,0,canvas.width,canvas.height);const img=ctx.getImageData(0,0,canvas.width,canvas.height);const res=window.jsQR(img.data,img.width,img.height,{inversionAttempts:"attemptBoth"});if(res&&res.data)found=res.data;}if(found){const done=await submitScannedQr(found);if(done)return;}}catch{}busy=false;}qrRafId=requestAnimationFrame(loop);};qrRafId=requestAnimationFrame(loop);}catch{stopQrScanner();gFlash("Izin kamera ditolak. Izinkan kamera di browser atau gunakan tombol Buka Layar IFP.");}}',
  'function logoutTeacher(msg){stopQrScanner();closeMobileSidebar();sess=null;saveSess(null,false);if(pollTmr){clearInterval(pollTmr);pollTmr=null;}if(tickTmr){clearInterval(tickTmr);tickTmr=null;}$("gApp").classList.add("hide");$("gLogin").classList.remove("hide");$("gPass").value="";if(msg)$("gLoginErr").textContent=msg;}',
  'document.querySelectorAll("[data-tab]").forEach(el=>{el.onclick=()=>{switchTab(el.getAttribute("data-tab"));closeMobileSidebar();};});',
  '$("sbToggleBtn").onclick=toggleSidebar;$("sbCloseMobBtn").onclick=closeMobileSidebar;$("sbBackdrop").onclick=closeMobileSidebar;',
  '$("heroGoMatBtn").onclick=()=>switchTab("materials");$("seeAllMatBtn").onclick=()=>switchTab("materials");',
  '$("tbQuickUploadBtn").onclick=openUploadModal;$("openUploadBtn").onclick=openUploadModal;$("closeUpModal").onclick=()=>$("upModal").classList.add("hide");$("doUploadBtn").onclick=doUploadFile;',
  '$("openLinkBtn").onclick=openLinkModal;$("closeLnkModal").onclick=()=>$("lnkModal").classList.add("hide");$("doAddLinkBtn").onclick=doAddLink;',
  '$("sbNewFolderBtn").onclick=createNewFolder;$("newFolderBtn2").onclick=createNewFolder;$("renameFolderBtn").onclick=renameCurrentFolder;$("delFolderBtn").onclick=deleteCurrentFolder;',
  '$("matSearch").oninput=renderMaterialsUI;',
  '$("gOpenQrBtn").onclick=openQrScanner;$("gCloseQrBtn").onclick=stopQrScanner;$("gRoom").onchange=renderRoomStatus;',
  '$("gRefreshBtn").onclick=()=>{refreshTeacher();gFlash("Data kelas & materi diperbarui");};',
  '$("gLogoutBtn").onclick=()=>logoutTeacher("");',
  '$("gTogglePass").onclick=()=>{const i=$("gPass");const s=i.type==="password";i.type=s?"text":"password";$("gTogglePass").textContent=s?"Tutup":"Lihat";};',
  '$("gToggleTotp").onclick=()=>{showTotp=!showTotp;$("gToggleTotp").textContent=showTotp?"Sembunyikan":"Tampilkan Token";renderTotp();};',
  '$("gCopyTotp").onclick=()=>{if(!rawTotp)return;if(navigator.clipboard)navigator.clipboard.writeText(rawTotp).then(()=>gFlash("Token 6 digit disalin: "+rawTotp)).catch(()=>gFlash("Token: "+rawTotp));else gFlash("Token: "+rawTotp);};',
  '$("gLoginBtn").onclick=async()=>{const username=$("gUser").value.trim().replace(/^@/,"");const password=$("gPass").value.trim();const rem=$("gRemember").checked;$("gLoginErr").textContent="";if(!username||!password){$("gLoginErr").textContent="Masukkan username dan token/password guru.";return;}try{const r=await fetch("/api/teachers/login",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({username,password})});if(r.status===429){$("gLoginErr").textContent="Terlalu banyak percobaan login. Tunggu 1 menit.";return;}const data=await r.json();if(!data.authenticated||!data.sessionToken){$("gLoginErr").textContent="Username atau token/password guru tidak cocok.";return;}const s={token:data.sessionToken,teacherId:data.teacherId||"",name:data.teacherName||username,username:data.username||username,totpSecret:data.totpSecret||"",totpPeriodSeconds:Number(data.totpPeriodSeconds||900)};saveSess(s,rem);enterPortal(s);}catch{$("gLoginErr").textContent="Gagal terhubung ke server sekolah.";}};',
  '$("gPass").addEventListener("keydown",e=>{if(e.key==="Enter")$("gLoginBtn").click();});',
  '$("gChatIn").addEventListener("keydown",e=>{if(e.key==="Enter")$("gChatSend").click();});',
  '$("gUnlockBtn").onclick=async()=>{const rooms=mergedRooms();const item=rooms.find(r=>r.id===$("gRoom").value);if(!item){gFlash("Pilih kelas terlebih dahulu.");return;}const btn=$("gUnlockBtn");btn.disabled=true;const mins=selectedDurationMins();try{const res=await tApi("/api/devices/"+encodeURIComponent(item.id)+"/unlock",{method:"POST",body:JSON.stringify({durationMinutes:mins,roomName:item.name,teacherName:sess.name})});const rName=(res&&res.roomName)||item.name;gFlash("Layar "+rName+" terbuka & materi pribadi Anda tampil di IFP!");refreshTeacher();}catch(e){gFlash(e&&e.status?("Gagal membuka ("+e.message+")."):"Server offline — gunakan Token Offline 6 digit di tab Token.");}finally{btn.disabled=false;}};',
  '$("gLockBtn").onclick=async()=>{const rooms=mergedRooms();const item=rooms.find(r=>r.id===$("gRoom").value);if(!item){gFlash("Pilih kelas terlebih dahulu.");return;}const btn=$("gLockBtn");btn.disabled=true;try{const res=await tApi("/api/devices/"+encodeURIComponent(item.id)+"/lock",{method:"POST",body:JSON.stringify({reason:"web_teacher_lock",roomName:item.name})});const rName=(res&&res.roomName)||item.name;gFlash("Selesai mengajar: layar "+rName+" dikunci kembali.");refreshTeacher();}catch(e){gFlash(e&&e.status?("Gagal mengunci ("+e.message+")."):"Server offline — kunci langsung dari layar IFP.");}finally{btn.disabled=false;}};',
  '$("gChatSend").onclick=async()=>{const text=$("gChatIn").value.trim();if(!text)return;const rooms=mergedRooms();const item=rooms.find(r=>r.id===$("gRoom").value);try{const r=await tApi("/api/support/messages",{method:"POST",body:JSON.stringify({text,roomName:item?item.name:""})});$("gChatIn").value="";renderChat(r.messages||[],Boolean(r.telegramDelivered));gFlash(r.telegramDelivered?"Terkirim ke Telegram Admin IT":"Tersimpan di Web Admin");}catch(e){gFlash(e&&e.status?("Gagal mengirim ("+e.message+")."):"Server offline.");}};',
  'if("serviceWorker" in navigator){navigator.serviceWorker.register("/sw.js").catch(()=>{});}',
  'let deferredPwa=null;window.addEventListener("beforeinstallprompt",e=>{e.preventDefault();deferredPwa=e;});',
  'async function triggerPwaInstall(){if(deferredPwa){deferredPwa.prompt();await deferredPwa.userChoice;deferredPwa=null;return;}const t=$("pwaTip");t.textContent="Di Chrome Android klik titik tiga (⋮) pojok kanan atas → pilih Tambahkan ke layar utama / Instal aplikasi. Di iPhone Safari tekan Bagikan → Tambah ke Layar Utama.";t.classList.remove("hide");}',
  '$("pwaInstallBtn").onclick=triggerPwaInstall;if($("pwaInstallBtn2"))$("pwaInstallBtn2").onclick=triggerPwaInstall;',
  'const saved=loadSess();if(saved&&saved.token)enterPortal(saved);',
  '</script></body></html>'
].join('');

const httpServer = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost');
  const cleanPath = url.pathname.replace(/\/+$/, '') || '/';
  const SESSION_SIGNING_KEY = crypto.createHash('sha256').update((API_TOKEN || 'bkc') + ':' + (SECRET || 'ifp')).digest();
  const loginFails = global.__ifpLoginFails || (global.__ifpLoginFails = new Map());
  function parseCookies(reqObj) {
    const out = {};
    const hdr = String((reqObj.headers && reqObj.headers.cookie) || '');
    for (const part of hdr.split(';')) {
      const eq = part.indexOf('=');
      if (eq <= 0) continue;
      const k = part.slice(0, eq).trim();
      const v = part.slice(eq + 1).trim();
      if (k) out[k] = v;
    }
    return out;
  }
  function isHttpsReq(reqObj) {
    const proto = String((reqObj.headers && reqObj.headers['x-forwarded-proto']) || '').toLowerCase();
    return proto === 'https' || Boolean(reqObj.socket && reqObj.socket.encrypted);
  }
  function signAdminSession(daysValid) {
    const exp = Date.now() + Math.max(1, Number(daysValid || 30)) * 86400000;
    const nonce = crypto.randomBytes(8).toString('hex');
    const payload = Buffer.from(exp + ':' + nonce).toString('base64url');
    const sig = crypto.createHmac('sha256', SESSION_SIGNING_KEY).update('adm:' + payload).digest('base64url').slice(0, 32);
    return 'bkc_a.' + payload + '.' + sig;
  }
  function verifyAdminSessionRaw(rawToken) {
    const raw = String(rawToken || '').replace(/^Bearer\s+/i, '').trim();
    if (!raw.startsWith('bkc_a.')) return false;
    const segs = raw.split('.');
    if (segs.length !== 3) return false;
    const expected = crypto.createHmac('sha256', SESSION_SIGNING_KEY).update('adm:' + segs[1]).digest('base64url').slice(0, 32);
    if (!safeEqualStr(expected, segs[2])) return false;
    const decoded = Buffer.from(segs[1], 'base64url').toString('utf8');
    const exp = Number(decoded.split(':')[0] || 0);
    return exp > Date.now();
  }
  function buildAdminCookieHeader(token, rememberMe) {
    const parts = ['ifp_bkc_admin=' + token, 'HttpOnly', 'Path=/', 'SameSite=Lax'];
    if (rememberMe) parts.push('Max-Age=2592000');
    if (isHttpsReq(req)) parts.push('Secure');
    return parts.join('; ');
  }
  function buildClearAdminCookieHeader() {
    const parts = ['ifp_bkc_admin=', 'HttpOnly', 'Path=/', 'SameSite=Lax', 'Max-Age=0'];
    if (isHttpsReq(req)) parts.push('Secure');
    return parts.join('; ');
  }
  function normHostNoDefaultPort(h) {
    return String(h || '').trim().toLowerCase().replace(/:(80|443)$/, '');
  }
  function isLocalOrProxyHost(h) {
    const clean = normHostNoDefaultPort(h).replace(/:\d+$/, '');
    return clean === '127.0.0.1' || clean === 'localhost' || clean === '::1' || clean === '[::1]' ||
      clean.startsWith('192.168.') || clean.startsWith('10.') || /^172\.(1[6-9]|2\d|3[01])\./.test(clean);
  }
  function isValidCookieMutationCsrf() {
    if (req.method === 'GET' || req.method === 'HEAD') return true;
    const xrw = String(req.headers['x-requested-with'] || '').trim();
    if (xrw !== 'ifp-admin') {
      console.warn('[CSRF] Missing X-Requested-With header on', req.method, cleanPath);
      return false;
    }
    const origin = String(req.headers['origin'] || '').trim();
    if (origin) {
      try {
        const oh = normHostNoDefaultPort(new URL(origin).host);
        const fwdHost = normHostNoDefaultPort(String(req.headers['x-forwarded-host'] || '').split(',')[0]);
        const rawHost = normHostNoDefaultPort(String(req.headers['host'] || '').split(',')[0]);
        const matchesHost = (fwdHost && oh === fwdHost) || (rawHost && oh === rawHost);
        const viaTunnelOrProxy = Boolean(req.headers['cf-ray'] || req.headers['cf-connecting-ip'] || req.headers['x-forwarded-proto'] || req.headers['x-forwarded-for']);
        if (!matchesHost && !(viaTunnelOrProxy && isLocalOrProxyHost(rawHost))) {
          console.warn('[CSRF] Origin mismatch:', oh, 'vs host:', rawHost, 'fwd:', fwdHost);
          return false;
        }
      } catch {
        return false;
      }
    }
    return true;
  }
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
      'Cache-Control': 'no-store, no-cache, must-revalidate, max-age=0',
      'CDN-Cache-Control': 'no-store',
      'Cloudflare-CDN-Cache-Control': 'no-store',
      'Pragma': 'no-cache',
      'X-Content-Type-Options': 'nosniff',
      'Content-Security-Policy': "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'"
    });
    return res.end(ADMIN_HTML);
  }
  if (req.method === 'GET' && cleanPath === '/guru') {
    res.writeHead(200, {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store, no-cache, must-revalidate, max-age=0',
      'CDN-Cache-Control': 'no-store',
      'Cloudflare-CDN-Cache-Control': 'no-store',
      'Pragma': 'no-cache',
      'X-Content-Type-Options': 'nosniff',
      'Content-Security-Policy': "default-src 'self'; script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://unpkg.com; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; media-src 'self' blob:; connect-src 'self'"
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
    return res.end('\uFEFFNama Guru;Username;Token 6 Digit;UID Kartu RFID;ID Telegram\r\n');
  }
  if (req.method === 'GET' && cleanPath === '/api/classes/template.csv') {
    res.writeHead(200, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="template-kelas-ifp-bkc.csv"' });
    return res.end('\uFEFFNama Kelas\r\n');
  }
  if (req.method === 'GET' && (cleanPath === '/download/apk' || cleanPath === '/apk')) {
    const serveLocalApk = info => {
      res.writeHead(200, {
        'Content-Type': 'application/vnd.android.package-archive',
        'Content-Disposition': 'attachment; filename="' + info.filename.replace(/[^A-Za-z0-9._-]/g, '_') + '"',
        'Content-Length': info.sizeBytes,
        'Cache-Control': 'no-store, no-cache, must-revalidate, private, max-age=0',
        'CDN-Cache-Control': 'no-store',
        'Cloudflare-CDN-Cache-Control': 'no-store',
        'Pragma': 'no-cache',
        'Expires': '0',
        'ETag': '"' + info.sizeBytes + '-' + (info.updatedAtMillis || 0) + '"'
      });
      return fs.createReadStream(info.filePath).pipe(res);
    };
    const info = resolveApkInfo();
    if (info.available && info.filePath) {
      return serveLocalApk(info);
    }
    if (info.externalUrl) {
      res.writeHead(302, {
        Location: info.externalUrl,
        'Cache-Control': 'no-store, no-cache, must-revalidate, max-age=0'
      });
      return res.end();
    }
    if (GITHUB_APK_REPO) {
      syncApkFromGithub('download', false).then(() => {
        const refreshed = resolveApkInfo();
        if (refreshed.available && refreshed.filePath) {
          return serveLocalApk(refreshed);
        }
        res.writeHead(302, {
          Location: getGithubDirectApkUrl(),
          'Cache-Control': 'no-store, no-cache, must-revalidate, max-age=0'
        });
        return res.end();
      }).catch(() => {
        res.writeHead(302, {
          Location: getGithubDirectApkUrl(),
          'Cache-Control': 'no-store, no-cache, must-revalidate, max-age=0'
        });
        return res.end();
      });
      return;
    }
    res.writeHead(404, { 'Content-Type': 'text/html; charset=utf-8' });
    return res.end('<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>APK Belum Diunggah</title></head><body style="margin:0;background:#FFFCF3;color:#17120C;font-family:system-ui,sans-serif;padding:24px"><div style="max-width:460px;margin:10vh auto;background:#fff;border:1px solid #DFD1AA;border-top:4px solid #9A6000;border-bottom:3px solid #B91C22;border-radius:14px;padding:22px"><h2 style="margin:0 0 8px">File APK Belum Tersedia</h2><p style="color:#473C2E;font-size:14px;line-height:1.5">Admin IT belum mengunggah file APK ke server sekolah. Admin bisa menarik otomatis melalui menu <b>Unduh & APK → Tarik APK Terbaru dari GitHub</b>.</p><div style="display:flex;gap:8px;margin-top:14px"><a href="/guru" style="flex:1;text-align:center;text-decoration:none;background:#9A6000;color:#fff;padding:10px;border-radius:8px;font-weight:700;font-size:14px">Ke Portal Guru</a><a href="/admin" style="flex:1;text-align:center;text-decoration:none;background:#1554A3;color:#fff;padding:10px;border-radius:8px;font-weight:700;font-size:14px">Ke AdminLTE</a></div></div></body></html>');
  }
  if (req.method === 'GET' && cleanPath === '/api/health') {
    const sum = getApkUpdateSummary();
    const apk = sum.apk;
    return send(res, 200, {
      ok: true,
      server: 'IFP SMK BKC Ciawi',
      serverVersion: SERVER_VERSION,
      serverTimeMillis: Date.now(),
      botUsername,
      telegramAdminReady: Boolean(getTgToken() && getAdminIds().size > 0),
      announcement: state.announcement || DEFAULT_ANN,
      apkAvailable: apk.available,
      apkFilename: apk.filename,
      apkSizeBytes: apk.sizeBytes,
      apkUpdatedAtMillis: apk.updatedAtMillis || 0,
      apkVersionCode: apk.versionCode || 0,
      apkVersionName: apk.versionName || '',
      apkSha256: apk.sha256 || '',
      apkGithubRepo: GITHUB_APK_REPO,
      apkSyncIntervalMinutes: 60,
      lastGithubApkSyncAt: Number(state.lastGithubApkSyncAt || 0),
      totalPanelsCount: sum.total,
      outdatedPanelsCount: sum.outdated.length,
      outdatedPanels: sum.outdated.map(d => ({
        deviceId: d.deviceId,
        roomName: d.roomName || d.deviceId,
        appVersionCode: Number(d.appVersionCode || 0),
        appVersionName: String(d.appVersionName || ''),
        online: Boolean(d.online)
      })),
      otaAutoUpdateEnabled: getOtaAutoEnabled(),
      otaWindowHoursWib: getOtaWindowHoursWib(),
      otaTriggerId: Number(state.otaTriggerId || 0)
    });
  }

  if (req.method === 'GET' && cleanPath === '/api/admin/session') {
    const cookies = parseCookies(req);
    const hdr = req.headers['authorization'] || '';
    const authed = !API_TOKEN || safeEqualStr('Bearer ' + API_TOKEN, hdr) || verifyAdminSessionRaw(hdr) || verifyAdminSessionRaw(cookies.ifp_bkc_admin || '');
    return send(res, 200, { ok: true, authenticated: authed });
  }
  if (req.method === 'POST' && cleanPath === '/api/admin/logout') {
    res.writeHead(200, { 'Content-Type': 'application/json', 'Set-Cookie': buildClearAdminCookieHeader() });
    return res.end(JSON.stringify({ ok: true }));
  }
  if (req.method === 'POST' && cleanPath === '/api/admin/request-otp') {
    if (!getTgToken() || getAdminIds().size === 0) {
      return send(res, 400, { ok: false, needsTokenSetup: true, error: 'Bot Telegram Admin belum diatur. Masuk dulu pakai API Token Sekolah di bawah, lalu aktifkan Bot di menu Server & Bot.' });
    }
    const now = Date.now();
    if (now - lastOtpRequestMillis < 20000) {
      const waitSec = Math.ceil((20000 - (now - lastOtpRequestMillis)) / 1000);
      return send(res, 429, { ok: false, error: 'Tunggu ' + waitSec + ' detik sebelum meminta kode OTP baru.' });
    }
    lastOtpRequestMillis = now;
    return sendAdminOtpViaTelegram().then(r => {
      if (!r.ok) return send(res, 502, { ok: false, error: r.error || 'Gagal mengirim OTP ke Telegram Admin.' });
      return send(res, 200, { ok: true, botUsername, sentCount: r.sentCount, expiresAtMillis: r.expiresAtMillis });
    }).catch(() => send(res, 500, { ok: false, error: 'Gagal menghubungi Telegram.' }));
  }
  if (req.method === 'POST' && cleanPath === '/api/admin/telegram-login') {
    let rawOtp = '';
    req.on('data', c => { if (rawOtp.length < 4096) rawOtp += c; });
    return req.on('end', () => {
      let body = {};
      try { body = rawOtp ? JSON.parse(rawOtp) : {}; } catch {}
      const clientIp = String(req.headers['cf-connecting-ip'] || (req.socket && req.socket.remoteAddress) || 'ip');
      const rlKey = 'admotp:' + clientIp;
      const now = Date.now();
      if (loginFails.size > 500) loginFails.clear();
      const failInfo = loginFails.get(rlKey);
      if (failInfo && failInfo.blockedUntil > now) {
        return send(res, 429, { ok: false, error: 'Terlalu banyak percobaan. Tunggu 1 menit.' });
      }
      if (!consumeAdminOtp(body.code, body.magicToken)) {
        const count = (failInfo ? failInfo.count : 0) + 1;
        loginFails.set(rlKey, { count, blockedUntil: count >= 5 ? now + 60000 : 0 });
        return send(res, 401, { ok: false, error: 'Kode OTP atau link Telegram salah / sudah kedaluwarsa.' });
      }
      loginFails.delete(rlKey);
      const rememberMe = body.rememberMe !== false;
      const sessionToken = signAdminSession(rememberMe ? 30 : 1);
      const headers = { 'Content-Type': 'application/json' };
      if (rememberMe) headers['Set-Cookie'] = buildAdminCookieHeader(sessionToken, true);
      res.writeHead(200, headers);
      return res.end(JSON.stringify({ ok: true, sessionToken: rememberMe ? '' : sessionToken }));
    });
  }
  if (req.method === 'POST' && cleanPath === '/api/admin/token-login') {
    let rawTok = '';
    req.on('data', c => { if (rawTok.length < 4096) rawTok += c; });
    return req.on('end', () => {
      let body = {};
      try { body = rawTok ? JSON.parse(rawTok) : {}; } catch {}
      const clientIp = String(req.headers['cf-connecting-ip'] || (req.socket && req.socket.remoteAddress) || 'ip');
      const rlKey = 'admtok:' + clientIp;
      const now = Date.now();
      if (loginFails.size > 500) loginFails.clear();
      const failInfo = loginFails.get(rlKey);
      if (failInfo && failInfo.blockedUntil > now) {
        return send(res, 429, { ok: false, error: 'Terlalu banyak percobaan. Tunggu 1 menit.' });
      }
      const submitted = String(body.apiToken || '').trim();
      if (API_TOKEN && !safeEqualStr(API_TOKEN, submitted)) {
        const count = (failInfo ? failInfo.count : 0) + 1;
        loginFails.set(rlKey, { count, blockedUntil: count >= 5 ? now + 60000 : 0 });
        return send(res, 401, { ok: false, error: 'Token API Admin salah' });
      }
      loginFails.delete(rlKey);
      const rememberMe = body.rememberMe !== false;
      const sessionToken = signAdminSession(rememberMe ? 30 : 1);
      const headers = { 'Content-Type': 'application/json' };
      if (rememberMe) headers['Set-Cookie'] = buildAdminCookieHeader(sessionToken, true);
      res.writeHead(200, headers);
      return res.end(JSON.stringify({ ok: true, sessionToken: rememberMe ? '' : sessionToken }));
    });
  }
  if (req.method === 'POST' && cleanPath === '/api/pairing/redeem') {
    let rawPair = '';
    req.on('data', c => { if (rawPair.length < 4096) rawPair += c; });
    return req.on('end', () => {
      let body = {};
      try { body = rawPair ? JSON.parse(rawPair) : {}; } catch {}
      const clientIp = String(req.headers['cf-connecting-ip'] || (req.socket && req.socket.remoteAddress) || 'ip');
      const rlKey = 'pair:' + clientIp;
      const now = Date.now();
      if (loginFails.size > 500) loginFails.clear();
      const failInfo = loginFails.get(rlKey);
      if (failInfo && failInfo.blockedUntil > now) {
        return send(res, 429, { ok: false, error: 'Terlalu banyak percobaan kode pairing. Tunggu 1 menit.' });
      }
      const active = getActivePairingCode();
      const cleanCode = String(body.code || '').replace(/\D/g, '');
      if (!active || cleanCode.length !== 6 || !safeEqualStr(active.code, cleanCode)) {
        const count = (failInfo ? failInfo.count : 0) + 1;
        loginFails.set(rlKey, { count, blockedUntil: count >= 5 ? now + 60000 : 0 });
        return send(res, 401, { ok: false, error: 'Kode Pairing 6 digit tidak valid atau sudah kedaluwarsa. Buat kode baru di Web Admin atau ketik /pair di Bot Telegram.' });
      }
      loginFails.delete(rlKey);
      const name = String(body.className || '').trim();
      let devId = '';
      if (name) {
        devId = slugClassId(name);
        if (!state.classes.some(c => c.id === devId)) state.classes.unshift({ id: devId, name });
        markDeviceHeartbeat(getDevice(devId, name));
        saveState();
      }
      return send(res, 200, {
        ok: true,
        paired: true,
        apiToken: API_TOKEN,
        deviceId: devId,
        roomName: name,
        totpSecret: SECRET,
        totpPeriodSeconds: PERIOD,
        botUsername,
        announcement: state.announcement || DEFAULT_ANN,
        classes: state.classes.map(sanitizeClassRecord).filter(Boolean),
        teachers: state.teachers.map(toPublicTeacher).filter(Boolean)
      });
    });
  }

  if (req.method === 'POST' && cleanPath === '/api/teachers/login') {
    let loginRaw = '';
    req.on('data', c => { if (loginRaw.length < 4096) loginRaw += c; });
    return req.on('end', () => {
      let body = {};
      try { body = loginRaw ? JSON.parse(loginRaw) : {}; } catch {}
      const userIn = String(body.username || '').trim().replace(/^@/, '').toLowerCase();
      const passIn = String(body.password || '').trim();
      const passDigits = passIn.replace(/\D/g, '');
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
        if (!idOk) return false;
        if (safeEqualStr(hashTeacherToken(t.tokenSalt, passIn), t.tokenHash)) return true;
        if (passDigits.length === 6 && passDigits !== passIn && safeEqualStr(hashTeacherToken(t.tokenSalt, passDigits), t.tokenHash)) return true;
        return false;
      });
      if (!matched) {
        const count = (failInfo ? failInfo.count : 0) + 1;
        loginFails.set(rlKey, { count, blockedUntil: count >= 5 ? now + 60000 : 0 });
        return send(res, 200, { authenticated: false });
      }
      loginFails.delete(rlKey);
      return send(res, 200, {
        authenticated: true,
        teacherId: matched.id,
        teacherName: matched.name,
        username: matched.username || slugUsername(matched.name),
        sessionToken: signTeacherSession(matched),
        botUsername,
        totpSecret: SECRET,
        totpPeriodSeconds: PERIOD,
        classes: state.classes.map(sanitizeClassRecord).filter(Boolean),
        teachers: [toPublicTeacher(matched)].filter(Boolean)
      });
    });
  }

  const authHdr = String(req.headers['authorization'] || '').trim();
  const reqCookies = parseCookies(req);
  const isTeacherTokenAttempt = /^Bearer\s+bkc_t\./i.test(authHdr);
  const sessionTeacher = isTeacherTokenAttempt ? verifyTeacherSession(authHdr) : null;
  if (isTeacherTokenAttempt && !sessionTeacher) {
    return send(res, 401, { error: 'teacher_session_expired' });
  }
  const isBearerAdmin = !sessionTeacher && (!API_TOKEN || safeEqualStr('Bearer ' + API_TOKEN, authHdr) || verifyAdminSessionRaw(authHdr));
  const isCookieAdmin = !sessionTeacher && !isBearerAdmin && verifyAdminSessionRaw(reqCookies.ifp_bkc_admin || '');
  if (isCookieAdmin && !isValidCookieMutationCsrf()) {
    return send(res, 403, { error: 'csrf_check_failed' });
  }
  const isAdminAuth = isBearerAdmin || isCookieAdmin;
  if (!isAdminAuth && !sessionTeacher) {
    return send(res, 401, { error: 'unauthorized' });
  }

  const parts = cleanPath.split('/').filter(Boolean);
  const isTeacherAllowedRoute = (
    (req.method === 'GET' && (
      cleanPath === '/api/devices' ||
      cleanPath === '/api/classes' ||
      cleanPath === '/api/support/messages' ||
      cleanPath === '/api/totp/current' ||
      cleanPath === '/api/teacher/sync' ||
      cleanPath === '/api/teacher/materials' ||
      (parts[0] === 'api' && parts[1] === 'teacher' && parts[2] === 'materials' && parts[3] && parts[4] === 'download')
    )) ||
    (req.method === 'POST' && (
      cleanPath === '/api/support/messages' ||
      cleanPath === '/api/teacher/folders' ||
      cleanPath === '/api/teacher/materials/upload' ||
      cleanPath === '/api/teacher/materials/link'
    )) ||
    (req.method === 'PATCH' && parts[0] === 'api' && parts[1] === 'teacher' && (parts[2] === 'folders' || parts[2] === 'materials') && parts[3] && !parts[4]) ||
    (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'teacher' && (parts[2] === 'folders' || parts[2] === 'materials') && parts[3] && !parts[4]) ||
    (req.method === 'POST' && parts[0] === 'api' && parts[1] === 'devices' && parts[2] && (parts[3] === 'unlock' || parts[3] === 'lock' || parts[3] === 'qr-unlock'))
  );
  if (!isAdminAuth && !isTeacherAllowedRoute) {
    return send(res, 403, { error: 'admin_only' });
  }

  if (req.method === 'GET' && cleanPath === '/api/teacher/sync') {
    return send(res, 200, {
      synced: true,
      totpSecret: SECRET,
      totpPeriodSeconds: PERIOD,
      botUsername,
      announcement: state.announcement || DEFAULT_ANN,
      classes: state.classes.map(sanitizeClassRecord).filter(Boolean),
      devices: Object.keys(state.devices).map(k => getDevice(k)),
      teacher: sessionTeacher ? toPublicTeacher(sessionTeacher) : null
    });
  }

  if (req.method === 'GET' && cleanPath === '/api/pairing/code') {
    const active = getActivePairingCode();
    return send(res, 200, active ? { ok: true, active: true, code: active.code, expiresAtMillis: active.expiresAtMillis } : { ok: true, active: false, code: '', expiresAtMillis: 0 });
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
      otaAutoUpdateEnabled: getOtaAutoEnabled(),
      otaWindowHoursWib: getOtaWindowHoursWib(),
      otaTriggerId: Number(state.otaTriggerId || 0),
      totpPeriodSeconds: PERIOD
    });
  }
  if (req.method === 'GET' && cleanPath === '/api/backup') {
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8', 'Content-Disposition': 'attachment; filename="backup-ifp-bkc.json"' });
    const safeState = Object.assign({}, state, { settings: Object.assign({}, state.settings, { telegramBotToken: '' }) });
    return res.end(JSON.stringify(safeState, null, 2));
  }
  if (req.method === 'GET' && (cleanPath === '/api/kiosk/installer.bat' || cleanPath === '/api/kiosk/installer.sh' || cleanPath === '/api/kiosk/bugjaeger' || cleanPath === '/api/kiosk/daftar-ifp.csv')) {
    const publicBase = PUBLIC_ADMIN_URL.replace(/\/admin\/?$/i, '') || 'https://ifp.adminbkc.web.id';
    const lanBase = 'http://192.168.30.2:' + PORT;
    const pkg = 'com.aistudio.ifpguard.vxrkmt';
    const receiver = pkg + '/com.example.kiosk.IfpDeviceAdminReceiver';
    const mainAct = pkg + '/com.example.MainActivity';
    const safeTok = String(API_TOKEN || '').replace(/[\r\n"&|<>^`$;]/g, '');

    if (cleanPath === '/api/kiosk/daftar-ifp.csv') {
      const clsList = (Array.isArray(state.classes) && state.classes.length)
        ? state.classes.map(sanitizeClassRecord).filter(Boolean)
        : [];
      const csvLines = [
        '# Daftar IFP untuk Pemasangan Massal 1-Wi-Fi (Hisense 75WM61FE)',
        '# Format tiap baris: IP_HISENSE,NAMA_KELAS (port default :5555 jika tidak ditulis)',
        '# Baris yang diawali tanda # akan dilewati otomatis oleh installer.'
      ];
      clsList.forEach((c, idx) => {
        csvLines.push('192.168.30.' + (101 + idx) + ',' + String(c.name || 'Ruang IFP').replace(/[\r\n,]/g, ' '));
      });
      res.writeHead(200, {
        'Content-Type': 'text/csv; charset=utf-8',
        'Content-Disposition': 'attachment; filename="daftar_ifp.csv"',
        'Cache-Control': 'no-store'
      });
      return res.end(csvLines.join('\r\n') + '\r\n');
    }

    if (cleanPath === '/api/kiosk/bugjaeger') {
      const roomRaw = String(url.searchParams.get('room') || 'Ruang IFP').replace(/[\r\n"'`$;\\]/g, '').trim().slice(0, 48) || 'Ruang IFP';
      const cmd =
        'dpm set-device-owner ' + receiver +
        ' && appops set ' + pkg + ' REQUEST_INSTALL_PACKAGES allow' +
        ' && dumpsys deviceidle whitelist +' + pkg +
        ' && pm grant ' + pkg + ' android.permission.CAMERA' +
        ' && am start -n ' + mainAct +
        ' -a com.example.action.ZERO_TOUCH_PROVISION' +
        ' --es server_url "' + publicBase + '"' +
        ' --es api_token "' + safeTok + '"' +
        ' --es room_name "' + roomRaw + '"';
      return send(res, 200, { ok: true, roomName: roomRaw, command: cmd });
    }

    if (cleanPath === '/api/kiosk/installer.bat') {
      const batLines = [
        '@echo off',
        'setlocal EnableDelayedExpansion',
        'title PASANG MASSAL KIOSK 1-WIFI - IFP SMK BKC CIAWI (Hisense 75WM61FE)',
        'cd /d "%~dp0"',
        '',
        'set "SERVER_URL=' + publicBase + '"',
        'set "LAN_URL=' + lanBase + '"',
        'set "API_TOKEN=' + safeTok + '"',
        'set "APP_PKG=' + pkg + '"',
        'set "ADMIN_RECEIVER=' + receiver + '"',
        'set "MAIN_ACTIVITY=' + mainAct + '"',
        '',
        'if not exist "%~dp0apk_tambahan" mkdir "%~dp0apk_tambahan" >nul 2>&1',
        '',
        'echo =======================================================================',
        'echo   INSTALLER MASSAL KIOSK 1-WIFI ZERO-TOUCH - IFP SMK BKC CIAWI',
        'echo   Target: Hisense 75WM61FE (Android 13) + Auto-Install apk_tambahan\\',
        'echo =======================================================================',
        'echo.',
        '',
        'REM --- 1. Cari adb.exe lokal atau unduh otomatis Platform-Tools ---',
        'set "ADB_BIN="',
        'if exist "%~dp0adb.exe" set "ADB_BIN=%~dp0adb.exe"',
        'if not defined ADB_BIN if exist "%~dp0platform-tools\\adb.exe" set "ADB_BIN=%~dp0platform-tools\\adb.exe"',
        'if not defined ADB_BIN (',
        '  for /f "delims=" %%A in (\'where adb 2^>nul\') do if not defined ADB_BIN set "ADB_BIN=%%A"',
        ')',
        'if not defined ADB_BIN (',
        '  echo [INFO] adb.exe belum ditemukan. Mengunduh Google Platform-Tools otomatis...',
        '  powershell -NoProfile -ExecutionPolicy Bypass -Command "try { [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -UseBasicParsing -Uri \'https://dl.google.com/android/repository/platform-tools-latest-windows.zip\' -OutFile \'%~dp0pt.zip\'; Expand-Archive -Force \'%~dp0pt.zip\' \'%~dp0\'; Remove-Item -Force \'%~dp0pt.zip\' } catch { exit 1 }"',
        '  if exist "%~dp0platform-tools\\adb.exe" set "ADB_BIN=%~dp0platform-tools\\adb.exe"',
        ')',
        'if not defined ADB_BIN (',
        '  echo [GAGAL] Tidak bisa menemukan/mengunduh adb.exe. Pastikan internet aktif atau salin folder platform-tools ke sini.',
        '  pause',
        '  exit /b 1',
        ')',
        'echo [OK] ADB siap: !ADB_BIN!',
        '',
        'REM --- 2. Cari APK utama lokal atau unduh otomatis dari CasaOS ---',
        'set "APK_FILE="',
        'if exist "%~dp0IFP-SMK-BKC-Ciawi.apk" set "APK_FILE=%~dp0IFP-SMK-BKC-Ciawi.apk"',
        'if not defined APK_FILE (',
        '  for %%F in ("%~dp0*.apk") do if not defined APK_FILE set "APK_FILE=%%~fF"',
        ')',
        'if not defined APK_FILE (',
        '  echo [INFO] Mengunduh APK terbaru IFP SMK BKC Ciawi dari Server CasaOS...',
        '  powershell -NoProfile -ExecutionPolicy Bypass -Command "try { Invoke-WebRequest -UseBasicParsing -TimeoutSec 20 -Uri \'!LAN_URL!/download/apk\' -OutFile \'%~dp0IFP-SMK-BKC-Ciawi.apk\' } catch { try { [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -UseBasicParsing -TimeoutSec 60 -Uri \'!SERVER_URL!/download/apk\' -OutFile \'%~dp0IFP-SMK-BKC-Ciawi.apk\' } catch { exit 1 } }"',
        '  if exist "%~dp0IFP-SMK-BKC-Ciawi.apk" set "APK_FILE=%~dp0IFP-SMK-BKC-Ciawi.apk"',
        ')',
        'if not defined APK_FILE (',
        '  echo [GAGAL] File APK utama tidak ditemukan dan gagal diunduh dari server.',
        '  pause',
        '  exit /b 1',
        ')',
        'echo [OK] APK Utama: !APK_FILE!',
        'set "EXTRA_CNT=0"',
        'for %%E in ("%~dp0apk_tambahan\\*.apk") do set /a EXTRA_CNT+=1',
        'echo [OK] APK Tambahan di folder apk_tambahan\\: !EXTRA_CNT! file',
        'echo.',
        '',
        'REM --- 3. Pilih Mode Pemasangan ---',
        'echo Pilih mode pemasangan:',
        'echo   [1] BATCH MASSAL 1-Wi-Fi (baca daftar IP ^& Kelas dari daftar_ifp.csv)',
        'echo   [2] 1 Unit via Android 13 Wireless Debugging (Pairing Code 6 digit)',
        'echo   [3] 1 Unit via Wi-Fi / LAN Network ADB (IP:5555 langsung)',
        'echo   [4] 1 Unit via Kabel USB (colok langsung ke port USB/Touch Hisense)',
        'set "CONN_MODE=1"',
        'set /p "CONN_MODE=Pilih [1/2/3/4] (Enter = 1 Batch 1-Wi-Fi): "',
        '',
        'set "ADMIN_PIN="',
        'set /p "ADMIN_PIN=PIN Admin baru minimal 4 angka (kosongkan/Enter jika pakai default): "',
        'set "ADMIN_PIN=!ADMIN_PIN:"=!"',
        '',
        'if "!CONN_MODE!"=="1" goto mode_batch',
        'if "!CONN_MODE!"=="2" goto mode_wireless_pair',
        'if "!CONN_MODE!"=="3" goto mode_wifi_direct',
        'goto mode_usb',
        '',
        ':mode_batch',
        'if not exist "%~dp0daftar_ifp.csv" (',
        '  echo # Format: IP_HISENSE,NAMA_KELAS > "%~dp0daftar_ifp.csv"',
        '  echo [INFO] File daftar_ifp.csv baru saja dibuat otomatis. Isi IP ^& Nama Kelas lalu jalankan ulang script ini.',
        '  echo        Atau unduh daftar_ifp.csv yang sudah terisi semua kelas dari Web Admin CasaOS.',
        '  pause',
        '  exit /b 0',
        ')',
        'set "OK_TOTAL=0"',
        'set "FAIL_TOTAL=0"',
        'echo.',
        'echo [BATCH] Memulai pemasangan massal dari daftar_ifp.csv ...',
        'for /f "usebackq tokens=1,2 delims=," %%A in ("%~dp0daftar_ifp.csv") do (',
        '  set "RAW_IP=%%A"',
        '  set "RAW_ROOM=%%B"',
        '  if not "!RAW_IP!"=="" if not "!RAW_IP:~0,1!"=="#" (',
        '    set "TARGET_IP=!RAW_IP: =!"',
        '    if "!TARGET_IP::=!"=="!TARGET_IP!" set "TARGET_IP=!TARGET_IP!:5555"',
        '    if "!RAW_ROOM!"=="" set "RAW_ROOM=Ruang IFP"',
        '    echo.',
        '    echo -----------------------------------------------------------------------',
        '    echo [PANEL] !RAW_ROOM!  ^|  !TARGET_IP!',
        '    echo -----------------------------------------------------------------------',
        '    "!ADB_BIN!" connect !TARGET_IP!',
        '    call :install_one_device "!TARGET_IP!" "!RAW_ROOM!"',
        '    if errorlevel 1 (set /a FAIL_TOTAL+=1) else (set /a OK_TOTAL+=1)',
        '  )',
        ')',
        'echo.',
        'echo =======================================================================',
        'echo   BATCH MASSAL SELESAI! Berhasil: !OK_TOTAL! panel  ^|  Gagal: !FAIL_TOTAL! panel',
        'echo =======================================================================',
        'pause',
        'endlocal',
        'exit /b 0',
        '',
        ':mode_wireless_pair',
        'echo.',
        'echo Di Hisense: buka Developer Options ^> Wireless Debugging ^> Pair device with pairing code.',
        'set "PAIR_ADDR="',
        'set /p "PAIR_ADDR=Masukkan IP:Port Pairing: "',
        'set "PAIR_CODE="',
        'set /p "PAIR_CODE=Masukkan 6 digit Kode Pairing Wi-Fi: "',
        'if not "!PAIR_ADDR!"=="" if not "!PAIR_CODE!"=="" (',
        '  "!ADB_BIN!" pair !PAIR_ADDR! !PAIR_CODE!',
        ')',
        'set "IFP_IP="',
        'set /p "IFP_IP=Masukkan IP:Port Koneksi di layar Wireless Debugging: "',
        'if "!IFP_IP!"=="" (echo [GAGAL] IP:Port koneksi kosong. & pause & exit /b 1)',
        'if "!IFP_IP::=!"=="!IFP_IP!" set "IFP_IP=!IFP_IP!:5555"',
        '"!ADB_BIN!" connect !IFP_IP!',
        'set "ROOM_NAME="',
        'set /p "ROOM_NAME=Masukkan Nama Kelas / Ruangan: "',
        'if "!ROOM_NAME!"=="" set "ROOM_NAME=Ruang IFP"',
        'call :install_one_device "!IFP_IP!" "!ROOM_NAME!"',
        'pause',
        'endlocal',
        'exit /b 0',
        '',
        ':mode_wifi_direct',
        'set "IFP_IP="',
        'set /p "IFP_IP=Masukkan IP Hisense (IP atau IP:5555): "',
        'if "!IFP_IP!"=="" (echo [GAGAL] IP Hisense kosong. & pause & exit /b 1)',
        'if "!IFP_IP::=!"=="!IFP_IP!" set "IFP_IP=!IFP_IP!:5555"',
        '"!ADB_BIN!" connect !IFP_IP!',
        '"!ADB_BIN!" devices',
        'echo Jika status "unauthorized", ketuk IZINKAN di layar Hisense lalu tekan Enter.',
        'pause',
        'set "ROOM_NAME="',
        'set /p "ROOM_NAME=Masukkan Nama Kelas / Ruangan: "',
        'if "!ROOM_NAME!"=="" set "ROOM_NAME=Ruang IFP"',
        'call :install_one_device "!IFP_IP!" "!ROOM_NAME!"',
        'pause',
        'endlocal',
        'exit /b 0',
        '',
        ':mode_usb',
        '"!ADB_BIN!" devices',
        'echo Jika status "unauthorized", ketuk IZINKAN / ALLOW USB DEBUGGING di layar Hisense lalu tekan Enter.',
        'pause',
        'set "ROOM_NAME="',
        'set /p "ROOM_NAME=Masukkan Nama Kelas / Ruangan: "',
        'if "!ROOM_NAME!"=="" set "ROOM_NAME=Ruang IFP"',
        'call :install_one_device "" "!ROOM_NAME!"',
        'pause',
        'endlocal',
        'exit /b 0',
        '',
        ':install_one_device',
        'set "DEV_SERIAL=%~1"',
        'set "DEV_ROOM=%~2"',
        'set "DEV_ROOM=!DEV_ROOM:"=!"',
        'if "!DEV_SERIAL!"=="" (set "ADB_OPT=") else (set "ADB_OPT=-s !DEV_SERIAL!")',
        'echo [1/5] Menginstal APK Utama IFP SMK BKC Ciawi...',
        '"!ADB_BIN!" !ADB_OPT! install -r -g "!APK_FILE!"',
        'if errorlevel 1 (',
        '  echo [GAGAL] Instalasi APK utama gagal pada !DEV_ROOM! (!DEV_SERIAL!).',
        '  exit /b 1',
        ')',
        'echo [2/5] Memeriksa ^& menginstal APK tambahan di folder apk_tambahan\\ ...',
        'for %%E in ("%~dp0apk_tambahan\\*.apk") do (',
        '  echo       + Menginstal %%~nxE ...',
        '  "!ADB_BIN!" !ADB_OPT! install -r -g "%%~fE"',
        ')',
        'echo [3/5] Memberi izin kamera, notifikasi, Silent-Install OTA, dan anti-tidur...',
        '"!ADB_BIN!" !ADB_OPT! shell pm grant !APP_PKG! android.permission.CAMERA >nul 2>&1',
        '"!ADB_BIN!" !ADB_OPT! shell pm grant !APP_PKG! android.permission.POST_NOTIFICATIONS >nul 2>&1',
        '"!ADB_BIN!" !ADB_OPT! shell appops set !APP_PKG! REQUEST_INSTALL_PACKAGES allow >nul 2>&1',
        '"!ADB_BIN!" !ADB_OPT! shell dumpsys deviceidle whitelist +!APP_PKG! >nul 2>&1',
        'echo [4/5] Mengaktifkan Device Owner (Kiosk Anti-Oprek Android 13)...',
        '"!ADB_BIN!" !ADB_OPT! shell dpm set-device-owner !ADMIN_RECEIVER!',
        'if errorlevel 1 (',
        '  echo [PERINGATAN] Device Owner belum terpasang (mungkin sudah aktif sebelumnya atau masih ada akun Google login).',
        ') else (',
        '  echo [OK] Device Owner AKTIF! Silent-Install APK Sekolah ^& Proteksi Penuh siap.',
        ')',
        'echo [5/5] Mengirim konfigurasi Zero-Touch untuk kelas "!DEV_ROOM!"...',
        'if "!ADMIN_PIN!"=="" (',
        '  "!ADB_BIN!" !ADB_OPT! shell am start -n !MAIN_ACTIVITY! -a com.example.action.ZERO_TOUCH_PROVISION --es server_url "!SERVER_URL!" --es api_token "!API_TOKEN!" --es room_name "\\"!DEV_ROOM!\\""',
        ') else (',
        '  "!ADB_BIN!" !ADB_OPT! shell am start -n !MAIN_ACTIVITY! -a com.example.action.ZERO_TOUCH_PROVISION --es server_url "!SERVER_URL!" --es api_token "!API_TOKEN!" --es room_name "\\"!DEV_ROOM!\\"" --es admin_pin "!ADMIN_PIN!"',
        ')',
        'echo [OK] SELESAI untuk kelas "!DEV_ROOM!"!',
        'exit /b 0'
      ];
      res.writeHead(200, {
        'Content-Type': 'application/octet-stream',
        'Content-Disposition': 'attachment; filename="PASANG_KIOSK_IFP.bat"',
        'Cache-Control': 'no-store'
      });
      return res.end(batLines.join('\r\n') + '\r\n');
    }

    const shLines = [
      '#!/usr/bin/env bash',
      'set -euo pipefail',
      'cd "$(dirname "$0")"',
      '',
      'SERVER_URL=' + JSON.stringify(publicBase),
      'LAN_URL=' + JSON.stringify(lanBase),
      'API_TOKEN=' + JSON.stringify(safeTok),
      'APP_PKG=' + JSON.stringify(pkg),
      'ADMIN_RECEIVER=' + JSON.stringify(receiver),
      'MAIN_ACTIVITY=' + JSON.stringify(mainAct),
      'mkdir -p "./apk_tambahan"',
      '',
      'echo "======================================================================="',
      'echo "  INSTALLER MASSAL KIOSK 1-WIFI ZERO-TOUCH - IFP SMK BKC CIAWI"',
      'echo "  Target: Hisense 75WM61FE (Android 13) + Auto-Install apk_tambahan/"',
      'echo "======================================================================="',
      '',
      'if ! command -v adb >/dev/null 2>&1; then',
      '  echo "[GAGAL] Perintah adb belum terpasang. Pasang android-tools-adb / platform-tools terlebih dahulu."',
      '  exit 1',
      'fi',
      '',
      'APK_FILE=""',
      'if [ -f "./IFP-SMK-BKC-Ciawi.apk" ]; then APK_FILE="./IFP-SMK-BKC-Ciawi.apk"; fi',
      'if [ -z "$APK_FILE" ]; then',
      '  FIRST_APK=$(ls -1 ./*.apk 2>/dev/null | head -n 1 || true)',
      '  if [ -n "$FIRST_APK" ]; then APK_FILE="$FIRST_APK"; fi',
      'fi',
      'if [ -z "$APK_FILE" ]; then',
      '  echo "[INFO] Mengunduh APK terbaru dari CasaOS..."',
      '  if curl -fsSL --connect-timeout 8 "${LAN_URL}/download/apk" -o "./IFP-SMK-BKC-Ciawi.apk"; then',
      '    APK_FILE="./IFP-SMK-BKC-Ciawi.apk"',
      '  elif curl -fsSL "${SERVER_URL}/download/apk" -o "./IFP-SMK-BKC-Ciawi.apk"; then',
      '    APK_FILE="./IFP-SMK-BKC-Ciawi.apk"',
      '  else',
      '    echo "[GAGAL] Gagal mengunduh APK dari server."',
      '    exit 1',
      '  fi',
      'fi',
      'echo "[OK] APK Utama: $APK_FILE"',
      '',
      'install_one_device() {',
      '  local SERIAL="$1"',
      '  local ROOM="$2"',
      '  local PIN="$3"',
      '  local ADB_ARGS=()',
      '  if [ -n "$SERIAL" ]; then ADB_ARGS=(-s "$SERIAL"); fi',
      '  echo "[1/5] Menginstal APK utama ke ${ROOM}..."',
      '  adb "${ADB_ARGS[@]}" install -r -g "$APK_FILE"',
      '  echo "[2/5] Memeriksa & menginstal APK tambahan di ./apk_tambahan/ ..."',
      '  shopt -s nullglob',
      '  for EXTRA_APK in ./apk_tambahan/*.apk; do',
      '    echo "      + Menginstal $(basename "$EXTRA_APK") ..."',
      '    adb "${ADB_ARGS[@]}" install -r -g "$EXTRA_APK" || echo "      [WARN] Gagal install $(basename "$EXTRA_APK")"',
      '  done',
      '  shopt -u nullglob',
      '  echo "[3/5] Memberi izin kamera, notifikasi, Silent-Install OTA, dan anti-tidur..."',
      '  adb "${ADB_ARGS[@]}" shell pm grant "$APP_PKG" android.permission.CAMERA >/dev/null 2>&1 || true',
      '  adb "${ADB_ARGS[@]}" shell pm grant "$APP_PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true',
      '  adb "${ADB_ARGS[@]}" shell appops set "$APP_PKG" REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true',
      '  adb "${ADB_ARGS[@]}" shell dumpsys deviceidle whitelist +"$APP_PKG" >/dev/null 2>&1 || true',
      '  echo "[4/5] Mengaktifkan Device Owner (Android 13 Kiosk)..."',
      '  if adb "${ADB_ARGS[@]}" shell dpm set-device-owner "$ADMIN_RECEIVER"; then',
      '    echo "[OK] Device Owner AKTIF!"',
      '  else',
      '    echo "[PERINGATAN] Device Owner gagal (mungkin sudah aktif sebelumnya atau masih ada akun Google login)."',
      '  fi',
      '  echo "[5/5] Mengirim konfigurasi Zero-Touch untuk kelas: $ROOM"',
      "  local SAFE_ROOM=$(printf '%s' \"$ROOM\" | tr -cd 'A-Za-z0-9 ._-')",
      "  local SAFE_PIN=$(printf '%s' \"${PIN:-}\" | tr -cd '0-9')",
      '  if [ -n "$SAFE_PIN" ]; then',
      "    adb \"${ADB_ARGS[@]}\" shell \"am start -n ${MAIN_ACTIVITY} -a com.example.action.ZERO_TOUCH_PROVISION --es server_url '${SERVER_URL}' --es api_token '${API_TOKEN}' --es room_name '${SAFE_ROOM}' --es admin_pin '${SAFE_PIN}'\"",
      '  else',
      "    adb \"${ADB_ARGS[@]}\" shell \"am start -n ${MAIN_ACTIVITY} -a com.example.action.ZERO_TOUCH_PROVISION --es server_url '${SERVER_URL}' --es api_token '${API_TOKEN}' --es room_name '${SAFE_ROOM}'\"",
      '  fi',
      '  echo "[OK] SELESAI untuk kelas ${ROOM}!"',
      '}',
      '',
      'echo "Pilih mode pemasangan:"',
      'echo "  [1] BATCH MASSAL 1-Wi-Fi (baca daftar IP & Kelas dari daftar_ifp.csv)"',
      'echo "  [2] 1 Unit via Android 13 Wireless Debugging (Pairing Code 6 digit)"',
      'echo "  [3] 1 Unit via Wi-Fi / LAN Network ADB (IP:5555 langsung)"',
      'echo "  [4] 1 Unit via Kabel USB"',
      'read -r -p "Pilih [1/2/3/4] (Enter = 1 Batch 1-Wi-Fi): " CONN_MODE || true',
      'read -r -p "PIN Admin baru minimal 4 angka (Enter untuk lewati): " ADMIN_PIN || true',
      '',
      'case "${CONN_MODE:-1}" in',
      '  1)',
      '    if [ ! -f "./daftar_ifp.csv" ]; then',
      '      printf "# Format: IP_HISENSE,NAMA_KELAS\\n" > "./daftar_ifp.csv"',
      '      echo "[INFO] daftar_ifp.csv baru dibuat. Isi IP & Nama Kelas lalu jalankan ulang script ini."',
      '      exit 0',
      '    fi',
      '    OK_CNT=0; FAIL_CNT=0',
      '    while IFS=, read -r RAW_IP RAW_ROOM || [ -n "${RAW_IP:-}" ]; do',
      '      RAW_IP=$(printf "%s" "${RAW_IP:-}" | tr -d " \\r\\n")',
      '      RAW_ROOM=$(printf "%s" "${RAW_ROOM:-}" | tr -d "\\r\\n")',
      '      [ -z "$RAW_IP" ] && continue',
      '      case "$RAW_IP" in \\#*) continue ;; esac',
      '      case "$RAW_IP" in *:*) TARGET_IP="$RAW_IP" ;; *) TARGET_IP="${RAW_IP}:5555" ;; esac',
      '      [ -z "$RAW_ROOM" ] && RAW_ROOM="Ruang IFP"',
      '      echo "-----------------------------------------------------------------------"',
      '      echo "[PANEL] ${RAW_ROOM} | ${TARGET_IP}"',
      '      if adb connect "$TARGET_IP" && install_one_device "$TARGET_IP" "$RAW_ROOM" "${ADMIN_PIN:-}"; then',
      '        OK_CNT=$((OK_CNT + 1))',
      '      else',
      '        FAIL_CNT=$((FAIL_CNT + 1))',
      '      fi',
      '    done < "./daftar_ifp.csv"',
      '    echo "BATCH SELESAI! Berhasil: ${OK_CNT} panel | Gagal: ${FAIL_CNT} panel"',
      '    ;;',
      '  2)',
      '    read -r -p "Masukkan IP:Port Pairing: " PAIR_ADDR',
      '    read -r -p "Masukkan 6 digit Kode Pairing Wi-Fi: " PAIR_CODE',
      '    if [ -n "$PAIR_ADDR" ] && [ -n "$PAIR_CODE" ]; then adb pair "$PAIR_ADDR" "$PAIR_CODE"; fi',
      '    read -r -p "Masukkan IP:Port Koneksi Wireless Debugging: " IFP_IP',
      '    case "$IFP_IP" in *:*) ;; *) IFP_IP="${IFP_IP}:5555" ;; esac',
      '    adb connect "$IFP_IP"',
      '    read -r -p "Masukkan Nama Kelas / Ruangan: " ROOM_NAME || true',
      '    install_one_device "$IFP_IP" "${ROOM_NAME:-Ruang IFP}" "${ADMIN_PIN:-}"',
      '    ;;',
      '  3)',
      '    read -r -p "Masukkan IP Hisense: " IFP_IP',
      '    case "$IFP_IP" in *:*) ;; *) IFP_IP="${IFP_IP}:5555" ;; esac',
      '    adb connect "$IFP_IP"',
      '    adb devices',
      '    read -r -p "Pastikan status device (Allow di layar jika unauthorized), lalu tekan Enter..." _ || true',
      '    read -r -p "Masukkan Nama Kelas / Ruangan: " ROOM_NAME || true',
      '    install_one_device "$IFP_IP" "${ROOM_NAME:-Ruang IFP}" "${ADMIN_PIN:-}"',
      '    ;;',
      '  *)',
      '    adb devices',
      '    read -r -p "Pastikan Hisense muncul status device (Allow di layar jika unauthorized), lalu tekan Enter..." _ || true',
      '    read -r -p "Masukkan Nama Kelas / Ruangan: " ROOM_NAME || true',
      '    install_one_device "" "${ROOM_NAME:-Ruang IFP}" "${ADMIN_PIN:-}"',
      '    ;;',
      'esac'
    ];
    res.writeHead(200, {
      'Content-Type': 'text/x-shellscript; charset=utf-8',
      'Content-Disposition': 'attachment; filename="PASANG_KIOSK_IFP.sh"',
      'Cache-Control': 'no-store'
    });
    return res.end(shLines.join('\n') + '\n');
  }

  if (req.method === 'GET' && cleanPath === '/api/managed-apps') {
    return send(res, 200, { ok: true, apps: summarizeManagedAppsForAdmin() });
  }
  if (req.method === 'GET' && parts[0] === 'api' && parts[1] === 'managed-apps' && parts[2] && parts[3] === 'download') {
    const appId = String(parts[2] || '').trim();
    const entry = (state.managedApps || []).find(a => a && a.id === appId);
    if (!entry) return send(res, 404, { ok: false, error: 'managed_app_not_found' });
    const fp = path.join(MANAGED_APPS_DIR, path.basename(entry.fileName || ''));
    if (!fs.existsSync(fp)) return send(res, 404, { ok: false, error: 'managed_app_file_missing' });
    const st = fs.statSync(fp);
    const dlName = (String(entry.name || entry.id).replace(/[^A-Za-z0-9._-]+/g, '_') || 'school-app') + '.apk';
    res.writeHead(200, {
      'Content-Type': 'application/vnd.android.package-archive',
      'Content-Length': st.size,
      'Content-Disposition': 'attachment; filename="' + dlName + '"',
      'X-APK-SHA256': String(entry.sha256 || ''),
      'Cache-Control': 'no-store'
    });
    const rs = fs.createReadStream(fp);
    rs.on('error', () => { try { res.end(); } catch {} });
    return rs.pipe(res);
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'managed-apps' && parts[2] && !parts[3]) {
    const appId = String(parts[2] || '').trim();
    const existing = (state.managedApps || []).find(a => a && a.id === appId);
    if (existing && existing.fileName) {
      try {
        const fp = path.join(MANAGED_APPS_DIR, path.basename(existing.fileName));
        if (fs.existsSync(fp)) fs.unlinkSync(fp);
      } catch {}
    }
    state.managedApps = (state.managedApps || []).filter(a => a && a.id !== appId);
    Object.values(state.devices || {}).forEach(d => {
      if (d && d.managedApps && d.managedApps[appId]) delete d.managedApps[appId];
    });
    saveState(true);
    return send(res, 200, { ok: true, apps: summarizeManagedAppsForAdmin() });
  }
  if (req.method === 'POST' && cleanPath === '/api/managed-apps/upload') {
    const MAX_MANAGED_APK = 250 * 1024 * 1024;
    const appId = 'app_' + crypto.randomBytes(6).toString('hex');
    const fileName = appId + '.apk';
    try { fs.mkdirSync(MANAGED_APPS_DIR, { recursive: true }); } catch {}
    const tmpPath = path.join(MANAGED_APPS_DIR, fileName + '.uploading.' + Date.now());
    const finalPath = path.join(MANAGED_APPS_DIR, fileName);
    const displayName = String(url.searchParams.get('name') || 'Aplikasi Sekolah').replace(/[\r\n<>]/g, '').trim().slice(0, 80) || 'Aplikasi Sekolah';
    const targetScope = String(url.searchParams.get('targetScope') || 'ALL').toUpperCase() === 'SELECTED' ? 'SELECTED' : 'ALL';
    const targetDeviceIds = String(url.searchParams.get('targetDeviceIds') || '')
      .split(',')
      .map(s => s.trim().toUpperCase().replace(/[^A-Z0-9-]/g, '-'))
      .filter(Boolean);

    const hasher = crypto.createHash('sha256');
    const ws = fs.createWriteStream(tmpPath);
    let total = 0;
    let headerChecked = false;
    let aborted = false;

    function failManagedUpload(code, err) {
      if (aborted) return;
      aborted = true;
      try { ws.destroy(); } catch {}
      try { fs.unlinkSync(tmpPath); } catch {}
      send(res, code, { ok: false, error: err });
    }
    ws.on('error', () => failManagedUpload(500, 'Gagal menulis file APK sekolah ke penyimpanan server'));
    req.on('data', chunk => {
      if (aborted) return;
      if (!headerChecked) {
        headerChecked = true;
        if (chunk.length < 2 || chunk[0] !== 0x50 || chunk[1] !== 0x4b) {
          return failManagedUpload(400, 'File bukan APK Android yang valid (header ZIP/PK tidak ditemukan)');
        }
      }
      total += chunk.length;
      if (total > MAX_MANAGED_APK) return failManagedUpload(413, 'Ukuran APK melebihi batas 250 MB');
      hasher.update(chunk);
      if (!ws.write(chunk)) {
        req.pause();
        ws.once('drain', () => { if (!aborted) req.resume(); });
      }
    });
    req.on('end', () => {
      if (aborted) return;
      ws.end(() => {
        if (aborted) return;
        if (total < 1024) return failManagedUpload(400, 'File APK terlalu kecil / kosong');
        try {
          fs.renameSync(tmpPath, finalPath);
          const sha256 = hasher.digest('hex');
          let packageName = '';
          let versionCode = 0;
          let versionName = '';
          if (total <= 90 * 1024 * 1024) {
            try {
              const entries = unzipEntries(fs.readFileSync(finalPath));
              const manifestBuf = entries.get('AndroidManifest.xml');
              if (manifestBuf) {
                const parsed = parseAxmlManifestVersion(manifestBuf);
                packageName = String(parsed.packageName || '').trim();
                versionCode = Number(parsed.versionCode || 0);
                versionName = String(parsed.versionName || '').trim();
              }
            } catch {}
          }
          const entry = sanitizeManagedApp({
            id: appId,
            name: displayName,
            packageName,
            versionCode,
            versionName,
            fileName,
            sizeBytes: total,
            sha256,
            enabled: true,
            targetScope: (targetScope === 'SELECTED' && targetDeviceIds.length > 0) ? 'SELECTED' : 'ALL',
            targetDeviceIds,
            uploadedAtMillis: Date.now()
          });
          if (!Array.isArray(state.managedApps)) state.managedApps = [];
          // If same packageName already exists, replace older file cleanly so IFP upgrades in place
          if (entry.packageName) {
            state.managedApps = state.managedApps.filter(old => {
              if (old && old.packageName && old.packageName === entry.packageName) {
                try {
                  const oldFp = path.join(MANAGED_APPS_DIR, path.basename(old.fileName || ''));
                  if (fs.existsSync(oldFp)) fs.unlinkSync(oldFp);
                } catch {}
                return false;
              }
              return true;
            });
          }
          state.managedApps.unshift(entry);
          saveState(true);
          notifyAdmins('📦 APK Sekolah "' + entry.name + '" (' + (total / 1048576).toFixed(1) + ' MB) diunggah — distribusi Silent-Install Wi-Fi aktif.');
          send(res, 200, { ok: true, app: entry, apps: summarizeManagedAppsForAdmin() });
        } catch {
          failManagedUpload(500, 'Gagal menyimpan APK sekolah di server');
        }
      });
    });
    req.on('error', () => failManagedUpload(500, 'Koneksi unggah terputus'));
    return;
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
    return send(res, 200, { classes: state.classes.map(sanitizeClassRecord).filter(Boolean) });
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'classes' && parts[2]) {
    state.classes = state.classes.filter(c => c.id !== parts[2]); saveState();
    return send(res, 200, { classes: state.classes.map(sanitizeClassRecord).filter(Boolean) });
  }
  if (req.method === 'GET' && cleanPath === '/api/teachers') {
    return send(res, 200, { teachers: state.teachers.map(toAdminTeacher).filter(Boolean) });
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'teachers' && parts[2]) {
    state.teachers = state.teachers.filter(t => t.id !== parts[2]); saveState(true);
    return send(res, 200, { teachers: state.teachers.map(toAdminTeacher).filter(Boolean) });
  }
  if (req.method === 'POST' && parts[0] === 'api' && parts[1] === 'teachers' && parts[2] && parts[3] === 'reset-token') {
    const t = state.teachers.find(x => x.id === parts[2]);
    if (!t) return send(res, 404, { ok: false, error: 'teacher_not_found' });
    const existingRfid = decryptRfidUid(t.rfidUidEnc);
    const newTok = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
    const salt = crypto.randomBytes(12).toString('hex');
    t.tokenSalt = salt;
    t.tokenHash = hashTeacherToken(salt, newTok);
    t.tokenEnc = encryptTeacherToken(newTok);
    if (existingRfid) {
      t.rfidUidHash = hashRfidUid(salt, existingRfid);
    }
    t.active = true;
    saveState();
    return send(res, 200, { ok: true, teacher: { name: t.name, username: t.username || slugUsername(t.name), token: newTok, savedRfid: existingRfid } });
  }

  if (req.method === 'POST' && cleanPath === '/api/apk/upload') {
    const MAX_APK = 80 * 1024 * 1024;
    const tmpPath = APK_FILE + '.uploading.' + Date.now();
    let total = 0;
    let headerChecked = false;
    let aborted = false;
    try { fs.mkdirSync(path.dirname(APK_FILE), { recursive: true }); } catch {}
    const ws = fs.createWriteStream(tmpPath);
    function failUpload(code, err) {
      if (aborted) return;
      aborted = true;
      try { ws.destroy(); } catch {}
      try { fs.unlinkSync(tmpPath); } catch {}
      send(res, code, { ok: false, error: err });
    }
    ws.on('error', () => failUpload(500, 'Gagal menulis file APK ke penyimpanan server'));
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
      if (!ws.write(chunk)) {
        req.pause();
        ws.once('drain', () => { if (!aborted) req.resume(); });
      }
    });
    req.on('end', () => {
      if (aborted) return;
      ws.end(() => {
        if (aborted) return;
        if (total < 1024) return failUpload(400, 'File APK terlalu kecil / kosong');
        try {
          try { if (fs.existsSync(APK_FILE)) fs.unlinkSync(APK_FILE); } catch {}
          fs.renameSync(tmpPath, APK_FILE);
          apkMetaCache = { key: '', versionCode: 0, versionName: '', sha256: '' };
          const info = resolveApkInfo();
          send(res, 200, { ok: true, filename: info.filename, sizeBytes: info.sizeBytes, updatedAtMillis: info.updatedAtMillis, versionCode: info.versionCode || 0, versionName: info.versionName || '', sha256: info.sha256 || '' });
        } catch {
          failUpload(500, 'Gagal menyimpan file APK di server');
        }
      });
    });
    req.on('error', () => failUpload(500, 'Koneksi unggah terputus'));
    return;
  }

  if (req.method === 'POST' && cleanPath === '/api/apk/sync-github') {
    syncApkFromGithub('manual', true).then(r => {
      send(res, r && r.ok ? 200 : 502, r || { ok: false, error: 'Gagal sinkron APK dari GitHub' });
    }).catch(e => {
      send(res, 500, { ok: false, error: e && e.message ? e.message : 'Gagal sinkron APK dari GitHub' });
    });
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
        let nameCol = -1, userCol = -1, tokCol = -1, rfidCol = -1, tgCol = -1;
        const h0 = rows[0].map(c => c.toLowerCase());
        const isHeader = h0.some(c => c.includes('nama') || c.includes('guru') || c.includes('username') || c.includes('token') || c.includes('password') || c.includes('rfid') || c.includes('kartu') || c.includes('card') || c.includes('uid') || c === 'no');
        if (isHeader) {
          start = 1;
          nameCol = h0.findIndex(c => c.includes('nama') || c.includes('guru'));
          rfidCol = h0.findIndex(c => c.includes('rfid') || c.includes('kartu') || c.includes('card') || c === 'uid' || c.includes('uid ') || c.includes(' uid') || c.includes('badge'));
          userCol = h0.findIndex((c, idx) => idx !== rfidCol && c.includes('user'));
          tokCol = h0.findIndex((c, idx) => idx !== rfidCol && (c.includes('token') || c.includes('pass') || c.includes('pin') || c.includes('kode')));
          tgCol = h0.findIndex((c, idx) => idx !== rfidCol && (c.includes('tele') || c === 'tg'));
          if (nameCol < 0) nameCol = (h0[0] === 'no' ? 1 : 0);
        }
        const created = [];
        let rfidCount = 0;
        for (let i = start; i < rows.length; i++) {
          const r = rows[i];
          if (!r.length) continue;
          let nCol = nameCol;
          if (nCol < 0) {
            nCol = (/^\d+$/.test(r[0] || '') && r[1] && /[a-zA-Z]/.test(r[1])) ? 1 : 0;
          }
          const name = String(r[nCol] || '').trim();
          if (!name || /^\d+$/.test(name)) continue;
          const usedCols = new Set([nCol, userCol, tokCol, rfidCol, tgCol].filter(x => x >= 0));
          const fbUserIdx = (!isHeader || !usedCols.has(nCol + 1)) ? (nCol + 1) : -1;
          const fbTokIdx = (!isHeader || !usedCols.has(nCol + 2)) ? (nCol + 2) : -1;
          const fbRfidIdx = (!isHeader || !usedCols.has(nCol + 3)) ? (nCol + 3) : -1;
          const fbTgIdx = (!isHeader || !usedCols.has(nCol + 4)) ? (nCol + 4) : -1;
          let rawUser = userCol >= 0 ? String(r[userCol] || '').trim() : (fbUserIdx >= 0 ? String(r[fbUserIdx] || '').trim() : '');
          let rawTok = tokCol >= 0 ? String(r[tokCol] || '').trim() : (fbTokIdx >= 0 ? String(r[fbTokIdx] || '').trim() : '');
          let rawRfid = rfidCol >= 0 ? String(r[rfidCol] || '').trim() : (fbRfidIdx >= 0 ? String(r[fbRfidIdx] || '').trim() : '');
          const rawTg = tgCol >= 0 ? String(r[tgCol] || '').trim() : (fbTgIdx >= 0 ? String(r[fbTgIdx] || '').trim() : '');
          if (userCol < 0 && rfidCol < 0 && /^\d{7,16}$/.test(rawUser) && !rawRfid) {
            rawRfid = rawUser;
            rawUser = '';
          } else if (userCol < 0 && tokCol < 0 && /^\d{6}$/.test(rawUser) && !rawTok) {
            rawTok = rawUser;
            rawUser = '';
          }
          const cleanTok = rawTok.replace(/\D/g, '');
          const username = rawUser.replace(/^@/, '').toLowerCase().replace(/[^a-z0-9_.]/g, '') || slugUsername(name);
          const telegramUserId = rawTg.replace(/\D/g, '');
          const cleanRfid = cleanRfidDisplay(rawRfid);
          const normName = name.toLowerCase();
          let existingIdx = state.teachers.findIndex(t => String(t.username || '').toLowerCase() === username);
          if (existingIdx < 0) {
            existingIdx = state.teachers.findIndex(t => String(t.name || '').trim().toLowerCase() === normName);
          }
          const prev = existingIdx >= 0 ? state.teachers[existingIdx] : null;
          const keepExistingToken = Boolean(prev && cleanTok.length !== 6 && prev.tokenSalt && prev.tokenHash);
          const salt = keepExistingToken ? prev.tokenSalt : crypto.randomBytes(12).toString('hex');
          const token = keepExistingToken
            ? (decryptTeacherToken(prev.tokenEnc) || '')
            : (cleanTok.length === 6 ? cleanTok : String(crypto.randomInt(0, 1000000)).padStart(6, '0'));
          const tokenHash = keepExistingToken ? prev.tokenHash : hashTeacherToken(salt, token);
          const tokenEnc = keepExistingToken ? (prev.tokenEnc || '') : encryptTeacherToken(token);
          let rfidUidHash = '';
          let rfidUidEnc = '';
          if (cleanRfid) {
            rfidUidHash = hashRfidUid(salt, cleanRfid);
            rfidUidEnc = encryptRfidUid(cleanRfid);
            rfidCount++;
          } else if (prev) {
            const prevRfid = decryptRfidUid(prev.rfidUidEnc);
            if (prevRfid) {
              rfidUidHash = hashRfidUid(salt, prevRfid);
              rfidUidEnc = prev.rfidUidEnc;
            } else if (keepExistingToken && prev.rfidUidHash) {
              rfidUidHash = prev.rfidUidHash;
            }
          }
          const entry = {
            id: prev ? prev.id : ('t_' + crypto.randomBytes(4).toString('hex')),
            name,
            username: prev ? (prev.username || username) : username,
            telegramUserId: telegramUserId || (prev ? (prev.telegramUserId || '') : ''),
            tokenSalt: salt,
            tokenHash,
            tokenEnc,
            rfidUidHash,
            rfidUidEnc,
            active: true,
            expiresAtMillis: 0
          };
          if (existingIdx >= 0) state.teachers[existingIdx] = entry; else state.teachers.unshift(entry);
          created.push({ id: entry.id, name, username: entry.username, token, savedRfid: cleanRfid || decryptRfidUid(rfidUidEnc), telegramUserId: entry.telegramUserId });
        }
        if (!created.length) return send(res, 400, { ok: false, error: 'Tidak ada baris guru valid ditemukan. Pastikan ada kolom Nama Guru.' });
        saveState();
        return send(res, 200, { ok: true, importedCount: created.length, rfidCount, created, teachers: state.teachers.map(toAdminTeacher).filter(Boolean) });
      } catch (e) {
        return send(res, 400, { ok: false, error: 'Gagal membaca file spreadsheet: ' + (e.message || 'format tidak valid') });
      }
    });
    return;
  }

  if (req.method === 'GET' && cleanPath === '/api/teacher/materials') {
    if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
    return send(res, 200, getTeacherMaterialsPayload(sessionTeacher.id, false));
  }
  if (req.method === 'GET' && parts[0] === 'api' && parts[1] === 'teacher' && parts[2] === 'materials' && parts[3] && parts[4] === 'download') {
    if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
    const mid = String(parts[3] || '').trim();
    const b = ensureTeacherBucket(sessionTeacher.id);
    const item = b.items.find(x => x && x.id === mid && x.kind === 'file');
    if (!item) return send(res, 404, { ok: false, error: 'material_not_found' });
    const safeTid = String(sessionTeacher.id).replace(/[^A-Za-z0-9_-]/g, '');
    const fp = path.join(TEACHER_MATERIALS_DIR, safeTid, path.basename(item.storedFileName));
    if (!fs.existsSync(fp)) return send(res, 404, { ok: false, error: 'material_file_missing' });
    const st = fs.statSync(fp);
    const dlName = (item.fileName || 'materi').replace(/["\r\n\\]/g, '_');
    res.writeHead(200, {
      'Content-Type': item.mimeType || 'application/octet-stream',
      'Content-Length': st.size,
      'Content-Disposition': 'attachment; filename="' + dlName + '"',
      'X-Material-Sha256': item.sha256 || '',
      'Cache-Control': 'no-store'
    });
    fs.createReadStream(fp).pipe(res);
    return;
  }
  if (req.method === 'POST' && cleanPath === '/api/teacher/materials/upload') {
    if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
    const tid = String(sessionTeacher.id).replace(/[^A-Za-z0-9_-]/g, '');
    const bucket = ensureTeacherBucket(tid);
    let rawName = 'materi.pdf';
    try { rawName = decodeURIComponent(String(req.headers['x-file-name'] || 'materi.pdf')); } catch {}
    const origName = path.basename(rawName).replace(/[^\w.\- ()\[\]]+/g, '_').trim().slice(0, 120) || 'materi.pdf';
    const ext = path.extname(origName).toLowerCase();
    const mimeType = MATERIAL_EXT_MIME[ext] || '';
    if (!mimeType) {
      return send(res, 400, { ok: false, error: 'Format file ' + (ext || '(tanpa ekstensi)') + ' belum didukung. Gunakan PDF, PPT/PPTX, DOC/DOCX, XLS/XLSX, JPG/PNG/WEBP, MP4, MP3, TXT, atau ZIP.' });
    }
    let rawTitle = '';
    try { rawTitle = decodeURIComponent(String(req.headers['x-title'] || '')); } catch {}
    const title = String(rawTitle || origName.replace(/\.[^.]+$/, '')).trim().slice(0, 120) || origName;
    const reqFolderId = String(req.headers['x-folder-id'] || 'f_umum').trim().replace(/[^A-Za-z0-9_-]/g, '');
    const folderId = bucket.folders.some(f => f.id === reqFolderId) ? reqFolderId : 'f_umum';
    const secretAutoClean = String(req.headers['x-secret-clean'] || '').trim().toLowerCase() === '1' || String(req.headers['x-secret-clean'] || '').trim().toLowerCase() === 'true';
    const usedBefore = getTeacherUsedBytes(tid);
    const remainingQuota = TEACHER_QUOTA_BYTES - usedBefore;
    if (remainingQuota <= 0) {
      return send(res, 413, { ok: false, error: 'Kuota penyimpanan pribadi (500 MB) penuh. Hapus sebagian file lama terlebih dahulu.' });
    }
    const contentLen = Number(req.headers['content-length'] || 0);
    if (contentLen > MAX_TEACHER_FILE_BYTES) {
      return send(res, 413, { ok: false, error: 'Ukuran file melebihi batas maksimal 50 MB per file.' });
    }
    if (contentLen > remainingQuota) {
      return send(res, 413, { ok: false, error: 'Ukuran file melebihi sisa kuota penyimpanan pribadi Anda.' });
    }
    const teacherDir = path.join(TEACHER_MATERIALS_DIR, tid);
    try { fs.mkdirSync(teacherDir, { recursive: true }); } catch {}
    const mid = 'm_' + crypto.randomBytes(6).toString('hex');
    const storedFileName = mid + ext;
    const tmpPath = path.join(teacherDir, storedFileName + '.uploading');
    const finalPath = path.join(teacherDir, storedFileName);
    const hash = crypto.createHash('sha256');
    let totalBytes = 0;
    let aborted = false;
    const ws = fs.createWriteStream(tmpPath);
    function failUpload(code, errMsg) {
      if (aborted) return;
      aborted = true;
      try { ws.destroy(); } catch {}
      try { if (fs.existsSync(tmpPath)) fs.unlinkSync(tmpPath); } catch {}
      return send(res, code, { ok: false, error: errMsg });
    }
    ws.on('error', err => failUpload(500, 'Gagal menyimpan file di server: ' + err.message));
    req.on('data', chunk => {
      if (aborted) return;
      totalBytes += chunk.length;
      if (totalBytes > MAX_TEACHER_FILE_BYTES) {
        return failUpload(413, 'Ukuran file melebihi batas maksimal 50 MB per file.');
      }
      if (usedBefore + totalBytes > TEACHER_QUOTA_BYTES) {
        return failUpload(413, 'Kuota penyimpanan pribadi 500 MB tidak mencukupi.');
      }
      hash.update(chunk);
      ws.write(chunk);
    });
    req.on('end', () => {
      if (aborted) return;
      if (totalBytes <= 0) return failUpload(400, 'File kosong (0 byte).');
      ws.end(() => {
        if (aborted) return;
        try {
          fs.renameSync(tmpPath, finalPath);
          const item = {
            id: mid,
            folderId,
            kind: 'file',
            title,
            fileName: origName,
            storedFileName,
            mimeType,
            sizeBytes: totalBytes,
            sha256: hash.digest('hex'),
            url: '',
            secretAutoClean,
            uploadedAtMillis: Date.now()
          };
          bucket.items.unshift(item);
          saveState(true);
          return send(res, 200, Object.assign({ item }, getTeacherMaterialsPayload(tid, false)));
        } catch (e) {
          return failUpload(500, 'Gagal menyelesaikan unggahan file: ' + e.message);
        }
      });
    });
    req.on('error', err => failUpload(500, 'Koneksi unggah terputus: ' + err.message));
    return;
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'teacher' && parts[2] === 'folders' && parts[3] && !parts[4]) {
    if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
    const fid = String(parts[3] || '').trim();
    if (fid === 'f_umum') return send(res, 400, { ok: false, error: 'Folder bawaan Umum tidak dapat dihapus.' });
    const b = ensureTeacherBucket(sessionTeacher.id);
    if (!b.folders.some(f => f.id === fid)) return send(res, 404, { ok: false, error: 'folder_not_found' });
    b.folders = b.folders.filter(f => f.id !== fid);
    b.items.forEach(it => { if (it && it.folderId === fid) it.folderId = 'f_umum'; });
    saveState(true);
    return send(res, 200, getTeacherMaterialsPayload(sessionTeacher.id, false));
  }
  if (req.method === 'DELETE' && parts[0] === 'api' && parts[1] === 'teacher' && parts[2] === 'materials' && parts[3] && !parts[4]) {
    if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
    const mid = String(parts[3] || '').trim();
    const b = ensureTeacherBucket(sessionTeacher.id);
    const idx = b.items.findIndex(x => x && x.id === mid);
    if (idx < 0) return send(res, 404, { ok: false, error: 'material_not_found' });
    const removed = b.items[idx];
    b.items.splice(idx, 1);
    if (removed && removed.kind === 'file') {
      deleteTeacherMaterialDiskFile(sessionTeacher.id, removed.storedFileName);
    }
    saveState(true);
    return send(res, 200, getTeacherMaterialsPayload(sessionTeacher.id, false));
  }
  if (req.method === 'GET' && cleanPath === '/api/ifp/teacher-materials') {
    const tid = String(url.searchParams.get('teacherId') || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
    if (!tid) return send(res, 400, { ok: false, error: 'missing_teacher_id' });
    const teacher = state.teachers.find(t => t && t.id === tid);
    if (!teacher) return send(res, 404, { ok: false, error: 'teacher_not_found' });
    return send(res, 200, Object.assign({ teacherName: teacher.name }, getTeacherMaterialsPayload(tid, true)));
  }
  if (req.method === 'GET' && parts[0] === 'api' && parts[1] === 'ifp' && parts[2] === 'teacher-materials' && parts[3] && parts[4] && parts[5] === 'download') {
    const tid = String(parts[3] || '').trim().replace(/[^A-Za-z0-9_-]/g, '');
    const mid = String(parts[4] || '').trim();
    const b = ensureTeacherBucket(tid);
    const item = b.items.find(x => x && x.id === mid && x.kind === 'file');
    if (!item) return send(res, 404, { ok: false, error: 'material_not_found' });
    const fp = path.join(TEACHER_MATERIALS_DIR, tid, path.basename(item.storedFileName));
    if (!fs.existsSync(fp)) return send(res, 404, { ok: false, error: 'material_file_missing' });
    const st = fs.statSync(fp);
    const dlName = (item.fileName || 'materi').replace(/["\r\n\\]/g, '_');
    res.writeHead(200, {
      'Content-Type': item.mimeType || 'application/octet-stream',
      'Content-Length': st.size,
      'Content-Disposition': 'attachment; filename="' + dlName + '"',
      'X-Material-Sha256': item.sha256 || '',
      'Cache-Control': 'no-store'
    });
    fs.createReadStream(fp).pipe(res);
    return;
  }

  let raw = '';
  req.on('data', c => raw += c);
  req.on('end', () => {
    let body = {};
    try { body = raw ? JSON.parse(raw) : {}; } catch {}

    if (req.method === 'POST' && cleanPath === '/api/teacher/folders') {
      if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
      const name = String(body.name || '').trim().slice(0, 60);
      if (!name) return send(res, 400, { ok: false, error: 'Nama folder tidak boleh kosong.' });
      const b = ensureTeacherBucket(sessionTeacher.id);
      if (b.folders.length >= 40) return send(res, 400, { ok: false, error: 'Maksimal 40 folder pribadi per guru.' });
      if (b.folders.some(f => f.name.toLowerCase() === name.toLowerCase())) {
        return send(res, 400, { ok: false, error: 'Folder dengan nama "' + name + '" sudah ada.' });
      }
      const folder = { id: 'f_' + crypto.randomBytes(4).toString('hex'), name, createdAtMillis: Date.now() };
      b.folders.push(folder);
      saveState(true);
      return send(res, 200, Object.assign({ folder }, getTeacherMaterialsPayload(sessionTeacher.id, false)));
    }
    if (req.method === 'PATCH' && parts[0] === 'api' && parts[1] === 'teacher' && parts[2] === 'folders' && parts[3] && !parts[4]) {
      if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
      const fid = String(parts[3] || '').trim();
      if (fid === 'f_umum') return send(res, 400, { ok: false, error: 'Folder bawaan Umum tidak dapat diubah namanya.' });
      const name = String(body.name || '').trim().slice(0, 60);
      if (!name) return send(res, 400, { ok: false, error: 'Nama folder tidak boleh kosong.' });
      const b = ensureTeacherBucket(sessionTeacher.id);
      const folder = b.folders.find(f => f.id === fid);
      if (!folder) return send(res, 404, { ok: false, error: 'folder_not_found' });
      if (b.folders.some(f => f.id !== fid && f.name.toLowerCase() === name.toLowerCase())) {
        return send(res, 400, { ok: false, error: 'Nama folder sudah digunakan.' });
      }
      folder.name = name;
      saveState(true);
      return send(res, 200, Object.assign({ folder }, getTeacherMaterialsPayload(sessionTeacher.id, false)));
    }
    if (req.method === 'POST' && cleanPath === '/api/teacher/materials/link') {
      if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
      const rawUrl = String(body.url || '').trim().slice(0, 1000);
      if (!/^https?:\/\/\S+/i.test(rawUrl)) {
        return send(res, 400, { ok: false, error: 'Masukkan tautan valid yang diawali https:// atau http://' });
      }
      const b = ensureTeacherBucket(sessionTeacher.id);
      const reqFolderId = String(body.folderId || 'f_umum').trim().replace(/[^A-Za-z0-9_-]/g, '');
      const folderId = b.folders.some(f => f.id === reqFolderId) ? reqFolderId : 'f_umum';
      const title = String(body.title || '').trim().slice(0, 120) || rawUrl.replace(/^https?:\/\//i, '').slice(0, 60);
      const item = {
        id: 'm_' + crypto.randomBytes(6).toString('hex'),
        folderId,
        kind: 'link',
        title,
        fileName: '',
        storedFileName: '',
        mimeType: 'text/uri-list',
        sizeBytes: 0,
        sha256: '',
        url: rawUrl,
        secretAutoClean: false,
        uploadedAtMillis: Date.now()
      };
      b.items.unshift(item);
      saveState(true);
      return send(res, 200, Object.assign({ item }, getTeacherMaterialsPayload(sessionTeacher.id, false)));
    }
    if (req.method === 'PATCH' && parts[0] === 'api' && parts[1] === 'teacher' && parts[2] === 'materials' && parts[3] && !parts[4]) {
      if (!sessionTeacher) return send(res, 403, { ok: false, error: 'teacher_auth_required' });
      const mid = String(parts[3] || '').trim();
      const b = ensureTeacherBucket(sessionTeacher.id);
      const item = b.items.find(x => x && x.id === mid);
      if (!item) return send(res, 404, { ok: false, error: 'material_not_found' });
      if (typeof body.title === 'string' && body.title.trim()) item.title = body.title.trim().slice(0, 120);
      if (typeof body.folderId === 'string') {
        const fid = body.folderId.trim().replace(/[^A-Za-z0-9_-]/g, '');
        if (b.folders.some(f => f.id === fid)) item.folderId = fid;
      }
      if (typeof body.secretAutoClean === 'boolean' && item.kind === 'file') {
        item.secretAutoClean = body.secretAutoClean;
      }
      if (typeof body.url === 'string' && item.kind === 'link' && /^https?:\/\/\S+/i.test(body.url.trim())) {
        item.url = body.url.trim().slice(0, 1000);
      }
      saveState(true);
      return send(res, 200, Object.assign({ item }, getTeacherMaterialsPayload(sessionTeacher.id, false)));
    }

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
    if (req.method === 'POST' && cleanPath === '/api/pairing/code') {
      if (body.revoke) {
        revokeIfpPairingCode();
        return send(res, 200, { ok: true, active: false, code: '', expiresAtMillis: 0 });
      }
      const p = createIfpPairingCode();
      return send(res, 200, { ok: true, active: true, code: p.code, expiresAtMillis: p.expiresAtMillis, validMinutes: 10 });
    }
    if (req.method === 'POST' && cleanPath === '/api/pair') {
      const name = String(body.className || 'Ruang IFP').trim();
      const id = slugClassId(name);
      if (!state.classes.some(c => c.id === id)) state.classes.unshift({ id, name });
      markDeviceHeartbeat(getDevice(id, name));
      saveState();
      return send(res, 200, { paired: true, deviceId: id, roomName: name, totpSecret: SECRET, totpPeriodSeconds: PERIOD, botUsername, classes: state.classes.map(sanitizeClassRecord).filter(Boolean), teachers: state.teachers.map(toPublicTeacher).filter(Boolean) });
    }
    if (req.method === 'POST' && cleanPath === '/api/sync') {
      const roomName = String(body.roomName || '').trim();
      const devId = slugClassId(body.deviceId || roomName || 'IFP-UNIT');
      const forceMerge = Boolean(body.forceMerge);
      let mutated = false;
      if (roomName) {
        const hadDevice = Boolean(state.devices[devId]);
        markDeviceHeartbeat(getDevice(devId, roomName));
        if (!hadDevice || (Date.now() - lastHeartbeatSaveMs) >= 60000) {
          lastHeartbeatSaveMs = Date.now();
          mutated = true;
        }
      }
      if ((forceMerge || state.classes.length === 0) && Array.isArray(body.pushLocalClasses)) {
        for (const c of body.pushLocalClasses) {
          const cName = String((c && c.name) || '').trim();
          if (!cName) continue;
          const cId = slugClassId((c && c.id) || cName);
          if (!state.classes.some(x => x.id === cId)) {
            state.classes.push({ id: cId, name: cName });
            mutated = true;
          }
        }
      }
      if (Array.isArray(body.pendingTeachers) && body.pendingTeachers.length > 0) {
        for (const t of body.pendingTeachers) {
          if (!t || !t.name || !t.tokenHash || !t.tokenSalt) continue;
          if (String(t.id || '').startsWith('t_demo_')) continue;
          const tid = String(t.id || ('t_' + crypto.randomBytes(4).toString('hex')));
          const rawU = String(t.username || '').trim().toLowerCase().replace(/[^a-z0-9_.]/g, '');
          const idxById = state.teachers.findIndex(x => x.id === tid);
          const u = rawU || ensureUniqueUsername(slugUsername(t.name), tid);
          const normalized = {
            id: tid,
            name: String(t.name).trim(),
            username: idxById >= 0 ? u : ensureUniqueUsername(u, tid),
            telegramUserId: String(t.telegramUserId || '').replace(/\D/g, ''),
            tokenSalt: String(t.tokenSalt),
            tokenHash: String(t.tokenHash),
            active: t.active !== false,
            expiresAtMillis: Number(t.expiresAtMillis || 0)
          };
          if (idxById >= 0) {
            state.teachers[idxById] = normalized;
          } else {
            const idxByUser = rawU ? state.teachers.findIndex(x => String(x.username || '').toLowerCase() === rawU) : -1;
            if (idxByUser >= 0) state.teachers[idxByUser] = normalized;
            else state.teachers.unshift(normalized);
          }
          mutated = true;
        }
      }
      if ((forceMerge || state.teachers.length === 0) && Array.isArray(body.pushLocalTeachers)) {
        for (const t of body.pushLocalTeachers) {
          if (!t || !t.name || !t.tokenHash || !t.tokenSalt) continue;
          if (String(t.id || '').startsWith('t_demo_')) continue;
          const tid = String(t.id || ('t_' + crypto.randomBytes(4).toString('hex')));
          const u = String(t.username || slugUsername(t.name)).trim().toLowerCase();
          const exists = state.teachers.some(x => x.id === tid || String(x.username || '').toLowerCase() === u);
          if (!exists) {
            state.teachers.push({
              id: tid,
              name: String(t.name).trim(),
              username: ensureUniqueUsername(u, tid),
              telegramUserId: String(t.telegramUserId || '').replace(/\D/g, ''),
              tokenSalt: String(t.tokenSalt),
              tokenHash: String(t.tokenHash),
              active: t.active !== false,
              expiresAtMillis: Number(t.expiresAtMillis || 0)
            });
            mutated = true;
          }
        }
      }
      if (mutated) saveState();
      return send(res, 200, {
        synced: true,
        deviceId: devId,
        roomName: roomName || devId,
        totpSecret: SECRET,
        totpPeriodSeconds: PERIOD,
        botUsername,
        announcement: state.announcement || DEFAULT_ANN,
        classes: state.classes.map(sanitizeClassRecord).filter(Boolean),
        teachers: state.teachers.map(toPublicTeacher).filter(Boolean),
        devices: Object.keys(state.devices).map(k => getDevice(k))
      });
    }
    if (req.method === 'POST' && parts[0] === 'api' && parts[1] === 'teachers' && parts[2] && parts[3] === 'rfid') {
      const t = state.teachers.find(x => x.id === parts[2]);
      if (!t) return send(res, 404, { ok: false, error: 'Guru tidak ditemukan.' });
      const rawRfid = String(body.rfidUid || '').trim();
      if (!rawRfid) {
        t.rfidUidHash = '';
        t.rfidUidEnc = '';
        saveState();
        return send(res, 200, { ok: true, teacher: toAdminTeacher(t), savedRfid: '' });
      }
      const cleanDisp = cleanRfidDisplay(rawRfid);
      if (!cleanDisp) {
        return send(res, 400, { ok: false, error: 'UID RFID tidak valid (minimal 4 karakter angka/huruf).' });
      }
      const conflict = findRfidConflict(cleanDisp, t.id);
      if (conflict) {
        return send(res, 409, { ok: false, error: 'Kartu RFID ini sudah dipakai oleh guru lain (' + conflict.name + ').' });
      }
      if (!t.tokenSalt) t.tokenSalt = crypto.randomBytes(12).toString('hex');
      t.rfidUidHash = hashRfidUid(t.tokenSalt, cleanDisp);
      t.rfidUidEnc = encryptRfidUid(cleanDisp);
      saveState();
      return send(res, 200, { ok: true, teacher: toAdminTeacher(t), savedRfid: cleanDisp });
    }
    if (req.method === 'POST' && cleanPath === '/api/teachers') {
      let entry = body;
      let generatedToken = '';
      const hasExplicitId = Boolean(entry && String(entry.id || '').trim());
      const explicitUser = String((entry && entry.username) || '').trim().replace(/^@/, '').toLowerCase().replace(/[^a-z0-9_.]/g, '');
      const rawRfidIn = String((entry && entry.rfidUid) || '').trim();
      const cleanRfidIn = rawRfidIn ? cleanRfidDisplay(rawRfidIn) : '';
      if (rawRfidIn && !cleanRfidIn) {
        return send(res, 400, { ok: false, error: 'UID Kartu RFID minimal 4 karakter angka/huruf (atau kosongkan).' });
      }
      if (!entry.tokenHash) {
        const name = String(entry.name || '').trim();
        if (!name) return send(res, 400, { ok: false, error: 'Nama guru wajib diisi.' });
        const rawTokStr = String(entry.rawToken || '').trim();
        const cleanTok = rawTokStr.replace(/\D/g, '');
        if (rawTokStr.length > 0 && cleanTok.length !== 6) {
          return send(res, 400, { ok: false, error: 'Token manual harus tepat 6 angka (atau kosongkan untuk acak).' });
        }
        generatedToken = cleanTok.length === 6 ? cleanTok : String(crypto.randomInt(0, 1000000)).padStart(6, '0');
        const salt = crypto.randomBytes(12).toString('hex');
        const id = hasExplicitId ? String(entry.id).trim() : ('t_' + crypto.randomBytes(4).toString('hex'));
        const username = explicitUser || ensureUniqueUsername(slugUsername(name), id);
        entry = {
          id,
          name,
          username,
          telegramUserId: String(entry.telegramUserId || '').replace(/\D/g, ''),
          tokenSalt: salt,
          tokenHash: hashTeacherToken(salt, generatedToken),
          tokenEnc: encryptTeacherToken(generatedToken),
          rfidUidHash: cleanRfidIn ? hashRfidUid(salt, cleanRfidIn) : '',
          rfidUidEnc: cleanRfidIn ? encryptRfidUid(cleanRfidIn) : '',
          active: true,
          expiresAtMillis: Number(entry.expiresAtMillis || 0)
        };
      } else {
        const name = String(entry.name || '').trim();
        if (!name) return send(res, 400, { ok: false, error: 'Nama guru wajib diisi.' });
        const id = hasExplicitId ? String(entry.id).trim() : ('t_' + crypto.randomBytes(4).toString('hex'));
        const username = explicitUser || ensureUniqueUsername(slugUsername(name), id);
        const salt = String(entry.tokenSalt || '');
        entry = {
          id,
          name,
          username,
          telegramUserId: String(entry.telegramUserId || '').replace(/\D/g, ''),
          tokenSalt: salt,
          tokenHash: String(entry.tokenHash || ''),
          rfidUidHash: cleanRfidIn ? hashRfidUid(salt, cleanRfidIn) : String(entry.rfidUidHash || '').trim().toLowerCase(),
          rfidUidEnc: cleanRfidIn ? encryptRfidUid(cleanRfidIn) : '',
          active: entry.active !== false,
          expiresAtMillis: Number(entry.expiresAtMillis || 0)
        };
      }
      const normUser = String(entry.username || '').toLowerCase();
      let idx = state.teachers.findIndex(t => t.id === entry.id);
      if (idx < 0 && explicitUser) {
        idx = state.teachers.findIndex(t => String(t.username || '').toLowerCase() === normUser);
      }
      const targetId = idx >= 0 ? state.teachers[idx].id : entry.id;
      if (cleanRfidIn) {
        const conflict = findRfidConflict(cleanRfidIn, targetId);
        if (conflict) {
          return send(res, 409, { ok: false, error: 'Kartu RFID ini sudah dipakai oleh guru lain (' + conflict.name + ').' });
        }
      }
      if (idx >= 0) {
        const prev = state.teachers[idx];
        entry.id = prev.id;
        if (!entry.tokenEnc && prev.tokenEnc && prev.tokenHash === entry.tokenHash) {
          entry.tokenEnc = prev.tokenEnc;
        }
        if (!cleanRfidIn) {
          const prevRfid = decryptRfidUid(prev.rfidUidEnc);
          if (prevRfid) {
            entry.rfidUidHash = hashRfidUid(entry.tokenSalt, prevRfid);
            entry.rfidUidEnc = prev.rfidUidEnc;
          } else if (prev.rfidUidHash && prev.tokenSalt === entry.tokenSalt) {
            entry.rfidUidHash = prev.rfidUidHash;
          }
        }
        state.teachers[idx] = entry;
      } else {
        entry.username = ensureUniqueUsername(entry.username, entry.id);
        state.teachers.unshift(entry);
      }
      if (!saveState()) {
        return send(res, 500, { ok: false, error: 'Gagal menulis data ke disk server (/app/data/data.json). Periksa izin folder & ruang penyimpanan CasaOS.' });
      }
      return send(res, 200, { ok: true, teacher: toAdminTeacher(entry), teachers: state.teachers.map(toAdminTeacher).filter(Boolean), generatedToken });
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
      if (typeof body.otaAutoUpdateEnabled === 'boolean') {
        state.settings.otaAutoUpdateEnabled = body.otaAutoUpdateEnabled;
      }
      if (typeof body.otaWindowHoursWib === 'string' && /^\d{1,2}\s*-\s*\d{1,2}$/.test(body.otaWindowHoursWib.trim())) {
        state.settings.otaWindowHoursWib = body.otaWindowHoursWib.trim();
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
    if (req.method === 'POST' && cleanPath === '/api/restore') {
      if (!body || typeof body !== 'object') {
        return send(res, 400, { ok: false, error: 'Format file backup JSON tidak valid.' });
      }
      if (Array.isArray(body.teachers)) {
        for (const t of body.teachers) {
          if (!t || !t.name || !t.tokenSalt || !t.tokenHash) continue;
          const tid = String(t.id || ('t_' + crypto.randomBytes(4).toString('hex')));
          const u = String(t.username || slugUsername(t.name)).trim().toLowerCase().replace(/[^a-z0-9_.]/g, '') || slugUsername(t.name);
          const normalized = {
            id: tid,
            name: String(t.name).trim(),
            username: u,
            telegramUserId: String(t.telegramUserId || '').replace(/\D/g, ''),
            tokenSalt: String(t.tokenSalt),
            tokenHash: String(t.tokenHash),
            rfidUidHash: String(t.rfidUidHash || '').trim().toLowerCase(),
            active: t.active !== false,
            expiresAtMillis: Number(t.expiresAtMillis || 0)
          };
          if (typeof t.tokenEnc === 'string' && t.tokenEnc.startsWith('v1:')) normalized.tokenEnc = t.tokenEnc;
          if (typeof t.rfidUidEnc === 'string' && t.rfidUidEnc.startsWith('v1:')) normalized.rfidUidEnc = t.rfidUidEnc;
          const idx = state.teachers.findIndex(x => x.id === tid || String(x.username || '').toLowerCase() === u);
          if (idx >= 0) state.teachers[idx] = normalized; else state.teachers.push(normalized);
        }
      }
      if (Array.isArray(body.classes)) {
        for (const c of body.classes) {
          const cName = String((c && c.name) || '').trim();
          if (!cName) continue;
          const cId = slugClassId((c && c.id) || cName);
          if (!state.classes.some(x => x.id === cId)) {
            state.classes.push({ id: cId, name: cName });
          }
        }
      }
      if (typeof body.announcement === 'string' && body.announcement.trim()) {
        state.announcement = body.announcement.trim().slice(0, 200);
      }
      if (body.settings && typeof body.settings === 'object') {
        if (typeof body.settings.adminChatIds === 'string' && body.settings.adminChatIds.trim()) {
          state.settings.adminChatIds = body.settings.adminChatIds.trim();
        }
        if (typeof body.settings.telegramBotToken === 'string' && body.settings.telegramBotToken.trim()) {
          state.settings.telegramBotToken = body.settings.telegramBotToken.trim();
        }
        if (typeof body.settings.schoolHoursWib === 'string' && body.settings.schoolHoursWib.trim()) {
          state.settings.schoolHoursWib = body.settings.schoolHoursWib.trim();
        }
        if (typeof body.settings.otaWindowHoursWib === 'string' && body.settings.otaWindowHoursWib.trim()) {
          state.settings.otaWindowHoursWib = body.settings.otaWindowHoursWib.trim();
        }
      }
      if (!saveState(true)) {
        return send(res, 500, { ok: false, error: 'Gagal menyimpan data hasil pemulihan ke disk server.' });
      }
      return send(res, 200, {
        ok: true,
        teachersCount: state.teachers.length,
        classesCount: state.classes.length,
        teachers: state.teachers,
        classes: state.classes
      });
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
        d.locked = true; d.expiresAtMillis = 0; d.activeTeacherName = ''; d.activeTeacherId = ''; d.updatedAtMillis = Date.now(); d.source = String(body.reason || 'remote_lock');
      }
      saveState();
      notifyAdmins('🔒 Darurat: Semua panel IFP (' + keys.length + ') berhasil dikunci.');
      return send(res, 200, { lockedCount: keys.length });
    }
    if (req.method === 'POST' && cleanPath === '/api/devices/guard-all') {
      const enabled = body.enabled !== false;
      const nowMs = Date.now();
      const keys = Object.keys(state.devices);
      for (const k of keys) {
        const d = getDevice(k);
        d.guardEnabled = enabled;
        d.guardUpdatedAtMillis = nowMs;
        d.locked = enabled;
        d.expiresAtMillis = 0;
        d.activeTeacherName = '';
        d.activeTeacherId = '';
        d.updatedAtMillis = nowMs;
        d.source = String(body.reason || (enabled ? 'web_guard_all_on' : 'web_guard_all_off'));
      }
      saveState();
      notifyAdmins((enabled ? '🔛 Saklar Kunci IFP SEMUA PANEL: ON (' : '📴 Saklar Kunci IFP SEMUA PANEL: OFF · Bebas Android (') + keys.length + ' panel).');
      return send(res, 200, { ok: true, guardEnabled: enabled, guardUpdatedAtMillis: nowMs, updatedCount: keys.length });
    }
    if (req.method === 'POST' && cleanPath === '/api/ota/trigger') {
      const apk = resolveApkInfo();
      if (!apk.available || !apk.filePath) {
        return send(res, 400, { ok: false, error: 'Unggah file APK terlebih dahulu sebelum memicu update OTA.' });
      }
      const targetId = String(body.deviceId || 'ALL').trim().toUpperCase();
      if (!targetId || targetId === 'ALL') {
        state.otaTriggerId = Math.max(Number(state.otaTriggerId || 0) + 1, Math.floor(Date.now() / 1000));
        saveState();
        notifyAdmins('⬆️ Perintah Update OTA (v' + (apk.versionName || 'terbaru') + ' / b' + (apk.versionCode || 0) + ') dikirim ke semua Panel IFP.');
        return send(res, 200, { ok: true, target: 'ALL', otaTriggerId: state.otaTriggerId, versionCode: apk.versionCode || 0, versionName: apk.versionName || '' });
      }
      const dev = getDevice(targetId, '');
      dev.otaTriggerId = Math.max(Number(dev.otaTriggerId || 0) + 1, Number(state.otaTriggerId || 0) + 1, Math.floor(Date.now() / 1000));
      saveState();
      notifyAdmins('⬆️ Perintah Update OTA dikirim ke panel ' + (dev.roomName || dev.deviceId) + '.');
      return send(res, 200, { ok: true, target: dev.deviceId, otaTriggerId: dev.otaTriggerId, versionCode: apk.versionCode || 0, versionName: apk.versionName || '' });
    }
    if (req.method === 'POST' && cleanPath === '/api/ota/report') {
      const devId = String(body.deviceId || '').trim().toUpperCase();
      if (!devId) return send(res, 400, { ok: false, error: 'device_id_required' });
      const dev = getDevice(devId, String(body.roomName || '').trim());
      const st = String(body.status || '').trim().toUpperCase();
      const rawMsg = String(body.message || '').trim().slice(0, 260);
      const nowMs = Date.now();
      if (st === 'OK' || st === 'SUCCESS') {
        dev.lastOtaError = '';
        dev.lastOtaErrorAtMillis = 0;
        if (Number(body.appVersionCode || 0) > 0) dev.appVersionCode = Number(body.appVersionCode);
        saveState();
        return send(res, 200, { ok: true, cleared: true });
      }
      const isSigConflict = /INCOMPATIBLE|CONFLICT|SIGNATURE|CERT|paket sudah ada/i.test(rawMsg);
      const friendlyMsg = isSigConflict
        ? 'Tanda tangan APK bentrok (paket sudah ada) — lepas Device Owner 1x lalu install ulang APK dari GitHub.'
        : (rawMsg || 'Gagal memasang pembaruan OTA.');
      const prevErr = String(dev.lastOtaError || '');
      const prevNotifyAt = Number(dev.lastOtaNotifyAtMillis || 0);
      dev.lastOtaError = friendlyMsg;
      dev.lastOtaErrorAtMillis = nowMs;
      const shouldNotify = (friendlyMsg !== prevErr) || (nowMs - prevNotifyAt >= 30 * 60 * 1000);
      if (shouldNotify) {
        dev.lastOtaNotifyAtMillis = nowMs;
        notifyAdmins('⚠️ Gagal Update OTA di ' + (dev.roomName || dev.deviceId) + ':\n' + friendlyMsg);
      }
      saveState();
      return send(res, 200, { ok: true, recorded: true, message: friendlyMsg });
    }
    if (req.method === 'PATCH' && parts[0] === 'api' && parts[1] === 'managed-apps' && parts[2] && !parts[3]) {
      const appId = String(parts[2] || '').trim();
      const idx = (state.managedApps || []).findIndex(a => a && a.id === appId);
      if (idx < 0) return send(res, 404, { ok: false, error: 'managed_app_not_found' });
      const cur = sanitizeManagedApp(state.managedApps[idx]);
      if (typeof body.enabled === 'boolean') cur.enabled = body.enabled;
      if (typeof body.name === 'string' && body.name.trim()) cur.name = body.name.trim().slice(0, 80);
      if (body.targetScope === 'ALL' || body.targetScope === 'SELECTED') cur.targetScope = body.targetScope;
      if (Array.isArray(body.targetDeviceIds)) {
        cur.targetDeviceIds = Array.from(new Set(body.targetDeviceIds.map(x => String(x || '').trim().toUpperCase().replace(/[^A-Z0-9-]/g, '-')).filter(Boolean)));
      }
      state.managedApps[idx] = cur;
      saveState(true);
      return send(res, 200, { ok: true, app: cur, apps: summarizeManagedAppsForAdmin() });
    }
    if (parts[0] === 'api' && parts[1] === 'devices' && parts[2]) {
      const isActionRoute = req.method === 'POST' && (parts[3] === 'unlock' || parts[3] === 'lock' || parts[3] === 'qr-unlock' || parts[3] === 'guard-toggle');
      const dev = isActionRoute
        ? resolveDeviceForAction(parts[2], body.roomName || url.searchParams.get('roomName') || '')
        : getDevice(parts[2], body.roomName || url.searchParams.get('roomName') || '');
      if (req.method === 'POST' && parts[3] === 'guard-toggle') {
        const enabled = body.enabled !== false;
        const nowMs = Date.now();
        dev.guardEnabled = enabled;
        dev.guardUpdatedAtMillis = nowMs;
        dev.locked = enabled;
        dev.expiresAtMillis = 0;
        dev.activeTeacherName = '';
        dev.activeTeacherId = '';
        dev.updatedAtMillis = nowMs;
        dev.source = String(body.reason || (enabled ? 'web_guard_on' : 'web_guard_off'));
        saveState();
        notifyAdmins((enabled ? '🔛 Saklar Kunci IFP ON: ' : '📴 Saklar Kunci IFP OFF (Bebas Android): ') + (dev.roomName || dev.deviceId));
        return send(res, 200, { ok: true, deviceId: dev.deviceId, roomName: dev.roomName, guardEnabled: dev.guardEnabled, guardUpdatedAtMillis: dev.guardUpdatedAtMillis, device: dev });
      }
      if (req.method === 'GET' && parts[3] === 'status') {
        const qVerCode = Number(url.searchParams.get('appVersionCode') || 0);
        const qVerName = String(url.searchParams.get('appVersionName') || '').trim();
        const qOwner = url.searchParams.get('deviceOwner');
        let metaChanged = false;
        if (qVerCode > 0 && dev.appVersionCode !== qVerCode) { dev.appVersionCode = qVerCode; metaChanged = true; }
        if (qVerName && dev.appVersionName !== qVerName) { dev.appVersionName = qVerName; metaChanged = true; }
        if (qOwner === '1' || qOwner === 'true' || qOwner === '0' || qOwner === 'false') {
          const isOwn = (qOwner === '1' || qOwner === 'true');
          if (dev.isDeviceOwner !== isOwn) { dev.isDeviceOwner = isOwn; metaChanged = true; }
        }
        const apk = resolveApkInfo();
        if (dev.lastOtaError && apk.versionCode > 0 && Number(dev.appVersionCode || 0) >= Number(apk.versionCode)) {
          dev.lastOtaError = '';
          dev.lastOtaErrorAtMillis = 0;
          metaChanged = true;
        }
        markDeviceHeartbeat(dev);
        if (metaChanged) saveState();
        const effectiveTrigger = Math.max(Number(state.otaTriggerId || 0), Number(dev.otaTriggerId || 0));
        return send(res, 200, Object.assign({}, dev, {
          announcement: state.announcement || DEFAULT_ANN,
          latestApkVersionCode: apk.versionCode || 0,
          latestApkVersionName: apk.versionName || '',
          latestApkSha256: apk.sha256 || '',
          latestApkSizeBytes: apk.sizeBytes || 0,
          latestApkUpdatedAtMillis: apk.updatedAtMillis || 0,
          otaAutoUpdateEnabled: getOtaAutoEnabled(),
          otaWindowHoursWib: getOtaWindowHoursWib(),
          otaTriggerId: effectiveTrigger,
          managedApps: getManagedAppsForDevice(dev.deviceId)
        }));
      }
      if (req.method === 'POST' && parts[3] === 'managed-apps' && parts[4] === 'report') {
        markDeviceHeartbeat(dev);
        const appId = String(body.appId || '').trim();
        const status = String(body.status || 'INSTALLED').trim().toUpperCase();
        const pkgName = String(body.packageName || '').trim().slice(0, 140);
        const verCode = Number.isFinite(Number(body.versionCode)) ? Math.max(0, Math.floor(Number(body.versionCode))) : 0;
        const verName = String(body.versionName || '').trim().slice(0, 40);
        const sha256 = String(body.sha256 || '').trim().toLowerCase();
        const message = String(body.message || '').trim().slice(0, 200);
        if (!appId) return send(res, 400, { ok: false, error: 'missing_app_id' });
        if (!dev.managedApps || typeof dev.managedApps !== 'object') dev.managedApps = {};
        dev.managedApps[appId] = {
          status,
          packageName: pkgName,
          versionCode: verCode,
          sha256,
          message,
          updatedAtMillis: Date.now()
        };
        // Backfill metadata for large (>90MB) APKs discovered by Android PackageManager
        const targetApp = (state.managedApps || []).find(a => a && a.id === appId);
        if (targetApp) {
          if (!targetApp.packageName && pkgName) targetApp.packageName = pkgName;
          if (!targetApp.versionCode && verCode > 0) targetApp.versionCode = verCode;
          if (!targetApp.versionName && verName) targetApp.versionName = verName;
        }
        saveState();
        return send(res, 200, { ok: true });
      }
      if (req.method === 'POST' && parts[3] === 'verify') {
        markDeviceHeartbeat(dev);
        const matchedTeacher = verifyTeacherRoster(body.token);
        const validTotp = !matchedTeacher && verifyTotp(body.token);
        if (matchedTeacher || validTotp) {
          const mins = Math.max(0, Number(body.durationMinutes || 0));
          const actor = matchedTeacher ? matchedTeacher.name : 'Token Dinamis';
          const tid = matchedTeacher ? matchedTeacher.id : '';
          dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'online_token'; dev.activeTeacherName = actor; dev.activeTeacherId = tid;
          saveState();
          notifyAdmins('🔓 [' + dev.roomName + '] Dibuka oleh ' + actor + (mins > 0 ? ' (' + mins + ' mnt)' : ''));
          return send(res, 200, { unlocked: true, teacherId: tid, teacherName: actor, expiresAtMillis: dev.expiresAtMillis });
        }
        return send(res, 200, { unlocked: false, reason: 'invalid_token', expiresAtMillis: 0 });
      }
      if (req.method === 'POST' && parts[3] === 'rfid-unlock') {
        markDeviceHeartbeat(dev);
        const matchedTeacher = verifyTeacherRfid(body.rfidUid);
        if (matchedTeacher) {
          const mins = Math.max(0, Number(body.durationMinutes || 0));
          const actor = matchedTeacher.name;
          const tid = matchedTeacher.id;
          dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'rfid_card'; dev.activeTeacherName = actor; dev.activeTeacherId = tid;
          saveState();
          notifyAdmins('💳 [' + dev.roomName + '] Dibuka via Kartu RFID oleh ' + actor + (mins > 0 ? ' (' + mins + ' mnt)' : ' (Tanpa batas)'));
          return send(res, 200, { unlocked: true, teacherId: tid, teacherName: actor, expiresAtMillis: dev.expiresAtMillis });
        }
        return send(res, 200, { unlocked: false, reason: 'unregistered_rfid', expiresAtMillis: 0 });
      }
      if (req.method === 'POST' && parts[3] === 'qr-unlock') {
        let rawQrId = String(parts[2] || '');
        try { rawQrId = decodeURIComponent(rawQrId); } catch {}
        const qrOk = verifyQrSignature(rawQrId, body.timeSlot, body.signatureHex) ||
          (dev.deviceId !== rawQrId.toUpperCase() && verifyQrSignature(dev.deviceId, body.timeSlot, body.signatureHex));
        if (!qrOk) {
          return send(res, 403, { error: 'invalid_or_expired_qr' });
        }
        const rawMins = (body.durationMinutes === undefined || body.durationMinutes === null) ? 0 : Number(body.durationMinutes);
        const mins = Number.isFinite(rawMins) && rawMins > 0 ? rawMins : 0;
        const actor = sessionTeacher ? sessionTeacher.name : String(body.teacherName || 'Guru (Scan QR)');
        const tid = sessionTeacher ? sessionTeacher.id : '';
        dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'qr_scan'; dev.activeTeacherName = actor; dev.activeTeacherId = tid;
        saveState();
        notifyAdmins('🔓 [' + dev.roomName + '] Dibuka via Scan QR oleh ' + actor + (mins > 0 ? ' (' + mins + ' mnt)' : ' (Tanpa batas)'));
        return send(res, 200, dev);
      }
      if (req.method === 'POST' && parts[3] === 'unlock') {
        const mins = Math.max(0, Number(body.durationMinutes || 0));
        const actor = sessionTeacher ? sessionTeacher.name : String(body.teacherName || 'Guru (Remote)');
        const tid = sessionTeacher ? sessionTeacher.id : '';
        dev.locked = false; dev.expiresAtMillis = mins > 0 ? Date.now() + mins * 60000 : 0; dev.updatedAtMillis = Date.now(); dev.source = 'remote_teacher'; dev.activeTeacherName = actor; dev.activeTeacherId = tid;
        saveState();
        notifyAdmins('🔓 [' + dev.roomName + '] Dibuka jarak jauh oleh ' + actor);
        return send(res, 200, dev);
      }
      if (req.method === 'POST' && parts[3] === 'lock') {
        const actor = sessionTeacher ? sessionTeacher.name : '';
        dev.locked = true; dev.expiresAtMillis = 0; dev.activeTeacherName = ''; dev.activeTeacherId = ''; dev.updatedAtMillis = Date.now(); dev.source = String(body.reason || 'remote_lock');
        saveState();
        notifyAdmins('🔒 [' + dev.roomName + '] Layar dikunci' + (actor ? ' oleh ' + actor : ' (' + dev.source + ')'));
        return send(res, 200, dev);
      }
    }
    send(res, 404, { error: 'not_found' });
  });
});
const server = httpServer;
server.listen(PORT, '0.0.0.0', () => {
  console.log('IFP SMK BKC Ciawi CasaOS Server (' + SERVER_VERSION + ') listening on :' + PORT);
  if (GITHUB_APK_AUTO_SYNC && GITHUB_APK_REPO) {
    setTimeout(() => { syncApkFromGithub('auto', false).catch(() => {}); }, 15000).unref();
    setInterval(() => { syncApkFromGithub('auto', false).catch(() => {}); }, 60 * 60 * 1000).unref();
  }
});
function gracefulShutdown(sig) {
  console.log('[INFO] Menerima sinyal ' + sig + ', menyimpan data terakhir ke disk & brankas...');
  saveState();
  server.close(() => process.exit(0));
  setTimeout(() => process.exit(0), 2000).unref();
}
process.on('SIGTERM', () => gracefulShutdown('SIGTERM'));
process.on('SIGINT', () => gracefulShutdown('SIGINT'));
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
      - /DATA/AppData/ifp-bkc-backup:/app/backup
    environment:
      PORT: "8788"
      DATA_FILE: "/app/data/data.json"
      BACKUP_DIR: "/app/backup"
      TOTP_SECRET: "${TOTP_SECRET}"
      TOTP_PERIOD: "900"
      API_TOKEN: "${API_TOKEN}"
      TELEGRAM_BOT_TOKEN: "${TELEGRAM_BOT_TOKEN}"
      ADMIN_CHAT_IDS: "${ADMIN_CHAT_IDS}"
      OFFLINE_ALERT_MINUTES: "2"
      SCHOOL_HOURS_WIB: "06-17"
      APK_FILE: "/app/data/IFP-SMK-BKC-Ciawi.apk"
      APK_DOWNLOAD_URL: "${APK_DOWNLOAD_URL}"
      GITHUB_APK_REPO: "smkbkciawi/IFP-SMK-BKC-Ciawi"
      GITHUB_APK_ASSET: "IFP-SMK-BKC-Ciawi.apk"
    command:
      - node
      - /app/data/server.js
EOF_IFP_COMPOSE

# Unduh otomatis APK terbaru dari GitHub Release (langsung jalan walau dijalankan dari /tmp/install-ifp.sh)
if [ -z "${APK_ARG_URL}" ] && git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  ORIGIN_URL="$(git remote get-url origin 2>/dev/null || true)"
  if echo "${ORIGIN_URL}" | grep -qE 'github\.com[:/][^/]+/[^/.]+'; then
    REPO_SLUG="$(echo "${ORIGIN_URL}" | sed -E 's#.*github\.com[:/]([^/]+/[^/.]+)(\.git)?$#\1#')"
    APK_ARG_URL="https://github.com/${REPO_SLUG}/releases/download/latest/IFP-SMK-BKC-Ciawi.apk"
  fi
fi
if [ -z "${APK_ARG_URL}" ]; then
  APK_ARG_URL="https://github.com/smkbkciawi/IFP-SMK-BKC-Ciawi/releases/download/latest/IFP-SMK-BKC-Ciawi.apk"
fi

if [ -n "${APK_ARG_URL}" ]; then
  echo "[INFO] Mengunduh APK terbaru dari ${APK_ARG_URL} ..."
  if curl -fSL "${APK_ARG_URL}" -o "${APK_DEST}.tmp" 2>/dev/null; then
    if [ "$(head -c 2 "${APK_DEST}.tmp" | tr -dc 'PK')" = "PK" ]; then
      mv -f "${APK_DEST}.tmp" "${APK_DEST}" 2>/dev/null || sudo mv -f "${APK_DEST}.tmp" "${APK_DEST}"
      chmod 644 "${APK_DEST}" 2>/dev/null || true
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
  docker compose up -d --force-recreate || docker restart ifp-bkc
else
  sudo docker compose up -d --force-recreate || sudo docker restart ifp-bkc
fi
sleep 2
echo "[CEK] Status Server CasaOS:"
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
