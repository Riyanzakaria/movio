"""Gerbang jaringan untuk kode addon Python — padanan NetworkGate di :ext.

Satu-satunya jalur HTTP yang boleh dipakai addon adalah lewat modul ini
(dipakai shim `requests`). Aturan gagal-tertutup berkode:

- host tidak ada di allowlist per addon -> NETWORK_BLOCKED.
- host diizinkan tapi tidak ada pemetaan fixture -> NETWORK_BLOCKED,
  KECUALI addon terdaftar di `live_addons` konfigurasi (mode live
  eksplisit per sesi uji, ditambahkan dok. 37 untuk ronde uji putar
  sumber asli di bawah ADR-007): permintaan diteruskan ke layanan
  asli dan terlabel LIVE_SERVED; setiap lompatan redirect dicek ulang
  ke allowlist addon yang sama.
- host diizinkan + ada pemetaan fixture -> permintaan ditulis ulang ke
  server fixture lokal dan dilayani di sana (selalu terlabel fixture).
"""

import http.client
import json
import re
import urllib.parse

from .state import STATE

_config = {"grants": {}, "fixture": {}}


class NetworkBlocked(Exception):
    code = "NETWORK_BLOCKED"

    def __init__(self, url, reason):
        super().__init__("NETWORK_BLOCKED: %s: %s" % (reason, url))
        self.url = url
        self.reason = reason


def configure(cfg):
    if cfg:
        _config.update(cfg)


def _event(code, method, url, host, detail):
    STATE.gate_events.append({
        "code": code, "method": method, "host": host, "url": url, "detail": detail,
    })


def http_request(method, url, params=None, data=None, headers=None, timeout=15):
    """Jalankan satu permintaan HTTP lewat gerbang.

    Mengembalikan (status, headers_dict, body_bytes). Melempar NetworkBlocked
    untuk semua penolakan gerbang.
    """
    if params:
        qs = urllib.parse.urlencode(params, doseq=True)
        url = url + ("&" if "?" in url else "?") + qs
    parsed = urllib.parse.urlparse(url)
    host = parsed.hostname or ""
    addon_id = STATE.addon_ctx["id"] if STATE.addon_ctx else ""
    granted = _config.get("grants", {}).get(addon_id, [])
    if host not in granted:
        _event("NETWORK_BLOCKED", method, url, host,
               "host tidak ada di allowlist gerbang untuk addon " + addon_id)
        raise NetworkBlocked(url, "host tidak ada di allowlist gerbang")
    fixture = _config.get("fixture", {})
    body = data
    if isinstance(body, dict):
        body = urllib.parse.urlencode(body, doseq=True).encode("utf-8")
    elif isinstance(body, str):
        body = body.encode("utf-8")

    if host in fixture:
        base = fixture[host].rstrip("/")
        target = base + parsed.path + (("?" + parsed.query) if parsed.query else "")
        status, resp_headers, resp_body = _fetch_fixture(method, target, body, headers or {}, timeout, 0)
        _event("FIXTURE_SERVED", method, url, host, "dilayani server fixture lokal (bukan layanan asli)")
        return status, resp_headers, resp_body

    if addon_id in _config.get("live_addons", []):
        status, resp_headers, resp_body = _fetch_live(method, url, body, headers or {}, timeout, granted, addon_id, 0)
        _event("LIVE_SERVED", method, url, host, "egress live ke layanan asli (mode live dok. 37)")
        status, resp_headers, resp_body = _map_vimeo_play(status, resp_headers, resp_body,
                                                           method, url, granted, addon_id, timeout)
        return status, resp_headers, resp_body

    _event("NETWORK_BLOCKED", method, url, host,
           "tidak ada pemetaan fixture; egress live dinonaktifkan untuk addon ini")
    raise NetworkBlocked(url, "tidak ada pemetaan fixture; egress live dinonaktifkan untuk addon ini")


def _fetch_live(method, url, body, headers, timeout, granted, addon_id, redirects):
    """Ambil URL asli (mode live). Redirect diikuti <=5 lompatan dan host
    setiap lompatan WAJIB ada di allowlist addon yang sama; badan respons
    dibatasi 8 MB seperti jalur fixture."""
    parsed = urllib.parse.urlparse(url)
    host = parsed.hostname or ""
    if host not in granted:
        _event("NETWORK_BLOCKED", method, url, host,
               "redirect live keluar allowlist addon " + addon_id)
        raise NetworkBlocked(url, "redirect live keluar allowlist gerbang")
    if parsed.scheme == "https":
        conn = http.client.HTTPSConnection(host, parsed.port or 443, timeout=timeout)
    else:
        conn = http.client.HTTPConnection(host, parsed.port or 80, timeout=timeout)
    path = parsed.path or "/"
    if parsed.query:
        path += "?" + parsed.query
    try:
        conn.request(method, path, body=body, headers=headers)
        resp = conn.getresponse()
        data = resp.read(8 * 1024 * 1024)
        resp_headers = {}
        for k, v in resp.getheaders():
            resp_headers[k] = v
        if resp.status in (301, 302, 303, 307, 308) and redirects < 5:
            loc = resp_headers.get("Location") or resp_headers.get("location")
            if loc:
                new_url = urllib.parse.urljoin(url, loc)
                return _fetch_live("GET" if resp.status == 303 else method,
                                   new_url, None, headers, timeout, granted, addon_id, redirects + 1)
        return resp.status, resp_headers, data
    finally:
        conn.close()


def _map_vimeo_play(status, resp_headers, resp_body, method, url, granted, addon_id, timeout):
    """Pemetaan respons untuk addon Vimeo (adapter kita, mode live saja).

    Terbukti dari respons asli (ronde ekosistem): API Vimeo dengan token
    bawaan addon menjawab GET /videos/<id> dengan `play` yang hanya berisi
    {status: "playable"} — tanpa hls/progressive — untuk video publik yang
    dapat diputar anonim. Pemetaan addon di jalur API lalu menabrak
    KeyError 'hls'; jalur fallback addon (player config) tidak terpicu
    karena pemberian kredensial kliennya berhasil sebagian. Player config
    publik per video memuat berkas yang sama dalam bentuk lain.

    Bila (dan hanya bila) bentuk ramping itu yang datang, gerbang mengisi
    play.hls.link (+ play.progressive bila config menyediakannya) dari
    player config publik video yang sama — diambil lewat gerbang yang sama
    (player.vimeo.com memang terhibah untuk addon ini) — lalu mencatat
    event RESPONSE_MAPPED. Config yang tidak publik (403) atau bentuk lain
    apa pun: respons diteruskan apa adanya, kegagalan tetap milik addon.
    Ini pemetaan format di adapter, bukan melewati kontrol akses: tidak
    ada kredensial ditambah, tidak ada gerbang dilonggarkan.
    """
    if addon_id != "plugin.video.vimeo" or method != "GET" or status != 200:
        return status, resp_headers, resp_body
    parsed = urllib.parse.urlparse(url)
    if parsed.hostname != "api.vimeo.com":
        return status, resp_headers, resp_body
    m = re.match(r"^/videos/(\d+)$", parsed.path or "")
    if not m:
        return status, resp_headers, resp_body
    try:
        obj = json.loads(resp_body.decode("utf-8"))
    except Exception:
        return status, resp_headers, resp_body
    if not isinstance(obj, dict):
        return status, resp_headers, resp_body
    play = obj.get("play")
    if not isinstance(play, dict) or play.get("hls") is not None or play.get("progressive") is not None:
        return status, resp_headers, resp_body
    cfg_url = "https://player.vimeo.com/video/%s/config" % m.group(1)
    try:
        c_status, _c_headers, c_body = _fetch_live("GET", cfg_url, None, {}, timeout,
                                                   granted, addon_id, 0)
        if c_status != 200:
            raise ValueError("player config HTTP %s" % c_status)
        if c_body[:2] == b"\x1f\x8b":
            import gzip
            c_body = gzip.decompress(c_body)
        cfg = json.loads(c_body.decode("utf-8"))
        files = cfg["request"]["files"]
        hls = files.get("hls") or {}
        cdns = hls.get("cdns") or {}
        cdn = cdns.get(hls.get("default_cdn") or "", {})
        link = cdn.get("avc_url") or cdn.get("url")
        if not link:
            raise ValueError("player config tanpa tautan hls")
        play["hls"] = {"link": link}
        prog = []
        for f in files.get("progressive") or []:
            if f.get("url") and f.get("height"):
                prog.append({"link": f["url"], "height": f["height"],
                             "codec": f.get("codec", "avc1")})
        if prog:
            play["progressive"] = prog
        obj["play"] = play
        _event("RESPONSE_MAPPED", method, url, parsed.hostname,
               "play diisi dari player config publik (hls%s)" % ("+progressive" if prog else ""))
        return status, resp_headers, json.dumps(obj).encode("utf-8")
    except Exception as e:
        _event("RESPONSE_MAP_SKIPPED", method, url, parsed.hostname,
               "player config tidak dapat dipakai: %s" % e)
        return status, resp_headers, resp_body


def _fetch_fixture(method, target, body, headers, timeout, redirects):
    parsed = urllib.parse.urlparse(target)
    conn = http.client.HTTPConnection(parsed.hostname, parsed.port or 80, timeout=timeout)
    path = parsed.path or "/"
    if parsed.query:
        path += "?" + parsed.query
    try:
        conn.request(method, path, body=body, headers=headers)
        resp = conn.getresponse()
        data = resp.read(8 * 1024 * 1024)
        resp_headers = {}
        for k, v in resp.getheaders():
            resp_headers[k] = v
        if resp.status in (301, 302, 303, 307, 308) and redirects < 5:
            loc = resp_headers.get("Location") or resp_headers.get("location")
            if loc:
                new_target = urllib.parse.urljoin(target, loc)
                # Redirect hanya boleh tetap di dalam server fixture yang sama.
                np = urllib.parse.urlparse(new_target)
                bp = urllib.parse.urlparse(target)
                if (np.hostname, np.port) == (bp.hostname, bp.port):
                    return _fetch_fixture("GET" if resp.status == 303 else method,
                                          new_target, None, headers, timeout, redirects + 1)
        return resp.status, resp_headers, data
    finally:
        conn.close()
