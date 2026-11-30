// Yerel Forum sunucusu — MyBB veri yapısıyla (forum/alt forum, konu, mesaj, üye, rütbe).
// Bağımlılık yok, Node.js 18+ yeter.   Çalıştır: node server.js
// Ayarlar: PORT=3000  FORUM_NAME="Mahalle Forumu"
const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const crypto = require('crypto');

const PORT = Number(process.env.PORT) || 3000;
const FORUM_NAME = process.env.FORUM_NAME || 'Mahalle Forumu';
const DATA_FILE = path.join(__dirname, 'data.json');
const PUBLIC_DIR = path.join(__dirname, 'public');
const PER_PAGE = 20;
const ONLINE_MS = 15 * 60 * 1000;

// MyBB'deki gibi kullanıcı grupları ve mesaj sayısına göre rütbeler
const GROUPS = {
  2: { name: 'Üye', color: null },
  3: { name: 'Moderatör', color: '#1E9E4A' },
  4: { name: 'Yönetici', color: '#CC0000' },
};
const RANKS = [ // [en az mesaj, unvan, yıldız]
  [0, 'Yeni Üye', 1], [10, 'Üye', 2], [50, 'Aktif Üye', 3], [100, 'Kıdemli Üye', 4], [250, 'Efsane', 5],
];

// ---------- Veri ----------
const now = () => Date.now();
const hashPw = (pw, salt) => crypto.scryptSync(pw, salt, 32).toString('hex');

function seed() {
  const t = now(), H = 3600e3;
  const adminPw = crypto.randomBytes(6).toString('base64url');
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

function save() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    const tmp = DATA_FILE + '.tmp';
    fs.writeFileSync(tmp, JSON.stringify(db, null, 2));
    fs.renameSync(tmp, DATA_FILE);
  }, 200);
}

// ---------- Türetilmiş bilgiler (küçük forum için anlık hesap) ----------
const userById = (uid) => db.users.find((u) => u.uid === uid);
const postsOf = (tid) => db.posts.filter((p) => p.tid === tid);
const childForums = (fid) => db.forums.filter((f) => f.pid === fid).sort((a, b) => a.disporder - b.disporder);
const descendants = (fid) => childForums(fid).flatMap((f) => [f.fid, ...descendants(f.fid)]);

function rankOf(u) {
  const postnum = db.posts.filter((p) => p.uid === u.uid).length;
  let r = RANKS[0];
  for (const x of RANKS) if (postnum >= x[0]) r = x;
  const g = GROUPS[u.usergroup] || GROUPS[2];
  return { postnum, usertitle: u.usergroup !== 2 ? g.name : r[1], stars: u.usergroup === 4 ? 5 : r[2], group: g };
}

function publicUser(u, full = false) {
  if (!u) return null;
  const r = rankOf(u);
  const o = { uid: u.uid, username: u.username, usertitle: r.usertitle, stars: r.stars, postnum: r.postnum,
    regdate: u.regdate, groupName: r.group.name, groupColor: r.group.color, isMod: isMod(u) };
  if (full) {
    o.threadnum = db.threads.filter((t) => t.uid === u.uid).length;
    o.lastactive = u.lastactive;
    o.online = now() - (u.lastactive || 0) < ONLINE_MS;
  }
  return o;
}

function threadOut(t) {
  const ps = postsOf(t.tid);
  const last = ps[ps.length - 1] || {};
  return { tid: t.tid, fid: t.fid, subject: t.subject, uid: t.uid, username: t.username, dateline: t.dateline,
    replies: Math.max(0, ps.length - 1), views: t.views, sticky: !!t.sticky, closed: !!t.closed,
    lastpost: { uid: last.uid, username: last.username, dateline: last.dateline } };
}

function forumOut(f) {
  const fids = [f.fid, ...descendants(f.fid)];
  const threads = db.threads.filter((t) => fids.includes(t.fid));
  const tids = new Set(threads.map((t) => t.tid));
  const posts = db.posts.filter((p) => tids.has(p.tid));
  const last = posts.reduce((a, p) => (!a || p.dateline > a.dateline ? p : a), null);
  const lt = last && db.threads.find((t) => t.tid === last.tid);
  return { fid: f.fid, name: f.name, description: f.description, threads: threads.length, posts: posts.length,
    lastpost: last ? { tid: lt.tid, subject: lt.subject, uid: last.uid, username: last.username, dateline: last.dateline } : null,
    subforums: childForums(f.fid).map((s) => ({ fid: s.fid, name: s.name })) };
}

function breadcrumb(fid) {
  const out = []; let f = db.forums.find((x) => x.fid === fid);
  while (f) { out.unshift({ fid: f.fid, name: f.name }); f = db.forums.find((x) => x.fid === f.pid); }
  return out;
}

function pageOf(list, page) {
  const pages = Math.max(1, Math.ceil(list.length / PER_PAGE));
  const p = Math.min(Math.max(1, page || 1), pages);
  return { items: list.slice((p - 1) * PER_PAGE, p * PER_PAGE), page: p, pages };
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
  if (u) { u.lastactive = now(); save(); }
  return u || null;
}
const isMod = (u) => !!u && (u.usergroup === 3 || u.usergroup === 4);
const lower = (x) => String(x).toLocaleLowerCase('tr-TR');
const forumName = (fid) => (db.forums.find((f) => f.fid === fid) || {}).name || '';
const requireUser = (req) => currentUser(req) || fail(401, 'Bu işlem için giriş yapmalısın');
const clean = (v, max) => String(v ?? '').trim().slice(0, max);

function newSession(u) {
  const token = crypto.randomBytes(24).toString('hex');
  db.sessions[token] = u.uid; save();
  return { token, user: publicUser(u, true) };
}

// ---------- API ----------
async function api(req, url) {
  const p = url.pathname, M = req.method, page = Number(url.searchParams.get('page')) || 1;
  let m;

  if (M === 'GET' && p === '/api/info') return { name: FORUM_NAME, software: 'yerel-forum', version: 2, canRegister: true };

  if (M === 'GET' && p === '/api/index') {
    currentUser(req);
    const cats = childForums(0).filter((f) => f.type === 'c');
    const online = db.users.filter((u) => now() - (u.lastactive || 0) < ONLINE_MS).map((u) => publicUser(u));
    const newest = db.users.reduce((a, u) => (!a || u.regdate > a.regdate ? u : a), null);
    return {
      categories: cats.map((c) => ({ fid: c.fid, name: c.name, description: c.description, forums: childForums(c.fid).map(forumOut) })),
      stats: { members: db.users.length, threads: db.threads.length, posts: db.posts.length,
        newestMember: newest ? { uid: newest.uid, username: newest.username } : null },
      online,
      latest: db.threads.map(threadOut).sort((a, b) => b.lastpost.dateline - a.lastpost.dateline).slice(0, 5)
        .map((t) => ({ ...t, forumName: forumName(t.fid) })),
    };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/forum\/(\d+)$/))) {
    const f = db.forums.find((x) => x.fid === Number(m[1]) && x.type === 'f') || fail(404, 'Forum bulunamadı');
    const list = db.threads.filter((t) => t.fid === f.fid).map(threadOut)
      .sort((a, b) => (b.sticky - a.sticky) || (b.lastpost.dateline - a.lastpost.dateline));
    const pg = pageOf(list, page);
    return { forum: { fid: f.fid, name: f.name, description: f.description, breadcrumb: breadcrumb(f.fid) },
      subforums: childForums(f.fid).map(forumOut), threads: pg.items, page: pg.page, pages: pg.pages };
  }

  if (M === 'GET' && (m = p.match(/^\/api\/thread\/(\d+)$/))) {
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    const u = currentUser(req), mod = isMod(u);
    t.views++; save();
    const pg = pageOf(postsOf(t.tid), page);
    return { thread: { ...threadOut(t), breadcrumb: breadcrumb(t.fid), canModerate: mod, canReply: !!u && (!t.closed || mod) },
      posts: pg.items.map((x) => ({ ...x, author: publicUser(userById(x.uid)), canEdit: !!u && (u.uid === x.uid || mod) })),
      page: pg.page, pages: pg.pages };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/forum\/(\d+)\/newthread$/))) {
    const u = requireUser(req), b = await readBody(req);
    const f = db.forums.find((x) => x.fid === Number(m[1]) && x.type === 'f') || fail(404, 'Forum bulunamadı');
    const subject = clean(b.subject, 120), message = clean(b.message, 20000);
    if (subject.length < 3) fail(400, 'Konu başlığı en az 3 karakter olmalı');
    if (message.length < 2) fail(400, 'Mesaj çok kısa');
    const t = { tid: db.next.tid++, fid: f.fid, subject, uid: u.uid, username: u.username, dateline: now(), views: 0, sticky: 0, closed: 0 };
    db.threads.push(t);
    db.posts.push({ pid: db.next.pid++, tid: t.tid, uid: u.uid, username: u.username, dateline: t.dateline, message });
    save();
    return threadOut(t);
  }

  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/reply$/))) {
    const u = requireUser(req), b = await readBody(req);
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    if (t.closed && u.usergroup === 2) fail(403, 'Bu konu kilitli');
    const message = clean(b.message, 20000);
    if (message.length < 2) fail(400, 'Mesaj çok kısa');
    const post = { pid: db.next.pid++, tid: t.tid, uid: u.uid, username: u.username, dateline: now(), message };
    db.posts.push(post); save();
    return { ...post, author: publicUser(u) };
  }

  if (M === 'GET' && p === '/api/search') {
    const q = lower(clean(url.searchParams.get('q'), 100));
    if (q.length < 3) fail(400, 'Arama en az 3 karakter olmalı');
    const results = [];
    for (const t of [...db.threads].sort((a, b) => b.dateline - a.dateline)) {
      const ps = postsOf(t.tid);
      const hitPost = ps.find((x) => lower(x.message).includes(q));
      if (!lower(t.subject).includes(q) && !hitPost) continue;
      const x = hitPost || ps[0];
      const i = lower(x.message).indexOf(q);
      const snippet = (i > 40 ? '…' : '') + x.message.slice(Math.max(0, i - 40), Math.max(0, i - 40) + 160).replace(/\[[^\]]*\]/g, '');
      results.push({ tid: t.tid, pid: x.pid, subject: t.subject, fid: t.fid, forumName: forumName(t.fid),
        uid: x.uid, username: x.username, dateline: x.dateline, snippet });
      if (results.length >= 50) break;
    }
    return { query: q, results };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/post\/(\d+)\/(edit|delete)$/))) {
    const u = requireUser(req), b = await readBody(req);
    const post = db.posts.find((x) => x.pid === Number(m[1])) || fail(404, 'Mesaj bulunamadı');
    if (post.uid !== u.uid && !isMod(u)) fail(403, 'Bu mesajı değiştirme iznin yok');
    const t = db.threads.find((x) => x.tid === post.tid);
    if (m[2] === 'edit') {
      const message = clean(b.message, 20000);
      if (message.length < 2) fail(400, 'Mesaj çok kısa');
      post.message = message; post.editdateline = now(); post.edituser = u.username; save();
      return { ...post, author: publicUser(userById(post.uid)), canEdit: true };
    }
    const first = postsOf(t.tid)[0];
    if (first.pid === post.pid) {
      db.posts = db.posts.filter((x) => x.tid !== t.tid);
      db.threads = db.threads.filter((x) => x.tid !== t.tid);
      save();
      return { deletedThread: true, tid: t.tid, fid: t.fid };
    }
    db.posts = db.posts.filter((x) => x.pid !== post.pid); save();
    return { deletedThread: false, tid: t.tid, fid: t.fid };
  }

  if (M === 'POST' && (m = p.match(/^\/api\/thread\/(\d+)\/moderate$/))) {
    const u = requireUser(req), b = await readBody(req);
    if (!isMod(u)) fail(403, 'Bu işlem için moderatör olmalısın');
    const t = db.threads.find((x) => x.tid === Number(m[1])) || fail(404, 'Konu bulunamadı');
    switch (b.action) {
      case 'stick': t.sticky = 1; break;
      case 'unstick': t.sticky = 0; break;
      case 'close': t.closed = 1; break;
      case 'open': t.closed = 0; break;
      case 'delete':
        db.posts = db.posts.filter((x) => x.tid !== t.tid);
        db.threads = db.threads.filter((x) => x.tid !== t.tid);
        save();
        return { deleted: true, fid: t.fid };
      default: fail(400, 'Geçersiz işlem');
    }
    save();
    return { deleted: false, ...threadOut(t) };
  }

  if (M === 'POST' && p === '/api/register') {
    const b = await readBody(req);
    const username = clean(b.username, 20), password = String(b.password || '');
    if (!/^[\p{L}\p{N}_.-]{3,20}$/u.test(username)) fail(400, 'Kullanıcı adı 3-20 karakter; harf, rakam, _ . - olabilir');
    if (password.length < 6) fail(400, 'Şifre en az 6 karakter olmalı');
    if (db.users.some((u) => u.username.toLowerCase() === username.toLowerCase())) fail(409, 'Bu kullanıcı adı alınmış');
    const salt = crypto.randomBytes(8).toString('hex');
    const u = { uid: db.next.uid++, username, email: clean(b.email, 120), salt, hash: hashPw(password, salt), usergroup: 2, regdate: now(), lastactive: now() };
    db.users.push(u);
    return newSession(u);
  }

  if (M === 'POST' && p === '/api/login') {
    const b = await readBody(req);
    const u = db.users.find((x) => x.username.toLowerCase() === clean(b.username, 20).toLowerCase());
    const ok = u && crypto.timingSafeEqual(Buffer.from(hashPw(String(b.password || ''), u.salt), 'hex'), Buffer.from(u.hash, 'hex'));
    if (!ok) fail(401, 'Kullanıcı adı veya şifre hatalı');
    u.lastactive = now();
    return newSession(u);
  }

  if (M === 'POST' && p === '/api/logout') {
    const mm = (req.headers.authorization || '').match(/^Bearer (.+)$/);
    if (mm) { delete db.sessions[mm[1]]; save(); }
    return { ok: true };
  }

  if (M === 'GET' && p === '/api/me') return publicUser(requireUser(req), true);

  if (M === 'GET' && (m = p.match(/^\/api\/user\/(\d+)$/))) {
    return publicUser(userById(Number(m[1])) || fail(404, 'Üye bulunamadı'), true);
  }

  fail(404, 'Bulunamadı');
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x');
  try {
    if (req.method === 'OPTIONS') return send(res, 204, {});
    if (url.pathname.startsWith('/api/')) return send(res, 200, await api(req, url));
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

server.listen(PORT, '0.0.0.0', () => {
  console.log(`\n  ${FORUM_NAME} çalışıyor 🚀\n`);
  console.log(`  Bu bilgisayar : http://localhost:${PORT}`);
  for (const list of Object.values(os.networkInterfaces())) {
    for (const i of list || []) if (i.family === 'IPv4' && !i.internal) console.log(`  Yerel ağ      : http://${i.address}:${PORT}   ← uygulamaya bunu gir`);
  }
  console.log('');
});
