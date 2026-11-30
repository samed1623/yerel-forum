// Yerel Forum sunucusu — bağımlılık yok, sadece Node.js (18+) yeter.
// Çalıştır:  node server.js        (port değiştirmek için: PORT=8080 node server.js)
const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');

const PORT = Number(process.env.PORT) || 3000;
const FORUM_NAME = process.env.FORUM_NAME || 'Mahalle Forumu';
const DATA_FILE = path.join(__dirname, 'data.json');
const PUBLIC_DIR = path.join(__dirname, 'public');

// ---------- Veri ----------
function seed() {
  const now = Date.now();
  return {
    nextThreadId: 2,
    nextPostId: 2,
    categories: [
      { id: 1, name: 'Genel', emoji: '💬', color: '#C6F432' },
      { id: 2, name: 'Teknoloji', emoji: '🛠️', color: '#A78BFA' },
      { id: 3, name: 'Oyun', emoji: '🎮', color: '#FF7A6B' },
      { id: 4, name: 'Pazar', emoji: '🛒', color: '#5CC8FF' },
    ],
    threads: [
      {
        id: 1, categoryId: 1, title: 'Foruma hoş geldin! 👋', author: 'admin', createdAt: now,
        posts: [{ id: 1, author: 'admin', createdAt: now,
          body: 'Bu forum yerel ağında çalışıyor. Uygulamanın Ayarlar ekranından sunucu adresini girip bağlanabilirsin.' }],
      },
    ],
  };
}

let db;
try { db = JSON.parse(fs.readFileSync(DATA_FILE, 'utf8')); } catch { db = seed(); save(); }

function save() {
  const tmp = DATA_FILE + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(db, null, 2));
  fs.renameSync(tmp, DATA_FILE);
}

const summary = (t) => ({
  id: t.id, categoryId: t.categoryId, title: t.title, author: t.author, createdAt: t.createdAt,
  replyCount: t.posts.length - 1,
  lastActivity: t.posts[t.posts.length - 1].createdAt,
  preview: t.posts[0].body.slice(0, 140),
});

// ---------- Yardımcılar ----------
function send(res, status, data) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Headers': 'Content-Type',
    'Access-Control-Allow-Methods': 'GET,POST,OPTIONS',
  });
  res.end(JSON.stringify(data));
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0; const chunks = [];
    req.on('data', (c) => {
      size += c.length;
      if (size > 64 * 1024) { reject(new Error('İstek çok büyük')); req.destroy(); return; }
      chunks.push(c);
    });
    req.on('end', () => {
      try { resolve(JSON.parse(Buffer.concat(chunks).toString('utf8') || '{}')); }
      catch { reject(new Error('Geçersiz JSON')); }
    });
    req.on('error', reject);
  });
}

const clean = (v, max) => String(v ?? '').trim().slice(0, max);
const cleanAuthor = (v) => clean(v, 32) || 'Anonim';

// ---------- Rotalar ----------
async function handleApi(req, res, url) {
  const p = url.pathname;
  let m;

  if (req.method === 'GET' && p === '/api/info') {
    return send(res, 200, { name: FORUM_NAME, version: 1, threadCount: db.threads.length });
  }
  if (req.method === 'GET' && p === '/api/categories') {
    return send(res, 200, db.categories);
  }
  if (req.method === 'GET' && p === '/api/threads') {
    const cat = Number(url.searchParams.get('category')) || null;
    const list = db.threads
      .filter((t) => !cat || t.categoryId === cat)
      .map(summary)
      .sort((a, b) => b.lastActivity - a.lastActivity);
    return send(res, 200, list);
  }
  if (req.method === 'GET' && (m = p.match(/^\/api\/threads\/(\d+)$/))) {
    const t = db.threads.find((x) => x.id === Number(m[1]));
    if (!t) return send(res, 404, { error: 'Konu bulunamadı' });
    return send(res, 200, { thread: summary(t), posts: t.posts });
  }
  if (req.method === 'POST' && p === '/api/threads') {
    const b = await readBody(req);
    const title = clean(b.title, 120), body = clean(b.body, 5000);
    const categoryId = Number(b.categoryId);
    if (title.length < 3) return send(res, 400, { error: 'Başlık en az 3 karakter olmalı' });
    if (!body) return send(res, 400, { error: 'Mesaj boş olamaz' });
    if (!db.categories.some((c) => c.id === categoryId)) return send(res, 400, { error: 'Kategori geçersiz' });
    const now = Date.now(), author = cleanAuthor(b.author);
    const t = { id: db.nextThreadId++, categoryId, title, author, createdAt: now,
      posts: [{ id: db.nextPostId++, author, body, createdAt: now }] };
    db.threads.push(t); save();
    return send(res, 201, summary(t));
  }
  if (req.method === 'POST' && (m = p.match(/^\/api\/threads\/(\d+)\/posts$/))) {
    const t = db.threads.find((x) => x.id === Number(m[1]));
    if (!t) return send(res, 404, { error: 'Konu bulunamadı' });
    const b = await readBody(req);
    const body = clean(b.body, 5000);
    if (!body) return send(res, 400, { error: 'Mesaj boş olamaz' });
    const post = { id: db.nextPostId++, author: cleanAuthor(b.author), body, createdAt: Date.now() };
    t.posts.push(post); save();
    return send(res, 201, post);
  }
  return send(res, 404, { error: 'Bulunamadı' });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x');
  try {
    if (req.method === 'OPTIONS') return send(res, 204, {});
    if (url.pathname.startsWith('/api/')) return await handleApi(req, res, url);
    // Basit web arayüzü (tarayıcıdan da forum açılabilsin)
    const file = url.pathname === '/' ? 'index.html' : path.basename(url.pathname);
    const full = path.join(PUBLIC_DIR, file);
    if (fs.existsSync(full)) {
      const type = file.endsWith('.html') ? 'text/html; charset=utf-8' : 'application/octet-stream';
      res.writeHead(200, { 'Content-Type': type });
      return fs.createReadStream(full).pipe(res);
    }
    send(res, 404, { error: 'Bulunamadı' });
  } catch (e) {
    send(res, 400, { error: e.message || 'Hata' });
  }
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`\n  ${FORUM_NAME} çalışıyor 🚀\n`);
  console.log(`  Bu bilgisayar : http://localhost:${PORT}`);
  for (const list of Object.values(os.networkInterfaces())) {
    for (const i of list || []) {
      if (i.family === 'IPv4' && !i.internal) console.log(`  Yerel ağ      : http://${i.address}:${PORT}   ← uygulamaya bunu gir`);
    }
  }
  console.log('');
});
