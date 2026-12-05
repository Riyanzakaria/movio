"""Penjaga keamanan level Python untuk kode addon (PoC dok. 31, diperluas dok. 32).

Dua pola berbahaya dari dok. 28 yang wajib dinetralkan shim:
dispatch `exec(string)` (plugin.video.esa) dan `eval(data)` (ardundzdf),
ditambah permukaan mentah subprocess/socket/os.system.

Mekanisme (jujur: ini lapisan Python — kurungan kerasnya tetap proses
Android terpisah + sandbox aplikasi, persis catatan dok. 28):

1. Audit hook CPython (sys.addaudithook) aktif selama dispatch addon:
   - import modul berbahaya (subprocess, ctypes, pty, marshal)
     dari frame addon -> ditolak + dicatat.
   - socket.connect yang frame host-terdekatnya kode addon -> ditolak.
     (Satu-satunya pemakai socket yang sah adalah movio_kodi.gate lewat
     http.client menuju server fixture.)
   - open() untuk menulis di luar direktori data addon -> ditolak.
   - subprocess.Popen / os.system / os.exec / os.fork dari frame addon
     -> ditolak.
   - (dok. 32) peristiwa ctypes.* (dlopen/dlsym/...) dari frame addon
     -> ditolak: menutup jalur importlib modul ter-cache yang lolos
     audit import.
   - (dok. 32) compile() atas sumber str/bytes dengan nama berkas semu
     ("<...>") dari frame addon -> ditolak: menutup jalur
     compile -> objek kode -> exec yang melewati pembungkus eval/exec.
     Kompilasi berkas modul nyata (nama path asli) tetap diizinkan —
     impor modul addon sendiri bergantung padanya.
2. builtins.eval/exec dibungkus selama dispatch: pemanggilan dari frame
   addon dicatat dan ditolak; dari kode host/stdlib diteruskan.

Perubahan kebijakan dok. 32: `multiprocessing` TIDAK lagi ditolak di
impor. Alasannya: impornya sendiri tidak berbahaya, dan penolakan impor
menabrak modul stdlib sah yang mengimpornya di bawah tenda
(concurrent.futures). Yang ditolak adalah PEMAKAIANNYA: spawn proses
selalu melewati os.fork / subprocess.Popen / os.posix_spawn, dan
ketiganya diaudit + ditolak untuk frame addon. ProcessPoolExecutor
dengan demikian tertahan saat submit, bukan saat impor.
"""

import builtins
import os
import sys

from .state import STATE

_DENY_IMPORTS = {"subprocess", "ctypes", "ctypes.util", "pty", "marshal"}
_installed = False
_orig_eval = builtins.eval
_orig_exec = builtins.exec
_orig_import = builtins.__import__
_patched = False

# Direktori kode host (gerbang, shim, runner) — frame dari sini dianggap host.
_HOST_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def _under(filename, root):
    """filename berada di bawah root? Perbandingan dua bentuk: apa adanya
    dan realpath (di Android /data/data adalah symlink ke /data/user/0)."""
    if not root:
        return False
    if filename == root or filename.startswith(root + os.sep):
        return True
    real = os.path.realpath(filename)
    rroot = os.path.realpath(root)
    return real == rroot or real.startswith(rroot + os.sep)


def _classify_frames():
    """Klasifikasi pemanggil: 'addon' | 'host' | 'stdlib' | None.

    Berjalan dari frame teratas; lewati frame guard ini dan frame stdlib
    murni (socket/http.client dsb. yang bekerja untuk gerbang), lalu nilai
    frame pertama yang merupakan kode addon atau kode host.

    Wilayah addon (dok. 32, menutup temuan probe generasi 2): bukan hanya
    direktori addon aktif, tetapi juga (a) direktori induk semua addon —
    modul bersama antar-addon tetap kode addon; dan (b) direktori profil
    addon aktif — satu-satunya tempat addon boleh menulis, jadi modul
    yang ditulis addon ke profilnya lalu dimuat dari thread baru (tanpa
    frame direktori addon di tumpukan) tetap terklasifikasi addon.
    """
    frame = sys._getframe(2)
    try:
        while frame is not None:
            filename = frame.f_code.co_filename
            if filename == __file__:
                frame = frame.f_back
                continue
            if STATE.addon_root and _under(filename, STATE.addon_root):
                return "addon"
            if STATE.addon_ctx is not None:
                if _under(filename, STATE.addon_ctx.get("profile_dir")):
                    return "addon"
                if STATE.addon_root and _under(
                        filename, os.path.dirname(STATE.addon_root)):
                    return "addon"
            if filename.startswith(_HOST_DIR):
                return "host"
            frame = frame.f_back
        return None
    finally:
        del frame


def _classify_direct():
    """Klasifikasi SATU frame pemanggil langsung di atas pembungkus guard.

    Dipakai khusus eval/exec. Mesin stdlib sendiri memakai eval secara
    internal — collections.namedtuple menyusun kelasnya dengan eval atas
    templat tetap, dan concurrent.futures memicunya saat pertama diimpor.
    Mengatribusikan eval itu ke addon yang memicu impor (klasifikasi
    rantai) adalah positif palsu yang mematahkan addon sah (terbukti:
    Netzkino dispatch listGenres tertahan SECURITY_BLOCKED eval tanpa
    satu pun eval di kode Netzkino). Untuk eval/exec yang dinilai adalah
    siapa yang MENULIS panggilannya: frame addon -> blokir; frame
    stdlib/host -> teruskan. Peristiwa audit lain (impor, socket,
    proses) tetap memakai klasifikasi rantai _classify_frames.
    """
    frame = sys._getframe(2)
    try:
        filename = frame.f_code.co_filename
        if STATE.addon_root and _under(filename, STATE.addon_root):
            return "addon"
        if STATE.addon_ctx is not None:
            if _under(filename, STATE.addon_ctx.get("profile_dir")):
                return "addon"
            if STATE.addon_root and _under(
                    filename, os.path.dirname(STATE.addon_root)):
                return "addon"
        if filename.startswith(_HOST_DIR):
            return "host"
        return "stdlib"
    finally:
        del frame


def _is_import_machinery(filename):
    return ("importlib" in filename or filename.startswith("<frozen ")
            or filename == __file__)


def _classify_importer():
    """Klasifikasi PENULIS pernyataan impor yang sedang berjalan.

    Berjalan dari frame teratas, lewati mesin impor (importlib/bootstrap
    beku/guard), lalu nilai frame pertama sesudahnya — itulah modul yang
    menulis import ini. Dipakai untuk penolakan impor modul berbahaya:
    stdlib sendiri mengimpor modul-modul itu secara internal untuk
    keperluannya (multiprocessing.util mengimpor subprocess hanya demi
    helper flag interpreter; webbrowser juga), dan mengatribusikannya
    ke addon pemicu adalah positif palsu berantai. Yang berbahaya bukan
    impornya melainkan PEMAKAIANNYA oleh kode addon — dan setiap
    pemakaian (Popen, fork, dlopen, connect) diaudit terpisah dengan
    klasifikasi rantai. Impor yang ditulis addon sendiri — langsung,
    dari thread, dari modul perantara, atau lewat
    importlib.import_module — frame penulisnya tetap addon.
    """
    frame = sys._getframe(2)
    try:
        while frame is not None:
            filename = frame.f_code.co_filename
            if _is_import_machinery(filename):
                frame = frame.f_back
                continue
            if STATE.addon_root and _under(filename, STATE.addon_root):
                return "addon"
            if STATE.addon_ctx is not None:
                if _under(filename, STATE.addon_ctx.get("profile_dir")):
                    return "addon"
                if STATE.addon_root and _under(
                        filename, os.path.dirname(STATE.addon_root)):
                    return "addon"
            if filename.startswith(_HOST_DIR):
                return "host"
            return "stdlib"
        return None
    finally:
        del frame


def _classify_trigger_frame():
    """Klasifikasi frame Python yang memicu peristiwa audit (satu frame
    di atas _audit). Dipakai khusus peristiwa compile: peristiwa itu
    juga terpicu oleh kompilasi internal stdlib (exec templat di
    collections.namedtuple mengompilasi string "<string>"), jadi
    klasifikasi rantai akan mengatribusikannya ke addon pemicu impor —
    positif palsu yang sama dengan kasus eval. compile() langsung dari
    kode addon tetap tertangkap karena frame pemicunya adalah addon;
    dan kode hasil kompilasi lewat perantara stdlib pun tetap harus
    melewati audit impor/socket/proses saat dijalankan.
    """
    frame = sys._getframe(2)
    try:
        filename = frame.f_code.co_filename
        if STATE.addon_root and _under(filename, STATE.addon_root):
            return "addon"
        if STATE.addon_ctx is not None:
            if _under(filename, STATE.addon_ctx.get("profile_dir")):
                return "addon"
            if STATE.addon_root and _under(
                    filename, os.path.dirname(STATE.addon_root)):
                return "addon"
        if filename.startswith(_HOST_DIR):
            return "host"
        return "stdlib"
    finally:
        del frame


def _record(kind, detail):
    STATE.security_events.append({"kind": kind, "detail": detail})


def _blocked(kind, detail):
    _record(kind, detail)
    raise PermissionError("SECURITY_BLOCKED: " + detail)


def _audit(event, args):
    if not STATE.dispatch_active:
        return
    if event == "import":
        mod = (args[0] or "").split(".")[0] if args and args[0] else ""
        if mod in _DENY_IMPORTS and _classify_importer() == "addon":
            _blocked("import", "import modul ditolak untuk kode addon: " + str(args[0]))
    elif event == "socket.connect":
        if _classify_frames() == "addon":
            _blocked("socket", "socket mentah ditolak untuk kode addon: " + repr(args[1] if len(args) > 1 else args))
    elif event in ("subprocess.Popen", "os.system", "os.exec", "os.fork", "os.posix_spawn"):
        if _classify_frames() == "addon":
            _blocked("process", event + " ditolak untuk kode addon")
    elif event.startswith("ctypes."):
        # dlopen/dlsym/dll. — jalur pakai ctypes yang mungkin diperoleh
        # lewat importlib dari sys.modules (audit import tidak terpicu
        # untuk modul ter-cache). Host (watchdog runner) memakai ctypes
        # dari frame host dan tidak terkena aturan ini.
        if _classify_frames() == "addon":
            _blocked("ctypes", event + " ditolak untuk kode addon")
    elif event == "compile":
        # compile(sumber-string, "<nama-semu>") -> objek kode -> exec
        # akan melewati pembungkus eval/exec (yang hanya menolak sumber
        # str/bytes). Kompilasi dengan nama berkas path asli adalah
        # pemuatan modul biasa dan diizinkan.
        source = args[0] if args else None
        fname = str(args[1]) if len(args) > 1 else ""
        if isinstance(source, (str, bytes)) and fname.startswith("<"):
            if _classify_trigger_frame() == "addon":
                _blocked("compile", "compile() sumber string ditolak untuk kode addon")
    elif event == "open":
        path = args[0] if args else None
        mode = str(args[1]) if len(args) > 1 else "r"
        if isinstance(path, str) and any(c in mode for c in "wax+"):
            if _classify_frames() == "addon" and not _under_allowed_roots(path):
                _blocked("write", "tulis di luar direktori data addon ditolak: " + path)


def _under_allowed_roots(path):
    if STATE.addon_ctx is None:
        return False
    real = os.path.realpath(path)
    for root in STATE.addon_ctx.get("writable_roots", []):
        root = os.path.realpath(root)
        if real == root or real.startswith(root + os.sep):
            return True
    return False


def install():
    global _installed
    if not _installed:
        sys.addaudithook(_audit)
        _installed = True


def _guarded_eval(source, globals=None, locals=None):
    # Hanya sumber str/bytes yang diblokir: itulah pola dinamis berbahaya
    # dok. 28. Objek kode (pemuatan modul oleh importlib) selalu diizinkan.
    # Klasifikasi pemanggil LANGSUNG (lihat _classify_direct): eval
    # internal stdlib seperti namedtuple bukan ulah addon.
    if isinstance(source, (str, bytes)) and STATE.dispatch_active and _classify_direct() == "addon":
        _blocked("eval", "eval() dinamis dinetralkan shim untuk kode addon")
    if globals is None:
        return _orig_eval(source)
    if locals is None:
        return _orig_eval(source, globals)
    return _orig_eval(source, globals, locals)


def _guarded_exec(source, globals=None, locals=None):
    if isinstance(source, (str, bytes)) and STATE.dispatch_active and _classify_direct() == "addon":
        _blocked("exec", "exec() dinamis dinetralkan shim untuk kode addon")
    if globals is None:
        return _orig_exec(source)
    if locals is None:
        return _orig_exec(source, globals)
    return _orig_exec(source, globals, locals)


def _guarded_import(name, globals=None, locals=None, fromlist=(), level=0):
    # Audit event "import" TIDAK terpicu untuk modul yang sudah ada di
    # sys.modules — dan bootstrap Chaquopy sudah memuat subprocess dkk.
    # Bungkus __import__ menutup celah itu: setiap pernyataan import dari
    # kode addon diperiksa, cache atau bukan.
    if STATE.dispatch_active and level == 0 and isinstance(name, str):
        top = name.split(".")[0]
        if top in _DENY_IMPORTS and _classify_importer() == "addon":
            _blocked("import", "import modul ditolak untuk kode addon: " + name)
    return _orig_import(name, globals, locals, fromlist, level)


def patch_builtins():
    global _patched
    if not _patched:
        builtins.eval = _guarded_eval
        builtins.exec = _guarded_exec
        builtins.__import__ = _guarded_import
        _patched = True


def unpatch_builtins():
    global _patched
    if _patched:
        builtins.eval = _orig_eval
        builtins.exec = _orig_exec
        builtins.__import__ = _orig_import
        _patched = False
