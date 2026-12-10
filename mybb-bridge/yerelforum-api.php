<?php
/**
 * Yerel Forum ↔ MyBB köprüsü (MyBB 1.8.x)
 *
 * KURULUM: Bu dosyayı MyBB'nin kurulu olduğu klasöre (index.php'nin yanına) yükle.
 * Uygulamada sunucu adresi olarak şunu gir:   siten.com/yerelforum-api.php
 * (HTTPS'li sitede "HTTPS kullan"ı aç.)
 *
 * Uygulamanın kullandığı JSON API'nin aynısını MyBB veritabanı üzerinden sunar.
 * Giriş MyBB hesabıyla yapılır; jeton MyBB'nin kendi "uid_loginkey" çerez biçimidir.
 * Konu/mesaj ekleme MyBB'nin PostDataHandler'ı ile yapılır (eklentiler, sayaçlar, önbellek çalışır).
 * Yeni üye kaydı güvenlik (captcha, onay) nedeniyle sitenin kendi kayıt sayfasından yapılır.
 */

define('IN_MYBB', 1);
define('THIS_SCRIPT', 'yerelforum-api.php');
define('NO_ONLINE', 1); // köprü isteklerini "kimler çevrimiçi"ye ayrı satır olarak yazma
require_once './global.php';
require_once MYBB_ROOT . 'inc/functions_user.php';

const YF_PER_PAGE = 20;

header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Yerel-Token');
header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') { http_response_code(204); exit; }

function yf_out($data, $status = 200) {
    http_response_code($status);
    echo json_encode($data, JSON_UNESCAPED_UNICODE);
    exit;
}
function yf_fail($status, $msg) { yf_out(['error' => $msg], $status); }
function yf_ms($ts) { return (int)$ts * 1000; }
function yf_body() {
    $b = json_decode(file_get_contents('php://input'), true);
    return is_array($b) ? $b : [];
}

// ---------- Oturum: "Authorization: Bearer <uid>_<loginkey>" ----------
/** Kullanıcının sayfa başı mesaj/konu tercihi (MyBB users.ppp / tpp) */
function yf_pp($u, $key) {
    global $mybb;
    $v = $u ? (int)($u[$key] ?? 0) : 0;
    if ($v <= 0) $v = (int)($mybb->settings[$key === 'ppp' ? 'postsperpage' : 'threadsperpage'] ?? YF_PER_PAGE);
    return max(5, min(50, $v ?: YF_PER_PAGE));
}

function yf_auth_user() {
    global $db;
    $h = $_SERVER['HTTP_AUTHORIZATION'] ?? ($_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '');
    if (!$h && function_exists('getallheaders')) {
        foreach (getallheaders() as $k => $v) if (strtolower($k) === 'authorization') $h = $v;
    }
    // Bazı paylaşımlı hostingler (LiteSpeed/Apache) Authorization başlığını PHP'ye geçirmez → yedek başlık
    if (!$h && !empty($_SERVER['HTTP_X_YEREL_TOKEN'])) $h = 'Bearer ' . $_SERVER['HTTP_X_YEREL_TOKEN'];
    if (!preg_match('/^Bearer (\d+)_([A-Za-z0-9]+)$/', $h, $m)) return null;
    $q = $db->simple_select('users', '*', 'uid=' . (int)$m[1], ['limit' => 1]);
    $u = $db->fetch_array($q);
    if (!$u || !hash_equals((string)$u['loginkey'], $m[2])) return null;
    if (function_exists('yf_is_banned') && yf_is_banned($u)) return null;
    $db->update_query('users', ['lastactive' => TIME_NOW], 'uid=' . (int)$u['uid']);
    return $u;
}
function yf_require_user() {
    $u = yf_auth_user();
    if (!$u) yf_fail(401, 'Bu işlem için giriş yapmalısın');
    return $u;
}

// ---------- Kullanıcı görünümü (rütbe, grup rengi) ----------
function yf_group_color($gid) {
    global $cache;
    $groups = $cache->read('usergroups');
    $style = $groups[$gid]['namestyle'] ?? '';
    return preg_match('/color:\s*(#[0-9a-fA-F]{3,6})/', $style, $m) ? $m[1] : null;
}
function yf_user($u, $full = false) {
    global $cache;
    if (!$u || empty($u['uid'])) return null;
    $groups = $cache->read('usergroups');
    $gid = !empty($u['displaygroup']) ? (int)$u['displaygroup'] : (int)$u['usergroup'];
    $g = $groups[$gid] ?? [];
    $title = $u['usertitle'] ?? '';
    $stars = (int)($g['stars'] ?? 0);
    if ($title === '' && !empty($g['usertitle'])) $title = $g['usertitle'];
    if ($title === '' || !$stars) {
        $titles = $cache->read('usertitles') ?: [];
        foreach ($titles as $t) { // posts'a göre azalan sırada gelir
            if ((int)$u['postnum'] >= (int)$t['posts']) {
                if ($title === '') $title = $t['title'];
                if (!$stars) $stars = (int)$t['stars'];
                break;
            }
        }
    }
    $o = [
        'uid' => (int)$u['uid'], 'username' => $u['username'], 'usertitle' => $title ?: 'Üye',
        'stars' => max(0, min(10, $stars)), 'postnum' => (int)$u['postnum'], 'regdate' => yf_ms($u['regdate']),
        'groupName' => $g['title'] ?? 'Üye', 'groupColor' => yf_group_color($gid),
        'isMod' => !empty($g['cancp']) || !empty($g['issupermod']) || !empty($g['canmodcp']),
        'isAdmin' => !empty(($groups[(int)$u['usergroup']] ?? [])['cancp']), 'gid' => (int)$u['usergroup'],
        'avatar' => yf_avatar_url($u['avatar'] ?? ''), 'signature' => (string)($u['signature'] ?? ''),
        'reputation' => (int)($u['reputation'] ?? 0),
    ];
    if (yf_is_banned($u)) { $o['banned'] = true; $o['bannedUntil'] = 0; }
    if ($full) {
        $o['threadnum'] = (int)($u['threadnum'] ?? 0);
        $o['lastactive'] = yf_ms($u['lastactive']);
        $o['online'] = (TIME_NOW - (int)$u['lastactive']) < 900 && empty($u['invisible']);
        if (!empty($u['invisible'])) $o['lastactive'] = 0;
        $o['profile'] = yf_profile_fields($u);
    }
    return $o;
}
function yf_avatar_url($a) {
    global $mybb;
    $a = trim((string)$a);
    if ($a === '') return '';
    $a = preg_replace('/\?dateline=\d+$/', '', $a);
    if (preg_match('#^https?://#i', $a)) return $a;
    return rtrim($mybb->settings['bburl'], '/') . '/' . ltrim(preg_replace('#^\./#', '', $a), '/');
}

/** MyBB varsayılan profil alanları: fid1 = Konum, fid2 = Hakkımda; doğum günü users.birthday (G-A-YYYY) */
function yf_profile_fields($u) {
    global $db;
    $uf = $db->fetch_array($db->simple_select('userfields', '*', 'ufid=' . (int)$u['uid']));
    $bd = '';
    if (!empty($u['birthday']) && preg_match('/^(\d{1,2})-(\d{1,2})-(\d{4})$/', $u['birthday'], $m)) $bd = sprintf('%04d-%02d-%02d', $m[3], $m[2], $m[1]);
    return ['location' => (string)($uf['fid1'] ?? ''), 'bio' => (string)($uf['fid2'] ?? ''), 'website' => (string)($u['website'] ?? ''), 'birthday' => $bd];
}

function yf_users_by_id($uids) {
    global $db;
    $uids = array_filter(array_map('intval', array_unique($uids)));
    if (!$uids) return [];
    $out = [];
    $q = $db->simple_select('users', '*', 'uid IN (' . implode(',', $uids) . ')');
    while ($u = $db->fetch_array($q)) $out[(int)$u['uid']] = $u;
    return $out;
}


// ---------- Yardımcılar: anket, ekler, posthash ----------
function yf_posthash($b) {
    $h = preg_replace('/[^a-f0-9]/', '', strtolower((string)($b['posthash'] ?? '')));
    return strlen($h) === 32 ? $h : md5(random_str(16));
}
function yf_poll_out($t, $u) {
    global $db;
    if (empty($t['poll'])) return null;
    $pl = $db->fetch_array($db->simple_select('polls', '*', 'pid=' . (int)$t['poll']));
    if (!$pl) return null;
    $opts = explode('||~|~||', $pl['options']);
    $votes = array_map('intval', explode('||~|~||', $pl['votes']));
    $votes = array_pad(array_slice($votes, 0, count($opts)), count($opts), 0);
    $mine = [];
    if ($u) {
        $q = $db->simple_select('pollvotes', 'voteoption', 'pid=' . (int)$pl['pid'] . ' AND uid=' . (int)$u['uid']);
        while ($v = $db->fetch_array($q)) $mine[] = (int)$v['voteoption'] - 1;   // MyBB seçenekleri 1'den sayar
    }
    $expired = (int)$pl['timeout'] > 0 && TIME_NOW > (int)$pl['dateline'] + (int)$pl['timeout'] * 86400;
    return ['pollid' => (int)$pl['pid'], 'question' => $pl['question'], 'options' => $opts, 'votes' => $votes,
            'numvoters' => (int)$db->fetch_field($db->simple_select('pollvotes', 'COUNT(DISTINCT uid) AS c', 'pid=' . (int)$pl['pid']), 'c'),
            'multiple' => (int)$pl['multiple'] === 1, 'closed' => (int)$pl['closed'] === 1 || $expired || $t['closed'] === '1', 'myVotes' => $mine];
}
function yf_attachments_for($pids) {
    global $db, $mybb;
    $pids = array_filter(array_map('intval', $pids));
    $out = [];
    if (!$pids) return $out;
    $q = $db->simple_select('attachments', 'aid,pid,filename,filetype,filesize', 'visible=1 AND pid IN (' . implode(',', $pids) . ')');
    while ($a = $db->fetch_array($q)) {
        $out[(int)$a['pid']][] = ['aid' => (int)$a['aid'], 'filename' => $a['filename'], 'size' => (int)$a['filesize'],
            'isImage' => strpos((string)$a['filetype'], 'image/') === 0,
            // MyBB'nin attachment.php'si oturum çerezi ister; uygulama köprü üzerinden anahtarla alır
            'url' => rtrim($mybb->settings['bburl'], '/') . '/' . basename($_SERVER['SCRIPT_NAME'] ?? 'yerelforum-api.php') . '?r=/api/attachment/' . (int)$a['aid']];
    }
    return $out;
}

// ---------- Forum izinleri ----------
function yf_perms($u) {
    $uid = $u ? (int)$u['uid'] : 0;
    $gid = $u ? $u['usergroup'] . (!empty($u['additionalgroups']) ? ',' . $u['additionalgroups'] : '') : 1;
    return forum_permissions(0, $uid, $gid);
}
function yf_can($perms, $fid, $key) { return isset($perms[$fid][$key]) && (int)$perms[$fid][$key] === 1; }

function yf_forums() {
    // MyBB'nin "forums" önbelleği konu/mesaj sayılarını ve son mesajı güncel tutmaz (sadece forum ayarı değişince yenilenir);
    // sitenin ana sayfası gibi doğrudan tablodan okunur.
    global $db;
    static $all = null;
    if ($all !== null) return $all;
    $all = [];
    $q = $db->simple_select('forums', '*', '', ['order_by' => 'pid, disporder']);
    while ($f = $db->fetch_array($q)) $all[(int)$f['fid']] = $f;
    // Sayaçlar MyBB'de bazen hiç güncellenmez (konular doğrudan eklendiyse, "Yeniden say" yapılmadıysa):
    // konu/mesaj sayısı ve son mesaj her seferinde konulardan hesaplanır.
    foreach ($all as &$f) { $f['threads'] = 0; $f['posts'] = 0; $f['lastpost'] = 0; }
    unset($f);
    $q = $db->query('SELECT fid, COUNT(*) AS t, SUM(replies) + COUNT(*) AS p FROM ' . TABLE_PREFIX . "threads
                     WHERE visible=1 AND closed NOT LIKE 'moved|%' GROUP BY fid");
    while ($r = $db->fetch_array($q)) if (isset($all[(int)$r['fid']])) { $all[(int)$r['fid']]['threads'] = (int)$r['t']; $all[(int)$r['fid']]['posts'] = (int)$r['p']; }
    $q = $db->query('SELECT t.fid, t.tid, t.subject, t.lastpost, t.lastposter, t.lastposteruid FROM ' . TABLE_PREFIX . 'threads t
                     JOIN (SELECT fid, MAX(lastpost) AS lp FROM ' . TABLE_PREFIX . "threads WHERE visible=1 AND closed NOT LIKE 'moved|%' GROUP BY fid) m
                       ON m.fid = t.fid AND m.lp = t.lastpost WHERE t.visible=1");
    while ($r = $db->fetch_array($q)) {
        $fid = (int)$r['fid'];
        if (!isset($all[$fid]) || (int)$all[$fid]['lastpost'] >= (int)$r['lastpost']) continue;
        $all[$fid] = ['lastpost' => (int)$r['lastpost'], 'lastposttid' => (int)$r['tid'], 'lastpostsubject' => $r['subject'],
                      'lastposter' => $r['lastposter'], 'lastposteruid' => (int)$r['lastposteruid']] + $all[$fid];
    }
    uasort($all, function ($a, $b) { return (int)$a['disporder'] - (int)$b['disporder']; });
    return $all;
}
function yf_children($all, $pid, $perms) {
    $out = [];
    foreach ($all as $f) {
        if ((int)$f['pid'] === (int)$pid && (int)$f['active'] === 1 && yf_can($perms, $f['fid'], 'canview')) $out[] = $f;
    }
    return $out;
}
function yf_forum_out($f, $all, $perms) {
    $subs = array_map(function ($s) { return ['fid' => (int)$s['fid'], 'name' => $s['name']]; }, yf_children($all, $f['fid'], $perms));
    $last = null;
    if ((int)$f['lastpost'] > 0 && yf_can($perms, $f['fid'], 'canviewthreads')) {
        $last = ['tid' => (int)$f['lastposttid'], 'subject' => $f['lastpostsubject'], 'uid' => (int)$f['lastposteruid'],
                 'username' => $f['lastposter'], 'dateline' => yf_ms($f['lastpost'])];
    }
    return ['fid' => (int)$f['fid'], 'name' => $f['name'], 'description' => strip_tags($f['description']),
            'threads' => (int)$f['threads'], 'posts' => (int)$f['posts'], 'lastpost' => $last, 'subforums' => $subs];
}
function yf_breadcrumb($all, $fid) {
    $out = [];
    $f = $all[$fid] ?? null;
    while ($f) { array_unshift($out, ['fid' => (int)$f['fid'], 'name' => $f['name']]); $f = $all[$f['pid']] ?? null; }
    return $out;
}
/** MyBB kelime filtresi (badwords) */
function yf_filter($text) {
    static $parser = null;
    global $cache;
    if ($text === '' || !($cache->read('badwords'))) return $text;
    if (!$parser) { require_once MYBB_ROOT . 'inc/class_parser.php'; $parser = new postParser; }
    return $parser->parse_badwords($text);
}
/** MyBB konu ön eki: displaystyle içinden renk çıkarılır */
function yf_prefix($id) {
    global $cache;
    if (!$id) return null;
    $all = $cache->read('threadprefixes') ?: [];
    $p = $all[(int)$id] ?? null;
    if (!$p) return null;
    $color = preg_match('/color:\s*(#[0-9a-fA-F]{3,6})/', (string)$p['displaystyle'], $m) ? $m[1] : '#1E88E5';
    return ['id' => (int)$p['pid'], 'name' => $p['prefix'], 'color' => $color];
}
function yf_prefixes_for($fid, $u) {
    global $cache;
    $out = [];
    $gids = $u ? explode(',', $u['usergroup'] . ',' . $u['additionalgroups']) : ['1'];
    foreach (($cache->read('threadprefixes') ?: []) as $p) {
        $forumsOk = $p['forums'] === '-1' || in_array((string)$fid, explode(',', (string)$p['forums']), true);
        $groupsOk = $p['groups'] === '-1' || array_intersect($gids, explode(',', (string)$p['groups']));
        if ($forumsOk && $groupsOk) $out[] = yf_prefix($p['pid']);
    }
    return $out;
}
/** Okunma zamanı: threadsread + forumsread + kesim süresi (MyBB threadreadcut) */
function yf_readtime($u, $tid, $fid) {
    global $db, $mybb;
    if (!$u) return PHP_INT_MAX;
    static $fr = [];
    $cut = TIME_NOW - max(1, (int)($mybb->settings['threadreadcut'] ?? 7)) * 86400;
    $tr = (int)$db->fetch_field($db->simple_select('threadsread', 'dateline', 'tid=' . (int)$tid . ' AND uid=' . (int)$u['uid']), 'dateline');
    if (!isset($fr[$fid])) $fr[$fid] = (int)$db->fetch_field($db->simple_select('forumsread', 'dateline', 'fid=' . (int)$fid . ' AND uid=' . (int)$u['uid']), 'dateline');
    return max($tr, $fr[$fid], $cut, (int)$u['regdate']);
}
function yf_thread_out($t, $u = null) {
    $o = ['tid' => (int)$t['tid'], 'fid' => (int)$t['fid'], 'subject' => yf_filter($t['subject']), 'uid' => (int)$t['uid'],
            'username' => $t['username'], 'dateline' => yf_ms($t['dateline']), 'replies' => (int)$t['replies'],
            'views' => (int)$t['views'], 'sticky' => (int)$t['sticky'] === 1, 'closed' => $t['closed'] === '1',
            'lastpost' => ['uid' => (int)$t['lastposteruid'], 'username' => $t['lastposter'], 'dateline' => yf_ms($t['lastpost'])],
            'prefix' => yf_prefix((int)($t['prefix'] ?? 0)), 'icon' => (int)($t['icon'] ?? 0),
            'rating' => (int)$t['numratings'] > 0 ? round((int)$t['totalratings'] / (int)$t['numratings'], 1) : 0, 'numratings' => (int)$t['numratings']];
    if ($u) $o['unread'] = (int)$t['lastpost'] > yf_readtime($u, $t['tid'], $t['fid']) && (int)$t['lastposteruid'] !== (int)$u['uid'];
    $o['solved'] = yf_solution_pid($t['tid']) > 0;
    return $o;
}

// ---------- ForumFena M3 Zero eklentisiyle ortak: tepkiler, çözüldü (en iyi cevap), kaydedilen konular ----------
// Sitedeki ffm3 eklentisinin tablolarını kullanır (ffm3_reactions, ffm3_solutions, ffm3_bookmarks); böylece
// sitede verilen tepki uygulamada, uygulamada verilen sitede görünür. Eklenti kurulu değilse aynı şemayla oluşturulur.
const YF_REACTIONS = ['like', 'fire', 'love', 'idea', 'haha'];
function yf_ffm3_tables() {
    global $db;
    static $done = false;
    if ($done) return;
    $done = true;
    $coll = $db->build_create_table_collation();
    if (!$db->table_exists('ffm3_reactions')) $db->write_query('CREATE TABLE ' . TABLE_PREFIX . "ffm3_reactions (
        rid INT UNSIGNED NOT NULL AUTO_INCREMENT, pid INT UNSIGNED NOT NULL, uid INT UNSIGNED NOT NULL,
        reaction VARCHAR(16) NOT NULL DEFAULT 'like', dateline INT UNSIGNED NOT NULL DEFAULT 0,
        PRIMARY KEY (rid), UNIQUE KEY uniq_pid_uid (pid, uid), KEY idx_pid (pid)) ENGINE=MyISAM{$coll}");
    if (!$db->table_exists('ffm3_solutions')) $db->write_query('CREATE TABLE ' . TABLE_PREFIX . "ffm3_solutions (
        tid INT UNSIGNED NOT NULL, pid INT UNSIGNED NOT NULL, marked_by INT UNSIGNED NOT NULL DEFAULT 0,
        dateline INT UNSIGNED NOT NULL DEFAULT 0, PRIMARY KEY (tid), KEY idx_pid (pid)) ENGINE=MyISAM{$coll}");
    if (!$db->table_exists('ffm3_bookmarks')) $db->write_query('CREATE TABLE ' . TABLE_PREFIX . "ffm3_bookmarks (
        bid INT UNSIGNED NOT NULL AUTO_INCREMENT, uid INT UNSIGNED NOT NULL, tid INT UNSIGNED NOT NULL,
        dateline INT UNSIGNED NOT NULL DEFAULT 0, PRIMARY KEY (bid), UNIQUE KEY uniq_uid_tid (uid, tid), KEY idx_uid (uid)) ENGINE=MyISAM{$coll}");
}
/** pid => ['counts' => [tür => sayı], 'mine' => tür|''] */
function yf_reactions_for($pids, $u) {
    global $db;
    yf_ffm3_tables();
    $out = [];
    $pids = array_values(array_filter(array_map('intval', $pids)));
    foreach ($pids as $pid) $out[$pid] = ['counts' => array_fill_keys(YF_REACTIONS, 0), 'mine' => ''];
    if (!$pids) return $out;
    $q = $db->simple_select('ffm3_reactions', 'pid,uid,reaction', 'pid IN (' . implode(',', $pids) . ')');
    while ($r = $db->fetch_array($q)) {
        $pid = (int)$r['pid']; $k = (string)$r['reaction'];
        if (!isset($out[$pid]['counts'][$k])) continue;
        $out[$pid]['counts'][$k]++;
        if ($u && (int)$r['uid'] === (int)$u['uid']) $out[$pid]['mine'] = $k;
    }
    return $out;
}
function yf_solution_pid($tid) {
    global $db;
    yf_ffm3_tables();
    return (int)$db->fetch_field($db->simple_select('ffm3_solutions', 'pid', 'tid=' . (int)$tid, ['limit' => 1]), 'pid');
}
function yf_bookmarked($tid, $u) {
    global $db;
    if (!$u) return false;
    yf_ffm3_tables();
    return (int)$db->fetch_field($db->simple_select('ffm3_bookmarks', 'COUNT(*) AS c', 'tid=' . (int)$tid . ' AND uid=' . (int)$u['uid']), 'c') > 0;
}


// ---------- MyBB showthread ekleri: bu konuyu görüntüleyenler, benzer konular ----------
/** Uygulamadan okuyan üyeyi de MyBB oturumlarına yazar (sitedeki "Kimler çevrimiçi" ve "görüntüleyenler"de görünsün) */
function yf_app_session($u, $location) {
    global $db;
    if (!$u) return;
    $db->replace_query('sessions', ['sid' => 'yfapp' . (int)$u['uid'], 'uid' => (int)$u['uid'], 'ip' => $db->escape_binary(my_inet_pton(get_ip())),
        'time' => TIME_NOW, 'location' => $db->escape_string($location), 'useragent' => 'ForumFena Android', 'anonymous' => (int)$u['invisible'],
        'nopermission' => 0, 'location1' => 0, 'location2' => 0], 'sid', false);
}
function yf_thread_viewers($tid, $me) {
    global $db;
    static $memo = [];
    if (isset($memo[$tid])) return $memo[$tid];
    $tid = (int)$tid;
    $cut = TIME_NOW - 900;
    $isMod = $me && is_moderator('', '', $me['uid']);
    $users = []; $seen = []; $guests = 0;
    $q = $db->query('SELECT s.uid AS suid, s.sid, u.* FROM ' . TABLE_PREFIX . 'sessions s LEFT JOIN ' . TABLE_PREFIX . "users u ON u.uid=s.uid
                     WHERE s.time>$cut AND (s.location LIKE '%showthread.php?tid=$tid' OR s.location LIKE '%showthread.php?tid=$tid&%')");
    while ($r = $db->fetch_array($q)) {
        if ((int)$r['suid'] === 0) { if (strpos((string)$r['sid'], 'bot=') !== 0) $guests++; continue; }
        if (isset($seen[(int)$r['suid']])) continue;
        $seen[(int)$r['suid']] = 1;
        if (!empty($r['invisible']) && !$isMod && (!$me || (int)$me['uid'] !== (int)$r['suid'])) continue;
        $users[] = yf_user($r);
    }
    return $memo[$tid] = ['users' => $users, 'guests' => $guests];
}
/** MyBB "Benzer Konular": başlıktaki 4+ harfli kelimelerle eşleşen, görme izni olan konular */
function yf_similar_threads($t, $perms) {
    global $db, $all;
    $words = array_values(array_filter(preg_split('/[^\p{L}\p{N}]+/u', my_strtolower((string)$t['subject'])), function ($w) { return my_strlen($w) >= 4; }));
    if (!$words) return [];
    usort($words, function ($a, $b) { return my_strlen($b) - my_strlen($a); });
    $words = array_slice($words, 0, 4);
    $like = implode(' OR ', array_map(function ($w) use ($db) { return "subject LIKE '%" . $db->escape_string_like($w) . "%'"; }, $words));
    $q = $db->simple_select('threads', '*', 'visible=1 AND tid<>' . (int)$t['tid'] . " AND closed NOT LIKE 'moved|%' AND ($like)",
                            ['order_by' => 'lastpost', 'order_dir' => 'DESC', 'limit' => 40]);
    $forums = yf_forums();
    $cand = [];
    while ($x = $db->fetch_array($q)) {
        if (!yf_can($perms, $x['fid'], 'canview') || !yf_can($perms, $x['fid'], 'canviewthreads')) continue;
        $s = my_strtolower((string)$x['subject']);
        $score = 0;
        foreach ($words as $w) if (my_strpos($s, $w) !== false) $score++;
        $cand[] = [$score, yf_thread_out($x) + ['forumName' => $forums[$x['fid']]['name'] ?? '']];
    }
    usort($cand, function ($a, $b) { return $b[0] - $a[0]; });
    return array_map(function ($c) { return $c[1]; }, array_slice($cand, 0, 5));
}

/** MyBB mesaj ikonları (resim) */
function yf_icons() {
    global $cache, $mybb;
    $out = [];
    foreach (($cache->read('posticons') ?: []) as $i) {
        $path = preg_match('#^https?://#', $i['path']) ? $i['path'] : rtrim($mybb->settings['bburl'], '/') . '/' . ltrim($i['path'], '/');
        $out[] = ['id' => (int)$i['iid'], 'name' => $i['name'], 'url' => str_replace('{theme}', 'images', $path)];
    }
    return $out;
}

// ---------- Yönlendirme: ?r=/api/... (PATH_INFO da desteklenir) ----------
$route = $_GET['r'] ?? ($_SERVER['PATH_INFO'] ?? '/api/info');
$method = $_SERVER['REQUEST_METHOD'];
$page = max(1, (int)($_GET['page'] ?? 1));

if ($method === 'GET' && $route === '/api/info') {
    yf_out(['name' => $mybb->settings['bbname'], 'software' => 'mybb', 'version' => $mybb->version,
            'canRegister' => false, 'registerUrl' => empty($mybb->settings['disableregs']) ? $mybb->settings['bburl'] . '/member.php?action=register' : null,
            'closed' => !empty($mybb->settings['boardclosed']), 'closedMessage' => !empty($mybb->settings['boardclosed']) ? (string)$mybb->settings['boardclosed_reason'] : '',
            'lostpwUrl' => $mybb->settings['bburl'] . '/member.php?action=lostpw', 'captcha' => false, 'email' => false]);
}

if ($method === 'GET' && $route === '/api/index') {
    $u = yf_auth_user();
    $perms = yf_perms($u);
    $all = yf_forums();
    $cats = [];
    foreach (yf_children($all, 0, $perms) as $c) {
        $forums = $c['type'] === 'c' ? yf_children($all, $c['fid'], $perms) : [$c];
        $cats[] = ['fid' => (int)$c['fid'], 'name' => $c['type'] === 'c' ? $c['name'] : 'Forumlar', 'description' => strip_tags($c['description']),
                   'forums' => array_map(function ($f) use ($all, $perms) { return yf_forum_out($f, $all, $perms); }, $forums)];
    }
    $stats = $cache->read('stats');
    $online = [];
    $q = $db->query("SELECT DISTINCT u.* FROM " . TABLE_PREFIX . "sessions s JOIN " . TABLE_PREFIX . "users u ON u.uid=s.uid
                     WHERE s.uid>0 AND s.time>" . (TIME_NOW - 900) . " AND u.invisible=0 ORDER BY u.username LIMIT 50");
    while ($o = $db->fetch_array($q)) $online[] = yf_user($o);
    // Son konular (görülebilen forumlardan)
    $visible = [];
    foreach ($all as $f) if ($f['type'] === 'f' && yf_can($perms, $f['fid'], 'canview') && yf_can($perms, $f['fid'], 'canviewthreads')
        && empty($perms[$f['fid']]['canonlyviewownthreads'])) $visible[] = (int)$f['fid'];
    $latest = [];
    if ($visible) {
        $q = $db->simple_select('threads', '*', 'visible=1 AND fid IN (' . implode(',', $visible) . ") AND closed NOT LIKE 'moved|%'",
                                ['order_by' => 'lastpost', 'order_dir' => 'DESC', 'limit' => 5]);
        while ($t = $db->fetch_array($q)) $latest[] = yf_thread_out($t) + ['forumName' => $all[$t['fid']]['name'] ?? ''];
    }
    $buddyIds = $u ? array_filter(array_map('intval', explode(',', (string)$u['buddylist']))) : [];
    $onlineBuddies = array_values(array_filter($online, function ($x) use ($buddyIds) { return in_array($x['uid'], $buddyIds, true); }));
    [$by, $bm, $bd] = yf_today();
    yf_out(['birthdays' => yf_birthdays_on($bm, $bd), 'announcements' => yf_active_announcements(0), 'icons' => yf_icons(), 'onlineBuddies' => $onlineBuddies, 'unreadPms' => $u ? (int)$u['unreadpms'] : 0, 'latest' => $latest, 'categories' => $cats,
            'stats' => ['members' => (int)$stats['numusers'], 'threads' => (int)$stats['numthreads'], 'posts' => (int)$stats['numposts'],
                        'newestMember' => $stats['lastuid'] ? ['uid' => (int)$stats['lastuid'], 'username' => $stats['lastusername']] : null],
            'online' => $online]);
}

if ($method === 'GET' && preg_match('#^/api/forum/(\d+)$#', $route, $m)) {
    $fid = (int)$m[1];
    $u = yf_auth_user();
    $perms = yf_perms($u);
    $all = yf_forums();
    $f = $all[$fid] ?? null;
    if (!$f || $f['type'] !== 'f' || !yf_can($perms, $fid, 'canview')) yf_fail(404, 'Forum bulunamadı');
    $subs = array_map(function ($s) use ($all, $perms) { return yf_forum_out($s, $all, $perms); }, yf_children($all, $fid, $perms));
    $threads = [];
    $pages = 1;
    if (yf_can($perms, $fid, 'canviewthreads')) {
        $own = yf_can($perms, $fid, 'canonlyviewownthreads') && $u ? ' AND uid=' . (int)$u['uid'] : '';
        $pf = (int)($_GET['prefix'] ?? 0);
        $where = "fid=$fid AND visible=1 AND closed NOT LIKE 'moved|%'" . $own . ($pf ? " AND prefix=$pf" : '');
        // MyBB forumdisplay.php: datecut (gün), sortby, order
        $cutDays = (int)($_GET['datecut'] ?? 0);
        if ($cutDays > 0) $where .= ' AND lastpost>=' . (TIME_NOW - $cutDays * 86400);
        $sortCol = ['lastpost' => 'lastpost', 'subject' => 'subject', 'replies' => 'replies', 'views' => 'views',
                    'starter' => 'username', 'started' => 'dateline', 'rating' => '(totalratings/GREATEST(numratings,1))'][$_GET['sort'] ?? 'lastpost'] ?? 'lastpost';
        $sortDir = ($_GET['order'] ?? '') === 'asc' ? 'ASC' : 'DESC';
        $total = (int)$db->fetch_field($db->simple_select('threads', 'COUNT(*) AS c', $where), 'c');
        $tpp = yf_pp($u, 'tpp');
        $pages = max(1, (int)ceil($total / $tpp));
        $page = min($page, $pages);
        $q = $db->simple_select('threads', '*', $where, ['order_by' => 'sticky DESC, ' . $sortCol, 'order_dir' => $sortDir,
                                'limit' => $tpp, 'limit_start' => ($page - 1) * $tpp]);
        while ($t = $db->fetch_array($q)) $threads[] = yf_thread_out($t, $u);
    }
    yf_out(['prefixes' => yf_prefixes_for($fid, $u), 'announcements' => yf_active_announcements($fid),
            'forum' => ['fid' => $fid, 'name' => $f['name'], 'description' => strip_tags($f['description']), 'breadcrumb' => yf_breadcrumb($all, $fid),
                        'canPostThreads' => $u && yf_can($perms, $fid, 'canpostthreads') && (int)$f['open'] === 1,
                        'rules' => ((int)($f['rulestype'] ?? 0) > 0 && trim((string)($f['rules'] ?? '')) !== '')
                            ? ['title' => (string)($f['rulestitle'] ?: 'Forum Kuralları'), 'text' => trim(strip_tags((string)$f['rules']))] : null,
                        'subscribed' => $u && (int)$db->fetch_field($db->simple_select('forumsubscriptions', 'COUNT(*) AS c', "fid=$fid AND uid=" . (int)$u['uid']), 'c') > 0],
            'subforums' => $subs, 'threads' => $threads, 'page' => $page, 'pages' => $pages]);
}

if ($method === 'GET' && preg_match('#^/api/thread/(\d+)$#', $route, $m)) {
    $tid = (int)$m[1];
    $u = yf_auth_user();
    $perms = yf_perms($u);
    $t = get_thread($tid);
    if (!$t || (int)$t['visible'] !== 1 || !yf_can($perms, $t['fid'], 'canview') || !yf_can($perms, $t['fid'], 'canviewthreads')) yf_fail(404, 'Konu bulunamadı');
    $db->update_query('threads', ['views' => 'views+1'], "tid=$tid", 1, true);
    yf_app_session($u, 'showthread.php?tid=' . $tid);
    $total = (int)$db->fetch_field($db->simple_select('posts', 'COUNT(*) AS c', "tid=$tid AND visible=1"), 'c');
    $ppp = yf_pp($u, 'ppp');
    $pages = max(1, (int)ceil($total / $ppp));
    $focusPid = 0;
    $go = $_GET['goto'] ?? '';
    $posBefore = function ($cond) use ($db, $tid) {
        return (int)$db->fetch_field($db->simple_select('posts', 'COUNT(*) AS c', "tid=$tid AND visible=1 AND $cond"), 'c');
    };
    if ($go === 'unread' && $u) {
        $rt = yf_readtime($u, $tid, $t['fid']);
        $first = $db->fetch_array($db->simple_select('posts', 'pid,dateline', "tid=$tid AND visible=1 AND dateline>$rt", ['order_by' => 'dateline', 'limit' => 1]));
        if (!$first) $first = $db->fetch_array($db->simple_select('posts', 'pid,dateline', "tid=$tid AND visible=1", ['order_by' => 'dateline', 'order_dir' => 'DESC', 'limit' => 1]));
        if ($first) { $focusPid = (int)$first['pid']; $page = intdiv($posBefore('dateline<' . (int)$first['dateline']), $ppp) + 1; }
    } elseif ($go === 'last') {
        $page = $pages;
    } elseif (!empty($_GET['pid'])) {
        $fp = get_post((int)$_GET['pid']);
        if ($fp && (int)$fp['tid'] === $tid) { $focusPid = (int)$fp['pid']; $page = intdiv($posBefore('dateline<' . (int)$fp['dateline']), $ppp) + 1; }
    }
    $page = min(max(1, $page), $pages);
    $rows = [];
    $q = $db->simple_select('posts', 'pid,tid,uid,username,message,dateline,edittime,edituid,editreason,icon', "tid=$tid AND visible=1",
                            ['order_by' => 'dateline', 'order_dir' => 'ASC', 'limit' => $ppp, 'limit_start' => ($page - 1) * $ppp]);
    while ($p = $db->fetch_array($q)) $rows[] = $p;
    $users = yf_users_by_id(array_column($rows, 'uid'));
    $fid = (int)$t['fid'];
    $mod = $u && is_moderator($fid, '', $u['uid']);
    $canEditOwn = yf_can($perms, $fid, 'caneditposts');
    $atts = yf_attachments_for(array_column($rows, 'pid'));
    $ignored = $u ? array_filter(array_map('intval', explode(',', (string)$u['ignorelist']))) : [];
    $posts = array_map(function ($p) use ($users, $u, $mod, $canEditOwn, $atts, $ignored) {
        return ['attachments' => $atts[(int)$p['pid']] ?? [], 'pid' => (int)$p['pid'], 'tid' => (int)$p['tid'], 'uid' => (int)$p['uid'], 'username' => $p['username'],
                'message' => $p['message'], 'dateline' => yf_ms($p['dateline']), 'author' => yf_user($users[(int)$p['uid']] ?? null),
                'canEdit' => $u && ($mod || ($canEditOwn && (int)$p['uid'] === (int)$u['uid'])),
                'ignored' => in_array((int)$p['uid'], $ignored, true), 'editdateline' => yf_ms($p['edittime'] ?? 0),
                'editreason' => (string)($p['editreason'] ?? ''), 'icon' => (int)($p['icon'] ?? 0), 'hasHistory' => false,
                'reported' => $u && $GLOBALS['db']->fetch_field($GLOBALS['db']->simple_select('reportedcontent', 'COUNT(*) AS c',
                    "type='post' AND id=" . (int)$p['pid'] . " AND reporters LIKE '%i:" . (int)$u['uid'] . ";%'"), 'c') > 0];
    }, $rows);
    $rx = yf_reactions_for(array_column($rows, 'pid'), $u);
    foreach ($posts as &$pp) {
        $pp['message'] = yf_filter($pp['message']);
        $pp['reactions'] = $rx[$pp['pid']]['counts'] ?? (object)[];
        $pp['myReaction'] = $rx[$pp['pid']]['mine'] ?? '';
    }
    unset($pp);
    // okundu işaretle (MyBB mark_thread_read)
    if ($u && $rows) {
        require_once MYBB_ROOT . 'inc/functions_indicators.php';
        $GLOBALS['mybb']->user = $u;
        mark_thread_read($tid, $fid);
    }
    $myRating = $u ? (int)$db->fetch_field($db->simple_select('threadratings', 'rating', "tid=$tid AND uid=" . (int)$u['uid']), 'rating') : 0;
    $all = yf_forums();
    $canReply = $u && yf_can($perms, $fid, 'canpostreplys') && ($t['closed'] !== '1' || $mod);
    $subscribed = $u && $db->fetch_field($db->simple_select('threadsubscriptions', 'COUNT(*) AS c', "tid=$tid AND uid=" . (int)$u['uid']), 'c') > 0;
    yf_out(['poll' => yf_poll_out($t, $u),
            'thread' => yf_thread_out($t) + ['breadcrumb' => yf_breadcrumb($all, $t['fid']), 'canModerate' => (bool)$mod, 'canReply' => (bool)$canReply,
                'subscribed' => (bool)$subscribed, 'myRating' => $myRating, 'canEditPrefix' => $u && ($mod || (int)$t['uid'] === (int)$u['uid']),
                'prefixes' => yf_prefixes_for($fid, $u),
                'solvedPid' => yf_solution_pid($tid), 'canSolve' => $u && ($mod || (int)$t['uid'] === (int)$u['uid']),
                'bookmarked' => yf_bookmarked($tid, $u)],
            'viewers' => yf_thread_viewers($tid, $u)['users'], 'guestViewers' => yf_thread_viewers($tid, $u)['guests'],
            'similar' => $page === 1 ? yf_similar_threads($t, $perms) : [],
            'posts' => $posts, 'page' => $page, 'pages' => $pages, 'perPage' => $ppp, 'focusPid' => $focusPid]);
}

if ($method === 'POST' && $route === '/api/login') {
    $b = yf_body();
    $name = trim((string)($b['username'] ?? ''));
    $row = $db->fetch_array($db->simple_select('users', 'uid,loginattempts,loginlockoutexpiry', "username='" . $db->escape_string($name) . "'", ['limit' => 1]));
    if ($row && (int)$row['loginlockoutexpiry'] > TIME_NOW) {
        yf_fail(429, 'Çok fazla hatalı deneme. ' . ceil(((int)$row['loginlockoutexpiry'] - TIME_NOW) / 60) . ' dakika sonra tekrar dene.');
    }
    $u = validate_password_from_username($name, (string)($b['password'] ?? ''));
    if (!$u) {
        if ($row) {
            $max = max(1, (int)($mybb->settings['failedlogincount'] ?? 5));
            $n = (int)$row['loginattempts'] + 1;
            $upd = ['loginattempts' => $n];
            if ($n >= $max) { $upd['loginlockoutexpiry'] = TIME_NOW + max(1, (int)($mybb->settings['failedlogintime'] ?? 15)) * 60; $upd['loginattempts'] = 0; }
            $db->update_query('users', $upd, 'uid=' . (int)$row['uid']);
        }
        yf_fail(401, 'Kullanıcı adı veya şifre hatalı');
    }
    $db->update_query('users', ['loginattempts' => 0, 'loginlockoutexpiry' => 0], 'uid=' . (int)$u['uid']);
    if (yf_is_banned($u)) yf_fail(403, yf_ban_text($u['uid']));
    $u = get_user($u['uid']);
    if (empty($u['loginkey'])) { $u['loginkey'] = generate_loginkey(); $db->update_query('users', ['loginkey' => $u['loginkey']], 'uid=' . (int)$u['uid']); }
    yf_out(['token' => $u['uid'] . '_' . $u['loginkey'], 'user' => yf_user($u, true)]);
}

if ($method === 'GET' && $route === '/api/search') {
    $u = yf_auth_user();
    $perms = yf_perms($u);
    $q = trim((string)($_GET['q'] ?? ''));
    $authorName = trim((string)($_GET['author'] ?? ''));
    $onlyFid = (int)($_GET['fid'] ?? 0); $days = (int)($_GET['days'] ?? 0); $titles = ($_GET['titles'] ?? '') === '1';
    if (my_strlen($q) < 3 && $authorName === '') yf_fail(400, 'Arama en az 3 karakter olmalı (ya da yazar seç)');
    $author = null;
    if ($authorName !== '') {
        $author = $db->fetch_array($db->simple_select('users', 'uid,username', "username='" . $db->escape_string($authorName) . "'", ['limit' => 1]));
        if (!$author) yf_fail(404, 'Bu kullanıcı adında üye yok');
    }
    $all = yf_forums();
    $allowed = null;
    if ($onlyFid) { $allowed = [$onlyFid]; foreach ($all as $f) if (in_array((string)$onlyFid, explode(',', (string)$f['parentlist']), true)) $allowed[] = (int)$f['fid']; }
    $fids = [];
    foreach ($all as $f) if ($f['type'] === 'f' && yf_can($perms, $f['fid'], 'canview') && yf_can($perms, $f['fid'], 'canviewthreads')
        && empty($perms[$f['fid']]['canonlyviewownthreads']) && (int)$f['active'] === 1 && (!$allowed || in_array((int)$f['fid'], $allowed, true))) $fids[(int)$f['fid']] = $f['name'];
    if (!$fids) yf_out(['query' => $q, 'results' => [], 'page' => 1, 'pages' => 1, 'total' => 0]);
    $in = implode(',', array_keys($fids));
    $cond = ["p.visible=1", "t.visible=1", "t.fid IN ($in)"];
    if ($author) $cond[] = 'p.uid=' . (int)$author['uid'];
    if ($days > 0) $cond[] = 'p.dateline>' . (TIME_NOW - $days * 86400);
    if ($q !== '') {
        $like = $db->escape_string_like($q);
        $cond[] = $titles ? "(t.subject LIKE '%$like%' AND p.pid=t.firstpost)" : "(p.message LIKE '%$like%' OR (t.subject LIKE '%$like%' AND p.pid=t.firstpost))";
    }
    $order = ($_GET['sort'] ?? '') === 'replies' ? 't.replies DESC, p.dateline DESC' : 'p.dateline DESC';
    $res = $db->query("SELECT p.pid, p.tid, p.uid, p.username, p.message, p.dateline, t.subject, t.fid, t.replies, t.prefix FROM " . TABLE_PREFIX . "posts p
            JOIN " . TABLE_PREFIX . "threads t ON t.tid=p.tid WHERE " . implode(' AND ', $cond) . " ORDER BY $order LIMIT 300");
    $seen = []; $all2 = [];
    while ($r = $db->fetch_array($res)) {
        if (isset($seen[$r['tid']])) continue;
        $seen[$r['tid']] = 1;
        $plain = yf_filter(preg_replace('/\[[^\]]*\]/', '', $r['message']));
        $i = $q === '' ? false : (function_exists('mb_stripos') ? mb_stripos($plain, $q, 0, 'UTF-8') : stripos($plain, $q));
        $start = $i === false ? 0 : max(0, $i - 40);
        $all2[] = ['tid' => (int)$r['tid'], 'pid' => (int)$r['pid'], 'subject' => yf_filter($r['subject']), 'fid' => (int)$r['fid'],
                  'forumName' => $fids[(int)$r['fid']], 'uid' => (int)$r['uid'], 'username' => $r['username'], 'replies' => (int)$r['replies'],
                  'dateline' => yf_ms($r['dateline']), 'snippet' => ($start > 0 ? '…' : '') . my_substr($plain, $start, 160), 'prefix' => yf_prefix((int)$r['prefix'])];
        if (count($all2) >= 100) break;
    }
    $pages = max(1, (int)ceil(count($all2) / YF_PER_PAGE));
    $page = min($page, $pages);
    yf_out(['query' => $q, 'results' => array_slice($all2, ($page - 1) * YF_PER_PAGE, YF_PER_PAGE), 'page' => $page, 'pages' => $pages, 'total' => count($all2)]);
}

if ($method === 'POST' && preg_match('#^/api/post/(\d+)/(edit|delete)$#', $route, $m)) {
    $u = yf_require_user();
    $p = get_post((int)$m[1]);
    if (!$p || (int)$p['visible'] !== 1) yf_fail(404, 'Mesaj bulunamadı');
    $t = get_thread($p['tid']);
    $fid = (int)$t['fid'];
    $perms = yf_perms($u);
    $mod = is_moderator($fid, $m[2] === 'edit' ? 'caneditposts' : 'candeleteposts', $u['uid']);
    $own = (int)$p['uid'] === (int)$u['uid'] && yf_can($perms, $fid, $m[2] === 'edit' ? 'caneditposts' : 'candeleteposts');
    if (!$mod && !$own) yf_fail(403, 'Bu mesajı değiştirme iznin yok');
    if (!$mod && $t['closed'] === '1') yf_fail(403, 'Bu konu kilitli');
    yf_as_user($u);
    if ($m[2] === 'edit') {
        require_once MYBB_ROOT . 'inc/datahandlers/post.php';
        $ph = new PostDataHandler('update');
        $ph->action = 'post';
        $ph->set_data(['pid' => (int)$p['pid'], 'tid' => (int)$p['tid'], 'fid' => $fid, 'subject' => $p['subject'],
                       'message' => (string)(yf_body()['message'] ?? ''), 'edit_uid' => (int)$u['uid'],
                       'editreason' => my_substr(trim((string)(yf_body()['reason'] ?? '')), 0, 150), 'icon' => (int)(yf_body()['icon'] ?? $p['icon'])]);
        if (!$ph->validate_post()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
        $ph->update_post();
        $p = get_post($p['pid']);
        yf_out(['pid' => (int)$p['pid'], 'tid' => (int)$p['tid'], 'uid' => (int)$p['uid'], 'username' => $p['username'],
                'message' => $p['message'], 'dateline' => yf_ms($p['dateline']), 'author' => yf_user(get_user($p['uid'])), 'canEdit' => true]);
    }
    // Geri alınabilir silme (MyBB "soft delete"); moderatör panelindeki Silinenler'den geri alınır
    $moderation = yf_moderation();
    if ((int)$t['firstpost'] === (int)$p['pid']) {
        if (!$mod && !yf_can($perms, $fid, 'candeletethreads')) yf_fail(403, 'Konuyu silme iznin yok');
        $moderation->soft_delete_threads([(int)$t['tid']]);
        if ($mod && (int)$p['uid'] !== (int)$u['uid']) log_moderator_action(['fid' => $fid, 'tid' => (int)$t['tid']], 'Yerel Forum: konu silindi');
        yf_out(['deletedThread' => true, 'tid' => (int)$t['tid'], 'fid' => $fid]);
    }
    $moderation->soft_delete_posts([(int)$p['pid']]);
    if ($mod && (int)$p['uid'] !== (int)$u['uid']) log_moderator_action(['fid' => $fid, 'tid' => (int)$t['tid'], 'pid' => (int)$p['pid']], 'Yerel Forum: mesaj silindi');
    yf_out(['deletedThread' => false, 'tid' => (int)$t['tid'], 'fid' => $fid]);
}

if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/moderate$#', $route, $m)) {
    $u = yf_require_user();
    $t = get_thread((int)$m[1]);
    if (!$t) yf_fail(404, 'Konu bulunamadı');
    $tid = (int)$t['tid']; $fid = (int)$t['fid'];
    $b = yf_body();
    $action = (string)($b['action'] ?? '');
    yf_as_user($u);
    if ($action === 'merge') {
        if (!is_moderator($fid, 'canmanagethreads', $u['uid'])) yf_fail(403, 'Bu işlem için moderatör olmalısın');
        preg_match('/(?:tid=|thread-)(\d+)|^\s*(\d+)\s*$/', (string)($b['into'] ?? ''), $mm);
        $into = get_thread((int)(($mm[1] ?? '') ?: ($mm[2] ?? 0)));
        if (!$into) yf_fail(400, 'Birleştirilecek konu bulunamadı (konu numarası ya da bağlantısı gir)');
        if ((int)$into['tid'] === $tid) yf_fail(400, 'Bir konu kendisiyle birleştirilemez');
        $subject = trim((string)($b['subject'] ?? '')) ?: $into['subject'];
        yf_moderation()->merge_threads($tid, (int)$into['tid'], $db->escape_string($subject));
        log_moderator_action(['fid' => (int)$into['fid'], 'tid' => (int)$into['tid']], 'Yerel Forum: konular birleştirildi #' . $tid);
        yf_out(['deleted' => true, 'fid' => $fid, 'mergedInto' => (int)$into['tid']]);
    }
    yf_thread_action($u, $t, $action, $b);
    if ($action === 'delete') yf_out(['deleted' => true, 'fid' => $fid]);
    yf_out(['deleted' => false] + yf_thread_out(get_thread($tid, true)));
}


// ---------- Üye listesi ----------
if ($method === 'GET' && $route === '/api/members') {
    $perms = $mybb->usergroup; // misafir izinleri global.php'den
    $q = trim((string)($_GET['q'] ?? ''));
    $sortMap = ['username' => 'username ASC', 'postnum' => 'postnum DESC', 'reputation' => 'reputation DESC', 'regdate' => 'regdate ASC'];
    $order = $sortMap[$_GET['sort'] ?? 'regdate'] ?? 'regdate ASC';
    $where = '1=1';
    if ($q !== '') $where .= " AND username LIKE '%" . $db->escape_string_like($q) . "%'";
    $total = (int)$db->fetch_field($db->simple_select('users', 'COUNT(*) AS c', $where), 'c');
    $pages = max(1, (int)ceil($total / YF_PER_PAGE));
    $page = min($page, $pages);
    $list = [];
    $res = $db->query('SELECT * FROM ' . TABLE_PREFIX . "users WHERE $where ORDER BY $order LIMIT " . (($page - 1) * YF_PER_PAGE) . ', ' . YF_PER_PAGE);
    while ($r = $db->fetch_array($res)) $list[] = yf_user($r, true);
    yf_out(['members' => $list, 'page' => $page, 'pages' => $pages, 'total' => $total]);
}

// ---------- Kullanıcı Kontrol Paneli: imza + avatar ----------
if ($method === 'POST' && $route === '/api/ucp/profile') {
    $u = yf_require_user();
    $b = yf_body();
    $perm = usergroup_permissions($u['usergroup'] . (!empty($u['additionalgroups']) ? ',' . $u['additionalgroups'] : ''));
    $upd = [];
    if (isset($b['signature'])) {
        if (empty($perm['canusesig'])) yf_fail(403, 'Grubun imza kullanamaz');
        $sig = (string)$b['signature'];
        $max = (int)($mybb->settings['siglength'] ?? 255);
        if ($max > 0 && my_strlen($sig) > $max) yf_fail(400, "İmza en fazla $max karakter olabilir");
        $upd['signature'] = $db->escape_string($sig);
    }
    if (isset($b['avatar'])) {
        $a = trim((string)$b['avatar']);
        if ($a !== '') {
            if (empty($mybb->settings['allowremoteavatars'])) yf_fail(403, 'Bu forumda uzak avatar kapalı; avatarı siteden yükle');
            if (!preg_match('#^https?://\S+$#i', $a)) yf_fail(400, 'Avatar adresi http:// veya https:// ile başlamalı');
            $upd['avatar'] = $db->escape_string($a);
            $upd['avatartype'] = 'remote';
        } else {
            $upd['avatar'] = ''; $upd['avatartype'] = '';
        }
    }
    if (isset($b['customTitle'])) {
        if (empty($perm['cancustomtitle'])) yf_fail(403, 'Grubun özel unvan kullanamaz');
        $upd['usertitle'] = $db->escape_string(my_substr(trim((string)$b['customTitle']), 0, (int)($mybb->settings['customtitlemaxlength'] ?? 40)));
    }
    if (isset($b['profile']) && is_array($b['profile'])) {
        $pr = $b['profile'];
        if (isset($pr['website'])) {
            $w = trim((string)$pr['website']);
            if ($w !== '' && !preg_match('#^https?://\S+$#i', $w)) yf_fail(400, 'Web sitesi http:// veya https:// ile başlamalı');
            $upd['website'] = $db->escape_string($w);
        }
        if (isset($pr['birthday'])) {
            $d = trim((string)$pr['birthday']);
            if ($d === '') $upd['birthday'] = '';
            elseif (preg_match('/^(\d{4})-(\d{2})-(\d{2})$/', $d, $mm) && checkdate((int)$mm[2], (int)$mm[3], (int)$mm[1])) $upd['birthday'] = (int)$mm[3] . '-' . (int)$mm[2] . '-' . (int)$mm[1];
            else yf_fail(400, 'Doğum tarihi YYYY-AA-GG biçiminde olmalı');
        }
        $uf = [];
        if (isset($pr['location'])) $uf['fid1'] = $db->escape_string(my_substr((string)$pr['location'], 0, 60));
        if (isset($pr['bio'])) $uf['fid2'] = $db->escape_string(my_substr((string)$pr['bio'], 0, 1000));
        if ($uf) {
            $exists = $db->fetch_field($db->simple_select('userfields', 'COUNT(*) AS c', 'ufid=' . (int)$u['uid']), 'c');
            if ($exists) $db->update_query('userfields', $uf, 'ufid=' . (int)$u['uid']);
            else $db->insert_query('userfields', $uf + ['ufid' => (int)$u['uid']]);
        }
    }
    if ($upd) $db->update_query('users', $upd, 'uid=' . (int)$u['uid']);
    yf_out(yf_user(get_user($u['uid']), true));
}

// ---------- KP: avatar yükleme ----------
if ($method === 'POST' && $route === '/api/ucp/avatar') {
    $u = yf_require_user();
    yf_as_user($u);
    if (empty($mybb->usergroup['canuploadavatars'])) yf_fail(403, 'Grubun avatar yükleyemez');
    if (empty($_FILES['file']) || (int)$_FILES['file']['error'] !== 0) yf_fail(400, 'Dosya alınamadı');
    require_once MYBB_ROOT . 'inc/functions_upload.php';
    $av = upload_avatar($_FILES['file'], (int)$u['uid']);
    if (!empty($av['error'])) yf_fail(400, strip_tags(is_array($av['error']) ? implode(' ', $av['error']) : $av['error']));
    $dims = (!empty($av['width']) && !empty($av['height'])) ? (int)$av['width'] . '|' . (int)$av['height'] : '';
    $db->update_query('users', ['avatar' => $db->escape_string($av['avatar'] . '?dateline=' . TIME_NOW), 'avatardimensions' => $dims, 'avatartype' => 'upload'], 'uid=' . (int)$u['uid']);
    yf_out(yf_user(get_user($u['uid']), true));
}

// ---------- KP: şifre değiştirme (MyBB UserDataHandler) ----------
if ($method === 'POST' && $route === '/api/ucp/password') {
    $u = yf_require_user();
    $b = yf_body();
    if (!validate_password_from_uid((int)$u['uid'], (string)($b['current'] ?? ''))) yf_fail(403, 'Mevcut şifre yanlış');
    yf_as_user($u);
    require_once MYBB_ROOT . 'inc/datahandlers/user.php';
    $uh = new UserDataHandler('update');
    $uh->set_data(['uid' => (int)$u['uid'], 'password' => (string)($b['password'] ?? ''), 'password2' => (string)($b['password'] ?? '')]);
    if (!$uh->validate_user()) yf_fail(400, implode(' ', array_map('strip_tags', $uh->get_friendly_errors())));
    $uh->update_user();
    $n = get_user((int)$u['uid']);
    yf_out(['ok' => true, 'token' => $n['uid'] . '_' . $n['loginkey']]);
}

// ---------- KP: kullanıcı adı değiştirme ----------
if ($method === 'POST' && $route === '/api/ucp/username') {
    $u = yf_require_user();
    $b = yf_body();
    if (!validate_password_from_uid((int)$u['uid'], (string)($b['password'] ?? ''))) yf_fail(403, 'Şifre yanlış');
    yf_as_user($u);
    if (empty($mybb->usergroup['canchangename'])) yf_fail(403, 'Grubun kullanıcı adını değiştiremez');
    require_once MYBB_ROOT . 'inc/datahandlers/user.php';
    $uh = new UserDataHandler('update');
    $uh->set_data(['uid' => (int)$u['uid'], 'username' => trim((string)($b['username'] ?? ''))]);
    if (!$uh->validate_user()) yf_fail(400, implode(' ', array_map('strip_tags', $uh->get_friendly_errors())));
    $uh->update_user();
    yf_out(yf_user(get_user((int)$u['uid']), true));
}

// ---------- KP: tercihler + görünmezlik ----------
if ($method === 'POST' && $route === '/api/ucp/prefs') {
    $u = yf_require_user();
    $b = yf_body();
    $allowed = [10, 15, 20, 25, 30, 50];
    $upd = [];
    foreach (['ppp', 'tpp'] as $k) if (isset($b[$k])) {
        if (!in_array((int)$b[$k], $allowed, true)) yf_fail(400, 'Geçersiz sayfa boyutu');
        $upd[$k] = (int)$b[$k];
    }
    if (isset($b['invisible'])) $upd['invisible'] = $b['invisible'] ? 1 : 0;
    if ($upd) $db->update_query('users', $upd, 'uid=' . (int)$u['uid']);
    $n = get_user((int)$u['uid']);
    yf_out(['prefs' => ['ppp' => yf_pp($n, 'ppp'), 'tpp' => yf_pp($n, 'tpp')], 'invisible' => (bool)$n['invisible']]);
}

// ---------- KP: arkadaş / engel listeleri ----------
function yf_idlist($s) { return array_values(array_unique(array_filter(array_map('intval', explode(',', (string)$s))))); }
if ($method === 'GET' && $route === '/api/ucp/lists') {
    $u = yf_require_user();
    $map = function ($ids) { return array_values(array_map(function ($x) { return yf_user($x, true); }, yf_users_by_id($ids))); };
    yf_out(['buddies' => $map(yf_idlist($u['buddylist'])), 'ignored' => $map(yf_idlist($u['ignorelist'])),
            'prefs' => ['ppp' => yf_pp($u, 'ppp'), 'tpp' => yf_pp($u, 'tpp')], 'invisible' => (bool)$u['invisible'],
            'emailVerified' => (int)$u['usergroup'] !== 5, 'email' => (string)$u['email']]);
}
if ($method === 'POST' && preg_match('#^/api/user/(\d+)/(buddy|ignore)$#', $route, $m)) {
    $u = yf_require_user();
    $tid = (int)$m[1];
    if ($tid === (int)$u['uid']) yf_fail(400, 'Kendini ekleyemezsin');
    if (!get_user($tid)) yf_fail(404, 'Üye bulunamadı');
    $key = $m[2] === 'buddy' ? 'buddylist' : 'ignorelist';
    $other = $key === 'buddylist' ? 'ignorelist' : 'buddylist';
    $list = array_values(array_diff(yf_idlist($u[$key]), [$tid]));
    $olist = yf_idlist($u[$other]);
    if ((yf_body()['on'] ?? true) !== false) { $list[] = $tid; $olist = array_values(array_diff($olist, [$tid])); }
    $db->update_query('users', [$key => implode(',', $list), $other => implode(',', $olist)], 'uid=' . (int)$u['uid']);
    yf_out(['buddies' => $key === 'buddylist' ? $list : $olist, 'ignored' => $key === 'ignorelist' ? $list : $olist]);
}

// ---------- Üyenin mesajları / konuları ----------
if ($method === 'GET' && preg_match('#^/api/user/(\d+)/(posts|threads)$#', $route, $m)) {
    $t = get_user((int)$m[1]);
    if (!$t) yf_fail(404, 'Üye bulunamadı');
    $me = yf_auth_user();
    $perms = yf_perms($me);
    $fids = [];
    foreach (yf_forums() as $f) if ($f['type'] === 'f' && yf_can($perms, $f['fid'], 'canview') && yf_can($perms, $f['fid'], 'canviewthreads')
        && empty($perms[$f['fid']]['canonlyviewownthreads'])) $fids[(int)$f['fid']] = $f['name'];
    $out = []; $total = 0; $pages = 1;
    if ($fids) {
        $in = implode(',', array_keys($fids)); $uid = (int)$t['uid'];
        $sqlBase = $m[2] === 'threads'
            ? 'FROM ' . TABLE_PREFIX . 'threads t JOIN ' . TABLE_PREFIX . "posts p ON p.pid=t.firstpost WHERE t.uid=$uid AND t.visible=1 AND t.fid IN ($in)"
            : 'FROM ' . TABLE_PREFIX . 'posts p JOIN ' . TABLE_PREFIX . "threads t ON t.tid=p.tid WHERE p.uid=$uid AND p.visible=1 AND t.visible=1 AND t.fid IN ($in)";
        $total = (int)$db->fetch_field($db->query("SELECT COUNT(*) AS c $sqlBase"), 'c');
        $pages = max(1, (int)ceil($total / YF_PER_PAGE));
        $page = min($page, $pages);
        $res = $db->query("SELECT p.pid, p.tid, p.message, p.dateline, t.subject, t.fid $sqlBase ORDER BY p.dateline DESC LIMIT " . (($page - 1) * YF_PER_PAGE) . ', ' . YF_PER_PAGE);
        while ($r = $db->fetch_array($res)) {
            $out[] = ['tid' => (int)$r['tid'], 'pid' => (int)$r['pid'], 'subject' => $r['subject'], 'fid' => (int)$r['fid'], 'forumName' => $fids[(int)$r['fid']],
                      'uid' => (int)$t['uid'], 'username' => $t['username'], 'dateline' => yf_ms($r['dateline']),
                      'snippet' => my_substr(preg_replace('/\[[^\]]*\]/', '', $r['message']), 0, 160)];
        }
    }
    yf_out(['query' => $t['username'], 'results' => $out, 'page' => $page, 'pages' => $pages, 'total' => $total]);
}

// ---------- E-posta işleri MyBB sitesinde yapılır ----------
if ($method === 'POST' && in_array($route, ['/api/lostpw', '/api/resetpw', '/api/verify', '/api/verify/send'], true)) {
    $url = $route === '/api/lostpw' || $route === '/api/resetpw' ? '/member.php?action=lostpw' : '/member.php?action=resendactivation';
    yf_fail(403, 'Bu işlem sitenin kendi sayfasından yapılır: ' . $mybb->settings['bburl'] . $url);
}
if ($method === 'GET' && $route === '/api/captcha') yf_fail(404, 'Kayıt sitede yapılır');

// ---------- İtibar ----------
if (preg_match('#^/api/user/(\d+)/rep$#', $route, $m)) {
    $target = get_user((int)$m[1]);
    if (!$target) yf_fail(404, 'Üye bulunamadı');
    $tuid = (int)$target['uid'];
    if ($method === 'GET') {
        $me = yf_auth_user();
        $list = [];
        $res = $db->query('SELECT r.*, u.* FROM ' . TABLE_PREFIX . 'reputation r LEFT JOIN ' . TABLE_PREFIX . "users u ON u.uid=r.adduid
                           WHERE r.uid=$tuid ORDER BY r.dateline DESC LIMIT 50");
        $mine = 0;
        while ($r = $db->fetch_array($res)) {
            $list[] = ['value' => (int)$r['reputation'], 'comment' => (string)$r['comments'], 'dateline' => yf_ms($r['dateline']), 'from' => yf_user($r)];
            if ($me && (int)$r['adduid'] === (int)$me['uid'] && (int)$r['pid'] === 0) $mine = (int)$r['reputation'] > 0 ? 1 : -1;
        }
        yf_out(['reputation' => (int)$target['reputation'], 'mine' => $mine, 'list' => $list]);
    }
    if ($method === 'POST') {
        $u = yf_require_user();
        if (empty($mybb->settings['enablereputation'])) yf_fail(403, 'Bu forumda itibar sistemi kapalı');
        if ((int)$u['uid'] === $tuid) yf_fail(400, 'Kendine itibar veremezsin');
        $perm = usergroup_permissions($u['usergroup'] . (!empty($u['additionalgroups']) ? ',' . $u['additionalgroups'] : ''));
        if (empty($perm['cangivereputations'])) yf_fail(403, 'Grubun itibar veremez');
        $b = yf_body();
        $v = (int)($b['value'] ?? 0);
        $v = $v > 0 ? max(1, (int)$perm['reputationpower']) : ($v < 0 ? -max(1, (int)$perm['reputationpower']) : 0);
        if ($v < 0 && empty($mybb->settings['negrep'])) yf_fail(403, 'Olumsuz itibar kapalı');
        $db->delete_query('reputation', "uid=$tuid AND adduid=" . (int)$u['uid'] . ' AND pid=0');
        if ($v !== 0) {
            $db->insert_query('reputation', ['uid' => $tuid, 'adduid' => (int)$u['uid'], 'pid' => 0, 'reputation' => $v,
                                             'dateline' => TIME_NOW, 'comments' => $db->escape_string(my_substr((string)($b['comment'] ?? ''), 0, 200))]);
        }
        $sum = (int)$db->fetch_field($db->simple_select('reputation', 'SUM(reputation) AS s', "uid=$tuid"), 's');
        $db->update_query('users', ['reputation' => $sum], "uid=$tuid");
        yf_out(['reputation' => $sum, 'given' => $v <=> 0]);
    }
}

// ---------- Özel Mesajlar (private.php) ----------
// MyBB 1.8 klasörleri: 1 Gelen, 2 Gönderilmiş, 3 Taslaklar, 4 Çöp Kutusu; users.pmfolders = "1**$%%$2**$%%$3**$%%$4**$%%$5**Ad"
function yf_pm_folders($u) {
    $names = [1 => 'Gelen Kutusu', 2 => 'Gönderilmiş', 3 => 'Taslaklar', 4 => 'Çöp Kutusu'];
    $out = [];
    $raw = trim((string)($u['pmfolders'] ?? ''));
    if ($raw === '') $raw = '1**$%%$2**$%%$3**$%%$4**';
    foreach (explode('$%%$', $raw) as $part) {
        $x = explode('**', $part, 2);
        $id = (int)$x[0];
        if ($id === 0) $id = 1;   // MyBB 1.6'dan kalma "0" gelen kutusu
        $name = $id <= 4 ? $names[$id] ?? '' : (string)($x[1] ?? '');
        if ($id <= 4 && trim((string)($x[1] ?? '')) !== '') $name = $x[1];
        $out[$id] = ['id' => $id, 'name' => $name, 'custom' => $id > 4];
    }
    foreach ($names as $id => $n) if (!isset($out[$id])) $out[$id] = ['id' => $id, 'name' => $n, 'custom' => false];
    ksort($out);
    return array_values($out);
}
function yf_pm_save_folders($u, $folders) {
    global $db;
    $parts = [];
    foreach ($folders as $f) $parts[] = $f['id'] . '**' . ($f['custom'] ? str_replace(['$%%$', '**'], '', $f['name']) : '');
    $db->update_query('users', ['pmfolders' => $db->escape_string(implode('$%%$', $parts))], 'uid=' . (int)$u['uid']);
}
function yf_pm_out($p, $full) {
    global $db;
    $rec = @my_unserialize($p['recipients']);
    $toids = array_map('intval', (array)($rec['to'] ?? []));
    if (!$toids && (int)$p['toid']) $toids = [(int)$p['toid']];
    $users = yf_users_by_id(array_merge([(int)$p['fromid']], $toids));
    $recips = [];
    foreach ($toids as $id) if (isset($users[$id])) $recips[] = yf_user($users[$id]);
    $o = ['pmid' => (int)$p['pmid'], 'folder' => (int)$p['folder'], 'subject' => $p['subject'], 'dateline' => yf_ms($p['dateline']),
          'read' => (int)$p['status'] !== 0, 'from' => yf_user($users[(int)$p['fromid']] ?? null), 'to' => $recips[0] ?? null,
          'recipients' => $recips, 'receipt' => (int)$p['receipt'] > 0];
    if ((int)$p['folder'] === 2 && (int)$p['receipt'] > 0) {
        // Okundu bilgisi: alıcıların kopyalarında receipt=2 + readtime
        $o['readBy'] = [];
        $q = $db->simple_select('privatemessages', 'uid, readtime', 'fromid=' . (int)$p['fromid'] . ' AND dateline=' . (int)$p['dateline'] .
            " AND folder!=2 AND folder!=3 AND receipt=2 AND uid!=" . (int)$p['fromid']);
        while ($r = $db->fetch_array($q)) $o['readBy'][] = ['uid' => (int)$r['uid'], 'username' => (yf_users_by_id([$r['uid']])[(int)$r['uid']]['username'] ?? '?'), 'readAt' => yf_ms($r['readtime'])];
    }
    if ((int)$p['folder'] === 3) $o['draftTo'] = implode(', ', array_map(function ($x) { return $x['username']; }, $recips));
    if ($full) $o['message'] = $p['message'];
    return $o;
}
function yf_pm_get($u, $pmid) {
    global $db;
    $p = $db->fetch_array($db->simple_select('privatemessages', '*', 'pmid=' . (int)$pmid . ' AND uid=' . (int)$u['uid']));
    if (!$p) yf_fail(404, 'Mesaj bulunamadı');
    return $p;
}
if (strpos($route, '/api/pm') === 0) {
    $u = yf_require_user();
    if (empty($mybb->settings['enablepms'])) yf_fail(403, 'Bu forumda özel mesajlar kapalı');
}
if ($method === 'GET' && $route === '/api/pm') {
    $fq = (string)($_GET['folder'] ?? '');
    $folder = $fq === 'sent' ? 2 : max(1, (int)$fq);
    $folders = yf_pm_folders($u);
    if (!in_array($folder, array_column($folders, 'id'), true)) yf_fail(404, 'Klasör bulunamadı');
    $where = 'uid=' . (int)$u['uid'] . " AND folder=$folder";
    $total = (int)$db->fetch_field($db->simple_select('privatemessages', 'COUNT(*) AS c', $where), 'c');
    $pages = max(1, (int)ceil($total / YF_PER_PAGE));
    $page = min($page, $pages);
    $out = [];
    $q = $db->simple_select('privatemessages', '*', $where, ['order_by' => 'dateline', 'order_dir' => 'DESC', 'limit' => YF_PER_PAGE, 'limit_start' => ($page - 1) * YF_PER_PAGE]);
    while ($p = $db->fetch_array($q)) $out[] = yf_pm_out($p, false);
    foreach ($folders as &$f) {
        $f['count'] = (int)$db->fetch_field($db->simple_select('privatemessages', 'COUNT(*) AS c', 'uid=' . (int)$u['uid'] . ' AND folder=' . $f['id']), 'c');
        $f['unread'] = (int)$db->fetch_field($db->simple_select('privatemessages', 'COUNT(*) AS c', 'uid=' . (int)$u['uid'] . ' AND status=0 AND folder=' . $f['id']), 'c');
    }
    unset($f);
    yf_out(['folder' => $folder, 'messages' => $out, 'page' => $page, 'pages' => $pages, 'unread' => (int)$u['unreadpms'], 'folders' => $folders]);
}
if ($route === '/api/pm/folders') {
    $folders = yf_pm_folders($u);
    if ($method === 'POST') {
        $b = yf_body();
        $nameOk = function ($n) use ($folders) {
            $v = my_substr(trim((string)$n), 0, 30);
            if ($v === '') yf_fail(400, 'Klasör adı boş olamaz');
            foreach ($folders as $f) if (my_strtolower($f['name']) === my_strtolower($v)) yf_fail(409, 'Bu adda bir klasör zaten var');
            return $v;
        };
        if (isset($b['create'])) {
            if (count($folders) >= 24) yf_fail(400, 'En fazla 20 klasör açabilirsin');
            $folders[] = ['id' => max(array_column($folders, 'id')) + 1, 'name' => $nameOk($b['create']), 'custom' => true];
        } elseif (isset($b['rename'])) {
            $found = false;
            foreach ($folders as &$f) if ($f['id'] === (int)$b['rename'] && $f['custom']) { $f['name'] = $nameOk($b['name'] ?? ''); $found = true; }
            unset($f);
            if (!$found) yf_fail(400, 'Hazır klasörlerin adı değiştirilemez');
        } elseif (isset($b['delete'])) {
            $id = (int)$b['delete'];
            if ($id <= 4 || !in_array($id, array_column($folders, 'id'), true)) yf_fail(400, 'Hazır klasörler silinemez');
            $folders = array_values(array_filter($folders, function ($f) use ($id) { return $f['id'] !== $id; }));
            $db->update_query('privatemessages', ['folder' => 1], 'uid=' . (int)$u['uid'] . " AND folder=$id");
        } else yf_fail(400, 'Geçersiz işlem');
        yf_pm_save_folders($u, $folders);
    }
    yf_out(['folders' => $folders]);
}
if ($method === 'POST' && $route === '/api/pm/trash/empty') {
    $n = (int)$db->fetch_field($db->simple_select('privatemessages', 'COUNT(*) AS c', 'uid=' . (int)$u['uid'] . ' AND folder=4'), 'c');
    $db->delete_query('privatemessages', 'uid=' . (int)$u['uid'] . ' AND folder=4');
    update_pm_count((int)$u['uid']);
    yf_out(['ok' => true, 'count' => $n]);
}
if ($method === 'GET' && preg_match('#^/api/pm/(\d+)$#', $route, $m)) {
    $p = yf_pm_get($u, $m[1]);
    if ((int)$p['status'] === 0) {
        $upd = ['status' => 1, 'readtime' => TIME_NOW];
        if ((int)$p['receipt'] === 1) $upd['receipt'] = 2;   // gönderene okundu bilgisi
        $db->update_query('privatemessages', $upd, 'pmid=' . (int)$p['pmid']);
        update_pm_count((int)$u['uid']);
        $p['status'] = 1;
    }
    yf_out(yf_pm_out($p, true));
}
function yf_pm_handler($u, $b, $draft) {
    global $mybb;
    yf_as_user($u);
    if (!$draft && empty($mybb->usergroup['cansendpms'])) yf_fail(403, 'Özel mesaj gönderme iznin yok');
    $to = is_array($b['to'] ?? null) ? $b['to'] : preg_split('/[,;]/', (string)($b['to'] ?? ''));
    $to = array_values(array_filter(array_map('trim', $to), 'strlen'));
    if (!$draft && !$to) yf_fail(400, 'Alıcı yaz');
    if (count($to) > 5) yf_fail(400, 'En fazla 5 alıcıya aynı anda gönderebilirsin');
    require_once MYBB_ROOT . 'inc/datahandlers/pm.php';
    $ph = new PMDataHandler();
    $ph->set_data(['subject' => (string)($b['subject'] ?? ''), 'message' => (string)($b['message'] ?? ''), 'icon' => 0,
                   'fromid' => (int)$u['uid'], 'do' => '', 'pmid' => '', 'ipaddress' => my_inet_pton(get_ip()),
                   'to' => $to, 'bcc' => [], 'saveasdraft' => $draft ? 1 : 0,
                   'options' => ['signature' => 1, 'disablesmilies' => 0, 'savecopy' => ($b['saveCopy'] ?? true) === false ? 0 : 1,
                                 'readreceipt' => empty($b['receipt']) ? 0 : 1, 'savedraft' => $draft ? 1 : 0]]);
    if (!$ph->validate_pm()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
    return $ph->insert_pm();
}
if ($method === 'POST' && $route === '/api/pm/send') {
    $b = yf_body();
    yf_pm_handler($u, $b, false);
    if (!empty($b['draftId'])) $db->delete_query('privatemessages', 'pmid=' . (int)$b['draftId'] . ' AND uid=' . (int)$u['uid'] . ' AND folder=3');
    $p = $db->fetch_array($db->simple_select('privatemessages', '*', 'uid=' . (int)$u['uid'] . ' AND folder=2', ['order_by' => 'pmid', 'order_dir' => 'DESC', 'limit' => 1]));
    yf_out($p ? yf_pm_out($p, true) : ['ok' => true]);
}
if ($method === 'POST' && $route === '/api/pm/draft') {
    $b = yf_body();
    if (trim((string)($b['message'] ?? '')) === '' && trim((string)($b['subject'] ?? '')) === '') yf_fail(400, 'Boş taslak kaydedilmez');
    if (trim((string)($b['subject'] ?? '')) === '') $b['subject'] = '[Konusuz]';
    yf_pm_handler($u, $b, true);
    if (!empty($b['pmid'])) $db->delete_query('privatemessages', 'pmid=' . (int)$b['pmid'] . ' AND uid=' . (int)$u['uid'] . ' AND folder=3');
    $p = $db->fetch_array($db->simple_select('privatemessages', '*', 'uid=' . (int)$u['uid'] . ' AND folder=3', ['order_by' => 'pmid', 'order_dir' => 'DESC', 'limit' => 1]));
    yf_out(yf_pm_out($p, true));
}
if ($method === 'POST' && preg_match('#^/api/pm/(\d+)/move$#', $route, $m)) {
    $p = yf_pm_get($u, $m[1]);
    $to = (int)(yf_body()['folder'] ?? 0);
    if (!in_array($to, array_column(yf_pm_folders($u), 'id'), true)) yf_fail(404, 'Klasör bulunamadı');
    if ($to === 3 || (int)$p['folder'] === 3) yf_fail(400, 'Taslaklar klasörüne taşınamaz');
    $db->update_query('privatemessages', ['folder' => $to, 'deletetime' => $to === 4 ? TIME_NOW : 0], 'pmid=' . (int)$p['pmid']);
    update_pm_count((int)$u['uid']);
    $p['folder'] = $to;
    yf_out(yf_pm_out($p, false));
}
if ($method === 'POST' && preg_match('#^/api/pm/(\d+)/delete$#', $route, $m)) {
    $p = yf_pm_get($u, $m[1]);
    $f = (int)$p['folder'];
    if ($f === 4 || $f === 3) $db->delete_query('privatemessages', 'pmid=' . (int)$p['pmid']);
    else $db->update_query('privatemessages', ['folder' => 4, 'deletetime' => TIME_NOW], 'pmid=' . (int)$p['pmid']);
    update_pm_count((int)$u['uid']);
    yf_out(['ok' => true, 'trashed' => $f !== 4 && $f !== 3]);
}

if ($method === 'POST' && $route === '/api/register') {
    yf_fail(403, 'Üye kaydı sitenin kendi sayfasından yapılır: ' . $mybb->settings['bburl'] . '/member.php?action=register');
}

if ($method === 'POST' && $route === '/api/logout') yf_out(['ok' => true]);

if ($method === 'GET' && $route === '/api/me') {
    $u = yf_require_user();
    yf_out(yf_user($u, true) + ['unreadPms' => (int)$u['unreadpms'], 'warnPoints' => (int)$u['warningpoints'],
        'warnPercent' => min(100, (int)$u['warningpoints'] * 100 / max(1, (int)($mybb->settings['maxwarningpoints'] ?? 10)))]);
}

if ($method === 'GET' && preg_match('#^/api/user/(\d+)$#', $route, $m)) {
    $u = get_user((int)$m[1]);
    if (!$u) yf_fail(404, 'Üye bulunamadı');
    yf_out(yf_user($u, true));
}


// ---------- Parti 3: moderasyon (Moderation sınıfı + MyBB tabloları) ----------
function yf_moderation() {
    require_once MYBB_ROOT . 'inc/class_moderation.php';
    return new Moderation;
}
function yf_require_mod($fid = '', $perm = '') {
    $u = yf_require_user();
    if (!is_moderator($fid, $perm, $u['uid'])) yf_fail(403, 'Bu işlem için moderatör olmalısın');
    yf_as_user($u);
    return $u;
}
function yf_banned_gid() {
    global $cache;
    foreach ((array)$cache->read('usergroups') as $g) if (!empty($g['isbannedgroup'])) return (int)$g['gid'];
    return 7;
}
function yf_is_banned($u) {
    global $cache, $db;
    $g = $cache->read('usergroups')[(int)$u['usergroup']] ?? null;
    if (!$g || empty($g['isbannedgroup'])) return false;
    // Süresi dolan yasak (MyBB bunu zamanlanmış görevle kaldırır; görev gecikirse burada kaldırılır)
    $bn = $db->fetch_array($db->simple_select('banned', '*', 'uid=' . (int)$u['uid']));
    if ($bn && (int)$bn['lifted'] > 0 && (int)$bn['lifted'] <= TIME_NOW) {
        $db->update_query('users', ['usergroup' => (int)$bn['oldgroup'], 'additionalgroups' => $db->escape_string($bn['oldadditionalgroups']),
            'displaygroup' => (int)$bn['olddisplaygroup']], 'uid=' . (int)$u['uid']);
        $db->delete_query('banned', 'uid=' . (int)$u['uid']);
        return false;
    }
    return true;
}
function yf_ban_text($uid) {
    global $db;
    $b = $db->fetch_array($db->simple_select('banned', '*', 'uid=' . (int)$uid));
    $t = 'Bu hesap yasaklandı' . (!empty($b['reason']) ? ': ' . $b['reason'] : '');
    return $t . (!empty($b['lifted']) ? ' (bitiş: ' . my_date('d.m.Y H:i', $b['lifted']) . ')' : ' (süresiz)');
}
function yf_thread_action($u, $t, $action, $b) {
    $tid = (int)$t['tid']; $fid = (int)$t['fid'];
    $need = ['stick' => 'canstickunstickthreads', 'unstick' => 'canstickunstickthreads', 'close' => 'canopenclosethreads',
             'open' => 'canopenclosethreads', 'delete' => 'cansoftdeletethreads', 'move' => 'canmanagethreads'][$action] ?? null;
    if (!$need) yf_fail(400, 'Geçersiz işlem');
    if (!is_moderator($fid, $need, $u['uid']) && !($action === 'delete' && is_moderator($fid, 'candeletethreads', $u['uid']))) yf_fail(403, 'Bu işlem için yetkin yok');
    $mod = yf_moderation();
    switch ($action) {
        case 'stick': $mod->stick_threads($tid); break;
        case 'unstick': $mod->unstick_threads($tid); break;
        case 'close': $mod->close_threads($tid); break;
        case 'open': $mod->open_threads($tid); break;
        case 'delete': $mod->soft_delete_threads([$tid]); break;   // geri alınabilir silme
        case 'move':
            $to = get_forum((int)($b['fid'] ?? 0));
            if (!$to || $to['type'] !== 'f') yf_fail(400, 'Hedef forum bulunamadı');
            if ((int)$to['fid'] === $fid) return;
            $mod->move_thread($tid, (int)$to['fid'], 'move');
            break;
    }
    log_moderator_action(['fid' => $fid, 'tid' => $tid], 'Yerel Forum: ' . $action);
}

if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/split$#', $route, $m)) {
    $t = get_thread((int)$m[1]);
    if (!$t) yf_fail(404, 'Konu bulunamadı');
    $u = yf_require_mod($t['fid'], 'canmanagethreads');
    $b = yf_body();
    $pids = array_values(array_filter(array_map('intval', (array)($b['pids'] ?? []))));
    if (!$pids) yf_fail(400, 'Bölünecek mesajları seç');
    $valid = [];
    $q = $db->simple_select('posts', 'pid', 'tid=' . (int)$t['tid'] . ' AND pid IN (' . implode(',', $pids) . ')');
    while ($r = $db->fetch_array($q)) $valid[] = (int)$r['pid'];
    $all = (int)$db->fetch_field($db->simple_select('posts', 'COUNT(*) AS c', 'tid=' . (int)$t['tid']), 'c');
    if (!$valid) yf_fail(400, 'Bölünecek mesajları seç');
    if (count($valid) >= $all) yf_fail(400, 'Tüm mesajlar taşınamaz; en az bir mesaj konuda kalmalı');
    $fid = (int)($b['fid'] ?? 0) ?: (int)$t['fid'];
    $f = get_forum($fid);
    if (!$f || $f['type'] !== 'f') yf_fail(400, 'Hedef forum bulunamadı');
    $subject = trim((string)($b['subject'] ?? '')) ?: '[Bölündü] ' . $t['subject'];
    $newtid = yf_moderation()->split_posts($valid, (int)$t['tid'], $fid, $db->escape_string(my_substr($subject, 0, 120)));
    log_moderator_action(['fid' => (int)$t['fid'], 'tid' => (int)$t['tid']], 'Yerel Forum: konu bölündü → ' . (int)$newtid);
    yf_out(yf_thread_out(get_thread($newtid, true)) + ['from' => (int)$t['tid']]);
}

if ($method === 'POST' && $route === '/api/moderate/bulk') {
    $u = yf_require_mod();
    $b = yf_body();
    $tids = array_slice(array_values(array_unique(array_filter(array_map('intval', (array)($b['tids'] ?? []))))), 0, 200);
    if (!$tids) yf_fail(400, 'Konu seçilmedi');
    $n = 0;
    foreach ($tids as $tid) {
        $t = get_thread($tid, true);
        if (!$t) continue;
        yf_thread_action($u, $t, (string)($b['action'] ?? ''), $b);
        $n++;
    }
    yf_out(['ok' => true, 'count' => $n]);
}

function yf_entry_out($kind, $t, $p, $idbase, $posts) {
    return ['id' => $idbase, 'kind' => $kind, 'tid' => (int)$t['tid'], 'fid' => (int)$t['fid'], 'forumName' => (string)(get_forum($t['fid'])['name'] ?? ''),
            'subject' => $t['subject'], 'author' => yf_user(get_user($p['uid'])), 'posts' => $posts,
            'snippet' => my_substr(trim(preg_replace('/\s+/', ' ', preg_replace('/\[[^\]]*\]/', '', $p['message']))), 0, 160),
            'dateline' => yf_ms($p['dateline']), 'by' => '', 'reason' => ''];
}
/** Onay kuyruğu (visible=0) ya da silinenler (visible=-1). id: konu = tid*2+1, mesaj = pid*2 */
function yf_mod_entries($visible) {
    global $db;
    $out = [];
    $q = $db->simple_select('threads', '*', "visible=$visible", ['order_by' => 'dateline', 'order_dir' => 'DESC', 'limit' => 100]);
    while ($t = $db->fetch_array($q)) {
        if (!is_moderator($t['fid'])) continue;
        $p = get_post($t['firstpost']) ?: ['uid' => $t['uid'], 'message' => '', 'dateline' => $t['dateline']];
        $out[] = yf_entry_out('thread', $t, $p, (int)$t['tid'] * 2 + 1, (int)$t['replies'] + 1);
    }
    $q = $db->query('SELECT p.*, t.subject AS tsubject, t.fid AS tfid FROM ' . TABLE_PREFIX . 'posts p INNER JOIN ' . TABLE_PREFIX . "threads t ON t.tid=p.tid
        WHERE p.visible=$visible AND t.visible=1 AND p.pid!=t.firstpost ORDER BY p.dateline DESC LIMIT 100");
    while ($p = $db->fetch_array($q)) {
        if (!is_moderator($p['tfid'])) continue;
        $out[] = yf_entry_out('post', ['tid' => $p['tid'], 'fid' => $p['tfid'], 'subject' => $p['tsubject']], $p, (int)$p['pid'] * 2, 1);
    }
    usort($out, function ($a, $b) { return $b['dateline'] <=> $a['dateline']; });
    return $out;
}

if ($method === 'GET' && $route === '/api/modcp') {
    $u = yf_require_mod();
    $reports = [];
    $where = ($_GET['closed'] ?? '') === '1' ? "type IN ('post','')" : "reportstatus=0 AND type IN ('post','')";
    $q = $db->simple_select('reportedcontent', '*', $where, ['order_by' => 'dateline', 'order_dir' => 'DESC', 'limit' => 100]);
    while ($r = $db->fetch_array($q)) {
        $p = get_post($r['id']); $t = get_thread($r['id2']);
        $reports[] = ['rid' => (int)$r['rid'], 'pid' => (int)$r['id'], 'tid' => (int)$r['id2'], 'subject' => $t ? $t['subject'] : '(silinmiş konu)',
            'reason' => (string)$r['reason'], 'dateline' => yf_ms($r['dateline']), 'status' => (int)$r['reportstatus'] ? 'closed' : 'open',
            'reporter' => yf_user(get_user($r['uid'])), 'author' => $p ? yf_user(get_user($p['uid'])) : null,
            'snippet' => $p ? my_substr(preg_replace('/\[[^\]]*\]/', '', $p['message']), 0, 160) : '(mesaj silinmiş)', 'exists' => $p && (int)$p['visible'] === 1];
    }
    $banned = [];
    $q = $db->simple_select('banned', '*', '', ['order_by' => 'dateline', 'order_dir' => 'DESC', 'limit' => 200]);
    while ($b = $db->fetch_array($q)) {
        $bu = get_user($b['uid']); if (!$bu) continue;
        $by = get_user($b['admin']);
        $banned[] = ['user' => yf_user($bu), 'by' => $by ? $by['username'] : '', 'reason' => (string)$b['reason'], 'dateline' => yf_ms($b['dateline']), 'until' => yf_ms($b['lifted'])];
    }
    $total = (int)$db->fetch_field($db->simple_select('moderatorlog', 'COUNT(*) AS c'), 'c');
    $pages = max(1, (int)ceil($total / 50)); $lp = min($page, $pages);
    $log = [];
    $q = $db->query('SELECT l.*, u.username FROM ' . TABLE_PREFIX . 'moderatorlog l LEFT JOIN ' . TABLE_PREFIX . 'users u ON u.uid=l.uid ORDER BY l.dateline DESC LIMIT ' . (($lp - 1) * 50) . ', 50');
    $i = 0;
    while ($l = $db->fetch_array($q)) $log[] = ['lid' => ++$i + ($lp - 1) * 50, 'uid' => (int)$l['uid'], 'username' => (string)$l['username'], 'action' => (string)$l['action'],
        'tid' => (int)$l['tid'], 'fid' => (int)$l['fid'], 'pid' => (int)$l['pid'], 'info' => '', 'dateline' => yf_ms($l['dateline'])];
    $queue = yf_mod_entries(0); $trash = yf_mod_entries(-1);
    yf_out(['counts' => ['reports' => count(array_filter($reports, function ($r) { return $r['status'] === 'open'; })), 'queue' => count($queue), 'trash' => count($trash), 'banned' => count($banned)],
            'reports' => $reports, 'queue' => $queue, 'trash' => $trash, 'banned' => $banned, 'log' => $log, 'logPage' => $lp, 'logPages' => $pages,
            'isAdmin' => !empty($mybb->usergroup['cancp'])]);
}

if ($method === 'POST' && preg_match('#^/api/reports/(\d+)/close$#', $route, $m)) {
    $u = yf_require_mod();
    $db->update_query('reportedcontent', ['reportstatus' => 1], 'rid=' . (int)$m[1]);
    $cache->update_reportedcontent();
    log_moderator_action([], 'Yerel Forum: rapor kapatıldı #' . (int)$m[1]);
    yf_out(['ok' => true]);
}

if ($method === 'POST' && preg_match('#^/api/modcp/(queue|trash)/(\d+)/(approve|delete|restore|purge)$#', $route, $m)) {
    $id = (int)$m[2]; $isThread = $id % 2 === 1; $xid = intdiv($id, 2);
    $t = $isThread ? get_thread($xid, true) : null;
    $p = $isThread ? null : get_post($xid);
    if (!$t && !$p) yf_fail(404, 'Kayıt bulunamadı');
    $fid = $t ? (int)$t['fid'] : (int)$p['fid'];
    $u = yf_require_mod($fid);
    $mod = yf_moderation();
    switch ($m[1] . '/' . $m[3]) {
        case 'queue/approve': if (!is_moderator($fid, 'canapproveunapprove' . ($t ? 'threads' : 'posts'), $u['uid'])) yf_fail(403, 'Yetkin yok');
            $t ? $mod->approve_threads([$xid]) : $mod->approve_posts([$xid]); break;
        case 'queue/delete': $t ? $mod->soft_delete_threads([$xid]) : $mod->soft_delete_posts([$xid]); break;
        case 'trash/restore': if (!is_moderator($fid, 'canrestore' . ($t ? 'threads' : 'posts'), $u['uid'])) yf_fail(403, 'Yetkin yok');
            $t ? $mod->restore_threads([$xid]) : $mod->restore_posts([$xid]); break;
        case 'trash/purge': if (!is_moderator($fid, 'candelete' . ($t ? 'threads' : 'posts'), $u['uid'])) yf_fail(403, 'Yetkin yok');
            $t ? $mod->delete_thread($xid) : $mod->delete_post($xid); break;
        default: yf_fail(400, 'Geçersiz işlem');
    }
    log_moderator_action(['fid' => $fid, 'tid' => $t ? $xid : (int)$p['tid'], 'pid' => $t ? 0 : $xid], 'Yerel Forum: ' . $m[1] . ' ' . $m[3]);
    yf_out(['ok' => true]);
}

// ---------- Uyarılar (warnings.php) ----------
function yf_warn_max() { global $mybb; return max(1, (int)($mybb->settings['maxwarningpoints'] ?? 10)); }
if ($method === 'GET' && preg_match('#^/api/user/(\d+)/warnings$#', $route, $m)) {
    $u = yf_require_user();
    $target = get_user((int)$m[1]);
    if (!$target) yf_fail(404, 'Üye bulunamadı');
    $isMod = is_moderator('', 'canwarnusers', $u['uid']) || is_moderator('', '', $u['uid']);
    if ((int)$u['uid'] !== (int)$target['uid'] && !$isMod) yf_fail(403, 'Bu üyenin uyarılarını göremezsin');
    $list = [];
    $q = $db->simple_select('warnings', '*', 'uid=' . (int)$target['uid'], ['order_by' => 'dateline', 'order_dir' => 'DESC']);
    while ($w = $db->fetch_array($q)) {
        $by = get_user($w['issuedby']);
        $title = $w['title'];
        if ($title === '' && $w['tid']) { $wt = $db->fetch_array($db->simple_select('warningtypes', 'title', 'tid=' . (int)$w['tid'])); $title = $wt['title'] ?? ''; }
        $list[] = ['wid' => (int)$w['wid'], 'points' => (int)$w['points'], 'reason' => $title, 'by' => ['uid' => (int)$w['issuedby'], 'username' => $by ? $by['username'] : ''],
            'dateline' => yf_ms($w['dateline']), 'expires' => yf_ms($w['expires']), 'revoked' => (int)$w['daterevoked'] > 0, 'revokeReason' => (string)$w['revokereason'],
            'active' => (int)$w['daterevoked'] === 0 && (int)$w['expired'] === 0 && ((int)$w['expires'] === 0 || (int)$w['expires'] > TIME_NOW)];
    }
    $pts = (int)$target['warningpoints'];
    $bn = yf_is_banned($target) ? $db->fetch_array($db->simple_select('banned', '*', 'uid=' . (int)$target['uid'])) : null;
    yf_out(['uid' => (int)$target['uid'], 'points' => $pts, 'max' => yf_warn_max(), 'percent' => min(100, $pts * 100 / yf_warn_max()),
            'canWarn' => $isMod && (int)$u['uid'] !== (int)$target['uid'] && !empty($mybb->settings['enablewarningsystem']),
            'banned' => $bn ? ['by' => (string)(get_user($bn['admin'])['username'] ?? ''), 'reason' => (string)$bn['reason'], 'until' => yf_ms($bn['lifted'])] : null,
            'warnings' => $list]);
}
if ($method === 'POST' && preg_match('#^/api/user/(\d+)/warn$#', $route, $m)) {
    $u = yf_require_mod('', 'canwarnusers');
    if (empty($mybb->settings['enablewarningsystem'])) yf_fail(403, 'Bu forumda uyarı sistemi kapalı');
    $target = get_user((int)$m[1]);
    if (!$target) yf_fail(404, 'Üye bulunamadı');
    if ((int)$target['uid'] === (int)$u['uid']) yf_fail(400, 'Kendine bu işlemi yapamazsın');
    $b = yf_body();
    $days = max(0, (int)($b['days'] ?? 0));
    require_once MYBB_ROOT . 'inc/datahandlers/warnings.php';
    $wh = new WarningsHandler('insert');
    $wh->set_data(['pid' => (int)($b['pid'] ?? 0), 'type' => 'custom', 'uid' => (int)$target['uid'], 'notes' => '',
                   'custom_reason' => my_substr(trim((string)($b['reason'] ?? '')), 0, 120), 'custom_points' => (int)($b['points'] ?? 0),
                   'expires' => $days, 'expires_period' => $days ? 'days' : 'never']);
    if (!$wh->validate_warning()) yf_fail(400, implode(' ', array_map('strip_tags', $wh->get_friendly_errors())));
    $wh->insert_warning();   // MyBB uyarı seviyesi eylemlerini (yasak, onaya düşme) kendisi uygular
    if (($b['notify'] ?? true) !== false && !empty($mybb->settings['enablepms'])) {
        require_once MYBB_ROOT . 'inc/datahandlers/pm.php';
        $ph = new PMDataHandler();
        $ph->admin_override = true;
        $ph->set_data(['subject' => 'Bir uyarı aldın', 'message' => "Merhaba {$target['username']},\n\n{$u['username']} sana " . (int)$b['points'] . " uyarı puanı verdi.\n\n[b]Neden:[/b] " . (string)($b['reason'] ?? ''),
            'icon' => 0, 'fromid' => (int)$u['uid'], 'toid' => [(int)$target['uid']], 'do' => '', 'pmid' => '', 'ipaddress' => my_inet_pton(get_ip()),
            'options' => ['signature' => 0, 'disablesmilies' => 0, 'savecopy' => 0, 'readreceipt' => 0]]);
        if ($ph->validate_pm()) $ph->insert_pm();
    }
    $target = get_user((int)$target['uid']);
    yf_out(['points' => (int)$target['warningpoints'], 'percent' => min(100, (int)$target['warningpoints'] * 100 / yf_warn_max()), 'autoBanned' => yf_is_banned($target)]);
}
if ($method === 'POST' && preg_match('#^/api/warnings/(\d+)/revoke$#', $route, $m)) {
    $u = yf_require_mod('', 'canwarnusers');
    $w = $db->fetch_array($db->simple_select('warnings', '*', 'wid=' . (int)$m[1]));
    if (!$w) yf_fail(404, 'Uyarı bulunamadı');
    if ((int)$w['daterevoked'] > 0) yf_fail(409, 'Bu uyarı zaten geri alınmış');
    $db->update_query('warnings', ['daterevoked' => TIME_NOW, 'revokedby' => (int)$u['uid'],
        'revokereason' => $db->escape_string(my_substr((string)(yf_body()['reason'] ?? ''), 0, 200))], 'wid=' . (int)$w['wid']);
    if ((int)$w['expired'] === 0) {
        $db->write_query('UPDATE ' . TABLE_PREFIX . 'users SET warningpoints=GREATEST(0, warningpoints-' . (int)$w['points'] . ') WHERE uid=' . (int)$w['uid']);
    }
    log_moderator_action([], 'Yerel Forum: uyarı geri alındı #' . (int)$w['wid']);
    yf_out(['wid' => (int)$w['wid'], 'points' => (int)$w['points'], 'reason' => (string)$w['title'], 'by' => ['uid' => (int)$w['issuedby'], 'username' => ''],
            'dateline' => yf_ms($w['dateline']), 'expires' => yf_ms($w['expires']), 'revoked' => true, 'revokeReason' => '', 'active' => false]);
}

// ---------- Yasaklama (modcp.php?action=banning) ----------
if ($method === 'POST' && preg_match('#^/api/user/(\d+)/(ban|unban)$#', $route, $m)) {
    $u = yf_require_mod('', 'canbanusers');
    $target = get_user((int)$m[1]);
    if (!$target) yf_fail(404, 'Üye bulunamadı');
    if ((int)$target['uid'] === (int)$u['uid']) yf_fail(400, 'Kendine bu işlemi yapamazsın');
    if ($m[2] === 'ban') {
        if (is_super_admin($target['uid']) || ((int)$target['usergroup'] === 4) || (is_moderator('', '', $target['uid']) && empty($mybb->usergroup['cancp']))) yf_fail(403, 'Bu üyeye bu işlemi yapamazsın');
        $b = yf_body();
        $reason = my_substr(trim((string)($b['reason'] ?? '')), 0, 200);
        if (my_strlen($reason) < 3) yf_fail(400, 'Yasaklama nedenini yaz');
        $days = max(0, (int)($b['days'] ?? 0));
        $gid = yf_banned_gid();
        $db->delete_query('banned', 'uid=' . (int)$target['uid']);
        $db->insert_query('banned', ['uid' => (int)$target['uid'], 'gid' => $gid, 'oldgroup' => (int)$target['usergroup'],
            'oldadditionalgroups' => $db->escape_string($target['additionalgroups']), 'olddisplaygroup' => (int)$target['displaygroup'],
            'admin' => (int)$u['uid'], 'dateline' => TIME_NOW, 'bantime' => $days ? "{$days}-0-0" : '---',
            'lifted' => $days ? TIME_NOW + $days * 86400 : 0, 'reason' => $db->escape_string($reason)]);
        $db->update_query('users', ['usergroup' => $gid, 'displaygroup' => 0, 'additionalgroups' => '', 'loginkey' => generate_loginkey()], 'uid=' . (int)$target['uid']);
        log_moderator_action(['uid' => (int)$target['uid'], 'username' => $target['username']], 'Yerel Forum: üye yasaklandı');
    } else {
        $bn = $db->fetch_array($db->simple_select('banned', '*', 'uid=' . (int)$target['uid']));
        if (!$bn) yf_fail(400, 'Bu üye yasaklı değil');
        $db->update_query('users', ['usergroup' => (int)$bn['oldgroup'], 'additionalgroups' => $db->escape_string($bn['oldadditionalgroups']),
            'displaygroup' => (int)$bn['olddisplaygroup']], 'uid=' . (int)$target['uid']);
        $db->delete_query('banned', 'uid=' . (int)$target['uid']);
        log_moderator_action(['uid' => (int)$target['uid'], 'username' => $target['username']], 'Yerel Forum: yasak kaldırıldı');
    }
    yf_out(yf_user(get_user((int)$target['uid']), true));
}

// ================= Parti 5: topluluk sayfaları =================
/** MyBB doğum günü "G-A-YYYY" (YYYY boş olabilir) → bugün doğanlar */
function yf_birthdays_on($m, $d) {
    global $db;
    $out = [];
    $q = $db->simple_select('users', '*', "birthday LIKE '" . (int)$d . '-' . (int)$m . "-%' AND birthdayprivacy='all'", ['limit' => 100]);
    while ($u = $db->fetch_array($q)) {
        $p = explode('-', $u['birthday']);
        $out[] = ['user' => yf_user($u), 'age' => !empty($p[2]) ? (int)my_date('Y') - (int)$p[2] : 0];
    }
    return $out;
}
function yf_tz_offset() { global $mybb; return (float)($mybb->settings['timezoneoffset'] ?? 0) * 3600; }
/** MyBB etkinlik satırı → uygulama biçimi (tarihler site saat diliminde) */
function yf_event_out($e) {
    $off = !empty($e['ignoretimezone']) ? 0 : yf_tz_offset();
    $s = (int)$e['starttime'] + $off; $en = (int)$e['endtime'] ? (int)$e['endtime'] + $off : 0;
    return ['eid' => (int)$e['eid'], 'name' => $e['name'], 'description' => $e['description'], 'date' => gmdate('Y-m-d', $s),
            'endDate' => $en ? gmdate('Y-m-d', $en) : '', 'time' => !empty($e['usingtime']) ? gmdate('H:i', $s) : '', 'private' => !empty($e['private']),
            'author' => yf_user(get_user($e['uid'])), 'dateline' => yf_ms($e['dateline'])];
}
function yf_event_where($u) {
    return 'visible=1 AND (private=0' . ($u ? ' OR uid=' . (int)$u['uid'] : '') . ')';
}
function yf_today() { return explode('-', my_date('Y-n-j', TIME_NOW, '', 0)); }

if ($method === 'GET' && $route === '/api/portal') {
    $u = yf_auth_user();
    $perms = yf_perms($u);
    $fids = array_filter(array_map('intval', explode(',', (string)($mybb->settings['portal_announcementsfid'] ?? '2'))));
    $fids = array_values(array_filter($fids, function ($f) use ($perms) { return yf_can($perms, $f, 'canview') && yf_can($perms, $f, 'canviewthreads'); }));
    $news = [];
    if ($fids) {
        $q = $db->simple_select('threads', '*', 'visible=1 AND fid IN (' . implode(',', $fids) . ')', ['order_by' => 'dateline', 'order_dir' => 'DESC',
            'limit' => max(1, min(10, (int)($mybb->settings['portal_numannouncements'] ?? 5)))]);
        while ($t = $db->fetch_array($q)) {
            $p = get_post($t['firstpost']);
            $news[] = yf_thread_out($t) + ['forumName' => (string)(get_forum($t['fid'])['name'] ?? ''), 'message' => $p ? $p['message'] : '', 'pid' => (int)$t['firstpost'],
                'author' => yf_user(get_user($t['uid']))];
        }
    }
    $upcoming = [];
    $q = $db->simple_select('events', '*', yf_event_where($u) . ' AND starttime BETWEEN ' . (TIME_NOW - 86400) . ' AND ' . (TIME_NOW + 7 * 86400), ['order_by' => 'starttime', 'limit' => 5]);
    while ($e = $db->fetch_array($q)) $upcoming[] = yf_event_out($e);
    $visible = [];
    foreach (yf_forums() as $f) if ($f['type'] === 'f' && yf_can($perms, $f['fid'], 'canview') && yf_can($perms, $f['fid'], 'canviewthreads')) $visible[] = (int)$f['fid'];
    $latest = [];
    if ($visible) {
        $q = $db->simple_select('threads', '*', 'visible=1 AND fid IN (' . implode(',', $visible) . ')', ['order_by' => 'lastpost', 'order_dir' => 'DESC', 'limit' => 10]);
        while ($t = $db->fetch_array($q)) $latest[] = yf_thread_out($t) + ['forumName' => (string)(get_forum($t['fid'])['name'] ?? '')];
    }
    $stats = $cache->read('stats');
    [$y, $m, $d] = yf_today();
    yf_out(['news' => $news, 'upcoming' => $upcoming, 'birthdays' => yf_birthdays_on($m, $d), 'latest' => $latest,
        'stats' => ['members' => (int)$stats['numusers'], 'threads' => (int)$stats['numthreads'], 'posts' => (int)$stats['numposts'],
            'online' => (int)$db->fetch_field($db->simple_select('sessions', 'COUNT(DISTINCT uid) AS c', 'uid>0 AND time>' . (TIME_NOW - 900)), 'c'),
            'guests' => (int)$db->fetch_field($db->simple_select('sessions', 'COUNT(*) AS c', "uid=0 AND sid NOT LIKE 'bot=%' AND time>" . (TIME_NOW - 900)), 'c')],
        'me' => $u ? yf_user($u, true) + ['unreadPms' => (int)$u['unreadpms']] : null]);
}

if ($method === 'GET' && $route === '/api/birthdays') {
    [$y, $m, $d] = yf_today();
    $days = [];
    for ($i = 0; $i < 8; $i++) {
        $ts = mktime(12, 0, 0, (int)$m, (int)$d + $i, (int)$y);
        $l = yf_birthdays_on((int)date('n', $ts), (int)date('j', $ts));
        if ($l) $days[] = ['date' => date('Y-m-d', $ts), 'users' => $l];
    }
    yf_out(['today' => yf_birthdays_on($m, $d), 'days' => $days]);
}

if ($method === 'GET' && $route === '/api/calendar') {
    $u = yf_auth_user();
    [$ty, $tm, $td] = yf_today();
    $y = (int)($_GET['year'] ?? 0) ?: (int)$ty; $mo = (int)($_GET['month'] ?? 0) ?: (int)$tm;
    if ($mo < 1 || $mo > 12 || $y < 1900 || $y > 3000) yf_fail(400, 'Geçersiz tarih');
    $start = gmmktime(0, 0, 0, $mo, 1, $y) - yf_tz_offset(); $end = gmmktime(0, 0, 0, $mo + 1, 1, $y) - yf_tz_offset();
    $events = [];
    $q = $db->simple_select('events', '*', yf_event_where($u) . " AND starttime>=" . ($start - 86400) . " AND starttime<" . ($end + 86400), ['order_by' => 'starttime']);
    while ($e = $db->fetch_array($q)) { $o = yf_event_out($e); if (substr($o['date'], 0, 7) === sprintf('%04d-%02d', $y, $mo)) $events[] = $o; }
    $birthdays = [];
    $q = $db->simple_select('users', '*', "birthday LIKE '%-" . $mo . "-%' AND birthdayprivacy='all'", ['limit' => 300]);
    while ($x = $db->fetch_array($q)) {
        $p = explode('-', $x['birthday']);
        if ((int)$p[1] === $mo) $birthdays[] = ['day' => (int)$p[0], 'user' => yf_user($x), 'age' => !empty($p[2]) ? $y - (int)$p[2] : 0];
    }
    usort($birthdays, function ($a, $b) { return $a['day'] <=> $b['day']; });
    yf_out(['year' => $y, 'month' => $mo, 'today' => sprintf('%04d-%02d-%02d', $ty, $tm, $td), 'events' => $events, 'birthdays' => $birthdays,
        'canAdd' => $u && !empty($mybb->settings['enablecalendar'])]);
}

if ($method === 'GET' && preg_match('#^/api/calendar/event/(\d+)$#', $route, $m)) {
    $u = yf_auth_user();
    $e = $db->fetch_array($db->simple_select('events', '*', 'eid=' . (int)$m[1] . ' AND ' . yf_event_where($u)));
    if (!$e) yf_fail(404, 'Etkinlik bulunamadı');
    yf_out(yf_event_out($e) + ['canEdit' => $u && ((int)$u['uid'] === (int)$e['uid'] || is_moderator('', '', $u['uid']))]);
}

if ($method === 'POST' && $route === '/api/calendar') {
    $u = yf_require_user(); yf_as_user($u);
    if (empty($mybb->settings['enablecalendar'])) yf_fail(403, 'Bu forumda takvim kapalı');
    $b = yf_body();
    $name = my_substr(trim((string)($b['name'] ?? '')), 0, 120);
    if (my_strlen($name) < 3) yf_fail(400, 'Etkinlik adı en az 3 karakter olmalı');
    $date = (string)($b['date'] ?? ''); $endD = (string)($b['endDate'] ?? ''); $time = (string)($b['time'] ?? '');
    $parse = function ($d) { return preg_match('/^(\d{4})-(\d{2})-(\d{2})$/', $d, $mm) && checkdate((int)$mm[2], (int)$mm[3], (int)$mm[1]) ? [(int)$mm[1], (int)$mm[2], (int)$mm[3]] : null; };
    $sd = $parse($date);
    if (!$sd) yf_fail(400, 'Tarih YYYY-AA-GG biçiminde olmalı');
    if ($time !== '' && !preg_match('/^([01]\d|2[0-3]):([0-5]\d)$/', $time, $tt)) yf_fail(400, 'Saat SS:DD biçiminde olmalı');
    $ed = $endD !== '' ? $parse($endD) : null;
    if ($endD !== '' && (!$ed || $endD < $date)) yf_fail(400, 'Bitiş tarihi başlangıçtan önce olamaz');
    $cal = $db->fetch_array($db->simple_select('calendars', 'cid', '', ['order_by' => 'disporder', 'limit' => 1]));
    if (!$cal) yf_fail(500, 'MyBB\'de takvim tanımlı değil');
    $usingTime = $time !== '';
    $start = gmmktime($usingTime ? (int)$tt[1] : 0, $usingTime ? (int)$tt[2] : 0, 0, $sd[1], $sd[2], $sd[0]) - ($usingTime ? yf_tz_offset() : 0);
    $row = ['cid' => (int)$cal['cid'], 'name' => $db->escape_string($name), 'description' => $db->escape_string(my_substr((string)($b['description'] ?? ''), 0, 5000)),
        'visible' => 1, 'private' => empty($b['private']) ? 0 : 1, 'starttime' => $start,
        'endtime' => $ed ? gmmktime(23, 59, 0, $ed[1], $ed[2], $ed[0]) - ($usingTime ? yf_tz_offset() : 0) : 0,
        'timezone' => $db->escape_string((string)($mybb->settings['timezoneoffset'] ?? '0')), 'ignoretimezone' => $usingTime ? 0 : 1, 'usingtime' => $usingTime ? 1 : 0,
        'repeats' => ''];
    if (!empty($b['eid'])) {
        $e = $db->fetch_array($db->simple_select('events', '*', 'eid=' . (int)$b['eid']));
        if (!$e) yf_fail(404, 'Etkinlik bulunamadı');
        if ((int)$e['uid'] !== (int)$u['uid'] && !is_moderator('', '', $u['uid'])) yf_fail(403, 'Bu etkinliği düzenleyemezsin');
        $db->update_query('events', $row, 'eid=' . (int)$e['eid']);
        $eid = (int)$e['eid'];
    } else {
        $eid = (int)$db->insert_query('events', $row + ['uid' => (int)$u['uid'], 'dateline' => TIME_NOW]);
    }
    yf_out(yf_event_out($db->fetch_array($db->simple_select('events', '*', "eid=$eid"))));
}

if ($method === 'POST' && preg_match('#^/api/calendar/event/(\d+)/delete$#', $route, $m)) {
    $u = yf_require_user();
    $e = $db->fetch_array($db->simple_select('events', '*', 'eid=' . (int)$m[1]));
    if (!$e) yf_fail(404, 'Etkinlik bulunamadı');
    if ((int)$e['uid'] !== (int)$u['uid'] && !is_moderator('', '', $u['uid'])) yf_fail(403, 'Bu etkinliği silemezsin');
    $db->delete_query('events', 'eid=' . (int)$e['eid']);
    yf_out(['ok' => true]);
}

if ($method === 'GET' && $route === '/api/team') {
    $groups = [];
    $online = [];
    foreach ((array)$cache->read('usergroups') as $g) {
        if (empty($g['showforumteam'])) continue;
        $members = [];
        $q = $db->simple_select('users', '*', 'usergroup=' . (int)$g['gid'] . ' OR CONCAT(\',\',additionalgroups,\',\') LIKE \'%,' . (int)$g['gid'] . ',%\'', ['order_by' => 'username']);
        while ($x = $db->fetch_array($q)) $members[] = yf_user($x, true);
        if ($members) $groups[] = ['gid' => (int)$g['gid'], 'name' => $g['title'], 'color' => yf_group_color($g['gid']), 'members' => $members];
    }
    // Forum moderatörleri (moderators tablosu)
    $mods = [];
    $q = $db->query('SELECT DISTINCT u.* FROM ' . TABLE_PREFIX . 'moderators m JOIN ' . TABLE_PREFIX . "users u ON u.uid=m.id WHERE m.isgroup=0 ORDER BY u.username");
    while ($x = $db->fetch_array($q)) $mods[] = yf_user($x, true);
    if ($mods) $groups[] = ['gid' => 0, 'name' => 'Forum Moderatörleri', 'color' => null, 'members' => $mods];
    yf_out(['groups' => $groups]);
}

if ($method === 'GET' && $route === '/api/online') {
    $u = yf_auth_user();
    if ($u) yf_as_user($u);
    require_once MYBB_ROOT . 'inc/functions_online.php';
    $isMod = $u && is_moderator('', '', $u['uid']);
    $cut = TIME_NOW - 900;
    $members = []; $seen = []; $hidden = 0; $guests = 0; $guestList = [];
    $q = $db->query('SELECT s.*, u.* FROM ' . TABLE_PREFIX . 'sessions s LEFT JOIN ' . TABLE_PREFIX . "users u ON u.uid=s.uid WHERE s.time>$cut ORDER BY s.time DESC");
    while ($r = $db->fetch_array($q)) {
        $act = fetch_wol_activity($r['location'], (int)$r['nopermission']);
        $text = trim(html_entity_decode(strip_tags(build_friendly_wol_location($act)), ENT_QUOTES, 'UTF-8'));
        $where = ['text' => $text ?: 'Forumda geziniyor', 'type' => !empty($act['tid']) ? 'thread' : (!empty($act['fid']) ? 'forum' : ''),
                  'id' => (int)($act['tid'] ?? ($act['fid'] ?? 0))];
        if ((int)$r['uid'] > 0) {
            if (isset($seen[(int)$r['uid']])) continue;
            $seen[(int)$r['uid']] = 1;
            if (!empty($r['invisible']) && !$isMod && (!$u || (int)$u['uid'] !== (int)$r['uid'])) { $hidden++; continue; }
            $members[] = ['user' => yf_user($r), 'invisible' => !empty($r['invisible']), 'at' => yf_ms($r['time']), 'where' => $where];
        } elseif (strpos((string)$r['sid'], 'bot=') !== 0) {
            $guests++;
            if (count($guestList) < 50) $guestList[] = ['at' => yf_ms($r['time']), 'where' => $where];
        }
    }
    $most = $cache->read('mostonline');
    yf_out(['members' => $members, 'guests' => $guests, 'guestList' => $guestList, 'hidden' => $hidden, 'minutes' => 15,
        'mostOnline' => ['count' => (int)($most['numusers'] ?? 0), 'at' => yf_ms($most['time'] ?? 0)]]);
}

// ================= Parti 4: Yönetim Paneli (MyBB ACP tabloları üzerinden) =================
// Yetki: kullanıcının grubunda "cancp" (yönetim paneline erişim) açık olmalı.
/** Yönetim kaydı: MyBB'nin "adminlog" tablosuna (ACP → Araçlar → Yönetici Kayıtları'nda görünür) */
function yf_admin_log($text) {
    global $db, $mybb;
    $db->insert_query('adminlog', ['uid' => (int)$mybb->user['uid'], 'ipaddress' => $db->escape_binary(my_inet_pton(get_ip())), 'dateline' => TIME_NOW,
        'module' => 'yerelforum', 'action' => 'app', 'data' => $db->escape_string(my_serialize([my_substr($text, 0, 200)]))]);
}
function yf_require_admin() {
    global $mybb;
    $u = yf_require_user();
    yf_as_user($u);
    if (empty($mybb->usergroup['cancp'])) yf_fail(403, 'Sadece yöneticiler');
    return $u;
}
// Uygulamadaki izin adı → MyBB usergroups / forumpermissions sütunu
const YF_PERM_MAP = ['canView' => 'canview', 'canPostThreads' => 'canpostthreads', 'canPostReplies' => 'canpostreplys', 'canPm' => 'cansendpms',
    'canSearch' => 'cansearch', 'canUpload' => 'canpostattachments', 'canRate' => 'canratethreads', 'canGiveRep' => 'cangivereputations',
    'canEditOwn' => 'caneditposts', 'canDeleteOwn' => 'candeleteposts'];
const YF_FORUM_PERM_COLS = ['canview', 'canviewthreads', 'canonlyviewownthreads', 'candlattachments', 'canpostthreads', 'canpostreplys',
    'canonlyreplyownthreads', 'canpostattachments', 'canratethreads', 'caneditposts', 'candeleteposts', 'candeletethreads', 'caneditattachments',
    'canviewdeletionnotice', 'modposts', 'modthreads', 'mod_edit_posts', 'modattachments', 'canpostpolls', 'canvotepolls', 'cansearch'];
function yf_group_out($g) {
    global $db;
    $o = ['gid' => (int)$g['gid'], 'name' => $g['title'], 'color' => (string)(yf_style_color($g['namestyle']) ?? ''),
          'isMod' => !empty($g['canmodcp']), 'isAdmin' => !empty($g['cancp']), 'builtin' => (int)$g['type'] === 1,
          'members' => (int)$db->fetch_field($db->simple_select('users', 'COUNT(*) AS c', 'usergroup=' . (int)$g['gid']), 'c')];
    foreach (YF_PERM_MAP as $k => $col) $o[$k] = !empty($g[$col]);
    return $o;
}
function yf_style_color($style) { return preg_match('/color:\s*(#[0-9a-fA-F]{3,6})/', (string)$style, $m) ? $m[1] : null; }
function yf_forum_tree() {
    global $db;
    $rows = [];
    $q = $db->simple_select('forums', '*', '', ['order_by' => 'disporder']);
    while ($f = $db->fetch_array($q)) $rows[] = $f;
    $perms = [];
    $q = $db->simple_select('forumpermissions', 'fid,gid,canview,canpostthreads,canpostreplys');
    while ($p = $db->fetch_array($q)) $perms[(int)$p['fid']][(int)$p['gid']] = ['canView' => !empty($p['canview']), 'canPostThreads' => !empty($p['canpostthreads']), 'canPostReplies' => !empty($p['canpostreplys'])];
    $out = [];
    $walk = function ($pid, $depth) use (&$walk, &$out, $rows, $perms, $db) {
        foreach ($rows as $f) if ((int)$f['pid'] === $pid) {
            $out[] = ['fid' => (int)$f['fid'], 'type' => $f['type'], 'pid' => (int)$f['pid'], 'name' => $f['name'], 'description' => strip_tags($f['description']),
                'disporder' => (int)$f['disporder'], 'depth' => $depth, 'modposts' => !empty($f['modposts']), 'modthreads' => !empty($f['modthreads']),
                'perms' => (object)($perms[(int)$f['fid']] ?? []), 'threads' => (int)$f['threads']];
            $walk((int)$f['fid'], $depth + 1);
        }
    };
    $walk(0, 0);
    return $out;
}
function yf_ann_out($a) {
    global $cache;
    $forums = $cache->read('forums');
    return ['aid' => (int)$a['aid'], 'fid' => (int)$a['fid'] > 0 ? (int)$a['fid'] : 0, 'forumName' => (int)$a['fid'] > 0 ? (string)($forums[$a['fid']]['name'] ?? '') : '',
            'subject' => $a['subject'], 'message' => $a['message'], 'author' => yf_user(get_user($a['uid'])), 'dateline' => yf_ms($a['startdate']), 'end' => yf_ms($a['enddate'])];
}
/** Etkin duyurular: forumun kendisi + tüm forumlar (MyBB'de fid = -1) */
function yf_active_announcements($fid) {
    global $db;
    $out = [];
    $where = 'startdate<=' . TIME_NOW . ' AND (enddate=0 OR enddate>' . TIME_NOW . ') AND (fid=-1' . ($fid ? ' OR fid=' . (int)$fid : '') . ')';
    $q = $db->simple_select('announcements', '*', $where, ['order_by' => 'startdate', 'order_dir' => 'DESC', 'limit' => 10]);
    while ($a = $db->fetch_array($q)) $out[] = yf_ann_out($a);
    return $out;
}
function yf_admin_settings() {
    global $mybb;
    $s = $mybb->settings;
    return ['boardName' => $s['bbname'], 'description' => '', 'closed' => !empty($s['boardclosed']), 'closedMessage' => (string)$s['boardclosed_reason'],
            'registration' => empty($s['disableregs']), 'floodSeconds' => (int)$s['postfloodsecs'], 'nameChangeDays' => null,
            'minMessageLength' => (int)$s['minmessagelength'], 'floodSecondsEffective' => (int)$s['postfloodsecs'], 'nameChangeDaysEffective' => 0];
}

if ($method === 'GET' && $route === '/api/admin') {
    yf_require_admin();
    $stats = $cache->read('stats');
    $groups = [];
    foreach ((array)$cache->read('usergroups') as $g) $groups[] = yf_group_out($g);
    $anns = [];
    $q = $db->simple_select('announcements', '*', '', ['order_by' => 'startdate', 'order_dir' => 'DESC']);
    while ($a = $db->fetch_array($q)) $anns[] = yf_ann_out($a);
    $bw = [];
    foreach ((array)$cache->read('badwords') as $w) $bw[] = ['id' => (int)$w['bid'], 'find' => $w['badword'], 'replace' => $w['replacement']];
    yf_out(['stats' => ['users' => (int)$stats['numusers'], 'threads' => (int)$stats['numthreads'], 'posts' => (int)$stats['numposts'], 'pms' => 0,
                'queue' => (int)$stats['numunapprovedthreads'] + (int)$stats['numunapprovedposts'],
                'reports' => (int)$db->fetch_field($db->simple_select('reportedcontent', 'COUNT(*) AS c', 'reportstatus=0'), 'c'),
                'banned' => (int)$db->fetch_field($db->simple_select('banned', 'COUNT(*) AS c'), 'c'),
                'online' => (int)$db->fetch_field($db->simple_select('sessions', 'COUNT(*) AS c', 'time>' . (TIME_NOW - 900)), 'c')],
            'settings' => yf_admin_settings(), 'groups' => $groups, 'permKeys' => array_keys(YF_PERM_MAP),
            'forumPermKeys' => ['canView', 'canPostThreads', 'canPostReplies'], 'forums' => yf_forum_tree(), 'announcements' => $anns, 'badwords' => $bw]);
}

if ($method === 'POST' && $route === '/api/admin/settings') {
    $u = yf_require_admin();
    $b = yf_body();
    $map = [];
    if (isset($b['boardName']) && trim($b['boardName']) !== '') $map['bbname'] = my_substr(trim($b['boardName']), 0, 60);
    if (isset($b['closed'])) $map['boardclosed'] = $b['closed'] ? 1 : 0;
    if (isset($b['closedMessage'])) $map['boardclosed_reason'] = my_substr((string)$b['closedMessage'], 0, 300);
    if (isset($b['registration'])) $map['disableregs'] = $b['registration'] ? 0 : 1;
    if (array_key_exists('floodSeconds', $b) && $b['floodSeconds'] !== null && $b['floodSeconds'] !== '') $map['postfloodsecs'] = max(0, min(600, (int)$b['floodSeconds']));
    if (array_key_exists('minMessageLength', $b) && $b['minMessageLength'] !== null && $b['minMessageLength'] !== '') $map['minmessagelength'] = max(1, (int)$b['minMessageLength']);
    foreach ($map as $name => $value) $db->update_query('settings', ['value' => $db->escape_string((string)$value)], "name='" . $db->escape_string($name) . "'");
    rebuild_settings();
    yf_admin_log('Yerel Forum: ayarlar ' . implode(',', array_keys($map)));
    yf_out(yf_admin_settings());
}

function yf_forum_caches() {
    global $cache;
    $cache->update_forums(); $cache->update_forumpermissions();
}
if ($method === 'POST' && $route === '/api/admin/forums') {
    yf_require_admin();
    $b = yf_body();
    $type = ($b['type'] ?? '') === 'c' ? 'c' : 'f';
    $name = my_substr(trim((string)($b['name'] ?? '')), 0, 80);
    if (my_strlen($name) < 2) yf_fail(400, 'Forum adı en az 2 karakter olmalı');
    $pid = $type === 'c' ? 0 : (int)($b['pid'] ?? 0);
    $parent = $pid ? get_forum($pid) : null;
    if ($type === 'f' && !$parent) yf_fail(400, 'Forum bir kategorinin ya da forumun altında olmalı');
    $order = (int)$db->fetch_field($db->simple_select('forums', 'MAX(disporder) AS m', "pid=$pid"), 'm') + 1;
    $fid = $db->insert_query('forums', ['name' => $db->escape_string($name), 'description' => $db->escape_string(my_substr((string)($b['description'] ?? ''), 0, 300)),
        'linkto' => '', 'type' => $type, 'pid' => $pid, 'parentlist' => '', 'disporder' => $order, 'active' => 1, 'open' => 1,
        'allowmycode' => 1, 'allowsmilies' => 1, 'allowimgcode' => 1, 'allowvideocode' => 1, 'allowpicons' => 1, 'allowtratings' => 1,
        'usepostcounts' => 1, 'usethreadcounts' => 1, 'showinjump' => 1, 'style' => 0, 'overridestyle' => 0, 'rulestype' => 0, 'rulestitle' => '', 'rules' => '',
        'defaultdatecut' => 0, 'defaultsortby' => '', 'defaultsortorder' => '', 'password' => '', 'requireprefix' => 0, 'modposts' => 0, 'modthreads' => 0, 'mod_edit_posts' => 0, 'modattachments' => 0]);
    $db->update_query('forums', ['parentlist' => $db->escape_string(($parent ? $parent['parentlist'] . ',' : '') . $fid)], "fid=$fid");
    yf_forum_caches();
    yf_admin_log('Yerel Forum: forum eklendi #' . $fid);
    yf_out(['forums' => yf_forum_tree(), 'fid' => (int)$fid]);
}

if ($method === 'POST' && preg_match('#^/api/admin/forums/(\d+)/(edit|delete|up|down|perms|settings)$#', $route, $m)) {
    yf_require_admin();
    $f = get_forum((int)$m[1]);
    if (!$f) yf_fail(404, 'Forum bulunamadı');
    $fid = (int)$f['fid'];
    $b = yf_body();
    switch ($m[2]) {
        case 'edit': case 'settings':
            $upd = [];
            if (isset($b['name'])) { $n = my_substr(trim($b['name']), 0, 80); if (my_strlen($n) < 2) yf_fail(400, 'Forum adı en az 2 karakter olmalı'); $upd['name'] = $db->escape_string($n); }
            if (isset($b['description'])) $upd['description'] = $db->escape_string(my_substr((string)$b['description'], 0, 300));
            if (isset($b['modposts'])) $upd['modposts'] = $b['modposts'] ? 1 : 0;
            if (isset($b['modthreads'])) $upd['modthreads'] = $b['modthreads'] ? 1 : 0;
            if (isset($b['pid']) && $f['type'] === 'f' && (int)$b['pid'] !== (int)$f['pid']) {
                $np = get_forum((int)$b['pid']);
                if (!$np) yf_fail(400, 'Üst forum bulunamadı');
                if (in_array((string)$fid, explode(',', $np['parentlist']), true)) yf_fail(400, 'Forum kendi altına taşınamaz');
                $upd['pid'] = (int)$np['fid'];
                // Bu forumun ve altındakilerin parentlist'ini yeniden yaz
                $old = $f['parentlist'];
                $new = $np['parentlist'] . ',' . $fid;
                $q = $db->simple_select('forums', 'fid,parentlist', "CONCAT(',',parentlist,',') LIKE '%," . $fid . ",%'");
                while ($r = $db->fetch_array($q)) $db->update_query('forums', ['parentlist' => $db->escape_string($new . substr($r['parentlist'], strlen($old)))], 'fid=' . (int)$r['fid']);
            }
            if ($upd) $db->update_query('forums', $upd, "fid=$fid");
            if ($m[2] === 'settings') { yf_forum_caches(); $f = get_forum($fid); yf_out(['fid' => $fid, 'modposts' => !empty($f['modposts']), 'modthreads' => !empty($f['modthreads'])]); }
            break;
        case 'delete':
            if ((int)$db->fetch_field($db->simple_select('forums', 'COUNT(*) AS c', "pid=$fid"), 'c')) yf_fail(409, 'Önce alt forumları sil ya da taşı');
            $n = (int)$db->fetch_field($db->simple_select('threads', 'COUNT(*) AS c', "fid=$fid"), 'c');
            if ($n) yf_fail(409, "Bu forumda $n konu var; önce konuları başka foruma taşı ya da sil");
            $db->delete_query('forums', "fid=$fid");
            $db->delete_query('forumpermissions', "fid=$fid");
            $db->delete_query('moderators', "fid=$fid");
            $db->delete_query('announcements', "fid=$fid");
            $cache->update_moderators();
            break;
        case 'up': case 'down':
            $sib = [];
            $q = $db->simple_select('forums', 'fid,disporder', 'pid=' . (int)$f['pid'], ['order_by' => 'disporder']);
            while ($r = $db->fetch_array($q)) $sib[] = (int)$r['fid'];
            $i = array_search($fid, $sib, true); $j = $m[2] === 'up' ? $i - 1 : $i + 1;
            if ($j >= 0 && $j < count($sib)) { [$sib[$i], $sib[$j]] = [$sib[$j], $sib[$i]]; }
            foreach ($sib as $k => $x) $db->update_query('forums', ['disporder' => $k + 1], "fid=$x");
            break;
        case 'perms':
            $g = $cache->read('usergroups')[(int)($b['gid'] ?? 0)] ?? null;
            if (!$g) yf_fail(400, 'Grup bulunamadı');
            if (!empty($g['cancp'])) yf_fail(400, 'Yöneticiler her forumu görür; izinleri değiştirilemez');
            $db->delete_query('forumpermissions', "fid=$fid AND gid=" . (int)$g['gid']);
            if (empty($b['reset'])) {
                $row = ['fid' => $fid, 'gid' => (int)$g['gid']];
                foreach (YF_FORUM_PERM_COLS as $c) if (array_key_exists($c, $g)) $row[$c] = (int)$g[$c];
                foreach (['canView' => 'canview', 'canPostThreads' => 'canpostthreads', 'canPostReplies' => 'canpostreplys'] as $k => $c)
                    if (isset($b[$k])) { $row[$c] = $b[$k] ? 1 : 0; if ($c === 'canview') $row['canviewthreads'] = $row[$c]; }
                $db->insert_query('forumpermissions', $row);
            }
            break;
    }
    yf_forum_caches();
    yf_admin_log('Yerel Forum: forum ' . $m[2] . ' #' . $fid);
    yf_out(['forums' => yf_forum_tree()]);
}

if ($method === 'POST' && ($route === '/api/admin/groups' || preg_match('#^/api/admin/groups/(\d+)/(edit|delete)$#', $route, $m))) {
    yf_require_admin();
    $b = yf_body();
    $groups = (array)$cache->read('usergroups');
    if ($route === '/api/admin/groups') {
        $name = my_substr(trim((string)($b['name'] ?? '')), 0, 40);
        if (my_strlen($name) < 2) yf_fail(400, 'Grup adı en az 2 karakter olmalı');
        $base = $db->fetch_array($db->simple_select('usergroups', '*', 'gid=' . (int)($b['copyFrom'] ?? 2)));
        if (!$base) yf_fail(400, 'Grup bulunamadı');
        unset($base['gid']);
        $base['type'] = 2; $base['title'] = $name; $base['cancp'] = 0; $base['issupermod'] = 0;
        $color = preg_match('/^#[0-9a-fA-F]{6}$/', (string)($b['color'] ?? '')) ? $b['color'] : '';
        $base['namestyle'] = $color ? '<span style="color: ' . $color . ';">{username}</span>' : '{username}';
        $db->insert_query('usergroups', array_map(function ($v) use ($db) { return $db->escape_string((string)$v); }, $base));
    } else {
        $gid = (int)$m[1];
        $g = $groups[$gid] ?? null;
        if (!$g) yf_fail(404, 'Grup bulunamadı');
        if ($m[2] === 'delete') {
            if ((int)$g['type'] === 1) yf_fail(400, 'Hazır gruplar silinemez');
            $db->update_query('users', ['usergroup' => 2, 'displaygroup' => 0], "usergroup=$gid");
            $db->delete_query('usergroups', "gid=$gid");
            $db->delete_query('forumpermissions', "gid=$gid");
        } else {
            $upd = [];
            if (isset($b['name'])) { $n = my_substr(trim($b['name']), 0, 40); if (my_strlen($n) < 2) yf_fail(400, 'Grup adı en az 2 karakter olmalı'); $upd['title'] = $db->escape_string($n); }
            if (isset($b['color'])) {
                if ($b['color'] !== '' && !preg_match('/^#[0-9a-fA-F]{6}$/', $b['color'])) yf_fail(400, 'Renk #RRGGBB biçiminde olmalı');
                $upd['namestyle'] = $db->escape_string($b['color'] ? '<span style="color: ' . $b['color'] . ';">{username}</span>' : '{username}');
            }
            if (isset($b['isMod']) && empty($g['cancp']) && $gid !== 1) $upd['canmodcp'] = $b['isMod'] ? 1 : 0;
            foreach (YF_PERM_MAP as $k => $col) if (isset($b[$k])) {
                if (!empty($g['cancp'])) yf_fail(400, 'Yönetici grubunun izinleri kısıtlanamaz');
                $upd[$col] = $b[$k] ? 1 : 0;
            }
            if ($upd) $db->update_query('usergroups', $upd, "gid=$gid");
        }
    }
    $cache->update_usergroups(); $cache->update_forumpermissions();
    yf_admin_log('Yerel Forum: grup ' . ($m[2] ?? 'eklendi'));
    $out = [];
    foreach ((array)$cache->read('usergroups') as $g) $out[] = yf_group_out($g);
    yf_out(['groups' => $out]);
}

if ($method === 'POST' && preg_match('#^/api/admin/users/(\d+)/group$#', $route, $m)) {
    $u = yf_require_admin();
    $t = get_user((int)$m[1]);
    if (!$t) yf_fail(404, 'Üye bulunamadı');
    $gid = (int)(yf_body()['gid'] ?? 0);
    $g = $cache->read('usergroups')[$gid] ?? null;
    if (!$g) yf_fail(400, 'Grup bulunamadı');
    if ($gid === 1) yf_fail(400, 'Üye misafir grubuna alınamaz');
    if ((int)$t['uid'] === (int)$u['uid']) yf_fail(400, 'Kendi grubunu değiştiremezsin (en az bir yönetici kalmalı)');
    if (is_super_admin($t['uid']) && !is_super_admin($u['uid'])) yf_fail(403, 'Süper yöneticinin grubunu değiştiremezsin');
    $db->update_query('users', ['usergroup' => $gid, 'displaygroup' => 0], 'uid=' . (int)$t['uid']);
    $cache->update_moderators();
    yf_admin_log('Yerel Forum: ' . $t['username'] . ' grubu → ' . $g['title']);
    yf_out(yf_user(get_user((int)$t['uid']), true));
}

if ($method === 'POST' && ($route === '/api/admin/announcements' || preg_match('#^/api/admin/announcements/(\d+)/delete$#', $route, $m))) {
    $u = yf_require_admin();
    $b = yf_body();
    if ($route !== '/api/admin/announcements') {
        $db->delete_query('announcements', 'aid=' . (int)$m[1]);
    } else {
        $subject = my_substr(trim((string)($b['subject'] ?? '')), 0, 120);
        $message = trim((string)($b['message'] ?? ''));
        if (my_strlen($subject) < 3) yf_fail(400, 'Duyuru başlığı en az 3 karakter olmalı');
        if ($message === '') yf_fail(400, 'Duyuru metni boş olamaz');
        $fid = (int)($b['fid'] ?? 0);
        if ($fid && !get_forum($fid)) yf_fail(400, 'Forum bulunamadı');
        $days = max(0, min(3650, (int)($b['days'] ?? 0)));
        $row = ['fid' => $fid ?: -1, 'subject' => $db->escape_string($subject), 'message' => $db->escape_string($message),
                'enddate' => $days ? TIME_NOW + $days * 86400 : 0, 'allowhtml' => 0, 'allowmycode' => 1, 'allowsmilies' => 1];
        if (!empty($b['aid'])) $db->update_query('announcements', $row, 'aid=' . (int)$b['aid']);
        else $db->insert_query('announcements', $row + ['uid' => (int)$u['uid'], 'startdate' => TIME_NOW]);
    }
    yf_admin_log('Yerel Forum: duyuru');
    $anns = [];
    $q = $db->simple_select('announcements', '*', '', ['order_by' => 'startdate', 'order_dir' => 'DESC']);
    while ($a = $db->fetch_array($q)) $anns[] = yf_ann_out($a);
    yf_out(['announcements' => $anns]);
}

if ($method === 'GET' && preg_match('#^/api/announcement/(\d+)$#', $route, $m)) {
    $a = $db->fetch_array($db->simple_select('announcements', '*', 'aid=' . (int)$m[1]));
    if (!$a) yf_fail(404, 'Duyuru bulunamadı');
    if ((int)$a['fid'] > 0 && !yf_can(yf_perms(yf_auth_user()), $a['fid'], 'canview')) yf_fail(403, 'Bu duyuruyu görme iznin yok');
    yf_out(yf_ann_out($a));
}

// ---------- Anket oyu ----------
if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/vote$#', $route, $m)) {
    $u = yf_require_user();
    $t = get_thread((int)$m[1]);
    if (!$t || (int)$t['visible'] !== 1) yf_fail(404, 'Konu bulunamadı');
    $perms = yf_perms($u);
    if (!yf_can($perms, $t['fid'], 'canview') || !yf_can($perms, $t['fid'], 'canvotepolls')) yf_fail(403, 'Ankete oy verme iznin yok');
    $po = yf_poll_out($t, $u);
    if (!$po) yf_fail(404, 'Bu konuda anket yok');
    if ($po['closed']) yf_fail(403, 'Anket kapalı');
    if ($po['myVotes']) yf_fail(409, 'Bu ankette zaten oy kullandın');
    $sel = array_values(array_unique(array_filter(array_map('intval', (array)(yf_body()['options'] ?? [])), function ($i) use ($po) { return $i >= 0 && $i < count($po['options']); })));
    if (!$sel) yf_fail(400, 'Bir seçenek seç');
    if (!$po['multiple']) $sel = [$sel[0]];
    $votes = $po['votes'];
    foreach ($sel as $i) {
        $db->insert_query('pollvotes', ['pid' => $po['pollid'], 'uid' => (int)$u['uid'], 'voteoption' => $i + 1, 'dateline' => TIME_NOW]);
        $votes[$i]++;
    }
    $db->update_query('polls', ['votes' => implode('||~|~||', $votes), 'numvotes' => array_sum($votes)], 'pid=' . (int)$po['pollid']);
    yf_out(yf_poll_out($t, $u));
}

// ---------- Konu aboneliği ----------




// ---------- Site kuralları (ForumFena kural eklentisi: ffrules_categories / ffrules_items) ----------
// Sitedeki "Kurallar" sayfası ve mesajlardaki [kural=1.2] atıfları bu listeden çizilir.
if ($method === 'GET' && $route === '/api/rules') {
    $cats = [];
    $available = $db->table_exists('ffrules_items') && $db->table_exists('ffrules_categories');
    if ($available) {
        $q = $db->query('SELECT i.rid, i.cid, i.code, i.title, i.body, i.severity, c.title AS cat_title
                         FROM ' . TABLE_PREFIX . 'ffrules_items i LEFT JOIN ' . TABLE_PREFIX . 'ffrules_categories c ON (c.cid = i.cid)
                         WHERE i.active = 1 AND (c.active = 1 OR c.cid IS NULL)
                         ORDER BY c.disporder ASC, i.disporder ASC, i.rid ASC');
        $seq = 0;
        while ($r = $db->fetch_array($q)) {
            $seq++;
            $sev = strtolower(trim((string)$r['severity']));
            if (!in_array($sev, ['info', 'important', 'critical'], true)) $sev = 'info';
            $cat = (string)($r['cat_title'] ?: 'Genel Kurallar');
            if (!isset($cats[$cat])) $cats[$cat] = ['title' => $cat, 'items' => []];
            $cats[$cat]['items'][] = ['rid' => (int)$r['rid'], 'seq' => $seq, 'code' => trim((string)$r['code']) !== '' ? trim((string)$r['code']) : (string)$r['rid'],
                                      'title' => (string)$r['title'], 'body' => (string)$r['body'], 'severity' => $sev];
        }
    }
    yf_out(['available' => $available, 'categories' => array_values($cats)]);
}

// ---------- Ek dosyası (attachment.php yerine; uygulamanın oturum anahtarıyla izin kontrolü) ----------
if ($method === 'GET' && preg_match('#^/api/attachment/(\d+)$#', $route, $m)) {
    $u = yf_auth_user();
    $a = $db->fetch_array($db->simple_select('attachments', '*', 'aid=' . (int)$m[1] . ' AND visible=1', ['limit' => 1]));
    if (!$a) yf_fail(404, 'Ek bulunamadı');
    $p = get_post((int)$a['pid']);
    $t = $p ? get_thread((int)$p['tid']) : null;
    $perms = yf_perms($u);
    if (!$t || !yf_can($perms, $t['fid'], 'canview') || !yf_can($perms, $t['fid'], 'canviewthreads')) yf_fail(404, 'Ek bulunamadı');
    $isImg = strpos((string)$a['filetype'], 'image/') === 0;
    // resimler MyBB'de de "küçük resim" olarak herkese gösterilir; diğer dosyalar indirme izni ister
    if (!$isImg && !yf_can($perms, $t['fid'], 'candlattachments')) yf_fail($u ? 403 : 401, 'Bu eki indirme iznin yok');
    $path = rtrim($mybb->settings['uploadspath'], '/') . '/' . basename(dirname($a['attachname'])) . '/' . basename($a['attachname']);
    if (!is_file($path)) $path = MYBB_ROOT . ltrim(str_replace('./', '', $mybb->settings['uploadspath']), '/') . '/' . $a['attachname'];
    if (!is_file($path)) yf_fail(404, 'Dosya sunucuda yok');
    if (!$isImg) $db->update_query('attachments', ['downloads' => 'downloads+1'], 'aid=' . (int)$a['aid'], 1, true);
    while (ob_get_level()) ob_end_clean();
    header('Content-Type: ' . ($a['filetype'] ?: 'application/octet-stream'));
    header('Content-Length: ' . filesize($path));
    header('Cache-Control: private, max-age=86400');
    header('Content-Disposition: ' . ($isImg ? 'inline' : 'attachment') . '; filename="' . str_replace('"', '', $a['filename']) . '"');
    readfile($path);
    exit;
}

// ---------- MyBB: forum aboneliği (usercp2.php?action=addsubscription&type=forum) ----------
if ($method === 'POST' && preg_match('#^/api/forum/(\d+)/subscribe$#', $route, $m)) {
    $u = yf_require_user();
    $fid = (int)$m[1];
    $all = yf_forums();
    if (!isset($all[$fid]) || !yf_can(yf_perms($u), $fid, 'canview')) yf_fail(404, 'Forum bulunamadı');
    $db->delete_query('forumsubscriptions', "fid=$fid AND uid=" . (int)$u['uid']);
    $on = (yf_body()['on'] ?? true) !== false;
    if ($on) $db->insert_query('forumsubscriptions', ['fid' => $fid, 'uid' => (int)$u['uid']]);
    yf_out(['subscribed' => $on]);
}
if ($method === 'GET' && $route === '/api/forumsubscriptions') {
    $u = yf_require_user();
    $perms = yf_perms($u);
    $all = yf_forums();
    $out = [];
    $q = $db->simple_select('forumsubscriptions', 'fid', 'uid=' . (int)$u['uid']);
    while ($r = $db->fetch_array($q)) {
        $f = $all[(int)$r['fid']] ?? null;
        if ($f && yf_can($perms, $f['fid'], 'canview')) $out[] = yf_forum_out($f, $all, $perms);
    }
    yf_out(['forums' => $out]);
}
// ---------- MyBB showthread.php?action=nextnewest / nextoldest ----------
if ($method === 'GET' && preg_match('#^/api/thread/(\d+)/near$#', $route, $m)) {
    $u = yf_auth_user();
    $t = get_thread((int)$m[1]);
    if (!$t || !yf_can(yf_perms($u), $t['fid'], 'canview')) yf_fail(404, 'Konu bulunamadı');
    $next = ($_GET['dir'] ?? '') === 'next';
    $r = $db->fetch_array($db->simple_select('threads', 'tid', 'fid=' . (int)$t['fid'] . ' AND visible=1 AND closed NOT LIKE \'moved|%\' AND lastpost' . ($next ? '>' : '<') . (int)$t['lastpost'],
                                             ['order_by' => 'lastpost', 'order_dir' => $next ? 'ASC' : 'DESC', 'limit' => 1]));
    yf_out(['tid' => (int)($r['tid'] ?? 0)]);
}
// ---------- MyBB misc.php?action=whoposted ----------
if ($method === 'GET' && preg_match('#^/api/thread/(\d+)/whoposted$#', $route, $m)) {
    $u = yf_auth_user();
    $t = get_thread((int)$m[1]);
    if (!$t || !yf_can(yf_perms($u), $t['fid'], 'canview')) yf_fail(404, 'Konu bulunamadı');
    $rows = []; $total = 0;
    $q = $db->query('SELECT uid, username, COUNT(*) AS c FROM ' . TABLE_PREFIX . 'posts WHERE tid=' . (int)$t['tid'] . ' AND visible=1 GROUP BY uid, username ORDER BY c DESC');
    while ($r = $db->fetch_array($q)) { $rows[] = $r; $total += (int)$r['c']; }
    $users = yf_users_by_id(array_column($rows, 'uid'));
    yf_out(['total' => $total, 'users' => array_map(function ($r) use ($users) {
        $usr = yf_user($users[(int)$r['uid']] ?? null) ?: ['uid' => 0, 'username' => $r['username'], 'usertitle' => 'Misafir', 'stars' => 0, 'postnum' => 0, 'regdate' => 0, 'groupName' => '', 'groupColor' => null];
        return ['user' => $usr, 'count' => (int)$r['c']];
    }, $rows)]);
}
// ---------- MyBB usercp.php?action=notepad ----------
if ($route === '/api/ucp/notepad') {
    $u = yf_require_user();
    if ($method === 'POST') {
        $text = my_substr((string)(yf_body()['text'] ?? ''), 0, 60000);
        $db->update_query('users', ['notepad' => $db->escape_string($text)], 'uid=' . (int)$u['uid']);
        $u['notepad'] = $text;
    }
    yf_out(['text' => (string)($u['notepad'] ?? '')]);
}

// Tepki ver / değiştir / geri al (aynı tepkiye tekrar basınca kalkar) — sitedeki ffm3 tepki çubuğuyla aynı tablo
if ($method === 'POST' && preg_match('#^/api/post/(\d+)/react$#', $route, $m)) {
    $u = yf_require_user();
    $p = get_post((int)$m[1]);
    if (!$p || (int)$p['visible'] !== 1) yf_fail(404, 'Mesaj bulunamadı');
    $t = get_thread((int)$p['tid']);
    $perms = yf_perms($u);
    if (!$t || !yf_can($perms, $t['fid'], 'canview')) yf_fail(404, 'Mesaj bulunamadı');
    $type = (string)(yf_body()['reaction'] ?? '');
    if (!in_array($type, YF_REACTIONS, true)) yf_fail(400, 'Geçersiz tepki');
    yf_ffm3_tables();
    $pid = (int)$p['pid'];
    $ex = $db->fetch_array($db->simple_select('ffm3_reactions', 'rid,reaction', "pid=$pid AND uid=" . (int)$u['uid'], ['limit' => 1]));
    if ($ex && $ex['reaction'] === $type) $db->delete_query('ffm3_reactions', 'rid=' . (int)$ex['rid']);
    elseif ($ex) $db->update_query('ffm3_reactions', ['reaction' => $db->escape_string($type), 'dateline' => TIME_NOW], 'rid=' . (int)$ex['rid']);
    else $db->insert_query('ffm3_reactions', ['pid' => $pid, 'uid' => (int)$u['uid'], 'reaction' => $db->escape_string($type), 'dateline' => TIME_NOW]);
    $r = yf_reactions_for([$pid], $u)[$pid];
    yf_out(['pid' => $pid, 'reactions' => $r['counts'], 'myReaction' => $r['mine']]);
}
// En iyi cevap / çözüldü işaretle (pid=0 → kaldır). Konu sahibi ve moderatörler.
if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/solve$#', $route, $m)) {
    $u = yf_require_user();
    $t = get_thread((int)$m[1]);
    if (!$t) yf_fail(404, 'Konu bulunamadı');
    $mod = is_moderator((int)$t['fid'], '', $u['uid']);
    if (!$mod && (int)$t['uid'] !== (int)$u['uid']) yf_fail(403, 'Sadece konu sahibi ve moderatörler çözüm seçebilir');
    yf_ffm3_tables();
    $tid = (int)$t['tid'];
    $pid = (int)(yf_body()['pid'] ?? 0);
    $db->delete_query('ffm3_solutions', "tid=$tid");
    if ($pid > 0) {
        $p = get_post($pid);
        if (!$p || (int)$p['tid'] !== $tid) yf_fail(400, 'Bu mesaj bu konuya ait değil');
        $db->insert_query('ffm3_solutions', ['tid' => $tid, 'pid' => $pid, 'marked_by' => (int)$u['uid'], 'dateline' => TIME_NOW]);
    }
    yf_out(['solvedPid' => $pid]);
}
// Konuyu kaydet / kayıttan çıkar
if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/bookmark$#', $route, $m)) {
    $u = yf_require_user();
    $t = get_thread((int)$m[1]);
    if (!$t) yf_fail(404, 'Konu bulunamadı');
    yf_ffm3_tables();
    $tid = (int)$t['tid'];
    $db->delete_query('ffm3_bookmarks', "tid=$tid AND uid=" . (int)$u['uid']);
    if ((yf_body()['on'] ?? true) !== false) $db->insert_query('ffm3_bookmarks', ['uid' => (int)$u['uid'], 'tid' => $tid, 'dateline' => TIME_NOW]);
    yf_out(['bookmarked' => yf_bookmarked($tid, $u)]);
}
if ($method === 'GET' && $route === '/api/bookmarks') {
    $u = yf_require_user();
    yf_ffm3_tables();
    $all = yf_forums();
    $out = [];
    $q = $db->query('SELECT t.* FROM ' . TABLE_PREFIX . 'ffm3_bookmarks b JOIN ' . TABLE_PREFIX . 'threads t ON t.tid=b.tid
                     WHERE b.uid=' . (int)$u['uid'] . ' AND t.visible=1 ORDER BY b.dateline DESC LIMIT 100');
    while ($t = $db->fetch_array($q)) $out[] = yf_thread_out($t) + ['forumName' => $all[$t['fid']]['name'] ?? ''];
    yf_out(['threads' => $out]);
}
if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/subscribe$#', $route, $m)) {
    $u = yf_require_user();
    $t = get_thread((int)$m[1]);
    if (!$t) yf_fail(404, 'Konu bulunamadı');
    yf_as_user($u);
    if ((yf_body()['on'] ?? true) !== false) add_subscribed_thread((int)$t['tid'], 0, (int)$u['uid']);
    else remove_subscribed_thread((int)$t['tid'], (int)$u['uid']);
    $c = $db->fetch_field($db->simple_select('threadsubscriptions', 'COUNT(*) AS c', 'tid=' . (int)$t['tid'] . ' AND uid=' . (int)$u['uid']), 'c');
    yf_out(['subscribed' => $c > 0]);
}
if ($method === 'GET' && $route === '/api/subscriptions') {
    $u = yf_require_user();
    $all = yf_forums();
    $out = [];
    $q = $db->query('SELECT t.* FROM ' . TABLE_PREFIX . 'threadsubscriptions s JOIN ' . TABLE_PREFIX . 'threads t ON t.tid=s.tid
                     WHERE s.uid=' . (int)$u['uid'] . ' AND t.visible=1 ORDER BY t.lastpost DESC LIMIT 100');
    while ($t = $db->fetch_array($q)) $out[] = yf_thread_out($t) + ['forumName' => $all[$t['fid']]['name'] ?? ''];
    yf_out(['threads' => $out]);
}

// ---------- Bildirimler (since: ms) ----------
if ($method === 'GET' && $route === '/api/notifications') {
    $u = yf_require_user();
    $uid = (int)$u['uid'];
    $since = (int)floor(((int)($_GET['since'] ?? 0)) / 1000);
    if ($since <= 0) $since = TIME_NOW - 7 * 86400;
    $items = [];
    // abone olunan konulara yanıtlar
    $q = $db->query('SELECT p.tid, MAX(p.pid) AS pid, MAX(p.dateline) AS d, COUNT(*) AS n FROM ' . TABLE_PREFIX . 'posts p
                     JOIN ' . TABLE_PREFIX . "threadsubscriptions s ON s.tid=p.tid AND s.uid=$uid
                     WHERE p.visible=1 AND p.uid<>$uid AND p.dateline>$since GROUP BY p.tid ORDER BY d DESC LIMIT 30");
    while ($r = $db->fetch_array($q)) {
        $p = get_post((int)$r['pid']); $t = get_thread((int)$r['tid']);
        if (!$p || !$t) continue;
        $n = (int)$r['n'];
        $items[] = ['type' => 'reply', 'id' => 'r' . $p['pid'], 'tid' => (int)$t['tid'], 'pid' => (int)$p['pid'], 'uid' => (int)$p['uid'],
                    'dateline' => yf_ms($p['dateline']), 'title' => $t['subject'],
                    'text' => $n > 1 ? $p['username'] . ' ve ' . ($n - 1) . ' kişi daha yanıt yazdı' : $p['username'] . ' yanıt yazdı'];
    }
    // alıntılanma (görülebilen forumlarda)
    $perms = yf_perms($u);
    $fids = [];
    foreach (yf_forums() as $f) if (yf_can($perms, $f['fid'], 'canview') && yf_can($perms, $f['fid'], 'canviewthreads')) $fids[] = (int)$f['fid'];
    if ($fids) {
        $n = $db->escape_string_like($u['username']);
        $q = $db->query('SELECT p.pid, p.tid, p.uid, p.username, p.dateline, t.subject FROM ' . TABLE_PREFIX . 'posts p JOIN ' . TABLE_PREFIX . "threads t ON t.tid=p.tid
                         WHERE p.visible=1 AND p.uid<>$uid AND p.dateline>$since AND t.fid IN (" . implode(',', $fids) . ")
                         AND (p.message LIKE '%[quote=\"$n\"%' OR p.message LIKE '%[quote=''$n''%' OR p.message LIKE '%[quote=$n]%' OR p.message LIKE '%[quote=$n %')
                         ORDER BY p.dateline DESC LIMIT 20");
        while ($r = $db->fetch_array($q)) $items[] = ['type' => 'quote', 'id' => 'q' . $r['pid'], 'tid' => (int)$r['tid'], 'pid' => (int)$r['pid'], 'uid' => (int)$r['uid'],
                                                      'dateline' => yf_ms($r['dateline']), 'title' => $r['subject'], 'text' => $r['username'] . ' seni alıntıladı'];
    }
    // okunmamış özel mesajlar
    $q = $db->query('SELECT pm.pmid, pm.subject, pm.dateline, pm.fromid, u.username FROM ' . TABLE_PREFIX . 'privatemessages pm LEFT JOIN ' . TABLE_PREFIX . "users u ON u.uid=pm.fromid
                     WHERE pm.uid=$uid AND pm.folder=1 AND pm.status=0 AND pm.dateline>$since ORDER BY pm.dateline DESC LIMIT 20");
    while ($r = $db->fetch_array($q)) $items[] = ['type' => 'pm', 'id' => 'p' . $r['pmid'], 'pmid' => (int)$r['pmid'], 'uid' => (int)$r['fromid'], 'dateline' => yf_ms($r['dateline']),
                                                  'title' => $r['subject'], 'text' => ($r['username'] ?: 'Sistem') . ' sana özel mesaj gönderdi'];
    // itibar
    $q = $db->query('SELECT r.*, u.username FROM ' . TABLE_PREFIX . 'reputation r LEFT JOIN ' . TABLE_PREFIX . "users u ON u.uid=r.adduid
                     WHERE r.uid=$uid AND r.dateline>$since ORDER BY r.dateline DESC LIMIT 20");
    while ($r = $db->fetch_array($q)) $items[] = ['type' => 'rep', 'id' => 'e' . $r['rid'], 'uid' => (int)$r['adduid'], 'dateline' => yf_ms($r['dateline']),
                                                  'title' => (int)$r['reputation'] > 0 ? 'Olumlu itibar' : 'Olumsuz itibar',
                                                  'text' => ($r['username'] ?: '?') . ': ' . ($r['comments'] !== '' ? $r['comments'] : ((int)$r['reputation'] > 0 ? '+1' : '-1'))];
    usort($items, function ($a, $b) { return $b['dateline'] <=> $a['dateline']; });
    yf_out(['now' => TIME_NOW * 1000, 'items' => array_slice($items, 0, 50)]);
}

// ---------- Resim yükleme → MyBB ek dosyası (multipart "file" + posthash) ----------
if ($method === 'POST' && $route === '/api/upload') {
    $u = yf_require_user();
    yf_as_user($u);
    if (empty($mybb->usergroup['canpostattachments'])) yf_fail(403, 'Grubun dosya ekleyemez');
    if (empty($_FILES['file']) || (int)$_FILES['file']['error'] !== 0) yf_fail(400, 'Dosya alınamadı');
    $ph = preg_replace('/[^a-f0-9]/', '', strtolower((string)($_POST['posthash'] ?? $_GET['posthash'] ?? '')));
    if (strlen($ph) !== 32) yf_fail(400, 'posthash eksik');
    $mybb->input['posthash'] = $ph;
    require_once MYBB_ROOT . 'inc/functions_upload.php';
    $att = upload_attachment($_FILES['file']);
    if (!empty($att['error'])) yf_fail(400, strip_tags(is_array($att['error']) ? implode(' ', $att['error']) : $att['error']));
    $aid = (int)$att['aid'];
    $isImg = strpos((string)($att['filetype'] ?? $_FILES['file']['type'] ?? ''), 'image/') === 0;
    yf_out(['aid' => $aid, 'url' => rtrim($mybb->settings['bburl'], '/') . '/attachment.php?aid=' . $aid, 'bbcode' => "[attachment=$aid]", 'isImage' => $isImg]);
}


// =================== Parti 2 ===================
/** Taslak yayınlanınca sil (MyBB taslağı: visible=-2) */
function yf_delete_draft($b, $u) {
    global $db;
    $did = (int)($b['draftId'] ?? 0);
    if (!$did) return;
    $p = get_post($did);
    if (!$p || (int)$p['uid'] !== (int)$u['uid'] || (int)$p['visible'] !== -2) return;
    require_once MYBB_ROOT . 'inc/class_moderation.php';
    $mod = new Moderation;
    $t = get_thread($p['tid']);
    if ($t && (int)$t['firstpost'] === (int)$p['pid'] && (int)$t['visible'] === -2) $mod->delete_thread((int)$t['tid']); else $mod->delete_post((int)$p['pid']);
}

if ($method === 'GET' && $route === '/api/prefixes') {
    $u = yf_auth_user();
    $fid = (int)($_GET['fid'] ?? 0);
    yf_out(['prefixes' => yf_prefixes_for($fid, $u), 'icons' => yf_icons()]);
}

if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/prefix$#', $route, $m)) {
    $u = yf_require_user();
    $t = get_thread((int)$m[1]);
    if (!$t) yf_fail(404, 'Konu bulunamadı');
    if ((int)$t['uid'] !== (int)$u['uid'] && !is_moderator($t['fid'], 'caneditposts', $u['uid'])) yf_fail(403, 'Bu konunun ön ekini değiştiremezsin');
    $pf = (int)(yf_body()['prefix'] ?? 0);
    if ($pf && !in_array($pf, array_column(yf_prefixes_for($t['fid'], $u), 'id'), true)) yf_fail(400, 'Bu forumda bu ön ek kullanılamaz');
    $db->update_query('threads', ['prefix' => $pf], 'tid=' . (int)$t['tid']);
    yf_out(yf_thread_out(get_thread($t['tid'], true), $u));
}

if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/rate$#', $route, $m)) {
    $u = yf_require_user();
    $t = get_thread((int)$m[1]);
    if (!$t) yf_fail(404, 'Konu bulunamadı');
    $f = get_forum($t['fid']);
    $perms = yf_perms($u);
    if (empty($f['allowtratings']) || !yf_can($perms, $t['fid'], 'canratethreads')) yf_fail(403, 'Bu forumda konu puanlama kapalı');
    $r = (int)(yf_body()['rating'] ?? 0);
    if ($r < 1 || $r > 5) yf_fail(400, 'Puan 1 ile 5 arasında olmalı');
    if ((int)$t['uid'] === (int)$u['uid']) yf_fail(403, 'Kendi konunu puanlayamazsın');
    if ($db->fetch_field($db->simple_select('threadratings', 'COUNT(*) AS c', 'tid=' . (int)$t['tid'] . ' AND uid=' . (int)$u['uid']), 'c')) yf_fail(409, 'Bu konuyu zaten puanladın');
    $db->insert_query('threadratings', ['tid' => (int)$t['tid'], 'uid' => (int)$u['uid'], 'rating' => $r, 'ipaddress' => $db->escape_binary(my_inet_pton(get_ip()))]);
    $db->update_query('threads', ['numratings' => 'numratings+1', 'totalratings' => 'totalratings+' . $r], 'tid=' . (int)$t['tid'], 1, true);
    $n = get_thread($t['tid'], true);
    yf_out(['rating' => round((int)$n['totalratings'] / max(1, (int)$n['numratings']), 1), 'numratings' => (int)$n['numratings'], 'myRating' => $r]);
}

if ($method === 'POST' && $route === '/api/markread') {
    $u = yf_require_user();
    require_once MYBB_ROOT . 'inc/functions_indicators.php';
    $mybb->user = $u;
    $fid = (int)(yf_body()['fid'] ?? 0);
    if ($fid) mark_forum_read($fid); else mark_all_forums_read();
    yf_out(['ok' => true]);
}

if ($method === 'GET' && $route === '/api/latest') {
    $u = yf_auth_user();
    $mode = ($_GET['mode'] ?? '') === 'new' ? 'new' : 'today';
    if ($mode === 'new' && !$u) yf_fail(401, 'Yeni mesajları görmek için giriş yapmalısın');
    $perms = yf_perms($u);
    $all = yf_forums();
    $fids = [];
    foreach ($all as $f) if ($f['type'] === 'f' && yf_can($perms, $f['fid'], 'canview') && yf_can($perms, $f['fid'], 'canviewthreads')
        && empty($perms[$f['fid']]['canonlyviewownthreads'])) $fids[] = (int)$f['fid'];
    $list = [];
    if ($fids) {
        $since = $mode === 'today' ? TIME_NOW - 86400 : TIME_NOW - max(1, (int)($mybb->settings['threadreadcut'] ?? 7)) * 86400;
        $q = $db->simple_select('threads', '*', 'visible=1 AND fid IN (' . implode(',', $fids) . ") AND lastpost>$since AND closed NOT LIKE 'moved|%'",
                                ['order_by' => 'lastpost', 'order_dir' => 'DESC', 'limit' => 200]);
        while ($t = $db->fetch_array($q)) {
            $o = yf_thread_out($t, $u) + ['forumName' => $all[$t['fid']]['name'] ?? ''];
            if ($mode === 'new' && empty($o['unread'])) continue;
            $list[] = $o;
        }
    }
    $tpp = yf_pp($u, 'tpp');
    $pages = max(1, (int)ceil(count($list) / $tpp));
    $page = min($page, $pages);
    yf_out(['mode' => $mode, 'threads' => array_slice($list, ($page - 1) * $tpp, $tpp), 'page' => $page, 'pages' => $pages, 'total' => count($list)]);
}

// Taslaklar: MyBB'nin kendi taslak sistemi (visible=-2)
if ($route === '/api/drafts' || preg_match('#^/api/drafts/(\d+)/delete$#', $route, $dm)) {
    $u = yf_require_user();
    yf_as_user($u);
    $uid = (int)$u['uid'];
    if ($method === 'GET') {
        $all = yf_forums();
        $out = [];
        $q = $db->query('SELECT p.pid, p.tid, p.subject, p.message, p.dateline, p.icon, t.fid, t.subject AS tsubject, t.firstpost, t.visible AS tvis, t.prefix FROM '
            . TABLE_PREFIX . 'posts p JOIN ' . TABLE_PREFIX . "threads t ON t.tid=p.tid WHERE p.uid=$uid AND p.visible=-2 ORDER BY p.dateline DESC LIMIT 50");
        while ($r = $db->fetch_array($q)) {
            $isThread = (int)$r['firstpost'] === (int)$r['pid'] && (int)$r['tvis'] === -2;
            $out[] = ['did' => (int)$r['pid'], 'type' => $isThread ? 'thread' : 'reply', 'fid' => (int)$r['fid'], 'tid' => $isThread ? 0 : (int)$r['tid'],
                      'subject' => $isThread ? $r['tsubject'] : '', 'message' => $r['message'], 'icon' => (int)$r['icon'], 'prefix' => (int)$r['prefix'],
                      'dateline' => yf_ms($r['dateline']), 'forumName' => $all[$r['fid']]['name'] ?? '', 'threadSubject' => $isThread ? '' : $r['tsubject']];
        }
        yf_out(['drafts' => $out]);
    }
    if (!empty($dm)) {
        $p = get_post((int)$dm[1]);
        if (!$p || (int)$p['uid'] !== $uid || (int)$p['visible'] !== -2) yf_fail(404, 'Taslak bulunamadı');
        yf_delete_draft(['draftId' => (int)$p['pid']], $u);
        yf_out(['ok' => true]);
    }
    // Kaydet: eskisini sil, yenisini taslak olarak ekle
    $b = yf_body();
    if (!empty($b['did'])) yf_delete_draft(['draftId' => (int)$b['did']], $u);
    require_once MYBB_ROOT . 'inc/datahandlers/post.php';
    $ph = new PostDataHandler('insert');
    $common = ['uid' => $uid, 'username' => $u['username'], 'message' => (string)($b['message'] ?? ''), 'icon' => (int)($b['icon'] ?? 0),
               'ipaddress' => my_inet_pton(get_ip()), 'posthash' => md5(random_str(16)), 'savedraft' => 1,
               'options' => ['signature' => 1, 'subscriptionmethod' => '', 'disablesmilies' => 0]];
    if (($b['type'] ?? '') === 'reply') {
        $t = get_thread((int)($b['tid'] ?? 0));
        if (!$t) yf_fail(404, 'Konu bulunamadı');
        $ph->action = 'post';
        $ph->set_data($common + ['tid' => (int)$t['tid'], 'fid' => (int)$t['fid'], 'subject' => 'RE: ' . $t['subject'], 'replyto' => 0]);
        if (!$ph->validate_post()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
        $info = $ph->insert_post();
        yf_out(['did' => (int)$info['pid'], 'type' => 'reply', 'tid' => (int)$t['tid'], 'fid' => (int)$t['fid'], 'message' => $common['message'], 'dateline' => TIME_NOW * 1000]);
    }
    $ph->action = 'thread';
    $ph->set_data($common + ['fid' => (int)($b['fid'] ?? 0), 'subject' => (string)($b['subject'] ?? ''), 'prefix' => (int)($b['prefix'] ?? 0)]);
    if (!$ph->validate_thread()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
    $info = $ph->insert_thread();
    yf_out(['did' => (int)$info['pid'], 'type' => 'thread', 'fid' => (int)($b['fid'] ?? 0), 'subject' => (string)($b['subject'] ?? ''), 'message' => $common['message'], 'dateline' => TIME_NOW * 1000]);
}

if ($method === 'GET' && preg_match('#^/api/post/(\d+)/history$#', $route, $m)) {
    yf_fail(404, "MyBB'de düzenleme geçmişi tutulmaz; sadece son düzenleme zamanı ve nedeni görünür.");
}

if ($method === 'POST' && preg_match('#^/api/post/(\d+)/report$#', $route, $m)) {
    $u = yf_require_user();
    $p = get_post((int)$m[1]);
    if (!$p || (int)$p['visible'] !== 1) yf_fail(404, 'Mesaj bulunamadı');
    if ((int)$p['uid'] === (int)$u['uid']) yf_fail(400, 'Kendi mesajını bildiremezsin');
    $reason = trim((string)(yf_body()['reason'] ?? ''));
    if (my_strlen($reason) < 3) yf_fail(400, 'Bildirme nedenini yaz');
    $ex = $db->fetch_array($db->simple_select('reportedcontent', '*', "type='post' AND id=" . (int)$p['pid'] . ' AND reportstatus=0', ['limit' => 1]));
    if ($ex) {
        $reporters = my_unserialize($ex['reporters']) ?: [];
        if (in_array((int)$u['uid'], array_map('intval', $reporters), true)) yf_fail(409, 'Bu mesajı zaten bildirdin');
        $reporters[] = (int)$u['uid'];
        $db->update_query('reportedcontent', ['reports' => 'reports+1', 'lastreport' => TIME_NOW, 'reporters' => $db->escape_string(my_serialize($reporters))], 'rid=' . (int)$ex['rid'], 1, true);
    } else {
        $db->insert_query('reportedcontent', ['id' => (int)$p['pid'], 'id2' => (int)$p['tid'], 'id3' => (int)$p['fid'], 'uid' => (int)$u['uid'], 'reportstatus' => 0,
            'reasonid' => 0, 'reason' => $db->escape_string(my_substr($reason, 0, 250)), 'type' => 'post', 'reports' => 1,
            'reporters' => $db->escape_string(my_serialize([(int)$u['uid']])), 'dateline' => TIME_NOW, 'lastreport' => TIME_NOW]);
    }
    $cache->update_reportedcontent();
    yf_out(['ok' => true]);
}

if ($route === '/api/admin/badwords') yf_fail(403, 'Kelime filtresi MyBB yönetim panelinden düzenlenir (Konfigürasyon → Kelime Filtreleri).');

// ---------- Yazma işlemleri (MyBB PostDataHandler ile) ----------
function yf_as_user($u) {
    global $mybb;
    $mybb->user = $u;
    $mybb->usergroup = usergroup_permissions($u['usergroup'] . (!empty($u['additionalgroups']) ? ',' . $u['additionalgroups'] : ''));
}

if ($method === 'POST' && preg_match('#^/api/forum/(\d+)/newthread$#', $route, $m)) {
    $fid = (int)$m[1];
    $u = yf_require_user();
    $perms = yf_perms($u);
    $f = get_forum($fid);
    if (!$f || $f['type'] !== 'f' || (int)$f['open'] !== 1 || !yf_can($perms, $fid, 'canview') || !yf_can($perms, $fid, 'canpostthreads')) {
        yf_fail(403, 'Bu foruma konu açma iznin yok');
    }
    yf_as_user($u);
    $b = yf_body();
    require_once MYBB_ROOT . 'inc/datahandlers/post.php';
    $ph = new PostDataHandler('insert');
    $ph->action = 'thread';
    $ph->set_data([
        'fid' => $fid, 'subject' => (string)($b['subject'] ?? ''), 'prefix' => (int)($b['prefix'] ?? 0), 'icon' => (int)($b['icon'] ?? 0),
        'uid' => (int)$u['uid'], 'username' => $u['username'], 'message' => (string)($b['message'] ?? ''),
        'ipaddress' => my_inet_pton(get_ip()), 'posthash' => yf_posthash($b), 'savedraft' => 0,
        'options' => ['signature' => 1, 'subscriptionmethod' => 'none', 'disablesmilies' => 0],
    ]);
    if (!$ph->validate_thread()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
    $info = $ph->insert_thread();
    yf_delete_draft($b, $u);
    $pendingThread = isset($info['visible']) && (int)$info['visible'] === 0;
    $poll = $b['poll'] ?? null;
    if (is_array($poll) && trim((string)($poll['question'] ?? '')) !== '' && yf_can($perms, $fid, 'canpostpolls')) {
        $opts = array_values(array_filter(array_map(function ($o) { return trim(str_replace('||~|~||', '', (string)$o)); }, (array)($poll['options'] ?? [])), 'strlen'));
        $opts = array_slice($opts, 0, max(2, (int)($mybb->settings['maxpolloptions'] ?? 10)));
        if (count($opts) >= 2) {
            $pollid = $db->insert_query('polls', ['tid' => (int)$info['tid'], 'question' => $db->escape_string(my_substr(trim($poll['question']), 0, 200)),
                'dateline' => TIME_NOW, 'options' => $db->escape_string(implode('||~|~||', $opts)), 'votes' => implode('||~|~||', array_fill(0, count($opts), 0)),
                'numoptions' => count($opts), 'numvotes' => 0, 'timeout' => 0, 'closed' => 0, 'multiple' => empty($poll['multiple']) ? 0 : 1, 'public' => 0, 'maxoptions' => 0]);
            $db->update_query('threads', ['poll' => (int)$pollid], 'tid=' . (int)$info['tid']);
        }
    }
    if ($pendingThread) yf_out(['tid' => (int)$info['tid'], 'fid' => $fid, 'subject' => (string)($b['subject'] ?? ''), 'pending' => true]);
    $t = get_thread($info['tid'], true);
    yf_out(yf_thread_out($t));
}

if ($method === 'POST' && preg_match('#^/api/thread/(\d+)/reply$#', $route, $m)) {
    $tid = (int)$m[1];
    $u = yf_require_user();
    $t = get_thread($tid);
    if (!$t || (int)$t['visible'] !== 1) yf_fail(404, 'Konu bulunamadı');
    $perms = yf_perms($u);
    if (!yf_can($perms, $t['fid'], 'canview') || !yf_can($perms, $t['fid'], 'canpostreplys')) yf_fail(403, 'Bu konuya yanıt verme iznin yok');
    yf_as_user($u);
    if ($t['closed'] === '1' && !is_moderator($t['fid'], 'canpostclosedthreads', $u['uid'])) yf_fail(403, 'Bu konu kilitli');
    $b = yf_body();
    require_once MYBB_ROOT . 'inc/datahandlers/post.php';
    $ph = new PostDataHandler('insert');
    $ph->action = 'post';
    $ph->set_data([
        'tid' => $tid, 'replyto' => 0, 'fid' => (int)$t['fid'], 'subject' => 'RE: ' . $t['subject'], 'icon' => (int)($b['icon'] ?? 0),
        'uid' => (int)$u['uid'], 'username' => $u['username'], 'message' => (string)($b['message'] ?? ''),
        'ipaddress' => my_inet_pton(get_ip()), 'posthash' => yf_posthash($b), 'savedraft' => 0,
        'options' => ['signature' => 1, 'subscriptionmethod' => 'none', 'disablesmilies' => 0],
    ]);
    if (!$ph->validate_post()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
    $info = $ph->insert_post();
    yf_delete_draft($b, $u);
    $p = get_post($info['pid']);
    yf_out(['pid' => (int)$p['pid'], 'tid' => $tid, 'uid' => (int)$p['uid'], 'username' => $p['username'],
            'message' => $p['message'], 'dateline' => yf_ms($p['dateline']), 'author' => yf_user(get_user($u['uid'])),
            'pending' => (int)$p['visible'] === 0]);
}

yf_fail(404, 'Bulunamadı');
