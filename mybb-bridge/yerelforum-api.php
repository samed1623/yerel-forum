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
header('Access-Control-Allow-Headers: Content-Type, Authorization');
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
function yf_auth_user() {
    global $db;
    $h = $_SERVER['HTTP_AUTHORIZATION'] ?? ($_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '');
    if (!$h && function_exists('getallheaders')) {
        foreach (getallheaders() as $k => $v) if (strtolower($k) === 'authorization') $h = $v;
    }
    if (!preg_match('/^Bearer (\d+)_([A-Za-z0-9]+)$/', $h, $m)) return null;
    $q = $db->simple_select('users', '*', 'uid=' . (int)$m[1], ['limit' => 1]);
    $u = $db->fetch_array($q);
    if (!$u || !hash_equals((string)$u['loginkey'], $m[2])) return null;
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
    ];
    if ($full) {
        $o['threadnum'] = (int)($u['threadnum'] ?? 0);
        $o['lastactive'] = yf_ms($u['lastactive']);
        $o['online'] = (TIME_NOW - (int)$u['lastactive']) < 900 && empty($u['invisible']);
    }
    return $o;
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

// ---------- Forum izinleri ----------
function yf_perms($u) {
    $uid = $u ? (int)$u['uid'] : 0;
    $gid = $u ? $u['usergroup'] . (!empty($u['additionalgroups']) ? ',' . $u['additionalgroups'] : '') : 1;
    return forum_permissions(0, $uid, $gid);
}
function yf_can($perms, $fid, $key) { return isset($perms[$fid][$key]) && (int)$perms[$fid][$key] === 1; }

function yf_forums() {
    global $cache;
    $all = $cache->read('forums') ?: [];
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
function yf_thread_out($t) {
    return ['tid' => (int)$t['tid'], 'fid' => (int)$t['fid'], 'subject' => $t['subject'], 'uid' => (int)$t['uid'],
            'username' => $t['username'], 'dateline' => yf_ms($t['dateline']), 'replies' => (int)$t['replies'],
            'views' => (int)$t['views'], 'sticky' => (int)$t['sticky'] === 1, 'closed' => $t['closed'] === '1',
            'lastpost' => ['uid' => (int)$t['lastposteruid'], 'username' => $t['lastposter'], 'dateline' => yf_ms($t['lastpost'])]];
}

// ---------- Yönlendirme: ?r=/api/... (PATH_INFO da desteklenir) ----------
$route = $_GET['r'] ?? ($_SERVER['PATH_INFO'] ?? '/api/info');
$method = $_SERVER['REQUEST_METHOD'];
$page = max(1, (int)($_GET['page'] ?? 1));

if ($method === 'GET' && $route === '/api/info') {
    yf_out(['name' => $mybb->settings['bbname'], 'software' => 'mybb', 'version' => $mybb->version,
            'canRegister' => false, 'registerUrl' => $mybb->settings['bburl'] . '/member.php?action=register']);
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
    yf_out(['categories' => $cats,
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
        $where = "fid=$fid AND visible=1 AND closed NOT LIKE 'moved|%'" . $own;
        $total = (int)$db->fetch_field($db->simple_select('threads', 'COUNT(*) AS c', $where), 'c');
        $pages = max(1, (int)ceil($total / YF_PER_PAGE));
        $page = min($page, $pages);
        $q = $db->simple_select('threads', '*', $where, ['order_by' => 'sticky DESC, lastpost', 'order_dir' => 'DESC',
                                'limit' => YF_PER_PAGE, 'limit_start' => ($page - 1) * YF_PER_PAGE]);
        while ($t = $db->fetch_array($q)) $threads[] = yf_thread_out($t);
    }
    yf_out(['forum' => ['fid' => $fid, 'name' => $f['name'], 'description' => strip_tags($f['description']), 'breadcrumb' => yf_breadcrumb($all, $fid)],
            'subforums' => $subs, 'threads' => $threads, 'page' => $page, 'pages' => $pages]);
}

if ($method === 'GET' && preg_match('#^/api/thread/(\d+)$#', $route, $m)) {
    $tid = (int)$m[1];
    $u = yf_auth_user();
    $perms = yf_perms($u);
    $t = get_thread($tid);
    if (!$t || (int)$t['visible'] !== 1 || !yf_can($perms, $t['fid'], 'canview') || !yf_can($perms, $t['fid'], 'canviewthreads')) yf_fail(404, 'Konu bulunamadı');
    $db->update_query('threads', ['views' => 'views+1'], "tid=$tid", 1, true);
    $total = (int)$db->fetch_field($db->simple_select('posts', 'COUNT(*) AS c', "tid=$tid AND visible=1"), 'c');
    $pages = max(1, (int)ceil($total / YF_PER_PAGE));
    $page = min($page, $pages);
    $rows = [];
    $q = $db->simple_select('posts', 'pid,tid,uid,username,message,dateline', "tid=$tid AND visible=1",
                            ['order_by' => 'dateline', 'order_dir' => 'ASC', 'limit' => YF_PER_PAGE, 'limit_start' => ($page - 1) * YF_PER_PAGE]);
    while ($p = $db->fetch_array($q)) $rows[] = $p;
    $users = yf_users_by_id(array_column($rows, 'uid'));
    $posts = array_map(function ($p) use ($users) {
        return ['pid' => (int)$p['pid'], 'tid' => (int)$p['tid'], 'uid' => (int)$p['uid'], 'username' => $p['username'],
                'message' => $p['message'], 'dateline' => yf_ms($p['dateline']), 'author' => yf_user($users[(int)$p['uid']] ?? null)];
    }, $rows);
    $all = yf_forums();
    yf_out(['thread' => yf_thread_out($t) + ['breadcrumb' => yf_breadcrumb($all, $t['fid'])],
            'posts' => $posts, 'page' => $page, 'pages' => $pages]);
}

if ($method === 'POST' && $route === '/api/login') {
    $b = yf_body();
    $u = validate_password_from_username(trim((string)($b['username'] ?? '')), (string)($b['password'] ?? ''));
    if (!$u) yf_fail(401, 'Kullanıcı adı veya şifre hatalı');
    $u = get_user($u['uid']);
    if (empty($u['loginkey'])) { $u['loginkey'] = generate_loginkey(); $db->update_query('users', ['loginkey' => $u['loginkey']], 'uid=' . (int)$u['uid']); }
    yf_out(['token' => $u['uid'] . '_' . $u['loginkey'], 'user' => yf_user($u, true)]);
}

if ($method === 'POST' && $route === '/api/register') {
    yf_fail(403, 'Üye kaydı sitenin kendi sayfasından yapılır: ' . $mybb->settings['bburl'] . '/member.php?action=register');
}

if ($method === 'POST' && $route === '/api/logout') yf_out(['ok' => true]);

if ($method === 'GET' && $route === '/api/me') yf_out(yf_user(yf_require_user(), true));

if ($method === 'GET' && preg_match('#^/api/user/(\d+)$#', $route, $m)) {
    $u = get_user((int)$m[1]);
    if (!$u) yf_fail(404, 'Üye bulunamadı');
    yf_out(yf_user($u, true));
}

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
        'fid' => $fid, 'subject' => (string)($b['subject'] ?? ''), 'prefix' => 0, 'icon' => 0,
        'uid' => (int)$u['uid'], 'username' => $u['username'], 'message' => (string)($b['message'] ?? ''),
        'ipaddress' => my_inet_pton(get_ip()), 'posthash' => md5(random_str(16)), 'savedraft' => 0,
        'options' => ['signature' => 1, 'subscriptionmethod' => '', 'disablesmilies' => 0],
    ]);
    if (!$ph->validate_thread()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
    $info = $ph->insert_thread();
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
        'tid' => $tid, 'replyto' => 0, 'fid' => (int)$t['fid'], 'subject' => 'RE: ' . $t['subject'], 'icon' => 0,
        'uid' => (int)$u['uid'], 'username' => $u['username'], 'message' => (string)($b['message'] ?? ''),
        'ipaddress' => my_inet_pton(get_ip()), 'posthash' => md5(random_str(16)), 'savedraft' => 0,
        'options' => ['signature' => 1, 'subscriptionmethod' => '', 'disablesmilies' => 0],
    ]);
    if (!$ph->validate_post()) yf_fail(400, implode(' ', array_map('strip_tags', $ph->get_friendly_errors())));
    $info = $ph->insert_post();
    $p = get_post($info['pid']);
    yf_out(['pid' => (int)$p['pid'], 'tid' => $tid, 'uid' => (int)$p['uid'], 'username' => $p['username'],
            'message' => $p['message'], 'dateline' => yf_ms($p['dateline']), 'author' => yf_user(get_user($u['uid']))]);
}

yf_fail(404, 'Bulunamadı');
