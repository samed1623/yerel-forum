// Yerel Forum sunucusu — MyBB veri yapısıyla (forum/alt forum, konu, mesaj, üye, rütbe).
// Bağımlılık yok, Node.js 18+ yeter.   Çalıştır: node server.js
// Ayarlar: PORT=3000  FORUM_NAME="Mahalle Forumu"
const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const crypto = require('crypto');
const mailer = require('./mailer');

const PORT = Number(process.env.PORT) || 3000;
const FORUM_NAME = process.env.FORUM_NAME || 'Mahalle Forumu';
const DATA_FILE = process.env.DATA_FILE || path.join(__dirname, 'data.json');
const PUBLIC_DIR = path.join(__dirname, 'public');
const UPLOAD_DIR = process.env.UPLOAD_DIR || path.join(__dirname, 'uploads');
const MAX_UPLOAD = 5 * 1024 * 1024;
const IMAGE_TYPES = { 'image/jpeg': 'jpg', 'image/png': 'png', 'image/gif': 'gif', 'image/webp': 'webp' };
// Resim dışı ekler: uzantı → [içerik türü, dosya başı imzası (hex) ya da null=metin]
const FILE_TYPES = {
  pdf: ['application/pdf', '25504446'], zip: ['application/zip', '504b0304'], rar: ['application/vnd.rar', '52617221'],
  '7z': ['application/x-7z-compressed', '377abcaf'], txt: ['text/plain; charset=utf-8', null],
  docx: ['application/vnd.openxmlformats-officedocument.wordprocessingml.document', '504b0304'],
  xlsx: ['application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', '504b0304'],
  pptx: ['application/vnd.openxmlformats-officedocument.presentationml.presentation', '504b0304'],
  mp3: ['audio/mpeg', null], mp4: ['video/mp4', null],
};
const MAX_FILE = 10 * 1024 * 1024;
// Mesaj ikonları (MyBB "post icons")
const ICONS = [null, '💡', '❓', '❗', '😀', '😢', '😡', '👍', '👎', '❤️', '🔥'];
const PER_PAGE = 20;
const ONLINE_MS = 15 * 60 * 1000;
// Yönetim panelindeki genel ayarlar ortam değişkenlerinin önüne geçer (boş bırakılırsa ortam değişkeni kullanılır)
const setting = (k) => (db && db.settings && db.settings[k] !== null && db.settings[k] !== undefined && db.settings[k] !== '' ? db.settings[k] : undefined);
const floodSeconds = () => Number(setting('floodSeconds') ?? process.env.FLOOD_SECONDS ?? 15);      // iki mesaj arası en az süre (moderatörler hariç)
const requireEmailVerify = () => process.env.REQUIRE_EMAIL_VERIFY === '1';   // SMTP ayarlıysa yeni üyeler e-postayı doğrulamadan yazamaz
const nameChangeDays = () => Number(setting('nameChangeDays') ?? process.env.NAME_CHANGE_DAYS ?? 30);
const boardName = () => setting('boardName') ?? FORUM_NAME;
const minMessage = () => Math.max(1, Number(setting('minMessageLength') ?? 2));

// MyBB'deki gibi kullanıcı grupları (izinleriyle) ve mesaj sayısına göre rütbeler
const PERM_KEYS = ['canView', 'canPostThreads', 'canPostReplies', 'canPm', 'canSearch', 'canUpload', 'canRate', 'canGiveRep', 'canEditOwn', 'canDeleteOwn'];
const FORUM_PERM_KEYS = ['canView', 'canPostThreads', 'canPostReplies'];
const allPerms = (v) => Object.fromEntries(PERM_KEYS.map((k) => [k, v]));
const DEFAULT_GROUPS = [
  { gid: 1, name: 'Misafir', color: '', isMod: false, isAdmin: false, ...allPerms(false), canView: true, canSearch: true },
  { gid: 2, name: 'Üye', color: '', isMod: false, isAdmin: false, ...allPerms(true) },
  { gid: 3, name: 'Moderatör', color: '#1E9E4A', isMod: true, isAdmin: false, ...allPerms(true) },
  { gid: 4, name: 'Yönetici', color: '#CC0000', isMod: true, isAdmin: true, ...allPerms(true) },
];
const DEFAULT_SETTINGS = { boardName: '', description: '', closed: false, closedMessage: 'Forum kısa bir bakımda, birazdan döneceğiz.',
  registration: true, floodSeconds: null, nameChangeDays: null, minMessageLength: 2, portalForums: [] };
const RANKS = [ // [en az mesaj, unvan, yıldız]
  [0, 'Yeni Üye', 1], [10, 'Üye', 2], [50, 'Aktif Üye', 3], [100, 'Kıdemli Üye', 4], [250, 'Efsane', 5],
];

// ---------- Veri ----------
const now = () => Date.now();
const hashPw = (pw, salt) => crypto.scryptSync(pw, salt, 32).toString('hex');

function seed() {
  const t = now(), H = 3600e3;
  const adminPw = process.env.ADMIN_PASSWORD || crypto.randomBytes(6).toString('base64url');
  const salt = crypto.randomBytes(8).toString('hex');
  console.log(`\n  İlk kurulum: yönetici hesabı → kullanıcı: admin  şifre: ${adminPw}\n  (Giriş yapıp ayarlardan değiştirmeyi unutma; bu şifre bir daha gösterilmez.)\n`);
  return {
    next: { uid: 2, fid: 7, tid: 3, pid: 4 },
    users: [{ uid: 1, username: 'admin', email: '', salt, hash: hashPw(adminPw, salt), usergroup: 4, regdate: t, lastactive: t }],
    sessions: {},
    forums: [
      { fid: 1, type: 'c', pid: 0, disporder: 1, name: 'Genel', description: '' },
      { fid: 2, type: 'f', pid: 1, disporder: 1, name: 'Duyurular', description: 'Forumla ilgili duyurular ve kurallar.' },
      { fid: 3, type: 'f', pid: 1, disporder: 2, name: 'Sohbet', description: 'Her konudan serbest sohbet.' },
      { fid: 4, type: 'c', pid: 0, disporder: 2, name: 'Teknoloji', description: '' },
      { fid: 5, type: 'f', pid: 4, disporder: 1, name: 'Donanım & Yazılım', description: 'Bilgisayar, telefon, uygulamalar.' },
      { fid: 6, type: 'f', pid: 5, disporder: 1, name: 'Android', description: 'Android cihazlar ve uygulamalar.' },
    ],
    threads: [
      { tid: 1, fid: 2, subject: 'Foruma hoş geldiniz!', uid: 1, username: 'admin', dateline: t - 48 * H, views: 0, sticky: 1, closed: 0 },
      { tid: 2, fid: 3, subject: 'Kendinizi tanıtın', uid: 1, username: 'admin', dateline: t - 24 * H, views: 0, sticky: 0, closed: 0 },
    ],
    posts: [
      { pid: 1, tid: 1, uid: 1, username: 'admin', dateline: t - 48 * H, message: '[b]Hoş geldiniz![/b]\n\nBu forum [i]MyBB yapısıyla[/i] çalışır. Konu açmak için üye olup giriş yapın.\n\n[list]\n[*]Saygılı olun\n[*]Konuyu doğru foruma açın\n[*]Spam yapmayın\n[/list]' },
      { pid: 2, tid: 2, uid: 1, username: 'admin', dateline: t - 24 * H, message: 'Yeni üyeler buraya kendini tanıtabilir. 👋' },
      { pid: 3, tid: 2, uid: 1, username: 'admin', dateline: t - 23 * H, message: '[quote="admin"]Yeni üyeler buraya kendini tanıtabilir.[/quote]\nBen başlıyorum: forumun yöneticisiyim. 🙂' },
    ],
  };
}

let db;
let saveTimer = null;
try { db = JSON.parse(fs.readFileSync(DATA_FILE, 'utf8')); } catch { db = seed(); save(); }
// eski veri dosyalarını yeni alanlarla tamamla
db.pms = db.pms || [];
db.polls = db.polls || [];
db.subs = db.subs || [];          // konu abonelikleri: { uid, tid, dateline }
db.next.pollid = db.next.pollid || 1;
// Parti 2
db.prefixes = db.prefixes || [
  { id: 1, name: 'Soru', color: '#1E88E5', forums: [] }, { id: 2, name: 'Çözüldü', color: '#2E9E4A', forums: [] },
  { id: 3, name: 'Rehber', color: '#8E24AA', forums: [] }, { id: 4, name: 'Duyuru', color: '#CC0000', forums: [2] },
];
db.ratings = db.ratings || [];        // { tid, uid, rating }
db.drafts = db.drafts || [];          // { did, uid, type, fid, tid, subject, message, icon, prefix, dateline }
db.reactions = db.reactions || [];  // ForumFena M3 Zero: { pid, uid, reaction, dateline }
db.solutions = db.solutions || [];  // { tid, pid, by, dateline }
db.bookmarks = db.bookmarks || [];  // { uid, tid, dateline }
const REACTIONS = ['like', 'fire', 'love', 'idea', 'haha'];
function reactionsOf(pid, u) {
  const counts = Object.fromEntries(REACTIONS.map((k) => [k, 0]));
  let mine = '';
  for (const r of db.reactions) if (r.pid === pid) { counts[r.reaction]++; if (u && r.uid === u.uid) mine = r.reaction; }
  return { reactions: counts, myReaction: mine };
}
function solutionOf(tid) { return (db.solutions.find((x) => x.tid === tid) || {}).pid || 0; }
db.forumSubs = db.forumSubs || [];  // MyBB forumsubscriptions: { uid, fid }
db.edits = db.edits || [];            // düzenleme geçmişi { pid, message, dateline, uid, reason }
db.reads = db.reads || {};            // { uid: { tid: okunma zamanı } }
db.reports = db.reports || [];        // { rid, pid, tid, uid, reason, dateline, status }
db.badwords = db.badwords || [];      // { id, find, replace }
db.next.did = db.next.did || 1; db.next.rid = db.next.rid || 1; db.next.bwid = db.next.bwid || 1;
db.reputation = db.reputation || [];
// Parti 4: yönetim paneli
db.groups = db.groups || DEFAULT_GROUPS.map((g) => ({ ...g }));
for (const g of db.groups) for (const k of PERM_KEYS) if (g[k] === undefined) g[k] = g.gid !== 1;
db.settings = { ...DEFAULT_SETTINGS, ...(db.settings || {}) };
db.announcements = db.announcements || [];
db.events = db.events || [];      // takvim: { eid, uid, name, description, date YYYY-AA-GG, endDate, time, private, dateline }
db.next.eid = db.next.eid || 1;   // { aid, fid (0 = tüm forumlar), subject, message, uid, start, end, dateline }
db.next.aid = db.next.aid || 1; db.next.gid = Math.max(db.next.gid || 0, 5);
for (const f of db.forums) f.perms = f.perms || {};   // { gid: { canView, canPostThreads, canPostReplies } } — grup izinlerini ezer
// Parti 3: silinen/onay bekleyen içerik ana listelerin dışında tutulur → geri alınabilir
db.queue = db.queue || [];            // onay kuyruğu { qid, kind: 'thread'|'post', thread?, poll?, posts, uid, dateline }
db.trash = db.trash || [];            // silinenler { xid, kind, thread?, poll?, posts, deletedBy, deletedByName, reason, dateline }
db.warnings = db.warnings || [];      // { wid, uid, points, reason, by, byName, dateline, expires, revoked, revokedBy, revokeReason }
db.modlog = db.modlog || [];          // { lid, uid, username, action, tid, fid, pid, info, dateline }
for (const k of ['qid', 'xid', 'wid', 'lid']) db.next[k] = db.next[k] || 1;
db.next.pmid = db.next.pmid || 1;
for (const u of db.users) {
  u.avatar = u.avatar || ''; u.signature = u.signature || '';
  u.profile = u.profile || { location: '', birthday: '', website: '', bio: '' };
  u.customTitle = u.customTitle || '';
  u.buddies = u.buddies || []; u.ignored = u.ignored || [];
  u.invisible = !!u.invisible;
  u.prefs = u.prefs || { ppp: 20, tpp: 20 };
  if (u.emailVerified === undefined) u.emailVerified = true;   // eski üyeler doğrulanmış sayılır
  u.pmFolders = u.pmFolders || [];   // özel ÖM klasörleri { id (5+), name }
  if (u.banned === undefined) u.banned = null;
}

function writeNow() {
  clearTimeout(saveTimer); saveTimer = null;
  const tmp = DATA_FILE + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(db, null, 2));
  fs.renameSync(tmp, DATA_FILE);
}
function save() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(writeNow, 200);
}
// Kapatılırken bekleyen kaydı diske yaz
for (const sig of ['SIGINT', 'SIGTERM']) process.on(sig, () => { if (saveTimer) writeNow(); process.exit(0); });

// ---------- Türetilmiş bilgiler (küçük forum için anlık hesap) ----------
const userById = (uid) => db.users.find((u) => u.uid === uid);
const postsOf = (tid) => db.posts.filter((p) => p.tid === tid).sort((a, b) => a.dateline - b.dateline || a.pid - b.pid);
const childForums = (fid) => db.forums.filter((f) => f.pid === fid).sort((a, b) => a.disporder - b.disporder);
const descendants = (fid) => childForums(fid).flatMap((f) => [f.fid, ...descendants(f.fid)]);

function rankOf(u) {
  const postnum = db.posts.filter((p) => p.uid === u.uid).length;
  let r = RANKS[0];
  for (const x of RANKS) if (postnum >= x[0]) r = x;
  const g = groupOf(u);
  return { postnum, usertitle: g.gid !== 2 ? g.name : r[1], stars: g.isAdmin ? 5 : g.isMod ? Math.max(4, r[2]) : r[2], group: { ...g, color: g.color || null } };
}

const repOf = (uid) => db.reputation.filter((x) => x.uid === uid).reduce((a, x) => a + x.value, 0);

function publicUser(u, full = false) {
  if (!u) return null;
  const r = rankOf(u);
  const o = { uid: u.uid, username: u.username, usertitle: u.customTitle || r.usertitle, stars: r.stars, postnum: r.postnum,
    regdate: u.regdate, groupName: r.group.name, groupColor: r.group.color, isMod: isMod(u), isAdmin: isAdmin(u), gid: u.usergroup,
    avatar: u.avatar || '', signature: u.signature || '', reputation: repOf(u.uid) };
  if (u.banned) { o.groupName = 'Yasaklı'; o.groupColor = '#777777'; o.usertitle = 'Yasaklı'; o.banned = true; o.bannedUntil = u.banned.until || 0; }
  if (full) {
    o.threadnum = db.threads.filter((t) => t.uid === u.uid).length;
    o.lastactive = u.invisible ? 0 : u.lastactive;
    o.online = !u.invisible && now() - (u.lastactive || 0) < ONLINE_MS;
    o.profile = u.profile;
  }
  return o;
}

// Kelime filtresi (MyBB badwords): '*' joker, büyük/küçük harf duyarsız, kelime sınırında
let badwordCache = null;
function filterText(text) {
  if (!db.badwords.length || !text) return text;
  if (!badwordCache) badwordCache = db.badwords.map((w) => {
    const esc = w.find.replace(/[.+?^${}()|[\]\\]/g, '\\$&').replace(/\*/g, '[\\p{L}\\p{N}]*');
    return [new RegExp(`(?<![\\p{L}\\p{N}])${esc}(?![\\p{L}\\p{N}])`, 'giu'), w.replace || '****'];
  });
  let out = String(text);
  for (const [re, rep] of badwordCache) out = out.replace(re, rep);
  return out;
}
const resetBadwords = () => { badwordCache = null; };

const prefixOut = (id) => { const x = id && db.prefixes.find((y) => y.id === id); return x ? { id: x.id, name: x.name, color: x.color } : null; };
const prefixesFor = (fid) => db.prefixes.filter((x) => !x.forums.length || x.forums.includes(fid));

function ratingOf(tid) {
  const rs = db.ratings.filter((x) => x.tid === tid);
  return { rating: rs.length ? Math.round((rs.reduce((a, x) => a + x.rating, 0) / rs.length) * 10) / 10 : 0, numratings: rs.length };
}

// Okunmuş takibi: kayıttan / 14 günden eski konular okunmuş sayılır (MyBB threadreadcut)
const READ_CUT = 14 * 864e5;
function readTime(u, tid) {
  if (!u) return Infinity;
  const r = (db.reads[u.uid] || {})[tid] || 0;
  return Math.max(r, u.readAllAt || 0, u.regdate || 0, now() - READ_CUT);
}
function markRead(u, tid, t) {
  if (!u) return;
  const m = (db.reads[u.uid] = db.reads[u.uid] || {});
  if ((m[tid] || 0) < t) m[tid] = t;
}

function threadOutFor(t, u) {
  const o = threadOut(t);
  o.unread = !!u && (o.lastpost.dateline || 0) > readTime(u, t.tid) && o.lastpost.uid !== u.uid;
  return o;
}

function threadOut(t) {
  const ps = postsOf(t.tid);
  const last = ps[ps.length - 1] || {};
  return { tid: t.tid, fid: t.fid, subject: filterText(t.subject), uid: t.uid, username: t.username, dateline: t.dateline,
    replies: Math.max(0, ps.length - 1), views: t.views, sticky: !!t.sticky, closed: !!t.closed,
    lastpost: { uid: last.uid, username: last.username, dateline: last.dateline },
    prefix: prefixOut(t.prefix), icon: (ps[0] && ps[0].icon) || 0, ...ratingOf(t.tid), solved: solutionOf(t.tid) > 0 };
}


// ---------- MyBB showthread ekleri ----------
function viewersOf(tid, me) {
  const path = `/api/thread/${tid}`;
  if (me) { me.lastWhere = path; me.lastactive = now(); }   // okuyan kişi şu an burada
  const vis = db.users.filter((x) => x.lastWhere === path && now() - (x.lastactive || 0) < ONLINE_MS && (!x.invisible || (me && (me.uid === x.uid || isMod(me)))));
  let g = 0; for (const v of guests.values()) if (v.path === path && now() - v.at < ONLINE_MS) g++;
  return { viewers: vis.map((x) => publicUser(x)), guestViewers: g };
}
function similarTo(t, u) {
  const words = t.subject.toLocaleLowerCase('tr').split(/[^\p{L}\p{N}]+/u).filter((w) => w.length >= 4);
  if (!words.length) return [];
  return db.threads.filter((x) => x.tid !== t.tid && canSee(u, x.fid))
    .map((x) => ({ x, score: words.filter((w) => x.subject.toLocaleLowerCase('tr').includes(w)).length }))
    .filter((o) => o.score > 0).sort((a, b) => b.score - a.score || b.x.tid - a.x.tid).slice(0, 5)
    .map((o) => ({ ...threadOut(o.x), forumName: forumName(o.x.fid) }));
}

// ---------- Parti 5: kimler çevrimiçi (konum takibi), doğum günleri ----------
const guests = new Map();   // ip → { path, at } (bellekte; kişisel bilgi saklanmaz)
const NO_TRACK = new Set(['/api/notifications', '/api/info', '/api/captcha', '/api/me', '/api/prefixes']);
function track(req, url) {
  if (req.method !== 'GET' || NO_TRACK.has(url.pathname)) return;
  const u = currentUser(req);
  const where = url.pathname;
  if (u) { u.lastWhere = where; return; }
  const ip = clientIp(req);
  guests.set(ip, { path: where, at: now() });
  if (guests.size > 5000) for (const [k, v] of guests) if (now() - v.at > ONLINE_MS) guests.delete(k);
}
const onlineGuests = () => { let n = 0; for (const [k, v] of guests) { if (now() - v.at < ONLINE_MS) n++; else guests.delete(k); } return n; };
/** Yolu "ne yapıyor" metnine çevirir; görme izni olmayan forum/konu adları gizlenir */
function whereText(path, viewer) {
  let m;
  if (!path || path === '/api/index') return { text: 'Ana sayfaya bakıyor', type: 'index', id: 0 };
  if ((m = path.match(/^\/api\/forum\/(\d+)/))) {
    const fid = Number(m[1]);
    return canSee(viewer, fid) ? { text: `Forumu görüntülüyor: ${forumName(fid)}`, type: 'forum', id: fid } : { text: 'Bir forumu görüntülüyor', type: '', id: 0 };
  }
  if ((m = path.match(/^\/api\/thread\/(\d+)/))) {
    const t = db.threads.find((x) => x.tid === Number(m[1]));
    return t && canSee(viewer, t.fid) ? { text: `Konuyu okuyor: ${filterText(t.subject)}`, type: 'thread', id: t.tid } : { text: 'Bir konuyu okuyor', type: '', id: 0 };
  }
  if ((m = path.match(/^\/api\/user\/(\d+)/))) {
    const u = userById(Number(m[1]));
    return { text: `Profile bakıyor: ${u ? u.username : '?'}`, type: 'user', id: u ? u.uid : 0 };
  }
  const map = { '/api/search': 'Arama yapıyor', '/api/members': 'Üye listesine bakıyor', '/api/pm': 'Özel mesajlarına bakıyor', '/api/portal': 'Portala bakıyor',
    '/api/calendar': 'Takvime bakıyor', '/api/team': 'Forum ekibine bakıyor', '/api/online': 'Kimler çevrimiçi sayfasında', '/api/latest': 'Yeni mesajlara bakıyor',
    '/api/subscriptions': 'Takip ettiği konulara bakıyor', '/api/ucp/lists': 'Kontrol panelinde', '/api/modcp': 'Moderatör panelinde', '/api/admin': 'Yönetim panelinde',
    '/api/drafts': 'Taslaklarına bakıyor', '/api/birthdays': 'Doğum günlerine bakıyor' };
  for (const [k, v] of Object.entries(map)) if (path.startsWith(k)) return { text: v, type: '', id: 0 };
  if (path.startsWith('/api/announcement')) return { text: 'Bir duyuruyu okuyor', type: '', id: 0 };
  return { text: 'Forumda geziniyor', type: '', id: 0 };
}
function recordMostOnline() {
  const n = db.users.filter((u) => now() - (u.lastactive || 0) < ONLINE_MS).length + onlineGuests();
  if (!db.mostOnline || n > db.mostOnline.count) { db.mostOnline = { count: n, at: now() }; save(); }
}
/** YYYY-AA-GG doğum gününden bu yılki yaş; bugün mü? */
function birthdayInfo(u, date = new Date()) {
  const b = (u.profile && u.profile.birthday) || '';
  const mm = b.match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!mm) return null;
  const tz = new Date(date.toLocaleString('en-US', { timeZone: 'Europe/Istanbul' }));
  return { year: Number(mm[1]), month: Number(mm[2]), day: Number(mm[3]), age: tz.getFullYear() - Number(mm[1]) };
}
function birthdaysOn(month, day) {
  return db.users.map((u) => ({ u, b: birthdayInfo(u) })).filter((x) => x.b && x.b.month === month && x.b.day === day)
    .map((x) => ({ user: publicUser(x.u), age: x.b.age }));
}
const todayTR = () => { const d = new Date(new Date().toLocaleString('en-US', { timeZone: 'Europe/Istanbul' })); return { y: d.getFullYear(), m: d.getMonth() + 1, d: d.getDate() }; };
const isoDate = (y, m, d) => `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
const isoPlus = (days) => { const t = todayTR(); return new Date(Date.UTC(t.y, t.m - 1, t.d + days)).toISOString().slice(0, 10); };
const eventOut = (e) => ({ eid: e.eid, name: e.name, description: e.description, date: e.date, endDate: e.endDate || '', time: e.time || '',
  private: !!e.private, author: publicUser(userById(e.uid)), dateline: e.dateline });

// Duyurular: forumun kendi duyuruları + tüm forumlara olanlar (fid 0), süresi geçmemiş
function activeAnnouncements(fid, u) {
  const t = now();
  return db.announcements.filter((a) => (a.fid === 0 || a.fid === fid) && (!a.end || a.end > t) && (!a.fid || canSee(u, a.fid)))
    .sort((a, b) => b.dateline - a.dateline);
}
const annOut = (a) => ({ aid: a.aid, fid: a.fid, forumName: a.fid ? forumName(a.fid) : '', subject: filterText(a.subject), message: a.message,
  author: publicUser(userById(a.uid)), dateline: a.dateline, end: a.end || 0 });

const isSubscribed = (uid, tid) => db.subs.some((x) => x.uid === uid && x.tid === tid);
function subscribe(uid, tid, on = true) {
  db.subs = db.subs.filter((x) => !(x.uid === uid && x.tid === tid));
  if (on) db.subs.push({ uid, tid, dateline: now() });
}

function pollOut(t, u) {
  const pl = t.pollid && db.polls.find((x) => x.pollid === t.pollid);
  if (!pl) return null;
  const counts = pl.options.map((_, i) => pl.votes.filter((v) => v.option === i).length);
  const voters = new Set(pl.votes.map((v) => v.uid));
  return { pollid: pl.pollid, question: pl.question, options: pl.options, votes: counts, numvoters: voters.size,
    multiple: !!pl.multiple, closed: !!pl.closed || !!t.closed,
    myVotes: u ? pl.votes.filter((v) => v.uid === u.uid).map((v) => v.option) : [] };
}

function forumOut(f, u = null) {
  const fids = [f.fid, ...descendants(f.fid)].filter((x) => canSee(u, x));
  const threads = db.threads.filter((t) => fids.includes(t.fid));
  const unread = !!u && threads.some((t) => { const ps = postsOf(t.tid); const l = ps[ps.length - 1]; return l && l.uid !== u.uid && l.dateline > readTime(u, t.tid); });
  const tids = new Set(threads.map((t) => t.tid));
  const posts = db.posts.filter((p) => tids.has(p.tid));
  const last = posts.reduce((a, p) => (!a || p.dateline > a.dateline ? p : a), null);
  const lt = last && db.threads.find((t) => t.tid === last.tid);
  return { fid: f.fid, name: f.name, description: f.description, threads: threads.length, posts: posts.length,
    lastpost: last ? { tid: lt.tid, subject: filterText(lt.subject), uid: last.uid, username: last.username, dateline: last.dateline } : null,
    subforums: childForums(f.fid).filter((s) => canSee(u, s.fid)).map((s) => ({ fid: s.fid, name: s.name })), unread };
}

function breadcrumb(fid) {
  const out = []; let f = db.forums.find((x) => x.fid === fid);
  while (f) { out.unshift({ fid: f.fid, name: f.name }); f = db.forums.find((x) => x.fid === f.pid); }
  return out;
}

function pageOf(list, page, size = PER_PAGE) {
  const pages = Math.max(1, Math.ceil(list.length / size));
  const p = Math.min(Math.max(1, page || 1), pages);
  return { items: list.slice((p - 1) * size, p * size), page: p, pages, size };
}

// ---------- HTTP yardımcıları ----------
class HttpError extends Error { constructor(status, msg) { super(msg); this.status = status; } }
const fail = (status, msg) => { throw new HttpError(status, msg); };

function send(res, status, data) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization',
    'Access-Control-Allow-Methods': 'GET,POST,OPTIONS',
  });
  res.end(JSON.stringify(data));
}

function readRaw(req, max) {
  return new Promise((resolve, reject) => {
    let size = 0; const chunks = [];
    req.on('data', (c) => { size += c.length; if (size > max) { reject(new HttpError(413, `Dosya en fazla ${Math.round(max / 1048576)} MB olabilir`)); req.destroy(); } else chunks.push(c); });
    req.on('end', () => resolve(Buffer.concat(chunks)));
    req.on('error', reject);
  });
}

/** Basit multipart/form-data ayrıştırıcı: istenen alandaki dosyayı { type, data } olarak döndürür */
function multipartFile(contentType, buf, field) {
  const m = /boundary=(?:"([^"]+)"|([^;]+))/i.exec(contentType || '');
  if (!m) return null;
  const boundary = Buffer.from('--' + (m[1] || m[2]).trim());
  let pos = buf.indexOf(boundary);
  while (pos !== -1) {
    const start = pos + boundary.length + 2;               // \r\n
    const next = buf.indexOf(boundary, start);
    if (next === -1) break;
    const part = buf.subarray(start, next - 2);            // sondaki \r\n
    const sep = part.indexOf('\r\n\r\n');
    if (sep !== -1) {
      const head = part.subarray(0, sep).toString('utf8');
      if (new RegExp(`name="${field}"`, 'i').test(head) && /filename=/i.test(head)) {
        const t = (/content-type:\s*([^\r\n;]+)/i.exec(head) || [])[1] || 'application/octet-stream';
        const fn = (/filename\*?=(?:UTF-8'')?"?([^"\r\n;]+)"?/i.exec(head) || [])[1] || '';
        let filename = fn;
        try { filename = decodeURIComponent(fn); } catch { /* olduğu gibi */ }
        return { type: t.trim().toLowerCase(), data: part.subarray(sep + 4), filename };
      }
    }
    pos = next;
  }
  return null;
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0; const chunks = [];
    req.on('data', (c) => { size += c.length; if (size > 64 * 1024) { reject(new HttpError(413, 'İstek çok büyük')); req.destroy(); } else chunks.push(c); });
    req.on('end', () => { try { resolve(JSON.parse(Buffer.concat(chunks).toString('utf8') || '{}')); } catch { reject(new HttpError(400, 'Geçersiz JSON')); } });
    req.on('error', reject);
  });
}

function currentUser(req) {
  const m = (req.headers.authorization || '').match(/^Bearer (.+)$/);
  const uid = m && db.sessions[m[1]];
  const u = uid && userById(uid);
  if (u && isBanned(u)) { delete db.sessions[m[1]]; save(); return null; }
  if (u) { u.lastactive = now(); save(); }
  return u || null;
}
const groupById = (gid) => db.groups.find((g) => g.gid === gid);
const groupOf = (u) => (u ? groupById(u.usergroup) || groupById(2) : groupById(1));
const isMod = (u) => !!u && (groupOf(u).isMod || groupOf(u).isAdmin);
const isAdmin = (u) => !!u && groupOf(u).isAdmin;
const requireAdmin = (req) => { const u = requireUser(req); if (!isAdmin(u)) fail(403, 'Sadece yöneticiler'); return u; };
/** Grup izni (forum verilirse: forumun ve üst forumlarının özel izinleri grup iznini ezer) */
function can(u, key, fid = 0) {
  if (isAdmin(u)) return true;
  const g = groupOf(u);
  let val = !!g[key];
  if (fid && FORUM_PERM_KEYS.includes(key)) {
    let f = db.forums.find((x) => x.fid === fid);
    while (f) {
      const o = f.perms && f.perms[g.gid];
      if (o && o[key] !== undefined) { val = !!o[key]; break; }
      f = db.forums.find((x) => x.fid === f.pid);
    }
  }
  return val;
}
/** Forum (ve tüm üst forumları) görülebilir mi */
function canSee(u, fid) {
  if (isAdmin(u)) return true;
  if (!can(u, 'canView')) return false;
  let f = db.forums.find((x) => x.fid === fid);
  while (f) { if (!can(u, 'canView', f.fid)) return false; f = db.forums.find((x) => x.fid === f.pid); }
  return true;
}
const requirePerm = (u, key, fid, msg) => { if (!can(u, key, fid)) fail(u ? 403 : 401, u ? msg : 'Bu işlem için giriş yapmalısın'); };
const lower = (x) => String(x).toLocaleLowerCase('tr-TR');
// Türkçe I/ı sorunu: hem tr hem genel küçük harfle karşılaştır ("VELI" = "veli")
const sameName = (a, b) => lower(a) === lower(b) || String(a).toLowerCase() === String(b).toLowerCase();
const forumName = (fid) => (db.forums.find((f) => f.fid === fid) || {}).name || '';
const requireUser = (req) => currentUser(req) || fail(401, 'Bu işlem için giriş yapmalısın');
const clean = (v, max) => String(v ?? '').trim().slice(0, max);

function newSession(u) {
  const token = crypto.randomBytes(24).toString('hex');
  db.sessions[token] = u.uid; save();
  return { token, user: publicUser(u, true) };
}

// ---------- Güvenlik yardımcıları ----------
const clientIp = (req) => String(req.headers['x-forwarded-for'] || req.socket.remoteAddress || '').split(',')[0].trim();

// Şifre deneme sınırı: aynı ad+IP için 15 dakikada 5 hatalı deneme → 15 dakika kilit
const loginFails = new Map();
function checkLoginLock(key) {
  const f = loginFails.get(key);
  if (f && f.until > now()) fail(429, `Çok fazla hatalı deneme. ${Math.ceil((f.until - now()) / 60000)} dakika sonra tekrar dene.`);
}
function loginFailed(key) {
  const f = loginFails.get(key) || { n: 0, first: now(), until: 0 };
  if (now() - f.first > 15 * 60000) { f.n = 0; f.first = now(); }
  f.n++;
  if (f.n >= 5) { f.until = now() + 15 * 60000; f.n = 0; f.first = now(); }
  loginFails.set(key, f);
}

// Basit bot koruması: toplama sorusu (10 dk geçerli, tek kullanımlık)
const captchas = new Map();
function newCaptcha() {
  for (const [k, v] of captchas) if (v.exp < now()) captchas.delete(k);
  const a = crypto.randomInt(2, 10), b = crypto.randomInt(2, 10);
  const id = crypto.randomBytes(8).toString('hex');
  captchas.set(id, { answer: a + b, exp: now() + 10 * 60000 });
  return { id, question: `${a} + ${b} = ?` };
}
function checkCaptcha(id, answer) {
  const c = captchas.get(String(id || ''));
  captchas.delete(String(id || ''));
  if (!c || c.exp < now() || Number(answer) !== c.answer) fail(400, 'Güvenlik sorusunun cevabı yanlış');
}

// Flood koruması
function floodCheck(u) {
  if (isMod(u) || floodSeconds() <= 0) return;
  const wait = Math.ceil(((u.lastPostTime || 0) + floodSeconds() * 1000 - now()) / 1000);
  if (wait > 0) fail(429, `Çok hızlı yazıyorsun. ${wait} saniye bekle.`);
}
const markPosted = (u) => { u.lastPostTime = now(); };

// E-posta doğrulaması gerekiyorsa yazmayı engelle
function requirePoster(req) {
  const u = requireUser(req);
  if (!u.emailVerified) fail(403, 'Yazabilmek için önce e-posta adresini doğrula (KP → Hesap).');
  return u;
}

// ---------- Parti 3: uyarı, yasak, onay kuyruğu, çöp kutusu, kayıtlar ----------
const WARN_MAX = 10;   // 10 puan = %100
const activeWarnings = (uid) => db.warnings.filter((w) => w.uid === uid && !w.revoked && (!w.expires || w.expires > now()));
const warnLevel = (u) => Math.min(WARN_MAX, activeWarnings(u.uid).reduce((a, w) => a + w.points, 0));
function isBanned(u) {
  if (!u || !u.banned) return false;
  if (u.banned.until && u.banned.until <= now()) { u.banned = null; save(); return false; }
  return true;
}
function banText(b) {
  return 'Bu hesap yasaklandı' + (b.reason ? ': ' + b.reason : '') +
    (b.until ? ` (bitiş: ${new Date(b.until).toLocaleString('tr-TR', { timeZone: 'Europe/Istanbul' })})` : ' (süresiz)');
}
function banUser(target, by, days, reason) {
  target.banned = { by: by.uid, byName: by.username, reason, dateline: now(), until: days > 0 ? now() + days * 864e5 : 0 };
  for (const [tok, uid] of Object.entries(db.sessions)) if (uid === target.uid) delete db.sessions[tok];
}
/** MyBB: forum "mesajlar onaylansın" ayarı ya da uyarı seviyesi %50+ ise yazılanlar onaya düşer */
function needsApproval(u, f, kind) {
  if (isMod(u)) return false;
  if (warnLevel(u) >= WARN_MAX / 2) return true;
  return kind === 'thread' ? !!(f.modthreads || f.modposts) : !!f.modposts;
}
function modlog(u, action, o = {}) {
  db.modlog.push({ lid: db.next.lid++, uid: u.uid, username: u.username, action, tid: o.tid || 0, fid: o.fid || 0, pid: o.pid || 0,
    info: String(o.info || '').slice(0, 200), dateline: now() });
  if (db.modlog.length > 3000) db.modlog.splice(0, db.modlog.length - 3000);
}
/** Konuyu (mesajları ve anketiyle) çöp kutusuna taşır */
function trashThread(t, by, reason = '') {
  const posts = db.posts.filter((x) => x.tid === t.tid);
  const poll = db.polls.find((x) => x.tid === t.tid) || null;
  db.trash.push({ xid: db.next.xid++, kind: 'thread', thread: t, poll, posts, deletedBy: by.uid, deletedByName: by.username, reason, dateline: now() });
  db.posts = db.posts.filter((x) => x.tid !== t.tid);
  db.threads = db.threads.filter((x) => x.tid !== t.tid);
  db.polls = db.polls.filter((x) => x.tid !== t.tid);
}
function trashPost(post, by, reason = '') {
  db.trash.push({ xid: db.next.xid++, kind: 'post', posts: [post], tid: post.tid, deletedBy: by.uid, deletedByName: by.username, reason, dateline: now() });
  db.posts = db.posts.filter((x) => x.pid !== post.pid);
}
/** Konunun ilk mesajı değiştiyse (bölme/birleştirme) yazar ve tarihi güncelle */
function fixThreadHead(t) {
  const first = postsOf(t.tid)[0];
  if (first) { t.uid = first.uid; t.username = first.username; t.dateline = first.dateline; }
}
const snippet = (msg, n = 160) => filterText(String(msg || '')).replace(/\[[^\]]*\]/g, '').replace(/\s+/g, ' ').trim().slice(0, n);
const threadIdFrom = (v) => { const mm = String(v ?? '').match(/(?:tid=|thread[/-])(\d+)|^\s*(\d+)\s*$/); return mm ? Number(mm[1] || mm[2]) : 0; };

/** Tek konuya moderasyon işlemi uygular (tekli ve toplu moderasyon ortak kullanır) */
function applyThreadAction(u, t, action, b) {
  switch (action) {
    case 'stick': t.sticky = 1; break;
    case 'unstick': t.sticky = 0; break;
    case 'close': t.closed = 1; break;
    case 'open': t.closed = 0; break;
    case 'move': {
      const f = db.forums.find((x) => x.fid === Number(b.fid) && x.type === 'f') || fail(400, 'Hedef forum bulunamadı');
      if (f.fid === t.fid) fail(400, 'Konu zaten bu forumda');
      modlog(u, 'Konu taşındı', { tid: t.tid, fid: t.fid, info: `${forumName(t.fid)} → ${f.name}` });
      if (t.prefix && !prefixesFor(f.fid).some((x) => x.id === t.prefix)) t.prefix = 0;
      t.fid = f.fid;
      return;
    }
    case 'delete':
      trashThread(t, u, clean(b.reason, 150));
      modlog(u, 'Konu silindi', { tid: t.tid, fid: t.fid, info: t.subject });
      return;
    default: fail(400, 'Geçersiz işlem');
  }
  const names = { stick: 'Konu sabitlendi', unstick: 'Sabitleme kaldırıldı', close: 'Konu kilitlendi', open: 'Kilit açıldı' };
  modlog(u, names[action], { tid: t.tid, fid: t.fid, info: t.subject });
}
const pmUnreadOf = (u) => db.pms.filter((x) => x.uid === u.uid && !x.read && ![2, 3, 4].includes(x.folder)).length;
const requireMod = (req) => { const u = requireUser(req); if (!isMod(u)) fail(403, 'Bu işlem için moderatör olmalısın'); return u; };

function makeCode() { return String(crypto.randomInt(100000, 1000000)); }
async function mailOrFail(to, subject, text) {
  try { await mailer.sendMail(to, subject, text); } catch (e) { fail(502, 'E-posta gönderilemedi: ' + e.message); }
}

/** Resim ya da izin verilen dosya (pdf, zip, txt, docx…) kaydeder */
async function saveUpload(req) {
  const ctype = String(req.headers['content-type'] || '').split(';')[0].trim().toLowerCase();
  const buf = await readRaw(req, MAX_FILE + 64 * 1024);
  let type = ctype, data = buf, name = 'dosya';
  if (ctype === 'multipart/form-data') {
    const part = multipartFile(req.headers['content-type'], buf, 'file') || fail(400, 'Dosya alınamadı');
    type = part.type; data = part.data; name = part.filename || name;
  }
  if (IMAGE_TYPES[type]) return { isImage: true, url: await storeImage(req, type, data) };
  const ext = (path.extname(name).slice(1) || '').toLowerCase();
  const spec = FILE_TYPES[ext] || fail(415, 'Bu dosya türüne izin verilmiyor (izinli: resim, ' + Object.keys(FILE_TYPES).join(', ') + ')');
  if (data.length > MAX_FILE) fail(413, 'Dosya en fazla 10 MB olabilir');
  if (data.length < 1) fail(400, 'Dosya boş');
  if (spec[1] && !data.subarray(0, 4).toString('hex').startsWith(spec[1])) fail(415, 'Dosya içeriği uzantısıyla uyuşmuyor');
  if (ext === 'txt' && data.includes(0)) fail(415, 'Metin dosyası değil');
  const safe = name.replace(/[^\p{L}\p{N}._ -]/gu, '_').slice(-80) || ('dosya.' + ext);
  fs.mkdirSync(path.join(UPLOAD_DIR, 'files'), { recursive: true });
  const stored = `${Date.now().toString(36)}_${crypto.randomBytes(6).toString('hex')}.${ext}`;
  fs.writeFileSync(path.join(UPLOAD_DIR, 'files', stored), data);
  db.files = db.files || {}; db.files[stored] = safe; save();
  const proto = String(req.headers['x-forwarded-proto'] || 'http').split(',')[0];
  return { isImage: false, url: `${proto}://${req.headers.host}/uploads/files/${stored}`, name: safe, size: data.length };
}

async function storeImage(req, type, buf) {
  if (buf.length > MAX_UPLOAD) fail(413, 'Resim en fazla 5 MB olabilir');
  const ext = IMAGE_TYPES[type];
  if (buf.length < 16) fail(400, 'Dosya boş');
  const sig = buf.subarray(0, 12).toString('hex');
  const ok = (ext === 'jpg' && sig.startsWith('ffd8ff')) || (ext === 'png' && sig.startsWith('89504e47')) ||
    (ext === 'gif' && sig.startsWith('47494638')) || (ext === 'webp' && sig.startsWith('52494646') && buf.subarray(8, 12).toString() === 'WEBP');
  if (!ok) fail(415, 'Dosya içeriği resim değil');
  fs.mkdirSync(UPLOAD_DIR, { recursive: true });
  const name = `${Date.now().toString(36)}_${crypto.randomBytes(6).toString('hex')}.${ext}`;
  fs.writeFileSync(path.join(UPLOAD_DIR, name), buf);
  const proto = String(req.headers['x-forwarded-proto'] || 'http').split(',')[0];
  return `${proto}://${req.headers.host}/uploads/${name}`;
}

async function saveImage(req) {
  let type = String(req.headers['content-type'] || '').split(';')[0].trim().toLowerCase();
  let buf = await readRaw(req, MAX_UPLOAD + 64 * 1024);
  if (type === 'multipart/form-data') {
    const part = multipartFile(req.headers['content-type'], buf, 'file') || fail(400, 'Dosya alınamadı');
    type = part.type; buf = part.data;
  }
  if (buf.length > MAX_UPLOAD) fail(413, 'Dosya en fazla 5 MB olabilir');
  const ext = IMAGE_TYPES[type] || fail(415, 'Sadece JPG, PNG, GIF veya WEBP resim yüklenebilir');
  if (buf.length < 16) fail(400, 'Dosya boş');
  const sig = buf.subarray(0, 12).toString('hex');
  const ok = (ext === 'jpg' && sig.startsWith('ffd8ff')) || (ext === 'png' && sig.startsWith('89504e47')) ||
    (ext === 'gif' && sig.startsWith('47494638')) || (ext === 'webp' && sig.startsWith('52494646') && buf.subarray(8, 12).toString() === 'WEBP');
  if (!ok) fail(415, 'Dosya içeriği resim değil');
  fs.mkdirSync(UPLOAD_DIR, { recursive: true });
  const name = `${Date.now().toString(36)}_${crypto.randomBytes(6).toString('hex')}.${ext}`;
  fs.writeFileSync(path.join(UPLOAD_DIR, name), buf);
  const proto = String(req.headers['x-forwarded-proto'] || 'http').split(',')[0];
  return `${proto}://${req.headers.host}/uploads/${name}`;
}

const findByName = (name) => db.users.find((x) => sameName(x.username, clean(name, 30)));

// ---------- API ----------
async function api(req, url) {
  const p = url.pathname, M = req.method, page = Number(url.searchParams.get('page')) || 1;
  let m;

  if (M === 'GET' && p === '/api/info') {
    return { name: boardName(), description: db.settings.description, closed: !!db.settings.closed, closedMessage: db.settings.closed ? db.settings.closedMessage : '',
      software: 'yerel-forum', version: 4, canRegister: !!db.settings.registration, captcha: true,
      email: mailer.enabled(), requireEmail: mailer.enabled() && requireEmailVerify(), floodSeconds: floodSeconds() };
  }

  if (M === 'GET' && p === '/api/captcha') return newCaptcha();

  // Forum kapalıysa (bakım modu) sadece yöneticiler girebilir
  if (db.settings.closed && !['/api/login', '/api/logout'].includes(p) && !isAdmin(currentUser(req))) {
    fail(503, db.settings.closedMessage || 'Forum şu an kapalı');
  }

  if (M === 'GET' && p === '/api/index') {
    const me = currentUser(req);
    const cats = childForums(0).filter((f) => f.type === 'c');
    const online = db.users.filter((u) => now() - (u.lastactive || 0) < ONLINE_MS && (!u.invisible || isMod(me) || (me && me.uid === u.uid)))
      .map((u) => publicUser(u));
    const newest = db.users.reduce((a, u) => (!a || u.regdate > a.regdate ? u : a), null);
    return {
      categories: cats.filter((c) => canSee(me, c.fid)).map((c) => ({ fid: c.fid, name: c.name, description: c.description,
        forums: childForums(c.fid).filter((f) => canSee(me, f.fid)).map((f) => forumOut(f, me)) })),
      announcements: activeAnnouncements(0, me).map(annOut),
      icons: ICONS.map((e, i) => (i ? { id: i, emoji: e } : null)).filter(Boolean),
      stats: { members: db.users.length, threads: db.threads.length, posts: db.posts.length,
        newestMember: newest ? { uid: newest.uid, username: newest.username } : null },
      online,
      onlineBuddies: me ? online.filter((x) => me.buddies.includes(x.uid)) : [],
      unreadPms: me ? pmUnreadOf(me) : 0,
      birthdays: (() => { recordMostOnline(); const t = todayTR(); return birthdaysOn(t.m, t.d); })(),
      guests: onlineGuests(), mostOnline: db.mostOnline || null,
      latest: db.threads.filter((t) => canSee(me, t.fid)).map(threadOut).sort((a, b) => b.lastpost.dateline - a.lastpost.dateline).slice(0, 5)
        .map((t) => ({ ...t, forumName: forumName(t.fid) })),
    };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/forum\/(\d+)$/))) {
    const f = db.forums.find((x) => x.fid === Number(m[1]) && x.type === 'f') || fail(404, 'Forum bulunamadı');
    const fu = currentUser(req);
    if (!canSee(fu, f.fid)) fail(fu ? 403 : 401, fu ? 'Bu forumu görme iznin yok' : 'Bu forumu görmek için giriş yapmalısın');
    const pf = Number(url.searchParams.get('prefix')) || 0;
    // MyBB forumdisplay.php: sortby (lastpost/subject/replies/views/starter/started/rating), order (asc/desc), datecut (gün)
    const sortBy = url.searchParams.get('sort') || 'lastpost', asc = url.searchParams.get('order') === 'asc';
    const cut = Number(url.searchParams.get('datecut')) || 0;
    const key = { lastpost: (t) => t.lastpost.dateline || 0, subject: (t) => t.subject.toLocaleLowerCase('tr'), replies: (t) => t.replies,
      views: (t) => t.views, starter: (t) => (t.username || '').toLocaleLowerCase('tr'), started: (t) => t.dateline, rating: (t) => t.rating || 0 }[sortBy] || ((t) => t.lastpost.dateline || 0);
    const list = db.threads.filter((t) => t.fid === f.fid && (!pf || t.prefix === pf)).map((t) => threadOutFor(t, fu))
      .filter((t) => !cut || (t.lastpost.dateline || 0) >= now() - cut * 864e5)
      .sort((a, b) => { if (b.sticky !== a.sticky) return b.sticky - a.sticky; const x = key(a), y = key(b); const c = x < y ? -1 : x > y ? 1 : 0; return asc ? c : -c; });
    const pg = pageOf(list, page, (fu && fu.prefs.tpp) || PER_PAGE);
    return { forum: { fid: f.fid, name: f.name, description: f.description, breadcrumb: breadcrumb(f.fid),
        canPostThreads: !!fu && can(fu, 'canPostThreads', f.fid),
        rules: f.rules ? { title: f.rulesTitle || 'Forum Kuralları', text: f.rules } : null,
        subscribed: !!fu && db.forumSubs.some((x) => x.uid === fu.uid && x.fid === f.fid) },
      announcements: activeAnnouncements(f.fid, fu).map(annOut),
      prefixes: prefixesFor(f.fid).map((x) => prefixOut(x.id)),
      subforums: childForums(f.fid).filter((x) => canSee(fu, x.fid)).map((x) => forumOut(x, fu)), threads: pg.items, page: pg.page, pages: pg.pages };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/thread\/(\d+)$/))) {
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    const u = currentUser(req), mod = isMod(u);
    if (!canSee(u, t.fid)) fail(u ? 403 : 401, u ? 'Bu konuyu görme iznin yok' : 'Bu konuyu görmek için giriş yapmalısın');
    t.views++;
    const all = postsOf(t.tid), size = (u && u.prefs.ppp) || PER_PAGE;
    let pgNo = page, focusPid = 0;
    // "İlk okunmamış mesaja git"
    const go = url.searchParams.get('goto');
    if (go === 'unread' && u) {
      const rt = readTime(u, t.tid);
      const idx = all.findIndex((x) => x.dateline > rt);
      const i = idx === -1 ? all.length - 1 : idx;
      pgNo = Math.floor(i / size) + 1; focusPid = all[i] ? all[i].pid : 0;
    } else if (go === 'last') { pgNo = Math.ceil(all.length / size); focusPid = all.length ? all[all.length - 1].pid : 0; }
    else if (Number(url.searchParams.get('pid'))) {
      const i = all.findIndex((x) => x.pid === Number(url.searchParams.get('pid')));
      if (i >= 0) { pgNo = Math.floor(i / size) + 1; focusPid = all[i].pid; }
    }
    const pg = pageOf(all, pgNo, size);
    if (u && pg.items.length) markRead(u, t.tid, pg.items[pg.items.length - 1].dateline);
    save();
    const mine = u ? (db.ratings.find((x) => x.tid === t.tid && x.uid === u.uid) || {}).rating || 0 : 0;
    return { perPage: pg.size, focusPid, thread: { ...threadOut(t), breadcrumb: breadcrumb(t.fid), canModerate: mod, canReply: !!u && (!t.closed || mod) && can(u, 'canPostReplies', t.fid),
      subscribed: !!u && isSubscribed(u.uid, t.tid), myRating: mine, canEditPrefix: !!u && (u.uid === t.uid || mod),
      prefixes: prefixesFor(t.fid).map((x) => prefixOut(x.id)),
      solvedPid: solutionOf(t.tid), canSolve: !!u && (u.uid === t.uid || mod), bookmarked: !!u && db.bookmarks.some((x) => x.uid === u.uid && x.tid === t.tid) },
      // MyBB showthread: "Bu konuyu görüntüleyenler" ve "Benzer Konular"
      ...viewersOf(t.tid, u), similar: pg.page === 1 ? similarTo(t, u) : [],
      poll: pollOut(t, u),
      posts: pg.items.map((x) => ({ ...x, message: filterText(x.message), author: publicUser(userById(x.uid)), canEdit: !!u && (u.uid === x.uid || mod),
        ignored: !!u && u.ignored.includes(x.uid), hasHistory: db.edits.some((e) => e.pid === x.pid) && !!u && (u.uid === x.uid || mod),
        reported: !!u && db.reports.some((r) => r.pid === x.pid && r.uid === u.uid), ...reactionsOf(x.pid, u) })),
      page: pg.page, pages: pg.pages };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/forum\/(\d+)\/newthread$/))) {
    const u = requirePoster(req), b = await readBody(req);
    floodCheck(u);
    const f = db.forums.find((x) => x.fid === Number(m[1]) && x.type === 'f') || fail(404, 'Forum bulunamadı');
    if (!canSee(u, f.fid) || !can(u, 'canPostThreads', f.fid)) fail(403, 'Bu foruma konu açma iznin yok');
    const subject = clean(b.subject, 120), message = clean(b.message, 20000);
    if (subject.length < 3) fail(400, 'Konu başlığı en az 3 karakter olmalı');
    if (message.length < minMessage()) fail(400, `Mesaj en az ${minMessage()} karakter olmalı`);
    let poll = null;
    if (b.poll && (b.poll.question || (b.poll.options || []).length)) {
      const question = clean(b.poll.question, 200);
      const options = (Array.isArray(b.poll.options) ? b.poll.options : []).map((o) => clean(o, 100)).filter(Boolean).slice(0, 20);
      if (question.length < 3) fail(400, 'Anket sorusu en az 3 karakter olmalı');
      if (options.length < 2) fail(400, 'Ankette en az 2 seçenek olmalı');
      poll = { pollid: db.next.pollid++, question, options, multiple: !!b.poll.multiple, closed: 0, votes: [] };
    }
    const prefix = Number(b.prefix) || 0;
    if (prefix && !prefixesFor(f.fid).some((x) => x.id === prefix)) fail(400, 'Bu forumda bu ön ek kullanılamaz');
    const icon = Number(b.icon) || 0;
    if (icon && !ICONS[icon]) fail(400, 'Geçersiz mesaj ikonu');
    const t = { tid: db.next.tid++, fid: f.fid, subject, uid: u.uid, username: u.username, dateline: now(), views: 0, sticky: 0, closed: 0,
      pollid: poll ? poll.pollid : 0, prefix };
    if (poll) poll.tid = t.tid;
    const first = { pid: db.next.pid++, tid: t.tid, uid: u.uid, username: u.username, dateline: t.dateline, message, icon };
    if (b.draftId) db.drafts = db.drafts.filter((d) => !(d.did === Number(b.draftId) && d.uid === u.uid));
    if (needsApproval(u, f, 'thread')) {
      db.queue.push({ qid: db.next.qid++, kind: 'thread', thread: t, poll, posts: [first], uid: u.uid, dateline: t.dateline });
      markPosted(u); save();
      return { tid: t.tid, fid: f.fid, subject, pending: true };
    }
    if (poll) db.polls.push(poll);
    db.threads.push(t);
    db.posts.push(first);
    markRead(u, t.tid, t.dateline);
    subscribe(u.uid, t.tid);   // MyBB varsayılanı: kendi konuna abone olursun
    markPosted(u);
    save();
    return threadOut(t);
  }

  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/reply$/))) {
    const u = requirePoster(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    if (!canSee(u, t.fid) || !can(u, 'canPostReplies', t.fid)) fail(403, 'Bu konuya yanıt verme iznin yok');
    if (t.closed && !isMod(u)) fail(403, 'Bu konu kilitli');
    floodCheck(u);
    const message = clean(b.message, 20000);
    if (message.length < minMessage()) fail(400, `Mesaj en az ${minMessage()} karakter olmalı`);
    const icon = Number(b.icon) || 0;
    if (icon && !ICONS[icon]) fail(400, 'Geçersiz mesaj ikonu');
    const post = { pid: db.next.pid++, tid: t.tid, uid: u.uid, username: u.username, dateline: now(), message, icon };
    const fr = db.forums.find((x) => x.fid === t.fid) || {};
    if (needsApproval(u, fr, 'post')) {
      db.queue.push({ qid: db.next.qid++, kind: 'post', tid: t.tid, posts: [post], uid: u.uid, dateline: post.dateline });
      if (b.draftId) db.drafts = db.drafts.filter((d) => !(d.did === Number(b.draftId) && d.uid === u.uid));
      markPosted(u); save();
      return { ...post, author: publicUser(u), pending: true };
    }
    db.posts.push(post);
    markRead(u, t.tid, post.dateline);
    if (b.draftId) db.drafts = db.drafts.filter((d) => !(d.did === Number(b.draftId) && d.uid === u.uid));
    if (b.subscribe !== false && !isSubscribed(u.uid, t.tid)) subscribe(u.uid, t.tid);
    markPosted(u);
    save();
    return { ...post, author: publicUser(u) };
  }

  // Gelişmiş arama: q (kelime), author (kullanıcı adı), fid (forum + alt forumları), days (son N gün), titles=1 (sadece başlık), sort=date|replies
  if (M === 'GET' && p === '/api/search') {
    const sp = url.searchParams;
    const su = currentUser(req);
    requirePerm(su, 'canSearch', 0, 'Arama yapma iznin yok');
    const q = lower(clean(sp.get('q'), 100));
    const authorName = clean(sp.get('author'), 30);
    const fid = Number(sp.get('fid')) || 0, days = Number(sp.get('days')) || 0, titles = sp.get('titles') === '1';
    if (q.length < 3 && !authorName) fail(400, 'Arama en az 3 karakter olmalı (ya da yazar seç)');
    const author = authorName ? (findByName(authorName) || fail(404, 'Bu kullanıcı adında üye yok')) : null;
    const fids = fid ? new Set([fid, ...descendants(fid)]) : null;
    const since = days ? now() - days * 864e5 : 0;
    const results = [];
    for (const t of [...db.threads].sort((a, b) => b.dateline - a.dateline)) {
      if (fids && !fids.has(t.fid)) continue;
      if (!canSee(su, t.fid)) continue;
      const ps = postsOf(t.tid).filter((x) => x.dateline >= since && (!author || x.uid === author.uid));
      if (!ps.length) continue;
      let hit = null;
      if (!q) hit = ps[0];
      else if (lower(filterText(t.subject)).includes(q) && (!author || t.uid === author.uid || ps.length)) hit = ps[0];
      else if (!titles) hit = ps.find((x) => lower(x.message).includes(q));
      if (!hit) continue;
      const msg = filterText(hit.message).replace(/\[[^\]]*\]/g, '');
      const i = q ? lower(msg).indexOf(q) : 0;
      const st = Math.max(0, i - 40);
      results.push({ tid: t.tid, pid: hit.pid, subject: filterText(t.subject), fid: t.fid, forumName: forumName(t.fid), uid: hit.uid,
        username: hit.username, dateline: hit.dateline, snippet: (st > 0 ? '…' : '') + msg.slice(st, st + 160), replies: postsOf(t.tid).length - 1,
        prefix: prefixOut(t.prefix) });
      if (results.length >= 100) break;
    }
    if (sp.get('sort') === 'replies') results.sort((a, b) => b.replies - a.replies);
    const pg = pageOf(results, page);
    return { query: q, results: pg.items, page: pg.page, pages: pg.pages, total: results.length };
  }

  // ---------- Parti 2 ----------
  if (M === 'GET' && p === '/api/prefixes') {
    const fid = Number(url.searchParams.get('fid')) || 0;
    return { prefixes: (fid ? prefixesFor(fid) : db.prefixes).map((x) => prefixOut(x.id)), icons: ICONS.map((e, i) => (i ? { id: i, emoji: e } : null)).filter(Boolean) };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/prefix$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    if (t.uid !== u.uid && !isMod(u)) fail(403, 'Bu konunun ön ekini değiştiremezsin');
    const pf = Number(b.prefix) || 0;
    if (pf && !prefixesFor(t.fid).some((x) => x.id === pf)) fail(400, 'Bu forumda bu ön ek kullanılamaz');
    t.prefix = pf; save();
    return threadOut(t);
  }

  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/rate$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    const r = Number(b.rating);
    if (!Number.isInteger(r) || r < 1 || r > 5) fail(400, 'Puan 1 ile 5 arasında olmalı');
    if (t.uid === u.uid) fail(403, 'Kendi konunu puanlayamazsın');
    requirePerm(u, 'canRate', t.fid, 'Konu puanlama iznin yok');
    if (db.ratings.some((x) => x.tid === t.tid && x.uid === u.uid)) fail(409, 'Bu konuyu zaten puanladın');
    db.ratings.push({ tid: t.tid, uid: u.uid, rating: r }); save();
    return { ...ratingOf(t.tid), myRating: r };
  }

  // Okundu işaretle: fid verilirse o forum (ve alt forumları), yoksa tüm forum
  if (M === 'POST' && p === '/api/markread') {
    const u = requireUser(req), b = await readBody(req);
    const fid = Number(b.fid) || 0;
    if (!fid) u.readAllAt = now();
    else {
      const fids = new Set([fid, ...descendants(fid)]);
      for (const t of db.threads) if (fids.has(t.fid)) markRead(u, t.tid, now());
    }
    save();
    return { ok: true };
  }

  // Yeni mesajlar (okunmamış) / Bugünkü mesajlar
  if (M === 'GET' && p === '/api/latest') {
    const u = currentUser(req);
    const mode = url.searchParams.get('mode') === 'new' ? 'new' : 'today';
    if (mode === 'new' && !u) fail(401, 'Yeni mesajları görmek için giriş yapmalısın');
    const list = db.threads.filter((t) => canSee(u, t.fid)).map((t) => threadOutFor(t, u))
      .filter((t) => (mode === 'new' ? t.unread : (t.lastpost.dateline || 0) > now() - 864e5))
      .sort((a, b) => b.lastpost.dateline - a.lastpost.dateline)
      .map((t) => ({ ...t, forumName: forumName(t.fid) }));
    const pg = pageOf(list, page, (u && u.prefs.tpp) || PER_PAGE);
    return { mode, threads: pg.items, page: pg.page, pages: pg.pages, total: list.length };
  }

  // Taslaklar (MyBB: "Taslak olarak kaydet")
  if (M === 'GET' && p === '/api/drafts') {
    const u = requireUser(req);
    return { drafts: db.drafts.filter((d) => d.uid === u.uid).sort((a, b) => b.dateline - a.dateline)
      .map((d) => ({ ...d, forumName: forumName(d.fid), threadSubject: d.tid ? ((db.threads.find((t) => t.tid === d.tid) || {}).subject || '') : '' })) };
  }
  if (M === 'POST' && p === '/api/drafts') {
    const u = requireUser(req), b = await readBody(req);
    const type = b.type === 'reply' ? 'reply' : 'thread';
    const message = clean(b.message, 20000);
    if (!message && !clean(b.subject, 120)) fail(400, 'Boş taslak kaydedilemez');
    if (type === 'thread' && !db.forums.some((f) => f.fid === Number(b.fid) && f.type === 'f')) fail(404, 'Forum bulunamadı');
    if (type === 'reply' && !db.threads.some((t) => t.tid === Number(b.tid))) fail(404, 'Konu bulunamadı');
    let d = b.did && db.drafts.find((x) => x.did === Number(b.did) && x.uid === u.uid);
    if (!d) {
      if (db.drafts.filter((x) => x.uid === u.uid).length >= 50) fail(400, 'En fazla 50 taslak saklanabilir');
      d = { did: db.next.did++, uid: u.uid }; db.drafts.push(d);
    }
    Object.assign(d, { type, fid: Number(b.fid) || 0, tid: Number(b.tid) || 0, subject: clean(b.subject, 120), message,
      icon: Number(b.icon) || 0, prefix: Number(b.prefix) || 0, dateline: now() });
    save();
    return d;
  }
  if (M === 'POST' && (m = p.match(/^\/api\/drafts\/(\d+)\/delete$/))) {
    const u = requireUser(req);
    const n = db.drafts.length;
    db.drafts = db.drafts.filter((d) => !(d.did === Number(m[1]) && d.uid === u.uid));
    if (n === db.drafts.length) fail(404, 'Taslak bulunamadı');
    save();
    return { ok: true };
  }

  // Düzenleme geçmişi (sadece yazar ve moderatörler)
  if (M === 'GET' && (m = p.match(/^\/api\/post\/(\d+)\/history$/))) {
    const u = requireUser(req);
    const post = db.posts.find((x) => x.pid === Number(m[1])) || fail(404, 'Mesaj bulunamadı');
    if (post.uid !== u.uid && !isMod(u)) fail(403, 'Düzenleme geçmişini sadece yazar ve moderatörler görebilir');
    const list = db.edits.filter((e) => e.pid === post.pid).sort((a, b) => b.dateline - a.dateline);
    return { current: { message: post.message, dateline: post.editdateline || post.dateline, username: post.edituser || post.username, reason: post.editreason || '' },
      history: list };
  }

  // Mesajı moderatöre bildir
  if (M === 'POST' && (m = p.match(/^\/api\/post\/(\d+)\/report$/))) {
    const u = requireUser(req), b = await readBody(req);
    const post = db.posts.find((x) => x.pid === Number(m[1])) || fail(404, 'Mesaj bulunamadı');
    if (post.uid === u.uid) fail(400, 'Kendi mesajını bildiremezsin');
    const reason = clean(b.reason, 300);
    if (reason.length < 3) fail(400, 'Bildirme nedenini yaz');
    if (db.reports.some((r) => r.pid === post.pid && r.uid === u.uid && r.status === 'open')) fail(409, 'Bu mesajı zaten bildirdin');
    db.reports.push({ rid: db.next.rid++, pid: post.pid, tid: post.tid, uid: u.uid, reason, dateline: now(), status: 'open' });
    save();
    return { ok: true };
  }

  // Kelime filtresi yönetimi (yönetici)
  if (p === '/api/admin/badwords') {
    const u = requireUser(req);
    if (!isAdmin(u)) fail(403, 'Sadece yöneticiler');
    if (M === 'POST') {
      const b = await readBody(req);
      if (b.delete) db.badwords = db.badwords.filter((w) => w.id !== Number(b.delete));
      else {
        const find = clean(b.find, 50);
        if (find.replace(/\*/g, '').length < 2) fail(400, 'Filtrelenecek kelime en az 2 harf olmalı');
        if (db.badwords.some((w) => lower(w.find) === lower(find))) fail(409, 'Bu kelime zaten listede');
        db.badwords.push({ id: db.next.bwid++, find, replace: clean(b.replace, 50) || '****' });
      }
      resetBadwords(); save();
    }
    return { badwords: db.badwords };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/post\/(\d+)\/(edit|delete)$/))) {
    const u = requireUser(req), b = await readBody(req);
    const post = db.posts.find((x) => x.pid === Number(m[1])) || fail(404, 'Mesaj bulunamadı');
    if (post.uid !== u.uid && !isMod(u)) fail(403, 'Bu mesajı değiştirme iznin yok');
    if (!isMod(u) && !can(u, m[2] === 'edit' ? 'canEditOwn' : 'canDeleteOwn')) fail(403, m[2] === 'edit' ? 'Mesaj düzenleme iznin yok' : 'Mesaj silme iznin yok');
    const t = db.threads.find((x) => x.tid === post.tid);
    if (m[2] === 'edit') {
      const message = clean(b.message, 20000);
      if (message.length < minMessage()) fail(400, `Mesaj en az ${minMessage()} karakter olmalı`);
      if (message !== post.message) db.edits.push({ pid: post.pid, message: post.message, dateline: post.editdateline || post.dateline,
        uid: post.edituser ? (findByName(post.edituser) || {}).uid || 0 : post.uid, username: post.edituser || post.username, reason: post.editreason || '' });
      post.message = message; post.editdateline = now(); post.edituser = u.username; post.editreason = clean(b.reason, 150);
      if (b.icon !== undefined) { const ic = Number(b.icon) || 0; if (ic && !ICONS[ic]) fail(400, 'Geçersiz mesaj ikonu'); post.icon = ic; }
      save();
      return { ...post, author: publicUser(userById(post.uid)), canEdit: true };
    }
    const first = postsOf(t.tid)[0];
    const reason = clean(b.reason, 150);
    if (first.pid === post.pid) {
      trashThread(t, u, reason);
      if (post.uid !== u.uid) modlog(u, 'Konu silindi', { tid: t.tid, fid: t.fid, info: t.subject });
      save();
      return { deletedThread: true, tid: t.tid, fid: t.fid };
    }
    trashPost(post, u, reason);
    if (post.uid !== u.uid) modlog(u, 'Mesaj silindi', { tid: t.tid, fid: t.fid, pid: post.pid, info: `${post.username}: ${snippet(post.message, 60)}` });
    save();
    return { deletedThread: false, tid: t.tid, fid: t.fid };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/moderate$/))) {
    const u = requireUser(req), b = await readBody(req);
    if (!isMod(u)) fail(403, 'Bu işlem için moderatör olmalısın');
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    if (b.action === 'merge') {
      // Bu konunun mesajları hedef konuya taşınır, bu konu kalkar (MyBB: Konuları birleştir)
      const into = db.threads.find((x) => x.tid === threadIdFrom(b.into)) || fail(400, 'Birleştirilecek konu bulunamadı (konu numarası ya da bağlantısı gir)');
      if (into.tid === t.tid) fail(400, 'Bir konu kendisiyle birleştirilemez');
      for (const x of db.posts) if (x.tid === t.tid) x.tid = into.tid;
      if (!into.pollid && t.pollid) { into.pollid = t.pollid; for (const pl of db.polls) if (pl.tid === t.tid) pl.tid = into.tid; }
      else db.polls = db.polls.filter((x) => x.tid !== t.tid);
      for (const sb of db.subs.filter((x) => x.tid === t.tid)) if (!isSubscribed(sb.uid, into.tid)) subscribe(sb.uid, into.tid);
      db.subs = db.subs.filter((x) => x.tid !== t.tid);
      db.ratings = db.ratings.filter((x) => x.tid !== t.tid);
      for (const r of db.reports) if (r.tid === t.tid) r.tid = into.tid;
      into.views += t.views;
      db.threads = db.threads.filter((x) => x.tid !== t.tid);
      fixThreadHead(into);
      if (b.subject) into.subject = clean(b.subject, 120) || into.subject;
      modlog(u, 'Konular birleştirildi', { tid: into.tid, fid: into.fid, info: `#${t.tid} "${t.subject}" → #${into.tid}` });
      save();
      return { deleted: true, fid: t.fid, mergedInto: into.tid };
    }
    applyThreadAction(u, t, b.action, b);
    save();
    if (b.action === 'delete') return { deleted: true, fid: t.fid };
    return { deleted: false, ...threadOut(t) };
  }



  // ---------- Parti 3: moderasyon ----------
  // Konuyu böl: seçilen mesajlar yeni bir konuya taşınır
  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/split$/))) {
    const u = requireMod(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    const all = postsOf(t.tid);
    const pids = new Set((Array.isArray(b.pids) ? b.pids : []).map(Number));
    const moving = all.filter((x) => pids.has(x.pid));
    if (!moving.length) fail(400, 'Bölünecek mesajları seç');
    if (moving.length === all.length) fail(400, 'Tüm mesajlar taşınamaz; en az bir mesaj konuda kalmalı');
    const f = db.forums.find((x) => x.fid === (Number(b.fid) || t.fid) && x.type === 'f') || fail(400, 'Hedef forum bulunamadı');
    const subject = clean(b.subject, 120) || ('[Bölündü] ' + t.subject).slice(0, 120);
    if (subject.length < 3) fail(400, 'Yeni konu başlığı en az 3 karakter olmalı');
    const nt = { tid: db.next.tid++, fid: f.fid, subject, uid: moving[0].uid, username: moving[0].username, dateline: moving[0].dateline,
      views: 0, sticky: 0, closed: 0, pollid: 0, prefix: 0 };
    db.threads.push(nt);
    for (const x of moving) x.tid = nt.tid;
    for (const r of db.reports) if (pids.has(r.pid)) r.tid = nt.tid;
    fixThreadHead(t);
    modlog(u, 'Konu bölündü', { tid: t.tid, fid: t.fid, info: `${moving.length} mesaj → #${nt.tid} "${subject}"` });
    save();
    return { ...threadOut(nt), from: t.tid };
  }

  // Toplu moderasyon (forum listesinde seçilen konular)
  if (M === 'POST' && p === '/api/moderate/bulk') {
    const u = requireMod(req), b = await readBody(req);
    const tids = [...new Set((Array.isArray(b.tids) ? b.tids : []).map(Number))].slice(0, 200);
    if (!tids.length) fail(400, 'Konu seçilmedi');
    if (!['stick', 'unstick', 'close', 'open', 'move', 'delete'].includes(b.action)) fail(400, 'Geçersiz işlem');
    let done = 0;
    for (const tid of tids) {
      const t = db.threads.find((x) => x.tid === tid);
      if (!t) continue;
      if (b.action === 'move' && t.fid === Number(b.fid)) continue;
      applyThreadAction(u, t, b.action, b); done++;
    }
    save();
    return { ok: true, count: done };
  }

  // Moderatör paneli: sayılar + listeler tek seferde
  if (M === 'GET' && p === '/api/modcp') {
    const u = requireMod(req);
    for (const x of db.users) isBanned(x);   // süresi dolan yasakları kaldır
    const tOf = (tid) => db.threads.find((x) => x.tid === tid);
    const reports = db.reports.filter((r) => url.searchParams.get('closed') === '1' || r.status === 'open')
      .sort((a, b) => b.dateline - a.dateline).slice(0, 100).map((r) => {
        const post = db.posts.find((x) => x.pid === r.pid), t = tOf(r.tid);
        return { rid: r.rid, pid: r.pid, tid: r.tid, subject: t ? filterText(t.subject) : '(silinmiş konu)', reason: r.reason, dateline: r.dateline,
          status: r.status, reporter: publicUser(userById(r.uid)), author: post ? publicUser(userById(post.uid)) : null,
          snippet: post ? snippet(post.message) : '(mesaj silinmiş)', exists: !!post };
      });
    const entryOut = (e, idKey) => {
      const first = e.posts[0] || {};
      const t = e.thread || tOf(e.tid || first.tid);
      return { id: e[idKey], kind: e.kind, tid: t ? t.tid : (e.tid || 0), fid: t ? t.fid : 0, forumName: t ? forumName(t.fid) : '',
        subject: t ? filterText(t.subject) : '(silinmiş konu)', author: publicUser(userById(first.uid)), posts: e.posts.length,
        snippet: snippet(first.message), dateline: e.dateline, by: e.deletedByName || '', reason: e.reason || '' };
    };
    const banned = db.users.filter((x) => x.banned).map((x) => ({ user: publicUser(x), by: x.banned.byName, reason: x.banned.reason,
      dateline: x.banned.dateline, until: x.banned.until || 0 }));
    const pg = pageOf([...db.modlog].reverse(), page, 50);
    return {
      counts: { reports: db.reports.filter((r) => r.status === 'open').length, queue: db.queue.length, trash: db.trash.length, banned: banned.length },
      reports, queue: [...db.queue].reverse().map((e) => entryOut(e, 'qid')), trash: [...db.trash].reverse().slice(0, 100).map((e) => entryOut(e, 'xid')),
      banned, log: pg.items, logPage: pg.page, logPages: pg.pages,
      isAdmin: isAdmin(u),
    };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/reports\/(\d+)\/close$/))) {
    const u = requireMod(req);
    const r = db.reports.find((x) => x.rid === Number(m[1])) || fail(404, 'Rapor bulunamadı');
    r.status = 'closed'; r.closedBy = u.uid;
    modlog(u, 'Rapor kapatıldı', { tid: r.tid, pid: r.pid, info: r.reason });
    save();
    return { ok: true };
  }

  // Onay kuyruğu: onayla / reddet (reddedilen çöp kutusuna gider)
  if (M === 'POST' && (m = p.match(/^\/api\/modcp\/queue\/(\d+)\/(approve|delete)$/))) {
    const u = requireMod(req);
    const e = db.queue.find((x) => x.qid === Number(m[1])) || fail(404, 'Kayıt bulunamadı');
    if (m[2] === 'approve') {
      if (e.kind === 'thread') {
        if (!db.forums.some((f) => f.fid === e.thread.fid)) fail(409, 'Konunun forumu artık yok');
        db.threads.push(e.thread); if (e.poll) db.polls.push(e.poll);
        db.posts.push(...e.posts);
        subscribe(e.thread.uid, e.thread.tid);
        modlog(u, 'Konu onaylandı', { tid: e.thread.tid, fid: e.thread.fid, info: e.thread.subject });
      } else {
        const t = db.threads.find((x) => x.tid === e.tid) || fail(409, 'Mesajın konusu silinmiş; önce konuyu geri al');
        db.posts.push(...e.posts);
        modlog(u, 'Mesaj onaylandı', { tid: t.tid, fid: t.fid, pid: e.posts[0].pid, info: e.posts[0].username });
      }
    } else {
      db.trash.push({ xid: db.next.xid++, kind: e.kind, thread: e.thread, poll: e.poll || null, posts: e.posts, tid: e.tid,
        deletedBy: u.uid, deletedByName: u.username, reason: 'Onaylanmadı', dateline: now() });
      modlog(u, e.kind === 'thread' ? 'Konu reddedildi' : 'Mesaj reddedildi', { tid: e.tid || e.thread.tid, info: e.posts[0].username });
    }
    db.queue = db.queue.filter((x) => x !== e);
    save();
    return { ok: true };
  }

  // Silinenler: geri al / kalıcı sil
  if (M === 'POST' && (m = p.match(/^\/api\/modcp\/trash\/(\d+)\/(restore|purge)$/))) {
    const u = requireMod(req);
    const e = db.trash.find((x) => x.xid === Number(m[1])) || fail(404, 'Kayıt bulunamadı');
    if (m[2] === 'restore') {
      if (e.kind === 'thread') {
        if (!db.forums.some((f) => f.fid === e.thread.fid && f.type === 'f')) fail(409, 'Konunun forumu artık yok');
        if (db.threads.some((x) => x.tid === e.thread.tid)) fail(409, 'Bu konu zaten yerinde');
        db.threads.push(e.thread); if (e.poll) db.polls.push(e.poll);
        db.posts.push(...e.posts);
        modlog(u, 'Konu geri alındı', { tid: e.thread.tid, fid: e.thread.fid, info: e.thread.subject });
      } else {
        const t = db.threads.find((x) => x.tid === e.tid) || fail(409, 'Mesajın konusu silinmiş; önce konuyu geri al');
        db.posts.push(...e.posts);
        fixThreadHead(t);
        modlog(u, 'Mesaj geri alındı', { tid: t.tid, fid: t.fid, pid: e.posts[0].pid, info: e.posts[0].username });
      }
    } else {
      const pids = new Set(e.posts.map((x) => x.pid));
      db.edits = db.edits.filter((x) => !pids.has(x.pid));
      db.reports = db.reports.filter((x) => !pids.has(x.pid));
      if (e.kind === 'thread') {
        const tid = e.thread.tid;
        db.subs = db.subs.filter((x) => x.tid !== tid); db.ratings = db.ratings.filter((x) => x.tid !== tid);
        for (const r of Object.values(db.reads)) delete r[tid];
      }
      modlog(u, 'Kalıcı olarak silindi', { tid: e.tid || (e.thread && e.thread.tid), info: e.kind === 'thread' ? e.thread.subject : e.posts[0].username });
    }
    db.trash = db.trash.filter((x) => x !== e);
    save();
    return { ok: true };
  }

  // Forumun onay ayarları (yönetici) — yönetim panelinde de kullanılır
  if (M === 'POST' && (m = p.match(/^\/api\/admin\/forums\/(\d+)\/settings$/))) {
    const u = requireUser(req), b = await readBody(req);
    if (!isAdmin(u)) fail(403, 'Sadece yöneticiler');
    const f = db.forums.find((x) => x.fid === Number(m[1])) || fail(404, 'Forum bulunamadı');
    if (b.modposts !== undefined) f.modposts = !!b.modposts;
    if (b.modthreads !== undefined) f.modthreads = !!b.modthreads;
    modlog(u, 'Forum ayarı değişti', { fid: f.fid, info: `${f.name}: onaylı mesaj ${f.modposts ? 'açık' : 'kapalı'}, onaylı konu ${f.modthreads ? 'açık' : 'kapalı'}` });
    save();
    return { fid: f.fid, modposts: !!f.modposts, modthreads: !!f.modthreads };
  }

  // ---------- Uyarı sistemi (warnings.php) ----------
  const warnOut = (w) => ({ wid: w.wid, points: w.points, reason: w.reason, by: { uid: w.by, username: w.byName }, dateline: w.dateline,
    expires: w.expires || 0, revoked: !!w.revoked, revokeReason: w.revokeReason || '', active: !w.revoked && (!w.expires || w.expires > now()) });
  const canPunish = (mod, target) => {
    if (target.uid === mod.uid) fail(400, 'Kendine bu işlemi yapamazsın');
    if (isAdmin(target) || (isMod(target) && !isAdmin(mod))) fail(403, 'Bu üyeye bu işlemi yapamazsın');
  };

  if (M === 'GET' && (m = p.match(/^\/api\/user\/(\d+)\/warnings$/))) {
    const u = requireUser(req);
    const target = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    if (u.uid !== target.uid && !isMod(u)) fail(403, 'Bu üyenin uyarılarını göremezsin');
    const lvl = warnLevel(target);
    return { uid: target.uid, points: lvl, max: WARN_MAX, percent: lvl * 100 / WARN_MAX, canWarn: isMod(u) && u.uid !== target.uid,
      banned: target.banned ? { by: target.banned.byName, reason: target.banned.reason, until: target.banned.until || 0 } : null,
      warnings: db.warnings.filter((w) => w.uid === target.uid).sort((a, b) => b.dateline - a.dateline).map(warnOut) };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/user\/(\d+)\/warn$/))) {
    const u = requireMod(req), b = await readBody(req);
    const target = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    canPunish(u, target);
    const points = Number(b.points);
    if (!Number.isInteger(points) || points < 1 || points > WARN_MAX) fail(400, `Puan 1 ile ${WARN_MAX} arasında olmalı`);
    const reason = clean(b.reason, 300);
    if (reason.length < 3) fail(400, 'Uyarı nedenini yaz');
    const days = Math.max(0, Math.min(3650, Number(b.days) || 0));
    db.warnings.push({ wid: db.next.wid++, uid: target.uid, points, reason, by: u.uid, byName: u.username, dateline: now(),
      expires: days ? now() + days * 864e5 : 0, revoked: false, pid: Number(b.pid) || 0 });
    const lvl = warnLevel(target);
    modlog(u, 'Üye uyarıldı', { pid: Number(b.pid) || 0, info: `${target.username} +${points} puan: ${reason}` });
    if (b.notify !== false) {
      const t = now(), subject = 'Bir uyarı aldın', message = `Merhaba ${target.username},\n\n${u.username} sana ${points} uyarı puanı verdi.\n\n[b]Neden:[/b] ${reason}\n\nŞu anki uyarı seviyen: %${lvl * 100 / WARN_MAX}.` +
        (days ? `\nBu uyarı ${days} gün sonra düşecek.` : '');
      db.pms.push({ pmid: db.next.pmid++, uid: target.uid, folder: 1, fromid: u.uid, toid: target.uid, toids: [target.uid], subject, message, dateline: t, read: 0 });
    }
    let autoBanned = false;
    if (lvl >= WARN_MAX && !target.banned) {
      banUser(target, u, 7, `Uyarı seviyesi %100 (${reason})`); autoBanned = true;
      modlog(u, 'Üye yasaklandı', { info: `${target.username}: 7 gün (uyarı seviyesi %100)` });
    }
    save();
    return { points: lvl, percent: lvl * 100 / WARN_MAX, autoBanned };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/warnings\/(\d+)\/revoke$/))) {
    const u = requireMod(req), b = await readBody(req);
    const w = db.warnings.find((x) => x.wid === Number(m[1])) || fail(404, 'Uyarı bulunamadı');
    if (w.revoked) fail(409, 'Bu uyarı zaten geri alınmış');
    w.revoked = true; w.revokedBy = u.uid; w.revokeReason = clean(b.reason, 200);
    modlog(u, 'Uyarı geri alındı', { info: `${(userById(w.uid) || {}).username}: ${w.reason}` });
    save();
    return warnOut(w);
  }

  // ---------- Yasaklama (modcp.php?action=banning) ----------
  if (M === 'POST' && (m = p.match(/^\/api\/user\/(\d+)\/(ban|unban)$/))) {
    const u = requireMod(req), b = await readBody(req);
    const target = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    if (m[2] === 'ban') {
      canPunish(u, target);
      const days = Math.max(0, Math.min(3650, Number(b.days) || 0));
      const reason = clean(b.reason, 200);
      if (reason.length < 3) fail(400, 'Yasaklama nedenini yaz');
      banUser(target, u, days, reason);
      modlog(u, 'Üye yasaklandı', { info: `${target.username}: ${days ? days + ' gün' : 'süresiz'} — ${reason}` });
    } else {
      if (!target.banned) fail(400, 'Bu üye yasaklı değil');
      target.banned = null;
      modlog(u, 'Yasak kaldırıldı', { info: target.username });
    }
    save();
    return publicUser(target, true);
  }

  // ================= Parti 5: topluluk sayfaları =================
  // Portal (portal.php): duyuru forumundaki son konular + özet kutular
  if (M === 'GET' && p === '/api/portal') {
    const u = currentUser(req);
    const pf = (db.settings.portalForums && db.settings.portalForums.length ? db.settings.portalForums : [2]).filter((fid) => canSee(u, fid));
    const news = db.threads.filter((t) => pf.includes(t.fid)).sort((a, b) => b.dateline - a.dateline).slice(0, 5).map((t) => {
      const first = postsOf(t.tid)[0] || { message: '', pid: 0 };
      return { ...threadOut(t), forumName: forumName(t.fid), message: filterText(first.message), pid: first.pid, author: publicUser(userById(t.uid)) };
    });
    const t = todayTR();
    const upcoming = db.events.filter((e) => e.date >= isoDate(t.y, t.m, t.d) && e.date <= isoPlus(7) && (!e.private || (u && e.uid === u.uid)))
      .sort((a, b) => a.date.localeCompare(b.date)).slice(0, 5).map(eventOut);
    recordMostOnline();
    return {
      news, upcoming, birthdays: birthdaysOn(t.m, t.d),
      latest: db.threads.filter((x) => canSee(u, x.fid)).map(threadOut).sort((a, b) => b.lastpost.dateline - a.lastpost.dateline).slice(0, 10)
        .map((x) => ({ ...x, forumName: forumName(x.fid) })),
      stats: { members: db.users.length, threads: db.threads.length, posts: db.posts.length,
        online: db.users.filter((x) => now() - (x.lastactive || 0) < ONLINE_MS).length, guests: onlineGuests() },
      me: u ? { ...publicUser(u, true), unreadPms: pmUnreadOf(u) } : null,
    };
  }

  // Doğum günleri: bugün + önümüzdeki 7 gün
  if (M === 'GET' && p === '/api/birthdays') {
    const t = todayTR();
    const days = [];
    for (let i = 0; i < 8; i++) {
      const d = new Date(Date.UTC(t.y, t.m - 1, t.d + i));
      const list = birthdaysOn(d.getUTCMonth() + 1, d.getUTCDate());
      if (list.length) days.push({ date: d.toISOString().slice(0, 10), users: list });
    }
    return { today: birthdaysOn(t.m, t.d), days };
  }

  // Takvim (calendar.php): ay görünümü, etkinlikler ve doğum günleri
  if (M === 'GET' && p === '/api/calendar') {
    const u = currentUser(req);
    const t = todayTR();
    const y = Number(url.searchParams.get('year')) || t.y, mo = Number(url.searchParams.get('month')) || t.m;
    if (mo < 1 || mo > 12 || y < 1900 || y > 3000) fail(400, 'Geçersiz tarih');
    const prefix = `${y}-${String(mo).padStart(2, '0')}-`;
    const events = db.events.filter((e) => e.date.startsWith(prefix) && (!e.private || (u && e.uid === u.uid))).sort((a, b) => a.date.localeCompare(b.date)).map(eventOut);
    const birthdays = [];
    for (const x of db.users) { const b = birthdayInfo(x); if (b && b.month === mo) birthdays.push({ day: b.day, user: publicUser(x), age: y - b.year }); }
    return { year: y, month: mo, today: isoDate(t.y, t.m, t.d), events, birthdays: birthdays.sort((a, b) => a.day - b.day), canAdd: !!u };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/calendar\/event\/(\d+)$/))) {
    const u = currentUser(req);
    const e = db.events.find((x) => x.eid === Number(m[1]));
    if (!e || (e.private && (!u || e.uid !== u.uid))) fail(404, 'Etkinlik bulunamadı');
    return { ...eventOut(e), canEdit: !!u && (u.uid === e.uid || isMod(u)) };
  }

  if (M === 'POST' && p === '/api/calendar') {
    const u = requirePoster(req), b = await readBody(req);
    const name = clean(b.name, 120), description = clean(b.description, 5000);
    if (name.length < 3) fail(400, 'Etkinlik adı en az 3 karakter olmalı');
    const date = clean(b.date, 10), end = clean(b.endDate, 10);
    const valid = (d) => { const mm = d.match(/^(\d{4})-(\d{2})-(\d{2})$/); if (!mm) return false; const x = new Date(Date.UTC(+mm[1], +mm[2] - 1, +mm[3])); return x.getUTCDate() === +mm[3]; };
    if (!valid(date)) fail(400, 'Tarih YYYY-AA-GG biçiminde olmalı');
    if (end && (!valid(end) || end < date)) fail(400, 'Bitiş tarihi başlangıçtan önce olamaz');
    const time = clean(b.time, 5);
    if (time && !/^([01]\d|2[0-3]):[0-5]\d$/.test(time)) fail(400, 'Saat SS:DD biçiminde olmalı');
    let e = b.eid ? db.events.find((x) => x.eid === Number(b.eid)) : null;
    if (b.eid && !e) fail(404, 'Etkinlik bulunamadı');
    if (e && e.uid !== u.uid && !isMod(u)) fail(403, 'Bu etkinliği düzenleyemezsin');
    if (!e) { floodCheck(u); markPosted(u); e = { eid: db.next.eid++, uid: u.uid, dateline: now() }; db.events.push(e); }
    Object.assign(e, { name, description, date, endDate: end || '', time: time || '', private: !!b.private });
    save();
    return eventOut(e);
  }

  if (M === 'POST' && (m = p.match(/^\/api\/calendar\/event\/(\d+)\/delete$/))) {
    const u = requireUser(req);
    const e = db.events.find((x) => x.eid === Number(m[1])) || fail(404, 'Etkinlik bulunamadı');
    if (e.uid !== u.uid && !isMod(u)) fail(403, 'Bu etkinliği silemezsin');
    db.events = db.events.filter((x) => x !== e);
    if (e.uid !== u.uid) modlog(u, 'Etkinlik silindi', { info: e.name });
    save();
    return { ok: true };
  }

  // Forum ekibi (showteam.php)
  if (M === 'GET' && p === '/api/team') {
    const groups = db.groups.filter((g) => g.isAdmin || g.isMod).sort((a, b) => Number(b.isAdmin) - Number(a.isAdmin))
      .map((g) => ({ gid: g.gid, name: g.name, color: g.color || null,
        members: db.users.filter((x) => x.usergroup === g.gid).sort((a, b) => a.username.localeCompare(b.username, 'tr')).map((x) => publicUser(x, true)) }))
      .filter((g) => g.members.length);
    return { groups };
  }

  // Kimler çevrimiçi (online.php): kim, ne zaman, nerede
  if (M === 'GET' && p === '/api/online') {
    const me = currentUser(req), mod = isMod(me);
    recordMostOnline();
    const act = db.users.filter((x) => now() - (x.lastactive || 0) < ONLINE_MS).sort((a, b) => b.lastactive - a.lastactive);
    const hidden = act.filter((x) => x.invisible && !(mod || (me && me.uid === x.uid))).length;
    const members = act.filter((x) => !x.invisible || mod || (me && me.uid === x.uid))
      .map((x) => ({ user: publicUser(x), invisible: !!x.invisible, at: x.lastactive, where: whereText(x.lastWhere, me) }));
    const guestList = [];
    for (const v of guests.values()) if (now() - v.at < ONLINE_MS) guestList.push({ at: v.at, where: whereText(v.path, me) });
    guestList.sort((a, b) => b.at - a.at);
    return { members, guests: guestList.length, guestList: guestList.slice(0, 50), hidden, minutes: ONLINE_MS / 60000,
      mostOnline: db.mostOnline || { count: 0, at: 0 } };
  }

  // ================= Parti 4: Yönetim Paneli (admin/index.php) =================
  const groupOut = (g) => ({ ...g, members: db.users.filter((u) => u.usergroup === g.gid).length, builtin: g.gid <= 4 });
  const forumTree = () => {
    const out = [];
    const walk = (pid, depth) => { for (const f of childForums(pid)) { out.push({ fid: f.fid, type: f.type, pid: f.pid, name: f.name, description: f.description || '',
      disporder: f.disporder, depth, modposts: !!f.modposts, modthreads: !!f.modthreads, perms: f.perms || {},
      threads: db.threads.filter((t) => t.fid === f.fid).length }); walk(f.fid, depth + 1); } };
    walk(0, 0);
    return out;
  };

  if (M === 'GET' && p === '/api/admin') {
    requireAdmin(req);
    return {
      stats: { users: db.users.length, threads: db.threads.length, posts: db.posts.length, pms: db.pms.length, queue: db.queue.length,
        reports: db.reports.filter((r) => r.status === 'open').length, banned: db.users.filter((u) => u.banned).length,
        online: db.users.filter((u) => now() - (u.lastactive || 0) < ONLINE_MS).length },
      settings: { ...db.settings, boardName: boardName(), floodSecondsEffective: floodSeconds(), nameChangeDaysEffective: nameChangeDays() },
      groups: db.groups.map(groupOut), permKeys: PERM_KEYS, forumPermKeys: FORUM_PERM_KEYS,
      forums: forumTree(), announcements: [...db.announcements].sort((a, b) => b.dateline - a.dateline).map(annOut),
      badwords: db.badwords,
    };
  }

  if (M === 'POST' && p === '/api/admin/settings') {
    const u = requireAdmin(req), b = await readBody(req);
    const st = db.settings;
    if (b.boardName !== undefined) { const v = clean(b.boardName, 60); st.boardName = v; }
    if (b.description !== undefined) st.description = clean(b.description, 200);
    if (b.closed !== undefined) st.closed = !!b.closed;
    if (b.closedMessage !== undefined) st.closedMessage = clean(b.closedMessage, 300) || DEFAULT_SETTINGS.closedMessage;
    if (b.registration !== undefined) st.registration = !!b.registration;
    const num = (v, lo, hi, name) => {
      if (v === null || v === '') return null;
      const n = Number(v);
      if (!Number.isInteger(n) || n < lo || n > hi) fail(400, `${name} ${lo}-${hi} arasında bir sayı olmalı`);
      return n;
    };
    if (b.floodSeconds !== undefined) st.floodSeconds = num(b.floodSeconds, 0, 600, 'Flood süresi');
    if (b.nameChangeDays !== undefined) st.nameChangeDays = num(b.nameChangeDays, 0, 365, 'Ad değiştirme aralığı');
    if (Array.isArray(b.portalForums)) st.portalForums = b.portalForums.map(Number).filter((fid) => db.forums.some((f) => f.fid === fid && f.type === 'f')).slice(0, 10);
    if (b.minMessageLength !== undefined) st.minMessageLength = num(b.minMessageLength, 1, 1000, 'En kısa mesaj') ?? 2;
    modlog(u, 'Genel ayarlar değişti', { info: Object.keys(b).join(', ') });
    save();
    return { ...st, boardName: boardName() };
  }

  // Forum / kategori ekle
  if (M === 'POST' && p === '/api/admin/forums') {
    const u = requireAdmin(req), b = await readBody(req);
    const type = b.type === 'c' ? 'c' : 'f';
    const name = clean(b.name, 80);
    if (name.length < 2) fail(400, 'Forum adı en az 2 karakter olmalı');
    const pid = type === 'c' ? 0 : Number(b.pid) || 0;
    if (type === 'f' && !db.forums.some((x) => x.fid === pid)) fail(400, 'Forum bir kategorinin ya da forumun altında olmalı');
    const f = { fid: db.next.fid++, type, pid, disporder: Math.max(0, ...childForums(pid).map((x) => x.disporder)) + 1, name,
      description: clean(b.description, 300), perms: {}, modposts: false, modthreads: false };
    db.forums.push(f);
    modlog(u, type === 'c' ? 'Kategori eklendi' : 'Forum eklendi', { fid: f.fid, info: name });
    save();
    return { forums: forumTree(), fid: f.fid };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/admin\/forums\/(\d+)\/(edit|delete|up|down|perms)$/))) {
    const u = requireAdmin(req), b = await readBody(req);
    const f = db.forums.find((x) => x.fid === Number(m[1])) || fail(404, 'Forum bulunamadı');
    switch (m[2]) {
      case 'edit': {
        if (b.name !== undefined) { const n = clean(b.name, 80); if (n.length < 2) fail(400, 'Forum adı en az 2 karakter olmalı'); f.name = n; }
        if (b.description !== undefined) f.description = clean(b.description, 300);
        if (b.modposts !== undefined) f.modposts = !!b.modposts;
        if (b.modthreads !== undefined) f.modthreads = !!b.modthreads;
        if (b.pid !== undefined && f.type === 'f' && Number(b.pid) !== f.pid) {
          const np = Number(b.pid);
          if (!db.forums.some((x) => x.fid === np)) fail(400, 'Üst forum bulunamadı');
          if (np === f.fid || descendants(f.fid).includes(np)) fail(400, 'Forum kendi altına taşınamaz');
          f.pid = np; f.disporder = Math.max(0, ...childForums(np).filter((x) => x !== f).map((x) => x.disporder)) + 1;
        }
        modlog(u, 'Forum düzenlendi', { fid: f.fid, info: f.name });
        break;
      }
      case 'delete': {
        if (childForums(f.fid).length) fail(409, 'Önce alt forumları sil ya da taşı');
        const n = db.threads.filter((t) => t.fid === f.fid).length + db.queue.filter((e) => (e.thread && e.thread.fid === f.fid)).length;
        if (n) fail(409, `Bu forumda ${n} konu var; önce konuları başka foruma taşı (toplu moderasyon) ya da sil`);
        db.forums = db.forums.filter((x) => x !== f);
        db.announcements = db.announcements.filter((a) => a.fid !== f.fid);
        modlog(u, 'Forum silindi', { info: f.name });
        break;
      }
      case 'up': case 'down': {
        const sib = childForums(f.pid);
        const i = sib.indexOf(f), j = m[2] === 'up' ? i - 1 : i + 1;
        if (j < 0 || j >= sib.length) break;
        sib.forEach((x, k) => { x.disporder = k + 1; });
        [sib[i].disporder, sib[j].disporder] = [sib[j].disporder, sib[i].disporder];
        break;
      }
      case 'perms': {
        const g = groupById(Number(b.gid)) || fail(400, 'Grup bulunamadı');
        if (g.isAdmin) fail(400, 'Yöneticiler her forumu görür; izinleri değiştirilemez');
        if (b.reset) delete f.perms[g.gid];
        else {
          const o = {};
          for (const k of FORUM_PERM_KEYS) if (b[k] !== undefined) o[k] = !!b[k];
          f.perms[g.gid] = o;
        }
        modlog(u, 'Forum izinleri değişti', { fid: f.fid, info: `${f.name} · ${g.name}` + (b.reset ? ': varsayılana döndü' : '') });
        break;
      }
    }
    save();
    return { forums: forumTree() };
  }

  // Kullanıcı grupları
  if (M === 'POST' && (p === '/api/admin/groups' || (m = p.match(/^\/api\/admin\/groups\/(\d+)\/(edit|delete)$/)))) {
    const u = requireAdmin(req), b = await readBody(req);
    if (p === '/api/admin/groups') {
      const name = clean(b.name, 40);
      if (name.length < 2) fail(400, 'Grup adı en az 2 karakter olmalı');
      if (db.groups.some((g) => lower(g.name) === lower(name))) fail(409, 'Bu adda bir grup var');
      const base = groupById(Number(b.copyFrom) || 2) || groupById(2);
      const g = { ...base, gid: db.next.gid++, name, isAdmin: false, color: /^#[0-9a-fA-F]{6}$/.test(b.color || '') ? b.color : '' };
      db.groups.push(g);
      modlog(u, 'Grup eklendi', { info: name });
    } else {
      const g = groupById(Number(m[1])) || fail(404, 'Grup bulunamadı');
      if (m[2] === 'delete') {
        if (g.gid <= 4) fail(400, 'Hazır gruplar silinemez');
        for (const x of db.users) if (x.usergroup === g.gid) x.usergroup = 2;
        for (const f of db.forums) delete f.perms[g.gid];
        db.groups = db.groups.filter((x) => x !== g);
        modlog(u, 'Grup silindi', { info: g.name });
      } else {
        if (b.name !== undefined) { const n = clean(b.name, 40); if (n.length < 2) fail(400, 'Grup adı en az 2 karakter olmalı'); g.name = n; }
        if (b.color !== undefined) { if (b.color && !/^#[0-9a-fA-F]{6}$/.test(b.color)) fail(400, 'Renk #RRGGBB biçiminde olmalı'); g.color = b.color || ''; }
        if (b.isMod !== undefined && g.gid !== 1 && !g.isAdmin) g.isMod = !!b.isMod;
        for (const k of PERM_KEYS) if (b[k] !== undefined) {
          if (g.isAdmin) fail(400, 'Yönetici grubunun izinleri kısıtlanamaz');
          if (g.gid === 1 && !['canView', 'canSearch'].includes(k) && b[k]) fail(400, 'Misafirler sadece görebilir ve arayabilir');
          g[k] = !!b[k];
        }
        modlog(u, 'Grup düzenlendi', { info: g.name });
      }
    }
    save();
    return { groups: db.groups.map(groupOut) };
  }

  // Üyenin grubunu değiştir (moderatör / yönetici yap)
  if (M === 'POST' && (m = p.match(/^\/api\/admin\/users\/(\d+)\/group$/))) {
    const u = requireAdmin(req), b = await readBody(req);
    const t = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    const g = groupById(Number(b.gid)) || fail(400, 'Grup bulunamadı');
    if (g.gid === 1) fail(400, 'Üye misafir grubuna alınamaz');
    if (t.uid === u.uid) fail(400, 'Kendi grubunu değiştiremezsin (en az bir yönetici kalmalı)');
    const old = groupOf(t).name;
    t.usergroup = g.gid;
    modlog(u, 'Üyenin grubu değişti', { info: `${t.username}: ${old} → ${g.name}` });
    save();
    return publicUser(t, true);
  }

  // Duyurular (announcements.php)
  if (M === 'POST' && (p === '/api/admin/announcements' || (m = p.match(/^\/api\/admin\/announcements\/(\d+)\/delete$/)))) {
    const u = requireAdmin(req), b = await readBody(req);
    if (m && p.endsWith('/delete')) {
      const a = db.announcements.find((x) => x.aid === Number(m[1])) || fail(404, 'Duyuru bulunamadı');
      db.announcements = db.announcements.filter((x) => x !== a);
      modlog(u, 'Duyuru silindi', { info: a.subject });
    } else {
      const subject = clean(b.subject, 120), message = clean(b.message, 20000);
      if (subject.length < 3) fail(400, 'Duyuru başlığı en az 3 karakter olmalı');
      if (message.length < 2) fail(400, 'Duyuru metni boş olamaz');
      const fid = Number(b.fid) || 0;
      if (fid && !db.forums.some((f) => f.fid === fid && f.type === 'f')) fail(400, 'Forum bulunamadı');
      const days = Math.max(0, Math.min(3650, Number(b.days) || 0));
      let a = b.aid ? db.announcements.find((x) => x.aid === Number(b.aid)) : null;
      if (!a) { a = { aid: db.next.aid++, uid: u.uid, dateline: now(), start: now() }; db.announcements.push(a); }
      Object.assign(a, { subject, message, fid, end: days ? (a.start || now()) + days * 864e5 : 0 });
      modlog(u, b.aid ? 'Duyuru düzenlendi' : 'Duyuru eklendi', { fid, info: subject });
    }
    save();
    return { announcements: [...db.announcements].sort((x, y) => y.dateline - x.dateline).map(annOut) };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/announcement\/(\d+)$/))) {
    const u = currentUser(req);
    const a = db.announcements.find((x) => x.aid === Number(m[1])) || fail(404, 'Duyuru bulunamadı');
    if (a.fid && !canSee(u, a.fid)) fail(403, 'Bu duyuruyu görme iznin yok');
    return { ...annOut(a), message: filterText(a.message) };
  }

  // ---------- Anket oyu (polls.php) ----------
  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/vote$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    const pl = (t.pollid && db.polls.find((x) => x.pollid === t.pollid)) || fail(404, 'Bu konuda anket yok');
    if (pl.closed || t.closed) fail(403, 'Anket kapalı');
    if (pl.votes.some((v) => v.uid === u.uid)) fail(409, 'Bu ankette zaten oy kullandın');
    let opts = [...new Set((Array.isArray(b.options) ? b.options : []).map(Number))].filter((i) => Number.isInteger(i) && i >= 0 && i < pl.options.length);
    if (!opts.length) fail(400, 'Bir seçenek seç');
    if (!pl.multiple) opts = opts.slice(0, 1);
    for (const o of opts) pl.votes.push({ uid: u.uid, option: o, dateline: now() });
    save();
    return pollOut(t, u);
  }

  // ---------- Site kuralları (ForumFena kural eklentisiyle aynı biçim) ----------
  if (M === 'GET' && p === '/api/rules') {
    const cats = db.rules || [
      { title: 'Genel Kurallar', items: [
        { rid: 1, seq: 1, code: '1.1', title: 'Saygılı ol', body: 'Hakaret, küfür ve kişisel saldırı yasaktır.', severity: 'critical' },
        { rid: 2, seq: 2, code: '1.2', title: 'Doğru bölüme yaz', body: 'Konunu ilgili foruma aç, gerekirse önce **ara**.', severity: 'important' },
        { rid: 3, seq: 3, code: '1.3', title: 'Açıklayıcı başlık', body: 'Başlık konuyu anlatsın; "yardım!!!" gibi başlıklar kapatılır.', severity: 'info' } ] },
      { title: 'Paylaşım Kuralları', items: [
        { rid: 4, seq: 4, code: '2.1', title: 'Reklam ve spam', body: 'İzinsiz reklam, tekrar eden mesaj ve yönlendirme bağlantıları yasaktır.', severity: 'critical' },
        { rid: 5, seq: 5, code: '2.2', title: 'Kaynak göster', body: 'Alıntı yaptığın içeriğin kaynağını belirt.', severity: 'info' } ] },
    ];
    return { available: true, categories: cats };
  }

  // ---------- MyBB: forum aboneliği, önceki/sonraki konu, kimler yazdı, not defteri ----------
  if (M === 'POST' && (m = p.match(/^\/api\/forum\/(\d+)\/subscribe$/))) {
    const u = requireUser(req), b = await readBody(req);
    const f = db.forums.find((x) => x.fid === Number(m[1]) && x.type === 'f') || fail(404, 'Forum bulunamadı');
    if (!canSee(u, f.fid)) fail(403, 'Bu forumu görme iznin yok');
    db.forumSubs = db.forumSubs.filter((x) => !(x.uid === u.uid && x.fid === f.fid));
    if (b.on !== false) db.forumSubs.push({ uid: u.uid, fid: f.fid });
    save();
    return { subscribed: b.on !== false };
  }
  if (M === 'GET' && p === '/api/forumsubscriptions') {
    const u = requireUser(req);
    return { forums: db.forumSubs.filter((x) => x.uid === u.uid).map((x) => db.forums.find((f) => f.fid === x.fid))
      .filter((f) => f && canSee(u, f.fid)).map((f) => forumOut(f, u)) };
  }
  if (M === 'GET' && (m = p.match(/^\/api\/thread\/(\d+)\/near$/))) {
    const u = currentUser(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    if (!canSee(u, t.fid)) fail(404, 'Konu bulunamadı');
    const lp = (x) => threadOut(x).lastpost.dateline || 0, cur = lp(t);
    const same = db.threads.filter((x) => x.fid === t.fid && x.tid !== t.tid);
    // MyBB: nextnewest = daha yeni son mesajlı ilk konu, nextoldest = daha eski son mesajlı ilk konu
    const next = url.searchParams.get('dir') === 'next'
      ? same.filter((x) => lp(x) > cur).sort((a, b) => lp(a) - lp(b))[0]
      : same.filter((x) => lp(x) < cur).sort((a, b) => lp(b) - lp(a))[0];
    return { tid: next ? next.tid : 0 };
  }
  if (M === 'GET' && (m = p.match(/^\/api\/thread\/(\d+)\/whoposted$/))) {
    const u = currentUser(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    if (!canSee(u, t.fid)) fail(404, 'Konu bulunamadı');
    const counts = new Map();
    for (const x of postsOf(t.tid)) counts.set(x.uid, (counts.get(x.uid) || 0) + 1);
    const users = [...counts].map(([uid, n]) => ({ user: publicUser(userById(uid)), count: n })).sort((a, b) => b.count - a.count);
    return { users, total: postsOf(t.tid).length };
  }
  if (p === '/api/ucp/notepad') {
    const u = requireUser(req);
    if (M === 'POST') { const b = await readBody(req); u.notepad = String(b.text || '').slice(0, 10000); save(); }
    return { text: u.notepad || '' };
  }

  // ---------- ForumFena M3 Zero: tepkiler, çözüldü, kaydedilen konular ----------
  if (M === 'POST' && (m = p.match(/^\/api\/post\/(\d+)\/react$/))) {
    const u = requireUser(req), b = await readBody(req);
    const post = db.posts.find((x) => x.pid === Number(m[1])) || fail(404, 'Mesaj bulunamadı');
    const t = db.threads.find((x) => x.tid === post.tid);
    if (!t || !canSee(u, t.fid)) fail(404, 'Mesaj bulunamadı');
    if (!REACTIONS.includes(b.reaction)) fail(400, 'Geçersiz tepki');
    const ex = db.reactions.find((x) => x.pid === post.pid && x.uid === u.uid);
    if (ex && ex.reaction === b.reaction) db.reactions = db.reactions.filter((x) => x !== ex);
    else if (ex) { ex.reaction = b.reaction; ex.dateline = now(); }
    else db.reactions.push({ pid: post.pid, uid: u.uid, reaction: b.reaction, dateline: now() });
    save();
    return { pid: post.pid, ...reactionsOf(post.pid, u) };
  }
  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/solve$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    if (u.uid !== t.uid && !isMod(u)) fail(403, 'Sadece konu sahibi ve moderatörler çözüm seçebilir');
    const pid = Number(b.pid) || 0;
    if (pid && !db.posts.some((x) => x.pid === pid && x.tid === t.tid)) fail(400, 'Bu mesaj bu konuya ait değil');
    db.solutions = db.solutions.filter((x) => x.tid !== t.tid);
    if (pid) db.solutions.push({ tid: t.tid, pid, by: u.uid, dateline: now() });
    save();
    return { solvedPid: pid };
  }
  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/bookmark$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    db.bookmarks = db.bookmarks.filter((x) => !(x.uid === u.uid && x.tid === t.tid));
    if (b.on !== false) db.bookmarks.unshift({ uid: u.uid, tid: t.tid, dateline: now() });
    save();
    return { bookmarked: b.on !== false };
  }
  if (M === 'GET' && p === '/api/bookmarks') {
    const u = requireUser(req);
    const list = db.bookmarks.filter((x) => x.uid === u.uid).map((x) => db.threads.find((t) => t.tid === x.tid)).filter((t) => t && canSee(u, t.fid))
      .map((t) => ({ ...threadOut(t), forumName: forumName(t.fid) }));
    return { threads: list };
  }

  // ---------- Konu aboneliği (usercp2.php) ----------
  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/subscribe$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    subscribe(u.uid, t.tid, b.on !== false); save();
    return { subscribed: isSubscribed(u.uid, t.tid) };
  }

  if (M === 'GET' && p === '/api/subscriptions') {
    const u = requireUser(req);
    const list = db.subs.filter((x) => x.uid === u.uid).map((x) => db.threads.find((t) => t.tid === x.tid)).filter((t) => t && canSee(u, t.fid))
      .map((t) => ({ ...threadOut(t), forumName: forumName(t.fid) })).sort((a, b) => b.lastpost.dateline - a.lastpost.dateline);
    return { threads: list };
  }

  // ---------- Bildirimler ----------
  // since: istemcinin son baktığı zaman (ms). Sunucu durum tutmaz; aynı istek MyBB köprüsünde de çalışır.
  if (M === 'GET' && p === '/api/notifications') {
    const u = requireUser(req);
    const since = Number(url.searchParams.get('since')) || now() - 7 * 864e5;
    const items = [];
    const myTids = new Set(db.subs.filter((x) => x.uid === u.uid).map((x) => x.tid));
    const visTid = new Set(db.threads.filter((t) => canSee(u, t.fid)).map((t) => t.tid));
    const fresh = db.posts.filter((x) => x.dateline > since && x.uid !== u.uid && visTid.has(x.tid));
    // Abone olunan konulara yanıtlar (konu başına en sonuncusu)
    const byThread = new Map();
    for (const x of fresh) if (myTids.has(x.tid)) byThread.set(x.tid, x);
    for (const [tid, x] of byThread) {
      const t = db.threads.find((y) => y.tid === tid); if (!t) continue;
      const n = fresh.filter((y) => y.tid === tid).length;
      items.push({ type: 'reply', id: `r${x.pid}`, tid, pid: x.pid, uid: x.uid, dateline: x.dateline,
        title: t.subject, text: n > 1 ? `${x.username} ve ${n - 1} kişi daha yanıt yazdı` : `${x.username} yanıt yazdı` });
    }
    // Alıntılanma
    const qre = new RegExp(`\\[quote=["']?${u.username.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}["' \\]]`, 'i');
    for (const x of fresh) if (qre.test(x.message)) {
      const t = db.threads.find((y) => y.tid === x.tid);
      if (t) items.push({ type: 'quote', id: `q${x.pid}`, tid: x.tid, pid: x.pid, uid: x.uid, dateline: x.dateline, title: t.subject, text: `${x.username} seni alıntıladı` });
    }
    // Özel mesajlar
    for (const x of db.pms) if (x.uid === u.uid && ![2, 3, 4].includes(x.folder) && !x.read && x.dateline > since) {
      const from = userById(x.fromid);
      items.push({ type: 'pm', id: `p${x.pmid}`, pmid: x.pmid, uid: x.fromid, dateline: x.dateline, title: x.subject, text: `${from ? from.username : '?'} sana özel mesaj gönderdi` });
    }
    // İtibar
    for (const x of db.reputation) if (x.uid === u.uid && x.dateline > since) {
      const from = userById(x.adduid);
      items.push({ type: 'rep', id: `e${x.adduid}_${x.dateline}`, uid: x.adduid, dateline: x.dateline,
        title: x.value > 0 ? 'Olumlu itibar' : 'Olumsuz itibar', text: `${from ? from.username : '?'}: ${x.comment || (x.value > 0 ? '+1' : '-1')}` });
    }
    items.sort((a, b) => b.dateline - a.dateline);
    return { now: now(), items: items.slice(0, 50) };
  }

  // ---------- Resim yükleme ----------
  if (M === 'POST' && p === '/api/upload') {
    requirePerm(requirePoster(req), 'canUpload', 0, 'Dosya yükleme iznin yok');
    const f = await saveUpload(req);
    if (f.isImage) return { url: f.url, bbcode: `[img]${f.url}[/img]`, isImage: true };
    return { url: f.url, isImage: false, filename: f.name, size: f.size,
      bbcode: `[url=${f.url}]📎 ${f.name} (${f.size >= 1048576 ? (f.size / 1048576).toFixed(1) + ' MB' : Math.max(1, Math.round(f.size / 1024)) + ' KB'})[/url]` };
  }


  // ---------- Üye listesi (memberlist.php) ----------
  if (M === 'GET' && p === '/api/members') {
    const q = lower(clean(url.searchParams.get('q'), 30));
    const sort = url.searchParams.get('sort') || 'regdate';
    let list = db.users.filter((u) => !q || lower(u.username).includes(q)).map((u) => publicUser(u, true));
    const cmp = { username: (a, b) => a.username.localeCompare(b.username, 'tr'), postnum: (a, b) => b.postnum - a.postnum,
      reputation: (a, b) => b.reputation - a.reputation, regdate: (a, b) => a.regdate - b.regdate }[sort] || ((a, b) => a.regdate - b.regdate);
    list.sort(cmp);
    const pg = pageOf(list, page);
    return { members: pg.items, page: pg.page, pages: pg.pages, total: list.length };
  }

  // ---------- Kullanıcı Kontrol Paneli (usercp.php) ----------
  if (M === 'POST' && p === '/api/ucp/profile') {
    const u = requireUser(req), b = await readBody(req);
    if (b.signature !== undefined) u.signature = clean(b.signature, 500);
    if (b.avatar !== undefined) {
      const a = clean(b.avatar, 300);
      if (a && !/^https?:\/\/\S+$/i.test(a)) fail(400, 'Avatar adresi http:// veya https:// ile başlamalı');
      u.avatar = a;
    }
    if (b.customTitle !== undefined) {
      const t = clean(b.customTitle, 40);
      if (t && !isMod(u) && rankOf(u).postnum < 50) fail(403, 'Özel unvan için en az 50 mesaj gerekir');
      u.customTitle = t;
    }
    if (b.profile && typeof b.profile === 'object') {
      const pr = b.profile;
      if (pr.website !== undefined) {
        const w = clean(pr.website, 200);
        if (w && !/^https?:\/\/\S+$/i.test(w)) fail(400, 'Web sitesi http:// veya https:// ile başlamalı');
        u.profile.website = w;
      }
      if (pr.birthday !== undefined) {
        const d = clean(pr.birthday, 10);
        if (d && !(/^\d{4}-\d{2}-\d{2}$/.test(d) && !isNaN(Date.parse(d)) && Date.parse(d) < now())) fail(400, 'Doğum tarihi YYYY-AA-GG biçiminde olmalı');
        u.profile.birthday = d;
      }
      if (pr.location !== undefined) u.profile.location = clean(pr.location, 60);
      if (pr.bio !== undefined) u.profile.bio = clean(pr.bio, 1000);
    }
    save();
    return publicUser(u, true);
  }

  // Avatar yükleme (dosya)
  if (M === 'POST' && p === '/api/ucp/avatar') {
    const u = requireUser(req);
    u.avatar = await saveImage(req); save();
    return publicUser(u, true);
  }

  // Şifre değiştirme: diğer oturumlar kapanır
  if (M === 'POST' && p === '/api/ucp/password') {
    const u = requireUser(req), b = await readBody(req);
    const cur = String(b.current || ''), next = String(b.password || '');
    if (!crypto.timingSafeEqual(Buffer.from(hashPw(cur, u.salt), 'hex'), Buffer.from(u.hash, 'hex'))) fail(403, 'Mevcut şifre yanlış');
    if (next.length < 6) fail(400, 'Yeni şifre en az 6 karakter olmalı');
    u.salt = crypto.randomBytes(8).toString('hex'); u.hash = hashPw(next, u.salt);
    const mine = (req.headers.authorization || '').replace(/^Bearer /, '');
    for (const k of Object.keys(db.sessions)) if (db.sessions[k] === u.uid && k !== mine) delete db.sessions[k];
    save();
    return { ok: true };
  }

  // Kullanıcı adı değiştirme (şifre onayı, NAME_CHANGE_DAYS günde bir)
  if (M === 'POST' && p === '/api/ucp/username') {
    const u = requireUser(req), b = await readBody(req);
    if (!crypto.timingSafeEqual(Buffer.from(hashPw(String(b.password || ''), u.salt), 'hex'), Buffer.from(u.hash, 'hex'))) fail(403, 'Şifre yanlış');
    const name = clean(b.username, 20);
    if (!/^[\p{L}\p{N}_.-]{3,20}$/u.test(name)) fail(400, 'Kullanıcı adı 3-20 karakter; harf, rakam, _ . - olabilir');
    if (db.users.some((x) => x.uid !== u.uid && sameName(x.username, name))) fail(409, 'Bu kullanıcı adı alınmış');
    const last = u.nameChangedAt || 0;
    if (!isMod(u) && now() - last < nameChangeDays() * 864e5) fail(429, `Kullanıcı adını ${nameChangeDays()} günde bir değiştirebilirsin`);
    const old = u.username;
    u.username = name; u.nameChangedAt = now();
    (u.nameHistory = u.nameHistory || []).push({ name: old, until: now() });
    for (const x of db.posts) if (x.uid === u.uid) x.username = name;
    for (const x of db.threads) if (x.uid === u.uid) x.username = name;
    save();
    return publicUser(u, true);
  }

  // Tercihler + görünmezlik
  if (M === 'POST' && p === '/api/ucp/prefs') {
    const u = requireUser(req), b = await readBody(req);
    const allowed = [10, 15, 20, 25, 30, 50];
    if (b.ppp !== undefined) { if (!allowed.includes(Number(b.ppp))) fail(400, 'Geçersiz sayfa boyutu'); u.prefs.ppp = Number(b.ppp); }
    if (b.tpp !== undefined) { if (!allowed.includes(Number(b.tpp))) fail(400, 'Geçersiz sayfa boyutu'); u.prefs.tpp = Number(b.tpp); }
    if (b.invisible !== undefined) u.invisible = !!b.invisible;
    save();
    return { prefs: u.prefs, invisible: u.invisible };
  }

  // Arkadaş ve engel listeleri
  if (M === 'GET' && p === '/api/ucp/lists') {
    const u = requireUser(req);
    const map = (ids) => ids.map(userById).filter(Boolean).map((x) => publicUser(x, true));
    return { buddies: map(u.buddies), ignored: map(u.ignored), prefs: u.prefs, invisible: u.invisible, emailVerified: u.emailVerified, email: u.email || '' };
  }
  if (M === 'POST' && (m = p.match(/^\/api\/user\/(\d+)\/(buddy|ignore)$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    if (t.uid === u.uid) fail(400, 'Kendini ekleyemezsin');
    const key = m[2] === 'buddy' ? 'buddies' : 'ignored';
    const other = key === 'buddies' ? 'ignored' : 'buddies';
    u[key] = u[key].filter((x) => x !== t.uid);
    if (b.on !== false) { u[key].push(t.uid); u[other] = u[other].filter((x) => x !== t.uid); }
    save();
    return { buddies: u.buddies, ignored: u.ignored };
  }

  // Üyenin mesajları / konuları
  if (M === 'GET' && (m = p.match(/^\/api\/user\/(\d+)\/(posts|threads)$/))) {
    const t = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    const viewer = currentUser(req);
    let results;
    if (m[2] === 'threads') {
      results = db.threads.filter((x) => x.uid === t.uid && canSee(viewer, x.fid)).sort((a, b) => b.dateline - a.dateline).map((x) => {
        const first = postsOf(x.tid)[0] || { message: '', pid: 0 };
        return { tid: x.tid, pid: first.pid, subject: x.subject, fid: x.fid, forumName: forumName(x.fid), uid: t.uid, username: t.username,
          dateline: x.dateline, snippet: first.message.replace(/\[[^\]]*\]/g, '').slice(0, 160) };
      });
    } else {
      const visT = new Set(db.threads.filter((x) => canSee(viewer, x.fid)).map((x) => x.tid));
      results = db.posts.filter((x) => x.uid === t.uid && visT.has(x.tid)).sort((a, b) => b.dateline - a.dateline).map((x) => {
        const th = db.threads.find((y) => y.tid === x.tid) || {};
        return { tid: x.tid, pid: x.pid, subject: th.subject || '', fid: th.fid || 0, forumName: forumName(th.fid), uid: t.uid,
          username: t.username, dateline: x.dateline, snippet: x.message.replace(/\[[^\]]*\]/g, '').slice(0, 160) };
      });
    }
    const pg = pageOf(results, page);
    return { query: t.username, results: pg.items, page: pg.page, pages: pg.pages, total: results.length };
  }

  // ---------- E-posta: doğrulama ve şifre sıfırlama ----------
  if (M === 'POST' && p === '/api/verify/send') {
    const u = requireUser(req), b = await readBody(req);
    if (!mailer.enabled()) fail(503, 'Bu sunucuda e-posta ayarlı değil');
    if (b.email !== undefined) {
      const e = clean(b.email, 120);
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(e)) fail(400, 'Geçersiz e-posta adresi');
      if (db.users.some((x) => x.uid !== u.uid && lower(x.email || '') === lower(e))) fail(409, 'Bu e-posta başka bir hesapta kayıtlı');
      u.email = e; u.emailVerified = false;
    }
    if (!u.email) fail(400, 'Önce e-posta adresini gir');
    if ((u.verifySentAt || 0) > now() - 60000) fail(429, 'Bir dakika sonra tekrar dene');
    u.verifyCode = makeCode(); u.verifySentAt = now(); u.verifyTries = 0; save();
    await mailOrFail(u.email, `${boardName()} - e-posta doğrulama kodu`,
      `Merhaba ${u.username},\n\nE-posta doğrulama kodun: ${u.verifyCode}\n\nBu kodu uygulamada KP → Hesap bölümüne gir.`);
    return { ok: true, email: u.email };
  }
  if (M === 'POST' && p === '/api/verify') {
    const u = requireUser(req), b = await readBody(req);
    if (!u.verifyCode) fail(400, 'Önce kod iste');
    if ((u.verifyTries = (u.verifyTries || 0) + 1) > 5) { u.verifyCode = null; save(); fail(429, 'Çok fazla hatalı deneme, yeni kod iste'); }
    if (String(b.code || '').trim() !== u.verifyCode) { save(); fail(400, 'Kod yanlış'); }
    u.emailVerified = true; u.verifyCode = null; save();
    return { ok: true };
  }
  if (M === 'POST' && p === '/api/lostpw') {
    const b = await readBody(req);
    if (!mailer.enabled()) fail(503, 'Bu sunucuda e-posta ayarlı değil; şifre sıfırlamak için yöneticine başvur');
    const key = 'lost:' + clientIp(req); checkLoginLock(key);
    const q = clean(b.username || b.email, 120);
    const u = db.users.find((x) => sameName(x.username, q) || (x.email && lower(x.email) === lower(q)));
    // Hesabın var olup olmadığını belli etme
    if (u && u.email && (u.resetSentAt || 0) < now() - 60000) {
      u.resetCode = makeCode(); u.resetSentAt = now(); u.resetTries = 0; save();
      await mailOrFail(u.email, `${boardName()} - şifre sıfırlama kodu`,
        `Merhaba ${u.username},\n\nŞifre sıfırlama kodun: ${u.resetCode}\n\nBu kod 30 dakika geçerlidir. Bu isteği sen yapmadıysan bu e-postayı yok say.`);
    }
    return { ok: true, message: 'Bu kullanıcıya kayıtlı bir e-posta varsa sıfırlama kodu gönderildi.' };
  }
  if (M === 'POST' && p === '/api/resetpw') {
    const b = await readBody(req);
    const key = 'reset:' + clientIp(req); checkLoginLock(key);
    const u = findByName(b.username);
    const valid = u && u.resetCode && (u.resetSentAt || 0) > now() - 30 * 60000 && String(b.code || '').trim() === u.resetCode;
    if (!valid) {
      loginFailed(key);
      if (u && u.resetCode && (u.resetTries = (u.resetTries || 0) + 1) >= 5) u.resetCode = null;
      save();
      fail(400, 'Kod yanlış veya süresi dolmuş');
    }
    if (String(b.password || '').length < 6) fail(400, 'Yeni şifre en az 6 karakter olmalı');
    u.salt = crypto.randomBytes(8).toString('hex'); u.hash = hashPw(String(b.password), u.salt);
    u.resetCode = null;
    for (const k of Object.keys(db.sessions)) if (db.sessions[k] === u.uid) delete db.sessions[k];
    u.lastactive = now();
    return newSession(u);
  }


  // ---------- İtibar (reputation.php) ----------
  if (M === 'POST' && (m = p.match(/^\/api\/user\/(\d+)\/rep$/))) {
    const u = requireUser(req), b = await readBody(req);
    const target = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    if (target.uid === u.uid) fail(400, 'Kendine itibar veremezsin');
    requirePerm(u, 'canGiveRep', 0, 'İtibar verme iznin yok');
    const value = Number(b.value) > 0 ? 1 : Number(b.value) < 0 ? -1 : 0;
    db.reputation = db.reputation.filter((x) => !(x.uid === target.uid && x.adduid === u.uid));
    if (value !== 0) db.reputation.push({ uid: target.uid, adduid: u.uid, value, comment: clean(b.comment, 200), dateline: now() });
    save();
    return { reputation: repOf(target.uid), given: value };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/user\/(\d+)\/rep$/))) {
    const target = userById(Number(m[1])) || fail(404, 'Üye bulunamadı');
    const me = currentUser(req);
    const list = db.reputation.filter((x) => x.uid === target.uid).sort((a, b) => b.dateline - a.dateline)
      .map((x) => ({ value: x.value, comment: x.comment, dateline: x.dateline, from: publicUser(userById(x.adduid)) }));
    const mine = me ? (db.reputation.find((x) => x.uid === target.uid && x.adduid === me.uid) || {}).value || 0 : 0;
    return { reputation: repOf(target.uid), mine, list: list.slice(0, 50) };
  }

  // ---------- Özel Mesajlar (private.php) ----------
  // Klasörler: 1 Gelen Kutusu, 2 Gönderilmiş, 3 Taslaklar, 4 Çöp Kutusu, 5+ üyenin kendi klasörleri
  const PM_FOLDERS = { 1: 'Gelen Kutusu', 2: 'Gönderilmiş', 3: 'Taslaklar', 4: 'Çöp Kutusu' };
  const pmFolders = (u) => [...Object.entries(PM_FOLDERS).map(([id, name]) => ({ id: Number(id), name, custom: false })),
    ...u.pmFolders.map((f) => ({ id: f.id, name: f.name, custom: true }))];
  const pmUnread = (u) => db.pms.filter((x) => x.uid === u.uid && !x.read && x.folder !== 2 && x.folder !== 3 && x.folder !== 4).length;
  const pmOut = (x, full) => {
    const toids = x.toids || [x.toid];
    const o = { pmid: x.pmid, folder: x.folder, subject: filterText(x.subject), dateline: x.dateline, read: !!x.read,
      from: publicUser(userById(x.fromid)), to: publicUser(userById(toids[0])), recipients: toids.map((id) => publicUser(userById(id))).filter(Boolean),
      receipt: !!x.receipt };
    if (x.folder === 2 && x.receipt) o.readBy = (x.readBy || []).map((r) => ({ uid: r.uid, username: (userById(r.uid) || {}).username || '?', readAt: r.readAt }));
    if (x.folder === 3) o.draftTo = x.draftTo || '';
    if (full) o.message = filterText(x.message);
    return o;
  };
  const myPm = (u, id) => db.pms.find((y) => y.pmid === Number(id) && y.uid === u.uid) || fail(404, 'Mesaj bulunamadı');

  if (M === 'GET' && p === '/api/pm') {
    const u = requireUser(req);
    const fq = url.searchParams.get('folder');
    const folder = fq === 'sent' ? 2 : (Number(fq) || 1);
    if (!pmFolders(u).some((f) => f.id === folder)) fail(404, 'Klasör bulunamadı');
    const list = db.pms.filter((x) => x.uid === u.uid && x.folder === folder).sort((a, b) => b.dateline - a.dateline);
    const pg = pageOf(list, page);
    return { folder, messages: pg.items.map((x) => pmOut(x, false)), page: pg.page, pages: pg.pages, unread: pmUnread(u),
      folders: pmFolders(u).map((f) => ({ ...f, count: db.pms.filter((x) => x.uid === u.uid && x.folder === f.id).length,
        unread: db.pms.filter((x) => x.uid === u.uid && x.folder === f.id && !x.read).length })) };
  }

  // Klasör yönetimi: { create: ad } | { rename: id, name } | { delete: id } (içindekiler Gelen Kutusu'na taşınır)
  if (p === '/api/pm/folders') {
    const u = requireUser(req);
    if (M === 'POST') {
      const b = await readBody(req);
      const nameOk = (n) => { const v = clean(n, 30); if (v.length < 1) fail(400, 'Klasör adı boş olamaz');
        if (pmFolders(u).some((f) => lower(f.name) === lower(v))) fail(409, 'Bu adda bir klasör zaten var'); return v; };
      if (b.create !== undefined) {
        if (u.pmFolders.length >= 20) fail(400, 'En fazla 20 klasör açabilirsin');
        const id = Math.max(4, ...u.pmFolders.map((f) => f.id)) + 1;
        u.pmFolders.push({ id, name: nameOk(b.create) });
      } else if (b.rename !== undefined) {
        const f = u.pmFolders.find((x) => x.id === Number(b.rename)) || fail(400, 'Hazır klasörlerin adı değiştirilemez');
        f.name = nameOk(b.name);
      } else if (b.delete !== undefined) {
        const id = Number(b.delete);
        if (!u.pmFolders.some((x) => x.id === id)) fail(400, 'Hazır klasörler silinemez');
        u.pmFolders = u.pmFolders.filter((x) => x.id !== id);
        for (const x of db.pms) if (x.uid === u.uid && x.folder === id) x.folder = 1;
      } else fail(400, 'Geçersiz işlem');
      save();
    }
    return { folders: pmFolders(u) };
  }

  if (M === 'POST' && p === '/api/pm/trash/empty') {
    const u = requireUser(req);
    const before = db.pms.length;
    db.pms = db.pms.filter((x) => !(x.uid === u.uid && x.folder === 4));
    save();
    return { ok: true, count: before - db.pms.length };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/pm\/(\d+)$/))) {
    const u = requireUser(req);
    const x = myPm(u, m[1]);
    if (!x.read) {
      x.read = 1; x.readAt = now();
      // Okundu bilgisi: gönderen istediyse onun "Gönderilmiş" kopyasına işlenir
      if (x.receipt && x.sentId) {
        const sent = db.pms.find((y) => y.pmid === x.sentId);
        if (sent) { sent.readBy = sent.readBy || []; if (!sent.readBy.some((r) => r.uid === u.uid)) sent.readBy.push({ uid: u.uid, readAt: x.readAt }); }
      }
      save();
    }
    return pmOut(x, true);
  }

  const parseRecipients = (u, raw) => {
    const names = (Array.isArray(raw) ? raw : String(raw || '').split(/[,;]/)).map((v) => clean(v, 30)).filter(Boolean);
    if (!names.length) fail(400, 'Alıcı yaz');
    const out = [];
    for (const n of names) {
      const to = db.users.find((x) => sameName(x.username, n)) || fail(404, `Alıcı bulunamadı: ${n}`);
      if (to.uid === u.uid) fail(400, 'Kendine mesaj gönderemezsin');
      if (to.ignored.includes(u.uid)) fail(403, `${to.username} senden özel mesaj almıyor`);
      if (!out.includes(to)) out.push(to);
    }
    if (out.length > 5) fail(400, 'En fazla 5 alıcıya aynı anda gönderebilirsin');
    return out;
  };

  if (M === 'POST' && p === '/api/pm/send') {
    const u = requirePoster(req), b = await readBody(req);
    requirePerm(u, 'canPm', 0, 'Özel mesaj gönderme iznin yok');
    const tos = parseRecipients(u, b.to);
    const subject = clean(b.subject, 120) || '[Konusuz]', message = clean(b.message, 10000);
    if (message.length < 1) fail(400, 'Mesaj boş olamaz');
    floodCheck(u);
    markPosted(u);
    const t = now(), receipt = !!b.receipt;
    const sent = { pmid: db.next.pmid++, uid: u.uid, folder: 2, fromid: u.uid, toid: tos[0].uid, toids: tos.map((x) => x.uid), subject, message,
      dateline: t, read: 1, receipt, readBy: [] };
    for (const to of tos) db.pms.push({ pmid: db.next.pmid++, uid: to.uid, folder: 1, fromid: u.uid, toid: to.uid, toids: sent.toids,
      subject, message, dateline: t, read: 0, receipt, sentId: b.saveCopy === false ? 0 : sent.pmid });
    if (b.saveCopy !== false) db.pms.push(sent);
    if (b.draftId) db.pms = db.pms.filter((x) => !(x.pmid === Number(b.draftId) && x.uid === u.uid && x.folder === 3));
    save();
    return pmOut(sent, true);
  }

  // ÖM taslağı kaydet / güncelle (Taslaklar klasörü)
  if (M === 'POST' && p === '/api/pm/draft') {
    const u = requireUser(req), b = await readBody(req);
    const message = clean(b.message, 10000), subject = clean(b.subject, 120);
    if (!message && !subject) fail(400, 'Boş taslak kaydedilmez');
    let d = b.pmid ? db.pms.find((x) => x.pmid === Number(b.pmid) && x.uid === u.uid && x.folder === 3) : null;
    if (!d) {
      if (db.pms.filter((x) => x.uid === u.uid && x.folder === 3).length >= 50) fail(400, 'En fazla 50 taslak saklanır');
      d = { pmid: db.next.pmid++, uid: u.uid, folder: 3, fromid: u.uid, toid: 0, toids: [], read: 1 };
      db.pms.push(d);
    }
    Object.assign(d, { subject: subject || '[Konusuz]', message, draftTo: clean(Array.isArray(b.to) ? b.to.join(', ') : b.to, 200), dateline: now(),
      receipt: !!b.receipt });
    save();
    return pmOut(d, true);
  }

  if (M === 'POST' && (m = p.match(/^\/api\/pm\/(\d+)\/move$/))) {
    const u = requireUser(req), b = await readBody(req);
    const x = myPm(u, m[1]);
    const to = Number(b.folder);
    if (!pmFolders(u).some((f) => f.id === to)) fail(404, 'Klasör bulunamadı');
    if (to === 3 || x.folder === 3) fail(400, 'Taslaklar klasörüne taşınamaz');
    x.folder = to; save();
    return pmOut(x, false);
  }

  // Sil: önce Çöp Kutusu'na, çöp kutusundaysa (ya da taslaksa) kalıcı olarak
  if (M === 'POST' && (m = p.match(/^\/api\/pm\/(\d+)\/delete$/))) {
    const u = requireUser(req);
    const x = myPm(u, m[1]);
    if (x.folder === 4 || x.folder === 3) db.pms = db.pms.filter((y) => y !== x);
    else { x.prevFolder = x.folder; x.folder = 4; x.read = 1; }
    save();
    return { ok: true, trashed: x.folder === 4 && db.pms.includes(x) };
  }

  if (M === 'POST' && p === '/api/register') {
    if (!db.settings.registration) fail(403, 'Şu an yeni üye alınmıyor');
    const b = await readBody(req);
    const key = 'reg:' + clientIp(req); checkLoginLock(key);
    const username = clean(b.username, 20), password = String(b.password || ''), email = clean(b.email, 120);
    if (!/^[\p{L}\p{N}_.-]{3,20}$/u.test(username)) fail(400, 'Kullanıcı adı 3-20 karakter; harf, rakam, _ . - olabilir');
    if (password.length < 6) fail(400, 'Şifre en az 6 karakter olmalı');
    try { checkCaptcha(b.captchaId, b.captchaAnswer); } catch (e) { loginFailed(key); throw e; }
    if (db.users.some((u) => sameName(u.username, username))) fail(409, 'Bu kullanıcı adı alınmış');
    const needMail = mailer.enabled() && requireEmailVerify();
    if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) fail(400, 'Geçersiz e-posta adresi');
    if (needMail && !email) fail(400, 'E-posta adresi gerekli');
    if (email && db.users.some((u) => lower(u.email || '') === lower(email))) fail(409, 'Bu e-posta başka bir hesapta kayıtlı');
    const salt = crypto.randomBytes(8).toString('hex');
    const u = { uid: db.next.uid++, username, email, salt, hash: hashPw(password, salt), usergroup: 2, regdate: now(), lastactive: now(),
      avatar: '', signature: '', profile: { location: '', birthday: '', website: '', bio: '' }, customTitle: '',
      buddies: [], ignored: [], invisible: false, prefs: { ppp: 20, tpp: 20 }, emailVerified: !needMail, pmFolders: [], banned: null };
    db.users.push(u);
    if (needMail) {
      u.verifyCode = makeCode(); u.verifySentAt = now();
      mailer.sendMail(email, `${boardName()} - e-posta doğrulama kodu`,
        `Merhaba ${username},\n\nHoş geldin! E-posta doğrulama kodun: ${u.verifyCode}\n\nBu kodu uygulamada KP → Hesap bölümüne gir.`).catch(() => {});
    }
    return newSession(u);
  }

  if (M === 'POST' && p === '/api/login') {
    const b = await readBody(req);
    const key = 'login:' + lower(clean(b.username, 20)) + '@' + clientIp(req);
    checkLoginLock(key);
    const u = db.users.find((x) => sameName(x.username, clean(b.username, 20)));
    const ok = u && crypto.timingSafeEqual(Buffer.from(hashPw(String(b.password || ''), u.salt), 'hex'), Buffer.from(u.hash, 'hex'));
    if (!ok) { loginFailed(key); fail(401, 'Kullanıcı adı veya şifre hatalı'); }
    loginFails.delete(key);
    if (isBanned(u)) fail(403, banText(u.banned));
    u.lastactive = now();
    return newSession(u);
  }

  if (M === 'POST' && p === '/api/logout') {
    const mm = (req.headers.authorization || '').match(/^Bearer (.+)$/);
    if (mm) { delete db.sessions[mm[1]]; save(); }
    return { ok: true };
  }

  if (M === 'GET' && p === '/api/me') {
    const u = requireUser(req);
    return { ...publicUser(u, true), unreadPms: pmUnreadOf(u), warnPoints: warnLevel(u), warnPercent: warnLevel(u) * 100 / WARN_MAX };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/user\/(\d+)$/))) {
    return publicUser(userById(Number(m[1])) || fail(404, 'Üye bulunamadı'), true);
  }

  fail(404, 'Bulunamadı');
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x');
  try {
    if (req.method === 'OPTIONS') return send(res, 204, {});
    if (url.pathname.startsWith('/api/')) { const out = await api(req, url); try { track(req, url); } catch {} return send(res, 200, out); }
    if (url.pathname.startsWith('/uploads/files/')) {
      const stored = path.basename(url.pathname);
      const full = path.join(UPLOAD_DIR, 'files', stored);
      const ext = path.extname(stored).slice(1);
      if (!FILE_TYPES[ext] || !fs.existsSync(full)) return send(res, 404, { error: 'Bulunamadı' });
      const nice = ((db.files || {})[stored]) || stored;
      res.writeHead(200, { 'Content-Type': FILE_TYPES[ext][0], 'X-Content-Type-Options': 'nosniff',
        'Content-Disposition': `attachment; filename*=UTF-8''${encodeURIComponent(nice)}` });
      return fs.createReadStream(full).pipe(res);
    }
    if (url.pathname.startsWith('/uploads/')) {
      const name = path.basename(url.pathname);
      const full = path.join(UPLOAD_DIR, name);
      const ext = path.extname(name).slice(1);
      const types = { jpg: 'image/jpeg', png: 'image/png', gif: 'image/gif', webp: 'image/webp' };
      if (!types[ext] || !fs.existsSync(full)) return send(res, 404, { error: 'Bulunamadı' });
      res.writeHead(200, { 'Content-Type': types[ext], 'Cache-Control': 'public, max-age=31536000, immutable', 'X-Content-Type-Options': 'nosniff' });
      return fs.createReadStream(full).pipe(res);
    }
    const file = url.pathname === '/' ? 'index.html' : path.basename(url.pathname);
    const full = path.join(PUBLIC_DIR, file);
    if (fs.existsSync(full)) {
      res.writeHead(200, { 'Content-Type': file.endsWith('.html') ? 'text/html; charset=utf-8' : 'application/octet-stream' });
      return fs.createReadStream(full).pipe(res);
    }
    send(res, 404, { error: 'Bulunamadı' });
  } catch (e) {
    send(res, e.status || 500, { error: e.status ? e.message : 'Sunucu hatası' });
    if (!e.status) console.error(e);
  }
});

module.exports = { server, flush: () => { if (saveTimer) writeNow(); } };
if (require.main === module) server.listen(PORT, '0.0.0.0', () => {
  console.log(`\n  ${boardName()} çalışıyor 🚀\n`);
  console.log(`  Bu bilgisayar : http://localhost:${PORT}`);
  for (const list of Object.values(os.networkInterfaces())) {
    for (const i of list || []) if (i.family === 'IPv4' && !i.internal) console.log(`  Yerel ağ      : http://${i.address}:${PORT}   ← uygulamaya bunu gir`);
  }
  console.log('');
});
