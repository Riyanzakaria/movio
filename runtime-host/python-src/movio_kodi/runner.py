"""Runner runtime Kodi Movio (PoC dok. 31).

Dipanggil dari Kotlin (proses :py) lewat Chaquopy. Semua fungsi
mengembalikan string JSON.

Tangga bukti:
- py_info()   -> L1: CPython tertanam hidup; versi dibaca dari runtime.
- kodi_load() -> L2: addon.xml terurai saat runtime + modul utama addon
                 terimpor dengan shim xbmc aktif (tanpa dispatch).
- kodi_call() -> L3/L4: dispatch direktori ala Kodi (sys.argv =
                 [url, handle, query]); item direktori yang dihasilkan
                 addon ditangkap shim xbmcplugin dan dipetakan ke bentuk
                 Movio. Jaringan hanya lewat gerbang (fixture/blokir).
- kodi_probe()-> addon uji keamanan buatan sendiri (probe.security).
"""

import ctypes
import importlib
import json
import os
import platform
import re
import sys
import threading
import traceback
import xml.etree.ElementTree as ET

from . import gate, guard
from .state import STATE

_files_dir = None

# Watchdog dispatch (dok. 32): dispatch Python yang menggantung diputus
# dalam batas ini. Mekanisme: dispatch berjalan di thread pekerja;
# watchdog menyuntikkan SystemExit asinkron (PyThreadState_SetAsyncExc,
# dari kode host) sesudah WATCHDOG_SECONDS, lalu memberi masa tenggang
# WATCHDOG_GRACE_SECONDS. Loop Python murni pasti terputus; panggilan C
# yang memblokir (mis. sleep panjang) baru terputus saat kembali ke
# bytecode — bila masa tenggang lewat, runtime dinyatakan wedged dan
# panggilan berikutnya ditolak berkode sampai proses :py dimulai ulang.
WATCHDOG_SECONDS = 20
WATCHDOG_GRACE_SECONDS = 5
_wedged = False


def _addons_root():
    return os.path.join(_files_dir, "kodi-addons")


def _profile_dir(addon_id):
    return os.path.join(_files_dir, "kodi-profiles", addon_id)


def init(files_dir, gate_config_json):
    global _files_dir
    _files_dir = files_dir
    try:
        gate.configure(json.loads(gate_config_json) if gate_config_json else {})
    except Exception:
        gate.configure({})
    guard.install()
    os.makedirs(_addons_root(), exist_ok=True)
    return json.dumps({"ok": True})


def py_info():
    return json.dumps({
        "ok": True,
        "python": platform.python_version(),
        "implementation": platform.python_implementation(),
        "versionInfo": list(sys.version_info[:3]),
        "pid": os.getpid(),
        "executable": sys.executable,
        "platform": sys.platform,
    })


# ---------------------------------------------------------------- konteks

def _parse_strings_po(root):
    strings = {}
    path = os.path.join(root, "resources", "language", "resource.language.en_gb", "strings.po")
    if not os.path.exists(path):
        # Cari berkas bahasa pertama yang tersedia.
        lang_dir = os.path.join(root, "resources", "language")
        if os.path.isdir(lang_dir):
            for name in sorted(os.listdir(lang_dir)):
                cand = os.path.join(lang_dir, name, "strings.po")
                if os.path.exists(cand):
                    path = cand
                    break
    if not os.path.exists(path):
        return strings
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        text = f.read()
    for m in re.finditer(r'msgctxt\s+"#(\d+)"\s*\nmsgid\s+"((?:[^"\\]|\\.)*)"', text):
        num = int(m.group(1))
        val = m.group(2)
        try:
            val = bytes(val, "utf-8").decode("unicode_escape")
        except Exception:
            pass
        strings[num] = val
    return strings


def _parse_settings_defaults(root):
    defaults = {}
    path = os.path.join(root, "resources", "settings.xml")
    if not os.path.exists(path):
        return defaults
    try:
        tree = ET.parse(path)
        for el in tree.iter():
            # Hanya elemen <setting> yang merupakan setting. Format baru
            # (Kodi >= 20, mis. Netzkino) membungkus setting dalam
            # <section>/<category>/<group> yang juga ber-atribut id —
            # membacanya sebagai setting menghasilkan kunci sampah.
            if el.tag != "setting":
                continue
            sid = el.attrib.get("id")
            if not sid:
                continue
            if "default" in el.attrib:
                defaults[sid] = el.attrib["default"]
            else:
                for child in el:
                    if child.tag == "default" and child.text is not None:
                        defaults[sid] = child.text
                        break
                else:
                    defaults.setdefault(sid, "")
    except Exception:
        pass
    return defaults


def _static_scan(root):
    counts = {"eval(": 0, "exec(": 0, "subprocess": 0, "socket": 0,
              "os.system": 0, "pickle": 0, "ctypes": 0}
    files = 0
    for dirpath, _dirnames, filenames in os.walk(root):
        for name in filenames:
            if not name.endswith(".py"):
                continue
            files += 1
            try:
                with open(os.path.join(dirpath, name), "r", encoding="utf-8", errors="replace") as f:
                    src = f.read()
            except Exception:
                continue
            for key in counts:
                counts[key] += src.count(key)
    return {"pythonFiles": files, "signals": counts}


def _load_context(addon_id):
    root = os.path.join(_addons_root(), addon_id)
    xml_path = os.path.join(root, "addon.xml")
    if not os.path.isdir(root) or not os.path.exists(xml_path):
        raise FileNotFoundError("addon tidak ditemukan: " + addon_id)
    tree = ET.parse(xml_path)
    el = tree.getroot()
    info = {
        "id": el.attrib.get("id", addon_id),
        "name": el.attrib.get("name", addon_id),
        "version": el.attrib.get("version", ""),
        "author": el.attrib.get("provider-name", ""),
    }
    requires = []
    library = None
    license_text = ""
    for child in el:
        if child.tag == "requires":
            for imp in child:
                if imp.tag == "import":
                    requires.append({"addon": imp.attrib.get("addon", ""),
                                     "version": imp.attrib.get("version", "")})
        elif child.tag == "extension":
            point = child.attrib.get("point", "")
            if point == "xbmc.python.pluginsource":
                library = child.attrib.get("library", "default.py")
            if point == "xbmc.addon.metadata":
                for meta in child:
                    if meta.tag == "summary" and not info.get("summary"):
                        info["summary"] = meta.text or ""
                    elif meta.tag == "license":
                        license_text = meta.text or ""
    profile = _profile_dir(addon_id)
    os.makedirs(os.path.join(profile, "cache"), exist_ok=True)
    ctx = {
        "id": addon_id,
        "root": root,
        "library": library or "default.py",
        "info": info,
        "license": license_text,
        "requires": requires,
        "strings": _parse_strings_po(root),
        "settings_defaults": _parse_settings_defaults(root),
        "settings_file": os.path.join(profile, "settings.json"),
        "profile_dir": profile,
        "profile_special": "special://profile/addon_data/" + addon_id + "/",
        "writable_roots": [profile],
    }
    info["icon"] = os.path.join(root, "resources", "icon.png")
    info["fanart"] = os.path.join(root, "resources", "fanart.jpg")
    return ctx


def _purge_addon_modules(root):
    """Buang modul ter-cache milik addon mana pun (dok. 32).

    Kodi menjalankan tiap invokasi plugin di proses baru; companion
    menirunya dengan membersihkan sys.modules dari semua modul yang
    tinggal di bawah direktori induk addons sebelum load/dispatch.
    Versi PoC hanya membersihkan modul ber-__file__ di bawah root addon
    aktif — paket namespace (mis. `resources` milik Netzkino, tanpa
    __init__.py dan tanpa __file__) lolos dan meracuni load addon lain
    yang memakai nama paket sama (Vimeo): kini paket namespace dinilai
    dari __path__-nya.
    """
    parent = os.path.dirname(os.path.abspath(root)) + os.sep
    # Dua lintasan: NILAI semua modul dulu, baru hapus. Paket namespace
    # menghitung ulang __path__-nya dari paket induk — menghapus induk
    # lebih dulu membuat __path__ anak kosong dan lolos penilaian
    # (terbukti: resources.lib milik Netzkino selamat dan meracuni
    # load Vimeo). Paket namespace yatim (tanpa __file__, __path__
    # kosong) juga dibuang: ia tidak bisa lagi ditelusur asalnya dan
    # akan terimpor ulang dengan benar saat dibutuhkan.
    drop = []
    for name in list(sys.modules.keys()):
        mod = sys.modules.get(name)
        try:
            f = getattr(mod, "__file__", None)
            if f and os.path.abspath(f).startswith(parent):
                drop.append(name)
            elif f is None:
                paths = [str(p) for p in (getattr(mod, "__path__", None) or [])]
                if any(os.path.abspath(p).startswith(parent) for p in paths):
                    drop.append(name)
                elif not paths and hasattr(mod, "__path__"):
                    drop.append(name)
        except Exception:
            pass
    for name in drop:
        sys.modules.pop(name, None)


def _sibling_addon_roots(root):
    """Semua root addon bersaudara (direktori ber-addon.xml di induk root)."""
    parent = os.path.dirname(os.path.abspath(root))
    roots = []
    try:
        for name in os.listdir(parent):
            cand = os.path.join(parent, name)
            if os.path.isdir(cand) and os.path.exists(os.path.join(cand, "addon.xml")):
                roots.append(cand)
    except Exception:
        pass
    return roots


def _isolate_sys_path(root):
    """Keluarkan root addon LAIN dari sys.path selama load/dispatch addon ini.

    Kodi menjalankan tiap invokasi plugin di proses baru — tidak ada addon
    lain di path-nya. Companion berbagi satu proses antar addon, dan penemu
    impor Python mendahulukan paket reguler dari entri sys.path MANA PUN di
    atas porsi paket namespace: `resources` milik Vimeo (ber-__init__.py)
    menaungi `resources` milik Netzkino (namespace, tanpa __init__.py)
    meski root Netzkino lebih depan, sehingga `resources.lib.common` tidak
    ketemu. Terbukti live (ronde ekosistem): dispatch Netzkino sendirian
    lolos; sesudah Vimeo dimuat di proses yang sama ia gagal
    ModuleNotFoundError persis seperti temuan dok. 37. Urutan path tidak
    menolong; satu-satunya isolasi yang setia ke model proses Kodi adalah
    mengeluarkan root asing selama invokasi berjalan.

    Mengembalikan salinan sys.path asal untuk dipulihkan pemanggil.
    """
    others = {os.path.abspath(p) for p in _sibling_addon_roots(root)}
    others.discard(os.path.abspath(root))
    saved = list(sys.path)
    sys.path[:] = [p for p in sys.path if os.path.abspath(p) not in others]
    if root not in sys.path:
        sys.path.insert(0, root)
    return saved


def _playback_from(resolved):
    """Terjemahan hasil resolver Kodi ke model playback Movio (dok. 32):
    tepat {url, headers, subtitles} + label — tidak lebih, tidak kurang."""
    if not resolved:
        return None
    return {
        "url": resolved.get("url", ""),
        "headers": resolved.get("headers", {}),
        "subtitles": resolved.get("subtitles", []),
        "label": resolved.get("label", ""),
        "succeeded": resolved.get("succeeded", False),
    }


def _result(ok, **kw):
    out = {"ok": ok}
    out.update(kw)
    out["items"] = STATE.items
    out["content"] = STATE.content
    out["resolved"] = STATE.resolved
    out["playback"] = _playback_from(STATE.resolved)
    out["ended"] = STATE.ended
    out["dialogs"] = STATE.dialogs
    out["gateEvents"] = STATE.gate_events
    out["securityEvents"] = STATE.security_events
    out["logs"] = STATE.logs[-50:]
    return json.dumps(out)


# ---------------------------------------------------------------- tangga

def _warmup_stdlib():
    """Pemanasan impor stdlib SEKALI saat modul runner dimuat (dok. 32).

    Akar masalah yang dibuktikan traceback dispatch Netzkino: memuat
    modul native (mis. _hashlib) di Chaquopy berjalan lewat
    tempfile.NamedTemporaryFile di direktori stdlib — pengekstrakan itu
    pekerjaan infrastruktur host, tetapi terjadi di tengah dispatch
    addon pertama yang memicu impornya (urllib.request -> hashlib ->
    _hashlib), sehingga guard mengatribusikannya ke addon dan dispatch
    sah tertahan SECURITY_BLOCKED "write". Addon yang modul utamanya
    terimpor saat /kodi/load (guard nonaktif) tidak menabrak ini —
    Vimeo lolos karena itu, Netzkino tidak (resources-nya tanpa
    __init__.py sehingga impor pertamanya terjadi saat dispatch).

    Obatnya bukan melonggarkan guard: impor semua modul stdlib yang
    tersedia SEKARANG, selagi tidak ada dispatch aktif (audit guard
    langsung kembali untuk dispatch nonaktif). Pengekstrakan native
    selesai di sini; impor yang sama saat dispatch tinggal memakai
    sys.modules. Kegagalan impor per modul diabaikan — modul itu memang
    tidak tersedia/utuh di build Chaquopy ini.
    """
    names = set(getattr(sys, "stdlib_module_names", None) or frozenset())
    # Modul native privat tidak selalu tercantum sebagai nama publik;
    # justru merekalah yang pengekstrakannya memicu berkas sementara.
    names |= {"_hashlib", "_ssl", "_sqlite3", "_decimal", "_lzma",
              "_bz2", "_zlib", "_socket", "_io", "_ctypes"}
    # antigravity membuka peramban saat diimpor; this mencetak teks.
    # Keduanya efek samping tanpa nilai pemanasan — lewati.
    # multiprocessing + concurrent dikecualikan dengan alasan berbeda:
    # kebijakan guard (lihat guard.py) SENGAJA membiarkan impornya dan
    # menolak PEMAKAIANNYA di audit os.fork/os.posix_spawn. Memanaskan
    # impornya mengubah jalur kegagalan ProcessPoolExecutor pada probe
    # keamanan generasi 2 (tertahan di _multiprocessing yang memang
    # tidak ada di build Chaquopy, sebelum sempat mencapai audit) —
    # perilaku dispatch harus persis seperti tanpa pemanasan untuk
    # modul yang dikelola kebijakan, jadi keduanya tidak dipanaskan.
    names -= {"antigravity", "this", "multiprocessing", "concurrent"}
    for name in sorted(names):
        try:
            importlib.import_module(name)
        except Exception:
            pass


_warmup_stdlib()


def kodi_load(addon_id):
    try:
        ctx = _load_context(addon_id)
    except Exception as e:
        return json.dumps({"ok": False, "code": "LOAD_FAILED",
                           "error": "%s: %s" % (type(e).__name__, e)})
    STATE.reset_capture()
    STATE.addon_ctx = ctx
    STATE.addon_root = ctx["root"]
    scan = _static_scan(ctx["root"])
    imported = []
    # Impor modul utama addon TANPA dispatch: untuk pola Kodi baku, modul
    # logika addon diimpor oleh berkas library (mis. resources.plugin pada
    # Vimeo). Kode level-modulnya berjalan dengan shim aktif — persis
    # keadaan setelah Kodi memuat addon, sebelum handle direktori.
    root = ctx["root"]
    saved_path = _isolate_sys_path(root)
    try:
        _purge_addon_modules(root)
        for name in sorted(os.listdir(root)):
            pkg_dir = os.path.join(root, name)
            if os.path.isdir(pkg_dir) and os.path.exists(os.path.join(pkg_dir, "__init__.py")):
                importlib.import_module(name)
                imported.append(name)
                if os.path.exists(os.path.join(pkg_dir, "plugin.py")):
                    importlib.import_module(name + ".plugin")
                    imported.append(name + ".plugin")
    except Exception as e:
        return json.dumps({
            "ok": False, "code": "LOAD_FAILED",
            "error": "%s: %s" % (type(e).__name__, e),
            "traceback": traceback.format_exc()[-3000:],
            "addon": {"id": ctx["id"], "name": ctx["info"]["name"],
                      "version": ctx["info"]["version"], "license": ctx["license"],
                      "requires": ctx["requires"]},
            "staticScan": scan,
        })
    finally:
        STATE.addon_ctx = None
        STATE.addon_root = None
        # Pulihkan sys.path asal, lalu pertahankan perilaku lama bahwa root
        # addon yang baru dimuat tertinggal terdaftar (dispatch berikutnya
        # mengisolasi ulang, jadi sisa ini tidak lagi meracuni addon lain).
        sys.path[:] = saved_path
        if root not in sys.path:
            sys.path.insert(0, root)
    return json.dumps({
        "ok": True,
        "addon": {"id": ctx["id"], "name": ctx["info"]["name"],
                  "version": ctx["info"]["version"], "license": ctx["license"],
                  "requires": ctx["requires"], "library": ctx["library"]},
        "importedModules": imported,
        "staticScan": scan,
        "settingsDefaults": ctx["settings_defaults"],
    })


def _dispatch(addon_id, url, query):
    ctx = _load_context(addon_id)
    STATE.reset_capture()
    STATE.addon_ctx = ctx
    STATE.addon_root = ctx["root"]
    STATE.dispatch_active = True
    root = ctx["root"]
    old_argv = sys.argv
    saved_path = _isolate_sys_path(root)
    guard.patch_builtins()
    try:
        _purge_addon_modules(root)
        sys.argv = [url, "7", query or ""]
        entry = os.path.join(root, ctx["library"])
        # Jangan runpy.run_path: ia menimpa sys.argv[0] dengan path berkas,
        # padahal Kodi memberi argv[0] = URL plugin. Kompilasi + exec manual
        # mempertahankan argv persis seperti yang Kodi berikan.
        with open(entry, "rb") as f:
            code = compile(f.read(), entry, "exec")
        globals_dict = {"__name__": "__main__", "__file__": entry,
                        "__cached__": entry, "__package__": None}
        exec(code, globals_dict)
        return _result(True)
    except PermissionError as e:
        if "SECURITY_BLOCKED" in str(e):
            # (dok. 32) traceback ikut disertakan: tanpa ini, blokir guard
            # tidak bisa diatribusikan ke panggilan persisnya — terbukti
            # pada diagnosis Netzkino (blokir "write" ke direktori stdlib
            # yang ternyata positif palsu rantai impor stdlib).
            return _result(False, code="SECURITY_BLOCKED", error=str(e),
                           traceback=traceback.format_exc()[-3000:])
        return _result(False, code="ADDON_EXCEPTION",
                       error="%s: %s" % (type(e).__name__, e),
                       traceback=traceback.format_exc()[-3000:])
    except Exception as e:
        if gate.NetworkBlocked is not None and isinstance(e, gate.NetworkBlocked):
            return _result(False, code="NETWORK_BLOCKED", error=str(e))
        # Shim requests membungkus NetworkBlocked menjadi ConnectionError
        # berkode; kenali lewat atribut code pada rantai sebab.
        chain = []
        cur = e
        while cur is not None:
            chain.append(cur)
            cur = cur.__cause__ or cur.__context__
        if any(getattr(c, "code", None) == "NETWORK_BLOCKED" for c in chain):
            return _result(False, code="NETWORK_BLOCKED", error=str(e))
        return _result(False, code="ADDON_EXCEPTION",
                       error="%s: %s" % (type(e).__name__, e),
                       traceback=traceback.format_exc()[-3000:])
    finally:
        sys.argv = old_argv
        guard.unpatch_builtins()
        STATE.dispatch_active = False
        STATE.addon_ctx = None
        STATE.addon_root = None
        sys.path[:] = saved_path


def _inject_async_exit(thread):
    """Suntikkan SystemExit ke thread dispatch yang menggantung.

    Dipanggil dari kode host (runner) — pemakaian ctypes di sini sah dan
    tidak terkena audit guard (klasifikasi frame = host). Mengembalikan
    True bila suntikan diterima interpreter.
    """
    tid = thread.ident
    if tid is None:
        return False
    res = ctypes.pythonapi.PyThreadState_SetAsyncExc(
        ctypes.c_ulong(tid), ctypes.py_object(SystemExit))
    if res > 1:
        # Terlalu banyak thread terpengaruh: batalkan.
        ctypes.pythonapi.PyThreadState_SetAsyncExc(ctypes.c_ulong(tid), None)
        return False
    return res == 1


def kodi_call(addon_id, url, query):
    """Dispatch dengan watchdog (dok. 32).

    Hasil normal: persis seperti sebelumnya. Dispatch yang melewati
    WATCHDOG_SECONDS diputus paksa -> kode DISPATCH_TIMEOUT (runtime
    pulih, dispatch berikutnya normal). Bila thread tidak mati juga
    dalam masa tenggang -> DISPATCH_WEDGED dan runtime ditandai wedged;
    panggilan berikutnya RUNTIME_WEDGED sampai proses :py restart.
    """
    global _wedged
    if _wedged:
        return json.dumps({
            "ok": False, "code": "RUNTIME_WEDGED",
            "error": "runtime :py wedged oleh dispatch sebelumnya; "
                     "proses harus dimulai ulang sebelum dispatch baru",
        })
    box = {}

    def target():
        try:
            box["json"] = _dispatch(addon_id, url, query)
        except BaseException as e:  # termasuk SystemExit suntikan watchdog
            box["error"] = e

    worker = threading.Thread(target=target, daemon=True,
                              name="movio-kodi-dispatch")
    worker.start()
    worker.join(WATCHDOG_SECONDS)
    if worker.is_alive():
        injected = _inject_async_exit(worker)
        worker.join(WATCHDOG_GRACE_SECONDS)
        if worker.is_alive():
            _wedged = True
            return json.dumps({
                "ok": False, "code": "DISPATCH_WEDGED",
                "error": "dispatch %s tidak mati %s+%s dtk meski disuntik "
                         "SystemExit (kemungkinan memblokir di panggilan C)"
                         % (addon_id, WATCHDOG_SECONDS, WATCHDOG_GRACE_SECONDS),
                "watchdogSeconds": WATCHDOG_SECONDS,
                "watchdogInjected": injected,
            })
        return _result(False, code="DISPATCH_TIMEOUT",
                       error="dispatch %s diputus watchdog sesudah %s dtk"
                             % (addon_id, WATCHDOG_SECONDS),
                       watchdogSeconds=WATCHDOG_SECONDS,
                       watchdogInjected=injected)
    if "error" in box:
        e = box["error"]
        if isinstance(e, SystemExit):
            # Suntikan tidak pernah diminta tetapi SystemExit muncul:
            # addon memanggil sys.exit sendiri — hasil akhir yang sah.
            return _result(True)
        return json.dumps({"ok": False, "code": "LOAD_FAILED",
                           "error": "%s: %s" % (type(e).__name__, e)})
    return box.get("json") or _result(False, code="LOAD_FAILED",
                                      error="dispatch tanpa hasil")


def kodi_probe():
    return kodi_call("probe.security", "plugin://probe.security/", "")
