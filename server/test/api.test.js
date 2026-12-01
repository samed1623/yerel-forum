// Sunucu API testleri:  cd server && node --test
// Her çalıştırmada geçici bir veri dosyasıyla temiz bir forum açar.
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const os = require('os');
const path = require('path');

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'yerelforum-'));
process.env.DATA_FILE = path.join(tmp, 'data.json');
process.env.UPLOAD_DIR = path.join(tmp, 'uploads');
process.env.ADMIN_PASSWORD = 'admin-test-123';
const { server, flush } = require('../server.js');

let base;
before(() => new Promise((r) => server.listen(0, '127.0.0.1', () => { base = `http://127.0.0.1:${server.address().port}`; r(); })));
after(() => { server.close(); flush(); fs.rmSync(tmp, { recursive: true, force: true }); });

async function call(method, p, { token, body, raw, type } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body) headers['Content-Type'] = 'application/json';
  if (raw) headers['Content-Type'] = type;
  const res = await fetch(base + p, { method, headers, body: raw || (body ? JSON.stringify(body) : undefined) });
  return { status: res.status, data: await res.json() };
}
const ok = async (...a) => { const r = await call(...a); assert.ok(r.status < 300, `${a[0]} ${a[1]} → ${r.status} ${JSON.stringify(r.data)}`); return r.data; };
const failsWith = async (code, ...a) => { const r = await call(...a); assert.equal(r.status, code, `${a[1]} → ${JSON.stringify(r.data)}`); return r.data; };

let admin, ali, veli;

test('kayıt ve giriş', async () => {
  admin = (await ok('POST', '/api/login', { body: { username: 'admin', password: 'admin-test-123' } })).token;
  ali = (await ok('POST', '/api/register', { body: { username: 'ali', password: '123456' } })).token;
  veli = (await ok('POST', '/api/register', { body: { username: 'veli', password: '123456' } })).token;
  await failsWith(409, 'POST', '/api/register', { body: { username: 'ALİ', password: '123456' } });
  await failsWith(409, 'POST', '/api/register', { body: { username: 'Ali', password: '123456' } });
  await failsWith(401, 'POST', '/api/login', { body: { username: 'ali', password: 'yanlis' } });
  const v2 = await ok('POST', '/api/login', { body: { username: 'VELI', password: '123456' } });
  assert.equal(v2.user.username, 'veli', 'Türkçe büyük harf (VELI) eşleşmeli');
});

test('forum dizini ve izinler', async () => {
  const idx = await ok('GET', '/api/index');
  assert.ok(idx.categories.length >= 2);
  await failsWith(401, 'POST', '/api/forum/3/newthread', { body: { subject: 'Misafir', message: 'olmamalı' } });
  await failsWith(404, 'GET', '/api/forum/1');   // kategori forum değildir
});

let tid;
test('anketli konu, oy, abonelik', async () => {
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: {
    subject: 'Hangi tema?', message: 'Oylayın :)', poll: { question: 'Tema seçimi', options: ['MyBB', 'Gece Asidi', ''], multiple: false } } });
  tid = t.tid;
  let d = await ok('GET', `/api/thread/${tid}`, { token: ali });
  assert.equal(d.poll.options.length, 2, 'boş seçenek atılmalı');
  assert.equal(d.thread.subscribed, true, 'konu sahibi otomatik abone');
  await failsWith(400, 'POST', `/api/forum/3/newthread`, { token: ali, body: { subject: 'Kötü anket', message: 'x x', poll: { question: 'Tek?', options: ['a'] } } });

  const p = await ok('POST', `/api/thread/${tid}/vote`, { token: veli, body: { options: [1, 0] } });
  assert.deepEqual(p.votes, [0, 1], 'tek seçimli ankette sadece ilk seçim sayılır');
  await failsWith(409, 'POST', `/api/thread/${tid}/vote`, { token: veli, body: { options: [0] } });
  await failsWith(401, 'POST', `/api/thread/${tid}/vote`, { body: { options: [0] } });

  await ok('POST', `/api/thread/${tid}/subscribe`, { token: veli, body: { on: true } });
  assert.equal((await ok('GET', '/api/subscriptions', { token: veli })).threads[0].tid, tid);
});

test('bildirimler: yanıt, alıntı, ÖM, itibar', async () => {
  const since = Date.now() - 1;
  await ok('POST', `/api/thread/${tid}/reply`, { token: veli, body: { message: '[quote="ali"]Oylayın[/quote]\nOyladım!' } });
  await ok('POST', '/api/pm/send', { token: veli, body: { to: 'ali', subject: 'Selam', message: 'nasılsın' } });
  await ok('POST', '/api/user/2/rep', { token: veli, body: { value: 1, comment: 'güzel anket' } });
  const n = await ok('GET', `/api/notifications?since=${since}`, { token: ali });
  const types = n.items.map((x) => x.type).sort();
  assert.deepEqual(types, ['pm', 'quote', 'rep', 'reply']);
  const own = await ok('GET', `/api/notifications?since=${since}`, { token: veli });
  assert.ok(!own.items.some((x) => x.type === 'reply'), 'kendi yanıtın bildirim olmamalı');
});

test('düzenleme / silme yetkileri ve moderasyon', async () => {
  const d = await ok('GET', `/api/thread/${tid}`, { token: ali });
  const first = d.posts[0];
  await failsWith(403, 'POST', `/api/post/${first.pid}/edit`, { token: veli, body: { message: 'ele geçirildi' } });
  await ok('POST', `/api/post/${first.pid}/edit`, { token: ali, body: { message: 'düzenlendi' } });
  await failsWith(403, 'POST', `/api/thread/${tid}/moderate`, { token: ali, body: { action: 'close' } });
  await ok('POST', `/api/thread/${tid}/moderate`, { token: admin, body: { action: 'close' } });
  await failsWith(403, 'POST', `/api/thread/${tid}/reply`, { token: veli, body: { message: 'kilitli mi?' } });
  await failsWith(403, 'POST', `/api/thread/${tid}/vote`, { token: admin, body: { options: [0] } });
});

test('resim yükleme', async () => {
  const png = Buffer.from('89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000d4944415478da63f8ffff3f0005fe02fea7d6a4c80000000049454e44ae426082', 'hex');
  const up = await ok('POST', '/api/upload', { token: ali, raw: png, type: 'image/png' });
  assert.match(up.bbcode, /^\[img\]http.*\.png\[\/img\]$/);
  const img = await fetch(up.url);
  assert.equal(img.headers.get('content-type'), 'image/png');
  // uygulamanın gönderdiği biçim: multipart "file"
  const fd = new FormData();
  fd.append('posthash', 'a'.repeat(32));
  fd.append('file', new Blob([png], { type: 'image/png' }), 'foto.png');
  const r2 = await fetch(base + '/api/upload', { method: 'POST', headers: { Authorization: `Bearer ${ali}` }, body: fd });
  assert.equal(r2.status, 200, await r2.clone().text());
  assert.match((await r2.json()).url, /\.png$/);
  await failsWith(415, 'POST', '/api/upload', { token: ali, raw: Buffer.from('<?php echo 1; ?>'.repeat(4)), type: 'image/png' });
  await failsWith(415, 'POST', '/api/upload', { token: ali, raw: Buffer.from('merhaba'.repeat(4)), type: 'text/html' });
  await failsWith(401, 'POST', '/api/upload', { raw: png, type: 'image/png' });
});

test('arama, üye listesi, profil', async () => {
  const s = await ok('GET', '/api/search?q=tema');
  assert.ok(s.results.some((r) => r.tid === tid));
  const m = await ok('GET', '/api/members?sort=reputation');
  assert.equal(m.members[0].username, 'ali');
  await ok('POST', '/api/ucp/profile', { token: ali, body: { signature: '[b]imza[/b]', avatar: 'https://ornek.com/a.png' } });
  await failsWith(400, 'POST', '/api/ucp/profile', { token: ali, body: { avatar: 'javascript:alert(1)' } });
});

test('konu silinince anket ve abonelikler de silinir', async () => {
  await ok('POST', `/api/thread/${tid}/moderate`, { token: admin, body: { action: 'delete' } });
  await failsWith(404, 'GET', `/api/thread/${tid}`);
  assert.equal((await ok('GET', '/api/subscriptions', { token: veli })).threads.length, 0);
});
