// Bağımlılıksız küçük SMTP istemcisi (465 SSL veya 587 STARTTLS).
// Ayarlar (ortam değişkenleri):
//   SMTP_HOST, SMTP_PORT (465|587|25), SMTP_USER, SMTP_PASS, SMTP_FROM, SMTP_SECURE=1 (465 için)
// Gmail örneği: SMTP_HOST=smtp.gmail.com SMTP_PORT=465 SMTP_SECURE=1 SMTP_USER=sen@gmail.com SMTP_PASS=<uygulama şifresi>
const net = require('net');
const tls = require('tls');
const os = require('os');

const cfg = () => ({
  host: process.env.SMTP_HOST || '',
  port: Number(process.env.SMTP_PORT) || 465,
  secure: process.env.SMTP_SECURE ? process.env.SMTP_SECURE === '1' : (Number(process.env.SMTP_PORT) || 465) === 465,
  user: process.env.SMTP_USER || '',
  pass: process.env.SMTP_PASS || '',
  from: process.env.SMTP_FROM || process.env.SMTP_USER || '',
});

const enabled = () => !!(cfg().host && cfg().from);

function b64(s) { return Buffer.from(String(s), 'utf8').toString('base64'); }

function sendMail(to, subject, text) {
  const c = cfg();
  if (!enabled()) return Promise.reject(new Error('E-posta ayarlı değil'));
  if (!/^[^\s@<>]+@[^\s@<>]+\.[^\s@<>]+$/.test(to)) return Promise.reject(new Error('Geçersiz e-posta adresi'));
  return new Promise((resolve, reject) => {
    let sock = c.secure ? tls.connect({ host: c.host, port: c.port, servername: c.host }) : net.connect({ host: c.host, port: c.port });
    let buf = '';
    let waiter = null;
    const timer = setTimeout(() => done(new Error('SMTP zaman aşımı')), 20000);
    function done(err) {
      clearTimeout(timer);
      try { sock.destroy(); } catch { /* yok */ }
      if (err) reject(err); else resolve();
    }
    function attach(s) {
      s.setEncoding('utf8');
      s.on('data', (d) => {
        buf += d;
        // çok satırlı yanıt "250-..." ile sürer, "250 ..." ile biter
        const lines = buf.split('\r\n');
        for (let i = 0; i < lines.length - 1; i++) {
          if (/^\d{3} /.test(lines[i])) {
            const resp = lines.slice(0, i + 1).join('\n');
            buf = lines.slice(i + 1).join('\r\n');
            const w = waiter; waiter = null;
            if (w) w(resp);
            return;
          }
        }
      });
      s.on('error', (e) => done(e));
    }
    const read = () => new Promise((r) => { waiter = r; });
    const cmd = async (line, expect) => {
      const p = read();
      sock.write(line + '\r\n');
      const resp = await p;
      if (!String(resp).startsWith(String(expect))) throw new Error(`SMTP: ${line.split(' ')[0]} → ${resp.split('\n').pop()}`);
      return resp;
    };
    attach(sock);
    (async () => {
      try {
        const greet = await read();
        if (!greet.startsWith('220')) throw new Error('SMTP karşılaması yok');
        const host = os.hostname() || 'localhost';
        let ehlo = await cmd(`EHLO ${host}`, 250);
        if (!c.secure && /STARTTLS/i.test(ehlo)) {
          await cmd('STARTTLS', 220);
          sock.removeAllListeners('data');
          sock = tls.connect({ socket: sock, servername: c.host });
          attach(sock);
          await new Promise((r, j) => { sock.once('secureConnect', r); sock.once('error', j); });
          ehlo = await cmd(`EHLO ${host}`, 250);
        }
        if (c.user) {
          await cmd('AUTH LOGIN', 334);
          await cmd(b64(c.user), 334);
          await cmd(b64(c.pass), 235);
        }
        await cmd(`MAIL FROM:<${c.from}>`, 250);
        await cmd(`RCPT TO:<${to}>`, 25);
        await cmd('DATA', 354);
        const body = [
          `From: =?UTF-8?B?${b64(process.env.FORUM_NAME || 'Forum')}?= <${c.from}>`,
          `To: <${to}>`,
          `Subject: =?UTF-8?B?${b64(subject)}?=`,
          `Date: ${new Date().toUTCString()}`,
          'MIME-Version: 1.0',
          'Content-Type: text/plain; charset=UTF-8',
          'Content-Transfer-Encoding: base64',
          '',
          b64(text).replace(/(.{76})/g, '$1\r\n'),
          '.',
        ].join('\r\n');
        await cmd(body, 250);
        try { sock.write('QUIT\r\n'); } catch { /* yok */ }
        done();
      } catch (e) { done(e); }
    })();
  });
}

module.exports = { sendMail, enabled };
