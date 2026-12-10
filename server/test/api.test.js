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
process.env.FLOOD_SECONDS = '0';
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

/** Güvenlik sorusunu çözüp kayıt olur */
async function register(username, password = '123456', extra = {}) {
  const c = await ok('GET', '/api/captcha');
  const [a, b] = c.question.match(/\d+/g).map(Number);
  return call('POST', '/api/register', { body: { username, password, captchaId: c.id, captchaAnswer: a + b, ...extra } });
}
const reg = async (...a) => { const r = await register(...a); assert.equal(r.status, 200, JSON.stringify(r.data)); return r.data; };

test('kayıt ve giriş', async () => {
  admin = (await ok('POST', '/api/login', { body: { username: 'admin', password: 'admin-test-123' } })).token;
  ali = (await reg('ali')).token;
  veli = (await reg('veli')).token;
  assert.equal((await register('ALİ')).status, 409);
  assert.equal((await register('Ali')).status, 409);
  // güvenlik sorusu yanlış / eksik
  const c = await ok('GET', '/api/captcha');
  await failsWith(400, 'POST', '/api/register', { body: { username: 'bot1', password: '123456', captchaId: c.id, captchaAnswer: 999 } });
  await failsWith(400, 'POST', '/api/register', { body: { username: 'bot2', password: '123456' } });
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

// ===================== PARTİ 1: hesap ve güvenlik =====================

test('şifre denemesi kilidi (5 hatalı → 429)', async () => {
  await reg('kilit');
  for (let i = 0; i < 5; i++) await failsWith(401, 'POST', '/api/login', { body: { username: 'kilit', password: 'yanlis' + i } });
  await failsWith(429, 'POST', '/api/login', { body: { username: 'kilit', password: '123456' } });
});

test('flood koruması', async () => {
  process.env.FLOOD_SECONDS = '30';
  const t = (await reg('hizli')).token;
  await ok('POST', '/api/forum/3/newthread', { token: t, body: { subject: 'İlk konu', message: 'merhaba' } });
  await failsWith(429, 'POST', '/api/forum/3/newthread', { token: t, body: { subject: 'İkinci konu', message: 'tekrar' } });
  await ok('POST', '/api/forum/3/newthread', { token: admin, body: { subject: 'Yönetici beklemez', message: 'x x' } });
  await ok('POST', '/api/forum/3/newthread', { token: admin, body: { subject: 'Yönetici beklemez 2', message: 'x x' } });
  process.env.FLOOD_SECONDS = '0';
});

test('şifre değiştirme diğer oturumları kapatır', async () => {
  const a1 = (await reg('sifreci', 'eski123')).token;
  const a2 = (await ok('POST', '/api/login', { body: { username: 'sifreci', password: 'eski123' } })).token;
  await failsWith(403, 'POST', '/api/ucp/password', { token: a1, body: { current: 'yanlis', password: 'yeni123' } });
  await failsWith(400, 'POST', '/api/ucp/password', { token: a1, body: { current: 'eski123', password: '123' } });
  await ok('POST', '/api/ucp/password', { token: a1, body: { current: 'eski123', password: 'yeni123' } });
  await ok('GET', '/api/me', { token: a1 });
  await failsWith(401, 'GET', '/api/me', { token: a2 });
  await ok('POST', '/api/login', { body: { username: 'sifreci', password: 'yeni123' } });
});

test('profil alanları, özel unvan, avatar yükleme', async () => {
  const t = (await reg('profilci')).token;
  const u = await ok('POST', '/api/ucp/profile', { token: t, body: { profile: { location: 'İstanbul', birthday: '2000-05-17', website: 'https://ornek.com', bio: 'Merhaba' } } });
  assert.equal(u.profile.location, 'İstanbul');
  await failsWith(400, 'POST', '/api/ucp/profile', { token: t, body: { profile: { birthday: '17.05.2000' } } });
  await failsWith(400, 'POST', '/api/ucp/profile', { token: t, body: { profile: { website: 'javascript:alert(1)' } } });
  await failsWith(403, 'POST', '/api/ucp/profile', { token: t, body: { customTitle: 'Efsane' } });
  const a = await ok('POST', '/api/ucp/profile', { token: admin, body: { customTitle: 'Kurucu' } });
  assert.equal(a.usertitle, 'Kurucu');
  const png = Buffer.from('89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000d4944415478da63f8ffff3f0005fe02fea7d6a4c80000000049454e44ae426082', 'hex');
  const fd = new FormData();
  fd.append('file', new Blob([png], { type: 'image/png' }), 'avatar.png');
  const r = await fetch(base + '/api/ucp/avatar', { method: 'POST', headers: { Authorization: `Bearer ${t}` }, body: fd });
  assert.equal(r.status, 200);
  assert.match((await r.json()).avatar, /\/uploads\/.*\.png$/);
});

test('arkadaş / engel listesi: engellenen ÖM gönderemez, mesajları işaretlenir', async () => {
  const x = await reg('engelleyen'), y = await reg('engellenen');
  await ok('POST', `/api/user/${y.user.uid}/buddy`, { token: x.token, body: { on: true } });
  let l = await ok('GET', '/api/ucp/lists', { token: x.token });
  assert.equal(l.buddies[0].username, 'engellenen');
  await ok('POST', `/api/user/${y.user.uid}/ignore`, { token: x.token, body: { on: true } });
  l = await ok('GET', '/api/ucp/lists', { token: x.token });
  assert.equal(l.buddies.length, 0, 'engellenince arkadaş listesinden çıkar');
  assert.equal(l.ignored[0].username, 'engellenen');
  await failsWith(403, 'POST', '/api/pm/send', { token: y.token, body: { to: 'engelleyen', message: 'selam' } });
  const th = await ok('POST', '/api/forum/3/newthread', { token: y.token, body: { subject: 'Engel testi', message: 'görünmemeli' } });
  const d = await ok('GET', `/api/thread/${th.tid}`, { token: x.token });
  assert.equal(d.posts[0].ignored, true);
});

test('görünmez mod ve sayfa boyutu tercihi', async () => {
  const g = await reg('gizli');
  await ok('POST', '/api/ucp/prefs', { token: g.token, body: { invisible: true, ppp: 10 } });
  const idx = await ok('GET', '/api/index', { token: ali });
  assert.ok(!idx.online.some((u) => u.username === 'gizli'), 'görünmez üye listede görünmemeli');
  const prof = await ok('GET', `/api/user/${g.user.uid}`);
  assert.equal(prof.online, false);
  await failsWith(400, 'POST', '/api/ucp/prefs', { token: g.token, body: { ppp: 7 } });
  const th = await ok('POST', '/api/forum/3/newthread', { token: g.token, body: { subject: 'Sayfa testi', message: 'ilk' } });
  for (let i = 0; i < 12; i++) await ok('POST', `/api/thread/${th.tid}/reply`, { token: g.token, body: { message: 'yanıt ' + i } });
  const d = await ok('GET', `/api/thread/${th.tid}`, { token: g.token });
  assert.equal(d.posts.length, 10); assert.equal(d.pages, 2);
});

test('kullanıcı adı değiştirme', async () => {
  const k = await reg('eskiad');
  await ok('POST', '/api/forum/3/newthread', { token: k.token, body: { subject: 'Ad testi', message: 'mesaj' } });
  await failsWith(403, 'POST', '/api/ucp/username', { token: k.token, body: { username: 'yeniad', password: 'yanlis' } });
  await failsWith(409, 'POST', '/api/ucp/username', { token: k.token, body: { username: 'ALI', password: '123456' } });
  const u = await ok('POST', '/api/ucp/username', { token: k.token, body: { username: 'yeniad', password: '123456' } });
  assert.equal(u.username, 'yeniad');
  const posts = await ok('GET', `/api/user/${k.user.uid}/posts`);
  assert.equal(posts.results[0].username, 'yeniad', 'eski mesajlar yeni adla görünmeli');
  await failsWith(429, 'POST', '/api/ucp/username', { token: k.token, body: { username: 'ucuncuad', password: '123456' } });
  const th = await ok('GET', `/api/user/${k.user.uid}/threads`);
  assert.equal(th.results[0].subject, 'Ad testi');
});

test('e-posta yoksa sıfırlama 503 der', async () => {
  await failsWith(503, 'POST', '/api/lostpw', { body: { username: 'ali' } });
  const i = await ok('GET', '/api/info');
  assert.equal(i.email, false);
});

test('SMTP ile e-posta doğrulama ve şifre sıfırlama (sahte posta sunucusu)', async () => {
  // Sahte SMTP sunucusu: gelen e-postaları yakalar
  const net = require('net');
  const inbox = [];
  const smtp = net.createServer((sock) => {
    let data = false, msg = '', auth = 0;
    sock.write('220 sahte ESMTP\r\n');
    sock.on('data', (d) => {
      for (const line of d.toString().split('\r\n')) {
        if (data) {
          if (line === '.') { data = false; inbox.push(msg); msg = ''; sock.write('250 tamam\r\n'); } else msg += line + '\n';
          continue;
        }
        if (!line) continue;
        if (/^EHLO/i.test(line)) sock.write('250-sahte\r\n250 AUTH LOGIN\r\n');
        else if (/^AUTH LOGIN/i.test(line)) sock.write('334 VXNlcm5hbWU6\r\n');
        else if (/^DATA/i.test(line)) { data = true; sock.write('354 devam\r\n'); }
        else if (/^QUIT/i.test(line)) { sock.write('221 bay\r\n'); sock.end(); }
        else if (/^(MAIL|RCPT)/i.test(line)) sock.write('250 ok\r\n');
        else sock.write(++auth === 1 ? '334 UGFzc3dvcmQ6\r\n' : '235 ok\r\n');
      }
    });
  });
  await new Promise((r) => smtp.listen(0, '127.0.0.1', r));
  Object.assign(process.env, { SMTP_HOST: '127.0.0.1', SMTP_PORT: String(smtp.address().port), SMTP_SECURE: '0',
    SMTP_USER: 'u', SMTP_PASS: 'p', SMTP_FROM: 'forum@ornek.com', REQUIRE_EMAIL_VERIFY: '1' });
  const codeIn = (i) => {
    const raw = inbox[i].split('\n\n').slice(1).join('').replace(/\s/g, '');
    return Buffer.from(raw, 'base64').toString().match(/\d{6}/)[0];
  };
  try {
    assert.equal((await ok('GET', '/api/info')).requireEmail, true);
    assert.equal((await register('mailsiz')).status, 400, 'e-posta zorunlu');
    const m = await reg('mailli', 'abc123', { email: 'mailli@ornek.com' });
    await new Promise((r) => setTimeout(r, 300));
    assert.equal(inbox.length, 1, 'doğrulama e-postası gitmeli');
    await failsWith(403, 'POST', '/api/forum/3/newthread', { token: m.token, body: { subject: 'Doğrulamadan', message: 'olmaz' } });
    await failsWith(400, 'POST', '/api/verify', { token: m.token, body: { code: '000000' } });
    await ok('POST', '/api/verify', { token: m.token, body: { code: codeIn(0) } });
    await ok('POST', '/api/forum/3/newthread', { token: m.token, body: { subject: 'Doğruladım', message: 'artık yazabilirim' } });

    // Şifremi unuttum
    await ok('POST', '/api/lostpw', { body: { username: 'mailli' } });
    assert.equal(inbox.length, 2);
    await failsWith(400, 'POST', '/api/resetpw', { body: { username: 'mailli', code: '111111', password: 'yeni999' } });
    const s2 = await ok('POST', '/api/resetpw', { body: { username: 'mailli', code: codeIn(1), password: 'yeni999' } });
    assert.ok(s2.token);
    await failsWith(401, 'GET', '/api/me', { token: m.token });   // eski oturum kapandı
    await ok('POST', '/api/login', { body: { username: 'mailli', password: 'yeni999' } });
    // olmayan kullanıcı: hesap var mı yok mu belli edilmez
    assert.equal((await ok('POST', '/api/lostpw', { body: { username: 'hayalet' } })).ok, true);
  } finally {
    for (const k of ['SMTP_HOST', 'SMTP_PORT', 'SMTP_SECURE', 'SMTP_USER', 'SMTP_PASS', 'SMTP_FROM', 'REQUIRE_EMAIL_VERIFY']) delete process.env[k];
    smtp.close();
  }
});

// ===================== PARTİ 2: konu ve mesaj =====================

test('ön ek, ikon ve ön ek değiştirme izni', async () => {
  const pf = await ok('GET', '/api/prefixes?fid=3');
  assert.ok(pf.prefixes.some((x) => x.name === 'Soru'));
  assert.ok(!pf.prefixes.some((x) => x.name === 'Duyuru'), 'Duyuru ön eki sadece Duyurular forumunda');
  await failsWith(400, 'POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Ön ek', message: 'x x', prefix: 4 } });
  await failsWith(400, 'POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'İkon', message: 'x x', icon: 99 } });
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Soru konusu', message: 'yardım', prefix: 1, icon: 2 } });
  assert.equal(t.prefix.name, 'Soru'); assert.equal(t.icon, 2);
  await failsWith(403, 'POST', `/api/thread/${t.tid}/prefix`, { token: veli, body: { prefix: 2 } });
  assert.equal((await ok('POST', `/api/thread/${t.tid}/prefix`, { token: ali, body: { prefix: 2 } })).prefix.name, 'Çözüldü');
  const f = await ok('GET', '/api/forum/3?prefix=2');
  assert.ok(f.threads.every((x) => x.prefix && x.prefix.id === 2) && f.threads.length >= 1);
});

test('konu puanlama', async () => {
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Puanla beni', message: 'x x' } });
  await failsWith(403, 'POST', `/api/thread/${t.tid}/rate`, { token: ali, body: { rating: 5 } });
  await failsWith(400, 'POST', `/api/thread/${t.tid}/rate`, { token: veli, body: { rating: 6 } });
  await ok('POST', `/api/thread/${t.tid}/rate`, { token: veli, body: { rating: 4 } });
  await failsWith(409, 'POST', `/api/thread/${t.tid}/rate`, { token: veli, body: { rating: 1 } });
  const r = await ok('POST', `/api/thread/${t.tid}/rate`, { token: admin, body: { rating: 5 } });
  assert.equal(r.rating, 4.5); assert.equal(r.numratings, 2);
  assert.equal((await ok('GET', `/api/thread/${t.tid}`, { token: veli })).thread.myRating, 4);
});

test('taslaklar: kaydet, güncelle, yayınlayınca silinir', async () => {
  const d = await ok('POST', '/api/drafts', { token: ali, body: { type: 'thread', fid: 3, subject: 'Taslak', message: 'yarım' } });
  await ok('POST', '/api/drafts', { token: ali, body: { did: d.did, type: 'thread', fid: 3, subject: 'Taslak 2', message: 'daha uzun' } });
  let list = await ok('GET', '/api/drafts', { token: ali });
  assert.equal(list.drafts.length, 1); assert.equal(list.drafts[0].subject, 'Taslak 2');
  assert.equal((await ok('GET', '/api/drafts', { token: veli })).drafts.length, 0, 'başkasının taslağı görünmez');
  await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Taslak 2', message: 'daha uzun', draftId: d.did } });
  list = await ok('GET', '/api/drafts', { token: ali });
  assert.equal(list.drafts.length, 0);
  const r = await ok('POST', '/api/drafts', { token: ali, body: { type: 'reply', tid: tid || 1, message: 'yanıt taslağı' } }).catch(() => null);
  if (r) await ok('POST', `/api/drafts/${r.did}/delete`, { token: ali });
});

test('düzenleme nedeni ve geçmişi', async () => {
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Geçmiş', message: 'ilk hali' } });
  const d = await ok('GET', `/api/thread/${t.tid}`, { token: ali });
  const pid = d.posts[0].pid;
  await ok('POST', `/api/post/${pid}/edit`, { token: ali, body: { message: 'ikinci hali', reason: 'yazım hatası' } });
  await ok('POST', `/api/post/${pid}/edit`, { token: ali, body: { message: 'üçüncü hali' } });
  const h = await ok('GET', `/api/post/${pid}/history`, { token: ali });
  assert.deepEqual(h.history.map((x) => x.message), ['ikinci hali', 'ilk hali']);
  assert.equal(h.history[0].reason, 'yazım hatası');
  await failsWith(403, 'GET', `/api/post/${pid}/history`, { token: veli });
  await ok('GET', `/api/post/${pid}/history`, { token: admin });
  const after = await ok('GET', `/api/thread/${t.tid}`, { token: ali });
  assert.equal(after.posts[0].hasHistory, true);
});

test('okunmamış takibi, ilk okunmamışa git, yeni/bugün listeleri, okundu say', async () => {
  const o = await reg('okuyucu');
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Okunacak konu', message: 'bir' } });
  let f = await ok('GET', '/api/forum/3', { token: o.token });
  assert.equal(f.threads.find((x) => x.tid === t.tid).unread, true);
  assert.ok((await ok('GET', '/api/latest?mode=new', { token: o.token })).threads.some((x) => x.tid === t.tid));
  await ok('GET', `/api/thread/${t.tid}`, { token: o.token });
  f = await ok('GET', '/api/forum/3', { token: o.token });
  assert.equal(f.threads.find((x) => x.tid === t.tid).unread, false, 'okununca okunmamış olmaktan çıkar');
  await new Promise((r) => setTimeout(r, 5));
  const r2 = await ok('POST', `/api/thread/${t.tid}/reply`, { token: veli, body: { message: 'iki' } });
  await ok('POST', `/api/thread/${t.tid}/reply`, { token: veli, body: { message: 'üç' } });
  const d = await ok('GET', `/api/thread/${t.tid}?goto=unread`, { token: o.token });
  assert.equal(d.focusPid, r2.pid, 'ilk okunmamış mesaja gitmeli');
  assert.ok((await ok('GET', '/api/latest?mode=today')).threads.some((x) => x.tid === t.tid));
  await failsWith(401, 'GET', '/api/latest?mode=new');
  await ok('POST', `/api/thread/${t.tid}/reply`, { token: veli, body: { message: 'dört' } });
  await ok('POST', '/api/markread', { token: o.token, body: {} });
  assert.equal((await ok('GET', '/api/latest?mode=new', { token: o.token })).total, 0, 'tümü okundu sayılmalı');
  const idx = await ok('GET', '/api/index', { token: o.token });
  assert.ok(idx.icons.length === 10);
});

test('dosya ekleri: pdf/zip/txt kabul, sahte ve yasaklı reddedilir', async () => {
  const up = async (name, bytes, type) => {
    const fd = new FormData();
    fd.append('file', new Blob([bytes], { type }), name);
    const r = await fetch(base + '/api/upload', { method: 'POST', headers: { Authorization: `Bearer ${ali}` }, body: fd });
    return { status: r.status, data: await r.json() };
  };
  const pdf = await up('belge.pdf', Buffer.from('%PDF-1.4\n%test\n'), 'application/pdf');
  assert.equal(pdf.status, 200, JSON.stringify(pdf.data));
  assert.match(pdf.data.bbcode, /^\[url=http.*\]📎 belge\.pdf \(1 KB\)\[\/url\]$/);
  const dl = await fetch(pdf.data.url);
  assert.match(dl.headers.get('content-disposition'), /belge\.pdf/);
  assert.equal((await up('not.txt', Buffer.from('merhaba dünya'), 'text/plain')).status, 200);
  assert.equal((await up('arsiv.zip', Buffer.from('504b030414000000', 'hex'), 'application/zip')).status, 200);
  assert.equal((await up('sahte.pdf', Buffer.from('<html>kötü</html>'), 'application/pdf')).status, 415);
  assert.equal((await up('virus.exe', Buffer.from('MZ....'), 'application/octet-stream')).status, 415);
  assert.equal((await up('kod.php', Buffer.from('<?php ?>'), 'text/plain')).status, 415);
});

test('mesaj bildirme (rapor)', async () => {
  const t = await ok('POST', '/api/forum/3/newthread', { token: veli, body: { subject: 'Spam konusu', message: 'reklam reklam' } });
  const pid = (await ok('GET', `/api/thread/${t.tid}`)).posts[0].pid;
  await failsWith(400, 'POST', `/api/post/${pid}/report`, { token: veli, body: { reason: 'kendim' } });
  await failsWith(400, 'POST', `/api/post/${pid}/report`, { token: ali, body: { reason: '' } });
  await ok('POST', `/api/post/${pid}/report`, { token: ali, body: { reason: 'Reklam yapıyor' } });
  await failsWith(409, 'POST', `/api/post/${pid}/report`, { token: ali, body: { reason: 'tekrar' } });
  const d = await ok('GET', `/api/thread/${t.tid}`, { token: ali });
  assert.equal(d.posts[0].reported, true);
});

test('gelişmiş arama: yazar, forum, sadece başlık, tarih', async () => {
  await ok('POST', '/api/forum/6/newthread', { token: veli, body: { subject: 'Kotlin coroutine sorusu', message: 'launch mı async mi?' } });
  await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Sohbet', message: 'coroutine konuşalım' } });
  let r = await ok('GET', '/api/search?q=coroutine&author=veli');
  assert.ok(r.results.length >= 1 && r.results.every((x) => x.username === 'veli'));
  r = await ok('GET', '/api/search?q=coroutine&fid=5');            // Donanım & Yazılım + alt forumu Android
  assert.ok(r.results.every((x) => [5, 6].includes(x.fid)) && r.results.length >= 1);
  r = await ok('GET', '/api/search?q=coroutine&titles=1');
  assert.ok(r.results.every((x) => x.subject.toLowerCase().includes('coroutine')));
  r = await ok('GET', '/api/search?author=veli&days=1');
  assert.ok(r.results.length >= 1);
  await failsWith(404, 'GET', '/api/search?author=hayalet');
  await failsWith(400, 'GET', '/api/search?q=ab');
});

test('kelime filtresi: sadece yönetici, joker, kelime sınırı', async () => {
  await failsWith(403, 'POST', '/api/admin/badwords', { token: ali, body: { find: 'salak' } });
  await ok('POST', '/api/admin/badwords', { token: admin, body: { find: 'salak' } });
  await ok('POST', '/api/admin/badwords', { token: admin, body: { find: 'aptal*', replace: '[sansür]' } });
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Salak başlık', message: 'sen salak mısın? aptallık etme. salakça değil, salamura.' } });
  const d = await ok('GET', `/api/thread/${t.tid}`);
  assert.equal(d.thread.subject, '**** başlık');
  assert.equal(d.posts[0].message, 'sen **** mısın? [sansür] etme. salakça değil, salamura.');
  const list = (await ok('GET', '/api/admin/badwords', { token: admin })).badwords;
  for (const w of list) await ok('POST', '/api/admin/badwords', { token: admin, body: { delete: w.id } });
});

// ---------- Parti 3 ----------
test('ÖM: çoklu alıcı, okundu bilgisi, klasörler, taşıma, çöp kutusu, taslak', async () => {
  const ayse = (await reg('ayse')).token;
  const s = await ok('POST', '/api/pm/send', { token: ali, body: { to: 'veli, AYSE', subject: 'Toplantı', message: 'Yarın 10da', receipt: true } });
  assert.equal(s.recipients.length, 2);
  assert.deepEqual(s.readBy, []);
  await failsWith(404, 'POST', '/api/pm/send', { token: ali, body: { to: 'veli, hayalet', message: 'x' } });
  for (const n of ['pm1', 'pm2', 'pm3', 'pm4', 'pm5', 'pm6']) await reg(n);
  await failsWith(400, 'POST', '/api/pm/send', { token: ali, body: { to: 'pm1,pm2,pm3,pm4,pm5,pm6', message: 'x' } });
  let inbox = await ok('GET', '/api/pm', { token: veli });
  const msg = inbox.messages.find((x) => x.subject === 'Toplantı');
  assert.ok(msg && !msg.read && msg.receipt);
  assert.ok(inbox.unread >= 1);
  assert.ok(inbox.folders.some((f) => f.id === 4 && f.name === 'Çöp Kutusu'));
  await ok('GET', `/api/pm/${msg.pmid}`, { token: veli });
  let sent = await ok('GET', '/api/pm?folder=2', { token: ali });
  let sm = sent.messages.find((x) => x.subject === 'Toplantı');
  assert.equal(sm.readBy.length, 1); assert.equal(sm.readBy[0].username, 'veli');
  await ok('GET', '/api/pm?folder=1', { token: ayse }).then(async (r) => ok('GET', `/api/pm/${r.messages[0].pmid}`, { token: ayse }));
  sm = (await ok('GET', '/api/pm?folder=2', { token: ali })).messages.find((x) => x.subject === 'Toplantı');
  assert.equal(sm.readBy.length, 2);
  // klasörler
  const f = (await ok('POST', '/api/pm/folders', { token: veli, body: { create: 'İş' } })).folders.find((x) => x.name === 'İş');
  assert.ok(f.id >= 5 && f.custom);
  await failsWith(409, 'POST', '/api/pm/folders', { token: veli, body: { create: 'iş' } });
  await failsWith(400, 'POST', '/api/pm/folders', { token: veli, body: { delete: 1 } });
  await ok('POST', `/api/pm/${msg.pmid}/move`, { token: veli, body: { folder: f.id } });
  assert.equal((await ok('GET', `/api/pm?folder=${f.id}`, { token: veli })).messages.length, 1);
  await ok('POST', '/api/pm/folders', { token: veli, body: { rename: f.id, name: 'İşler' } });
  await ok('POST', '/api/pm/folders', { token: veli, body: { delete: f.id } });
  assert.ok((await ok('GET', '/api/pm', { token: veli })).messages.some((x) => x.pmid === msg.pmid), 'silinen klasörün mesajı gelen kutusuna döner');
  // çöp kutusu: ilk silme taşır, ikinci kalıcı
  const d1 = await ok('POST', `/api/pm/${msg.pmid}/delete`, { token: veli });
  assert.equal(d1.trashed, true);
  assert.equal((await ok('GET', '/api/pm?folder=4', { token: veli })).messages.length, 1);
  await ok('POST', '/api/pm/trash/empty', { token: veli });
  await failsWith(404, 'GET', `/api/pm/${msg.pmid}`, { token: veli });
  // taslak
  const dr = await ok('POST', '/api/pm/draft', { token: ali, body: { to: 'veli', subject: 'Taslak', message: 'yarım' } });
  assert.equal(dr.folder, 3); assert.equal(dr.draftTo, 'veli');
  await ok('POST', '/api/pm/draft', { token: ali, body: { pmid: dr.pmid, to: 'veli', subject: 'Taslak', message: 'bitti' } });
  assert.equal((await ok('GET', '/api/pm?folder=3', { token: ali })).messages.length, 1);
  await failsWith(400, 'POST', `/api/pm/${dr.pmid}/move`, { token: ali, body: { folder: 1 } });
  await ok('POST', '/api/pm/send', { token: ali, body: { to: 'veli', subject: 'Taslak', message: 'bitti', draftId: dr.pmid } });
  assert.equal((await ok('GET', '/api/pm?folder=3', { token: ali })).messages.length, 0, 'gönderilen taslak silinir');
});

test('moderasyon: taşı, birleştir, böl, toplu işlem, kayıtlar', async () => {
  const a = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Birinci konu', message: 'A1' } });
  await ok('POST', `/api/thread/${a.tid}/reply`, { token: veli, body: { message: 'A2' } });
  const b = await ok('POST', '/api/forum/3/newthread', { token: veli, body: { subject: 'İkinci konu', message: 'B1' } });
  await failsWith(403, 'POST', `/api/thread/${a.tid}/moderate`, { token: ali, body: { action: 'move', fid: 5 } });
  await ok('POST', `/api/thread/${a.tid}/moderate`, { token: admin, body: { action: 'move', fid: 5 } });
  assert.equal((await ok('GET', `/api/thread/${a.tid}`)).thread.fid, 5);
  await failsWith(400, 'POST', `/api/thread/${a.tid}/moderate`, { token: admin, body: { action: 'move', fid: 1 } });   // kategori
  // birleştir: B → A (bağlantı ile)
  const mg = await ok('POST', `/api/thread/${b.tid}/moderate`, { token: admin, body: { action: 'merge', into: `http://x/showthread.php?tid=${a.tid}` } });
  assert.equal(mg.mergedInto, a.tid);
  await failsWith(404, 'GET', `/api/thread/${b.tid}`);
  let d = await ok('GET', `/api/thread/${a.tid}`);
  assert.deepEqual(d.posts.map((x) => x.message), ['A1', 'A2', 'B1'], 'tarih sırasıyla birleşmeli');
  // böl: A2 ve B1 yeni konuya
  await failsWith(400, 'POST', `/api/thread/${a.tid}/split`, { token: admin, body: { pids: d.posts.map((x) => x.pid), subject: 'Hepsi' } });
  const sp = await ok('POST', `/api/thread/${a.tid}/split`, { token: admin, body: { pids: [d.posts[1].pid, d.posts[2].pid], subject: 'Bölünen konu', fid: 3 } });
  assert.equal(sp.replies, 1); assert.equal(sp.fid, 3); assert.equal(sp.username, 'veli');
  assert.equal((await ok('GET', `/api/thread/${a.tid}`)).posts.length, 1);
  // toplu: sabitle + kilitle + taşı
  await ok('POST', '/api/moderate/bulk', { token: admin, body: { tids: [a.tid, sp.tid], action: 'close' } });
  const r = await ok('POST', '/api/moderate/bulk', { token: admin, body: { tids: [a.tid, sp.tid], action: 'move', fid: 6 } });
  assert.equal(r.count, 2);
  const f6 = await ok('GET', '/api/forum/6');
  assert.ok(f6.threads.filter((t) => [a.tid, sp.tid].includes(t.tid)).every((t) => t.closed));
  await failsWith(403, 'POST', '/api/moderate/bulk', { token: ali, body: { tids: [a.tid], action: 'open' } });
  const cp = await ok('GET', '/api/modcp', { token: admin });
  const acts = cp.log.map((x) => x.action);
  for (const x of ['Konu taşındı', 'Konular birleştirildi', 'Konu bölündü', 'Konu kilitlendi']) assert.ok(acts.includes(x), x);
  await failsWith(403, 'GET', '/api/modcp', { token: ali });
});

test('silinenler: geri al ve kalıcı sil; raporu kapat', async () => {
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Silinecek konu', message: 'ilk', poll: { question: 'Soru mu?', options: ['E', 'H'] } } });
  const rp = await ok('POST', `/api/thread/${t.tid}/reply`, { token: veli, body: { message: 'kötü cevap' } });
  await ok('POST', `/api/post/${rp.pid}/report`, { token: ali, body: { reason: 'hakaret var' } });
  await ok('POST', `/api/post/${rp.pid}/delete`, { token: admin, body: { reason: 'kural ihlali' } });
  assert.equal((await ok('GET', `/api/thread/${t.tid}`)).posts.length, 1);
  let cp = await ok('GET', '/api/modcp', { token: admin });
  const px = cp.trash.find((x) => x.kind === 'post' && x.tid === t.tid);
  assert.equal(px.reason, 'kural ihlali'); assert.equal(px.by, 'admin');
  const rep = cp.reports.find((x) => x.pid === rp.pid);
  assert.equal(rep.exists, false);
  await ok('POST', `/api/modcp/trash/${px.id}/restore`, { token: admin });
  assert.equal((await ok('GET', `/api/thread/${t.tid}`)).posts.length, 2);
  await ok('POST', `/api/reports/${rep.rid}/close`, { token: admin });
  assert.ok(!(await ok('GET', '/api/modcp', { token: admin })).reports.some((x) => x.rid === rep.rid));
  // konu sil → geri al (anketiyle) → tekrar sil → kalıcı sil
  await ok('POST', `/api/thread/${t.tid}/moderate`, { token: admin, body: { action: 'delete' } });
  await failsWith(404, 'GET', `/api/thread/${t.tid}`);
  cp = await ok('GET', '/api/modcp', { token: admin });
  let tx = cp.trash.find((x) => x.kind === 'thread' && x.tid === t.tid);
  assert.equal(tx.posts, 2);
  await failsWith(403, 'POST', `/api/modcp/trash/${tx.id}/restore`, { token: ali });
  await ok('POST', `/api/modcp/trash/${tx.id}/restore`, { token: admin });
  const back = await ok('GET', `/api/thread/${t.tid}`);
  assert.equal(back.posts.length, 2); assert.equal(back.poll.options.length, 2);
  await ok('POST', `/api/post/${back.posts[0].pid}/delete`, { token: ali });   // sahibi ilk mesajı silerse konu gider
  tx = (await ok('GET', '/api/modcp', { token: admin })).trash.find((x) => x.kind === 'thread' && x.tid === t.tid);
  await ok('POST', `/api/modcp/trash/${tx.id}/purge`, { token: admin });
  assert.ok(!(await ok('GET', '/api/modcp', { token: admin })).trash.some((x) => x.tid === t.tid));
});

test('onay kuyruğu: forum ayarı ve uyarı seviyesi', async () => {
  await failsWith(403, 'POST', '/api/admin/forums/3/settings', { token: ali, body: { modposts: true } });
  await ok('POST', '/api/admin/forums/3/settings', { token: admin, body: { modthreads: true } });
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Onay bekleyen konu', message: 'bekliyorum' } });
  assert.equal(t.pending, true);
  await failsWith(404, 'GET', `/api/thread/${t.tid}`);
  assert.ok(!(await ok('GET', '/api/forum/3')).threads.some((x) => x.tid === t.tid));
  const own = await ok('POST', '/api/forum/3/newthread', { token: admin, body: { subject: 'Moderatör konusu', message: 'direkt' } });
  assert.ok(!own.pending, 'moderatör onaya düşmez');
  let cp = await ok('GET', '/api/modcp', { token: admin });
  const q = cp.queue.find((x) => x.tid === t.tid);
  assert.equal(q.kind, 'thread'); assert.equal(q.author.username, 'ali');
  await ok('POST', `/api/modcp/queue/${q.id}/approve`, { token: admin });
  assert.equal((await ok('GET', `/api/thread/${t.tid}`)).posts.length, 1);
  await ok('POST', '/api/admin/forums/3/settings', { token: admin, body: { modthreads: false, modposts: true } });
  const r = await ok('POST', `/api/thread/${t.tid}/reply`, { token: veli, body: { message: 'onaysız cevap' } });
  assert.equal(r.pending, true);
  cp = await ok('GET', '/api/modcp', { token: admin });
  const q2 = cp.queue.find((x) => x.kind === 'post' && x.tid === t.tid);
  await ok('POST', `/api/modcp/queue/${q2.id}/delete`, { token: admin });
  assert.equal((await ok('GET', `/api/thread/${t.tid}`)).posts.length, 1);
  assert.ok((await ok('GET', '/api/modcp', { token: admin })).trash.some((x) => x.reason === 'Onaylanmadı'));
  await ok('POST', '/api/admin/forums/3/settings', { token: admin, body: { modposts: false } });
});

test('uyarı ve yasaklama', async () => {
  const kotu = await reg('kotu');
  const uid = kotu.user.uid;
  await failsWith(403, 'POST', `/api/user/${uid}/warn`, { token: ali, body: { points: 2, reason: 'spam' } });
  await failsWith(400, 'POST', `/api/user/${uid}/warn`, { token: admin, body: { points: 11, reason: 'spam' } });
  await failsWith(400, 'POST', '/api/user/1/warn', { token: admin, body: { points: 1, reason: 'kendime' } });
  const w1 = await ok('POST', `/api/user/${uid}/warn`, { token: admin, body: { points: 5, reason: 'küfür', days: 30 } });
  assert.equal(w1.percent, 50);
  // %50 → mesajları onaya düşer
  const t = await ok('POST', '/api/forum/3/newthread', { token: kotu.token, body: { subject: 'Uyarılı üye konusu', message: 'deneme' } });
  assert.equal(t.pending, true);
  // uyarı ÖM ile bildirilir, kendisi görebilir, başkası göremez
  assert.ok((await ok('GET', '/api/pm', { token: kotu.token })).messages.some((x) => x.subject === 'Bir uyarı aldın'));
  const mine = await ok('GET', `/api/user/${uid}/warnings`, { token: kotu.token });
  assert.equal(mine.points, 5); assert.equal(mine.warnings[0].by.username, 'admin');
  await failsWith(403, 'GET', `/api/user/${uid}/warnings`, { token: veli });
  assert.equal((await ok('GET', '/api/me', { token: kotu.token })).warnPercent, 50);
  // geri al
  await ok('POST', `/api/warnings/${mine.warnings[0].wid}/revoke`, { token: admin, body: { reason: 'yanlışlık' } });
  assert.equal((await ok('GET', `/api/user/${uid}/warnings`, { token: admin })).points, 0);
  // %100 → otomatik 7 gün yasak, oturum düşer
  const w2 = await ok('POST', `/api/user/${uid}/warn`, { token: admin, body: { points: 10, reason: 'tekrarlayan ihlal' } });
  assert.equal(w2.autoBanned, true);
  await failsWith(401, 'GET', '/api/me', { token: kotu.token });
  const lg = await failsWith(403, 'POST', '/api/login', { body: { username: 'kotu', password: '123456' } });
  assert.match(lg.error, /yasaklandı.*bitiş/);
  assert.equal((await ok('GET', `/api/user/${uid}`)).groupName, 'Yasaklı');
  // kaldır → giriş açılır; süresiz yasak
  await ok('POST', `/api/user/${uid}/unban`, { token: admin });
  await ok('POST', `/api/warnings/${(await ok('GET', `/api/user/${uid}/warnings`, { token: admin })).warnings[0].wid}/revoke`, { token: admin });
  const again = await ok('POST', '/api/login', { body: { username: 'kotu', password: '123456' } });
  await failsWith(400, 'POST', `/api/user/${uid}/ban`, { token: admin, body: { days: 0, reason: '' } });
  await ok('POST', `/api/user/${uid}/ban`, { token: admin, body: { days: 0, reason: 'süresiz' } });
  await failsWith(401, 'GET', '/api/me', { token: again.token });
  const cp = await ok('GET', '/api/modcp', { token: admin });
  const bn = cp.banned.find((x) => x.user.uid === uid);
  assert.equal(bn.until, 0); assert.equal(bn.reason, 'süresiz');
  await failsWith(403, 'POST', '/api/user/1/ban', { token: veli, body: { days: 1, reason: 'olmaz' } });
  await failsWith(400, 'POST', '/api/user/1/ban', { token: admin, body: { days: 1, reason: 'kendini' } });
  await ok('POST', `/api/user/${uid}/unban`, { token: admin });
});

// ---------- Parti 4: yönetim paneli ----------
test('yönetim: forum/kategori ekle, düzenle, sırala, sil', async () => {
  await failsWith(403, 'GET', '/api/admin', { token: ali });
  let a = await ok('GET', '/api/admin', { token: admin });
  assert.ok(a.groups.some((g) => g.gid === 4 && g.isAdmin));
  const c = await ok('POST', '/api/admin/forums', { token: admin, body: { type: 'c', name: 'Yeni Kategori' } });
  const f = await ok('POST', '/api/admin/forums', { token: admin, body: { type: 'f', name: 'Yeni Forum', pid: c.fid, description: 'açıklama' } });
  const f2 = await ok('POST', '/api/admin/forums', { token: admin, body: { type: 'f', name: 'İkinci Forum', pid: c.fid } });
  await failsWith(400, 'POST', '/api/admin/forums', { token: admin, body: { type: 'f', name: 'Boşta', pid: 999 } });
  let idx = await ok('GET', '/api/index');
  const cat = idx.categories.find((x) => x.fid === c.fid);
  assert.deepEqual(cat.forums.map((x) => x.name), ['Yeni Forum', 'İkinci Forum']);
  await ok('POST', `/api/admin/forums/${f2.fid}/up`, { token: admin });
  idx = await ok('GET', '/api/index');
  assert.deepEqual(idx.categories.find((x) => x.fid === c.fid).forums.map((x) => x.name), ['İkinci Forum', 'Yeni Forum']);
  await ok('POST', `/api/admin/forums/${f.fid}/edit`, { token: admin, body: { name: 'Adı Değişti', pid: f2.fid } });
  await failsWith(400, 'POST', `/api/admin/forums/${f2.fid}/edit`, { token: admin, body: { pid: f.fid } });   // kendi altına
  assert.equal((await ok('GET', `/api/forum/${f.fid}`)).forum.breadcrumb.map((x) => x.name).join('>'), 'Yeni Kategori>İkinci Forum>Adı Değişti');
  await ok('POST', `/api/forum/${f.fid}/newthread`, { token: ali, body: { subject: 'Silinmesin', message: 'içerik var' } });
  await failsWith(409, 'POST', `/api/admin/forums/${f2.fid}/delete`, { token: admin });   // alt forum var
  await failsWith(409, 'POST', `/api/admin/forums/${f.fid}/delete`, { token: admin });    // konu var
  const t = (await ok('GET', `/api/forum/${f.fid}`)).threads[0];
  await ok('POST', `/api/thread/${t.tid}/moderate`, { token: admin, body: { action: 'move', fid: 3 } });
  await ok('POST', `/api/admin/forums/${f.fid}/delete`, { token: admin });
  await ok('POST', `/api/admin/forums/${f2.fid}/delete`, { token: admin });
  await ok('POST', `/api/admin/forums/${c.fid}/delete`, { token: admin });
  assert.ok(!(await ok('GET', '/api/index')).categories.some((x) => x.fid === c.fid));
});

test('yönetim: gruplar, izinler, forum bazlı izin, üyeyi moderatör yapma', async () => {
  const gizli = (await ok('POST', '/api/admin/forums', { token: admin, body: { type: 'f', name: 'Ekip Odası', pid: 1 } })).fid;
  // misafir ve üyeler göremesin, moderatörler görsün
  await ok('POST', `/api/admin/forums/${gizli}/perms`, { token: admin, body: { gid: 1, canView: false } });
  await ok('POST', `/api/admin/forums/${gizli}/perms`, { token: admin, body: { gid: 2, canView: false } });
  await failsWith(401, 'GET', `/api/forum/${gizli}`);
  await failsWith(403, 'GET', `/api/forum/${gizli}`, { token: ali });
  assert.ok(!(await ok('GET', '/api/index', { token: ali })).categories.flatMap((c) => c.forums).some((f) => f.fid === gizli));
  const t = await ok('POST', `/api/forum/${gizli}/newthread`, { token: admin, body: { subject: 'Ekip konusu', message: 'gizli' } });
  await failsWith(403, 'GET', `/api/thread/${t.tid}`, { token: ali });
  assert.equal((await ok('GET', '/api/search?q=gizli', { token: ali })).results.length, 0);
  // ali'yi moderatör yap → görür
  const aliUid = (await ok('GET', '/api/me', { token: ali })).uid;
  await failsWith(403, 'POST', `/api/admin/users/${aliUid}/group`, { token: veli, body: { gid: 3 } });
  await failsWith(400, 'POST', '/api/admin/users/1/group', { token: admin, body: { gid: 2 } });   // kendini
  assert.equal((await ok('POST', `/api/admin/users/${aliUid}/group`, { token: admin, body: { gid: 3 } })).groupName, 'Moderatör');
  await ok('GET', `/api/thread/${t.tid}`, { token: ali });
  await ok('GET', '/api/modcp', { token: ali });
  await ok('POST', `/api/admin/users/${aliUid}/group`, { token: admin, body: { gid: 2 } });
  // sadece okuma forumu: üyeler konu açamasın ama yanıt verebilsin
  await ok('POST', '/api/admin/forums/2/perms', { token: admin, body: { gid: 2, canPostThreads: false } });
  await failsWith(403, 'POST', '/api/forum/2/newthread', { token: veli, body: { subject: 'Olmamalı', message: 'yasak' } });
  assert.equal((await ok('GET', '/api/forum/2', { token: veli })).forum.canPostThreads, false);
  await ok('POST', '/api/admin/forums/2/perms', { token: admin, body: { gid: 2, reset: true } });
  // özel grup: ÖM gönderemeyen "Çaylak"
  const gs = (await ok('POST', '/api/admin/groups', { token: admin, body: { name: 'Çaylak', color: '#888888' } })).groups;
  const cay = gs.find((g) => g.name === 'Çaylak');
  assert.equal(cay.canPm, true);
  await ok('POST', `/api/admin/groups/${cay.gid}/edit`, { token: admin, body: { canPm: false } });
  const yeni = await reg('caylak1');
  await ok('POST', `/api/admin/users/${yeni.user.uid}/group`, { token: admin, body: { gid: cay.gid } });
  await failsWith(403, 'POST', '/api/pm/send', { token: yeni.token, body: { to: 'ali', message: 'merhaba' } });
  assert.equal((await ok('GET', `/api/user/${yeni.user.uid}`)).groupName, 'Çaylak');
  await failsWith(400, 'POST', '/api/admin/groups/4/edit', { token: admin, body: { canView: false } });
  await failsWith(400, 'POST', '/api/admin/groups/2/delete', { token: admin });
  await ok('POST', `/api/admin/groups/${cay.gid}/delete`, { token: admin });
  assert.equal((await ok('GET', `/api/user/${yeni.user.uid}`)).groupName, 'Üye');
  await ok('POST', `/api/admin/forums/${gizli}/delete`, { token: admin }).catch(() => {});
});

test('yönetim: duyurular ve genel ayarlar (kapalı forum, kayıt, flood)', async () => {
  const an = await ok('POST', '/api/admin/announcements', { token: admin, body: { subject: 'Bakım duyurusu', message: 'Cumartesi bakım var', days: 7 } });
  const aid = an.announcements[0].aid;
  assert.equal((await ok('GET', '/api/forum/3')).announcements[0].subject, 'Bakım duyurusu');
  assert.equal((await ok('GET', '/api/index')).announcements.length, 1);
  await ok('POST', '/api/admin/announcements', { token: admin, body: { subject: 'Sohbet kuralı', message: 'sadece burada', fid: 3 } });
  assert.equal((await ok('GET', '/api/forum/3')).announcements.length, 2);
  assert.equal((await ok('GET', '/api/forum/5')).announcements.length, 1);
  assert.equal((await ok('GET', `/api/announcement/${aid}`)).message, 'Cumartesi bakım var');
  await failsWith(403, 'POST', '/api/admin/announcements', { token: ali, body: { subject: 'x', message: 'y' } });
  for (const a of (await ok('GET', '/api/admin', { token: admin })).announcements)
    await ok('POST', `/api/admin/announcements/${a.aid}/delete`, { token: admin });
  // ayarlar
  await failsWith(400, 'POST', '/api/admin/settings', { token: admin, body: { floodSeconds: -3 } });
  await ok('POST', '/api/admin/settings', { token: admin, body: { boardName: 'Test Forumu', registration: false, minMessageLength: 5 } });
  assert.equal((await ok('GET', '/api/info')).name, 'Test Forumu');
  assert.equal((await ok('GET', '/api/info')).canRegister, false);
  assert.equal((await register('kayitolamaz')).status, 403);
  await failsWith(400, 'POST', '/api/thread/2/reply', { token: veli, body: { message: 'kısa' } });
  await ok('POST', '/api/admin/settings', { token: admin, body: { closed: true, closedMessage: 'Bakımdayız' } });
  const cl = await failsWith(503, 'GET', '/api/index', { token: veli });
  assert.equal(cl.error, 'Bakımdayız');
  assert.equal((await ok('GET', '/api/info')).closed, true);
  await ok('GET', '/api/index', { token: admin });   // yönetici girebilir
  await ok('POST', '/api/login', { body: { username: 'admin', password: 'admin-test-123' } });
  await ok('POST', '/api/admin/settings', { token: admin, body: { closed: false, registration: true, boardName: '', minMessageLength: 2 } });
  await ok('GET', '/api/index', { token: veli });
});

// ---------- Parti 5: topluluk sayfaları ----------
const trToday = () => { const d = new Date(new Date().toLocaleString('en-US', { timeZone: 'Europe/Istanbul' })); return [d.getFullYear(), d.getMonth() + 1, d.getDate()]; };
const iso = (y, m, d) => `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;

test('doğum günleri: bugün doğanlar, yaş, takvimde görünür', async () => {
  const [y, m, d] = trToday();
  const dogan = await reg('dogan');
  await ok('POST', '/api/ucp/profile', { token: dogan.token, body: { profile: { birthday: iso(y - 25, m, d) } } });
  const idx = await ok('GET', '/api/index');
  const b = idx.birthdays.find((x) => x.user.username === 'dogan');
  assert.equal(b.age, 25);
  const bd = await ok('GET', '/api/birthdays');
  assert.ok(bd.today.some((x) => x.user.username === 'dogan'));
  const cal = await ok('GET', `/api/calendar?year=${y}&month=${m}`);
  assert.ok(cal.birthdays.some((x) => x.day === d && x.user.username === 'dogan'));
});

test('takvim: etkinlik ekle, özel etkinlik, düzenle, sil, izin', async () => {
  const [y, m] = trToday();
  await failsWith(401, 'POST', '/api/calendar', { body: { name: 'Misafir', date: iso(y, m, 1) } });
  await failsWith(400, 'POST', '/api/calendar', { token: ali, body: { name: 'Bozuk tarih', date: `${y}-02-30` } });
  await failsWith(400, 'POST', '/api/calendar', { token: ali, body: { name: 'Ters', date: iso(y, m, 10), endDate: iso(y, m, 5) } });
  const e = await ok('POST', '/api/calendar', { token: ali, body: { name: 'Forum buluşması', description: 'Kafede', date: iso(y, m, 15), time: '19:30' } });
  const priv = await ok('POST', '/api/calendar', { token: ali, body: { name: 'Gizli not', date: iso(y, m, 16), private: true } });
  let cal = await ok('GET', `/api/calendar?year=${y}&month=${m}`, { token: veli });
  assert.ok(cal.events.some((x) => x.eid === e.eid && x.time === '19:30'));
  assert.ok(!cal.events.some((x) => x.eid === priv.eid), 'özel etkinliği başkası görmez');
  assert.ok((await ok('GET', `/api/calendar?year=${y}&month=${m}`, { token: ali })).events.some((x) => x.eid === priv.eid));
  await failsWith(404, 'GET', `/api/calendar/event/${priv.eid}`, { token: veli });
  await failsWith(403, 'POST', '/api/calendar', { token: veli, body: { eid: e.eid, name: 'Ele geçir', date: iso(y, m, 15) } });
  await ok('POST', '/api/calendar', { token: ali, body: { eid: e.eid, name: 'Forum buluşması (ertelendi)', date: iso(y, m, 20) } });
  assert.equal((await ok('GET', `/api/calendar/event/${e.eid}`)).date, iso(y, m, 20));
  await failsWith(403, 'POST', `/api/calendar/event/${e.eid}/delete`, { token: veli });
  await ok('POST', `/api/calendar/event/${e.eid}/delete`, { token: admin });   // moderatör silebilir
  await ok('POST', `/api/calendar/event/${priv.eid}/delete`, { token: ali });
  await failsWith(400, 'GET', '/api/calendar?year=2026&month=13');
});

test('portal, forum ekibi, kimler çevrimiçi (konum + gizli üye + misafir)', async () => {
  const portal = await ok('GET', '/api/portal', { token: veli });
  assert.ok(Array.isArray(portal.news) && portal.news.every((n) => n.fid === 2));
  assert.equal(portal.me.username, 'veli');
  const team = await ok('GET', '/api/team');
  assert.equal(team.groups[0].name, 'Yönetici');
  assert.ok(team.groups[0].members.some((u) => u.username === 'admin'));
  // konum: veli bir konuyu okusun, ali görünmez olsun, misafir ana sayfada
  await ok('GET', '/api/thread/1', { token: veli });
  await ok('POST', '/api/ucp/prefs', { token: ali, body: { invisible: true } });
  await ok('GET', '/api/index', { token: ali });
  await ok('GET', '/api/index');
  const on = await ok('GET', '/api/online', { token: veli });
  const v = on.members.find((x) => x.user.username === 'veli');
  assert.ok(v, 'veli listede');
  assert.ok(!on.members.some((x) => x.user.username === 'ali'), 'görünmez üye listede yok');
  assert.ok(on.hidden >= 1);
  assert.ok(on.guests >= 1);
  const asMod = await ok('GET', '/api/online', { token: admin });
  assert.ok(asMod.members.some((x) => x.user.username === 'ali' && x.invisible), 'moderatör görünmezleri görür');
  const veliMod = asMod.members.find((x) => x.user.username === 'veli');
  assert.match(veliMod.where.text, /Çevrimiçi|Konuyu okuyor|sayfasında|bakıyor/);
  assert.ok(asMod.mostOnline.count >= 2);
  await ok('POST', '/api/ucp/prefs', { token: ali, body: { invisible: false } });
});

test('ForumFena M3 Zero: tepkiler, çözüldü ve kaydedilen konular', async () => {
  const t = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Tepki denemesi', message: 'Bir sorum var' } });
  const tid = t.tid || t.thread?.tid;
  assert.ok(tid, JSON.stringify(t));
  await ok('POST', `/api/thread/${tid}/reply`, { token: veli, body: { message: 'Cevabım bu' } });
  let d = await ok('GET', `/api/thread/${tid}`, { token: veli });
  const [first, answer] = d.posts;
  assert.ok(answer, 'yanıt eklendi');
  assert.equal(first.reactions.like, 0);
  // tepki ver, değiştir, geri al
  let x = await ok('POST', `/api/post/${first.pid}/react`, { token: veli, body: { reaction: 'like' } });
  assert.equal(x.reactions.like, 1); assert.equal(x.myReaction, 'like');
  x = await ok('POST', `/api/post/${first.pid}/react`, { token: veli, body: { reaction: 'fire' } });
  assert.equal(x.reactions.like, 0); assert.equal(x.reactions.fire, 1);
  x = await ok('POST', `/api/post/${first.pid}/react`, { token: veli, body: { reaction: 'fire' } });
  assert.equal(x.reactions.fire, 0); assert.equal(x.myReaction, '');
  await failsWith(400, 'POST', `/api/post/${first.pid}/react`, { token: veli, body: { reaction: 'kotu' } });
  await failsWith(401, 'POST', `/api/post/${first.pid}/react`, { body: { reaction: 'like' } });
  // çözüm: sadece konu sahibi (ali) ya da moderatör
  await failsWith(403, 'POST', `/api/thread/${tid}/solve`, { token: veli, body: { pid: answer.pid } });
  await ok('POST', `/api/thread/${tid}/solve`, { token: ali, body: { pid: answer.pid } });
  d = await ok('GET', `/api/thread/${tid}`, { token: ali });
  assert.equal(d.thread.solvedPid, answer.pid); assert.equal(d.thread.canSolve, true);
  const f = await ok('GET', '/api/forum/3', { token: ali });
  assert.ok(f.threads.find((y) => y.tid === tid).solved, 'listede çözüldü');
  await ok('POST', `/api/thread/${tid}/solve`, { token: ali, body: { pid: 0 } });
  // kaydet
  await ok('POST', `/api/thread/${tid}/bookmark`, { token: veli, body: { on: true } });
  assert.equal((await ok('GET', `/api/thread/${tid}`, { token: veli })).thread.bookmarked, true);
  assert.ok((await ok('GET', '/api/bookmarks', { token: veli })).threads.some((y) => y.tid === tid));
  await ok('POST', `/api/thread/${tid}/bookmark`, { token: veli, body: { on: false } });
  assert.equal((await ok('GET', '/api/bookmarks', { token: veli })).threads.length, 0);
});

test('MyBB: sıralama, forum aboneliği, önceki/sonraki, kimler yazdı, görüntüleyenler, benzer konular, not defteri', async () => {
  const a = await ok('POST', '/api/forum/3/newthread', { token: ali, body: { subject: 'Zeytinyağı tarifleri', message: 'ilk tarif' } });
  const b = await ok('POST', '/api/forum/3/newthread', { token: veli, body: { subject: 'Zeytinyağı ile salata', message: 'ikinci' } });
  const ta = a.tid, tb = b.tid;
  await ok('POST', `/api/thread/${ta}/reply`, { token: veli, body: { message: 'güzel' } });
  await ok('POST', `/api/thread/${ta}/reply`, { token: veli, body: { message: 'çok güzel' } });
  // sıralama: başlığa göre artan
  const f = await ok('GET', '/api/forum/3?sort=subject&order=asc');
  const subs = f.threads.filter((t) => !t.sticky).map((t) => t.subject.toLocaleLowerCase('tr'));
  assert.deepEqual(subs, [...subs].sort((x, y) => x.localeCompare(y, 'tr')));
  assert.ok((await ok('GET', '/api/forum/3?datecut=1')).threads.length >= 2);
  // forum aboneliği
  await ok('POST', '/api/forum/3/subscribe', { token: ali, body: { on: true } });
  assert.equal((await ok('GET', '/api/forum/3', { token: ali })).forum.subscribed, true);
  assert.ok((await ok('GET', '/api/forumsubscriptions', { token: ali })).forums.some((x) => x.fid === 3));
  await ok('POST', '/api/forum/3/subscribe', { token: ali, body: { on: false } });
  assert.equal((await ok('GET', '/api/forumsubscriptions', { token: ali })).forums.length, 0);
  // önceki / sonraki: ta'nın son mesajı tb'den yeni → tb'den "daha yeni" = ta
  assert.equal((await ok('GET', `/api/thread/${tb}/near?dir=next`)).tid, ta);
  assert.equal((await ok('GET', `/api/thread/${ta}/near?dir=prev`)).tid, tb);
  // kimler yazdı
  const w = await ok('GET', `/api/thread/${ta}/whoposted`);
  assert.equal(w.total, 3); assert.equal(w.users[0].user.username, 'veli'); assert.equal(w.users[0].count, 2);
  // görüntüleyenler + benzer konular
  const d = await ok('GET', `/api/thread/${ta}`, { token: veli });
  assert.ok(d.viewers.some((x) => x.username === 'veli'), 'okuyan kendini görür');
  assert.ok(d.similar.some((x) => x.tid === tb), 'benzer konu bulundu');
  // not defteri
  await ok('POST', '/api/ucp/notepad', { token: ali, body: { text: 'yarın yedek al' } });
  assert.equal((await ok('GET', '/api/ucp/notepad', { token: ali })).text, 'yarın yedek al');
});

test('Site kuralları listesi', async () => {
  const r = await ok('GET', '/api/rules');
  assert.equal(r.available, true);
  assert.ok(r.categories.length > 0 && r.categories[0].items[0].code);
});
