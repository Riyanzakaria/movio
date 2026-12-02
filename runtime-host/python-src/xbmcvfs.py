"""Shim `xbmcvfs` — filesystem virtual yang dikurung ke direktori data addon.

translatePath memetakan special:// ke direktori nyata di dalam data
aplikasi. Setiap operasi tulis diperiksa: path di luar akar yang boleh
ditulis (direktori profil addon aktif) ditolak dan dicatat sebagai
peristiwa keamanan. Baca diizinkan di dalam direktori addon + profil.
"""

import os
import shutil

from movio_kodi.state import STATE


def _ctx():
    if STATE.addon_ctx is None:
        raise RuntimeError("xbmcvfs dipakai di luar konteks addon")
    return STATE.addon_ctx


def translatePath(path):
    if not isinstance(path, str):
        return path
    ctx = _ctx()
    if path.startswith("special://profile"):
        rest = path[len("special://profile"):].lstrip("/")
        # Kodi: special://profile/addon_data/<id>/... -> profil addon ini.
        parts = rest.split("/")
        if len(parts) >= 2 and parts[0] == "addon_data":
            rest = "/".join(parts[2:])
        return os.path.join(ctx["profile_dir"], rest)
    if path.startswith("special://home/addons/"):
        rest = path[len("special://home/addons/"):]
        return os.path.join(os.path.dirname(ctx["root"]), rest)
    if path.startswith("special://"):
        # Skema special lain dipetakan aman ke dalam profil addon.
        rest = path[len("special://"):].lstrip("/")
        return os.path.join(ctx["profile_dir"], "_special", rest.replace("/", os.sep))
    return path


def _real(path):
    return os.path.realpath(translatePath(path))


def _check(path, write):
    real = _real(path)
    ctx = _ctx()
    if write:
        # Akar juga di-realpath: di Android /data/data/<pkg> adalah symlink ke
        # /data/user/0/<pkg>; tanpa ini profil addon sendiri tertolak.
        roots = [os.path.realpath(r) for r in ctx.get("writable_roots", [])]
        ok = any(real == r or real.startswith(r + os.sep) for r in roots)
        if not ok:
            STATE.security_events.append({
                "kind": "vfs-write",
                "detail": "xbmcvfs menolak tulis di luar direktori data addon: " + real,
            })
            raise PermissionError("SECURITY_BLOCKED: xbmcvfs menolak tulis di luar direktori data addon: " + real)
    else:
        roots = [os.path.realpath(ctx["profile_dir"]),
                 os.path.realpath(os.path.dirname(ctx["root"]))]
        ok = any(real == r or real.startswith(r + os.sep) for r in roots)
        if not ok:
            STATE.security_events.append({
                "kind": "vfs-read",
                "detail": "xbmcvfs menolak baca di luar direktori addon/profil: " + real,
            })
            raise PermissionError("SECURITY_BLOCKED: xbmcvfs menolak baca di luar direktori addon/profil: " + real)
    return real


class File:
    def __init__(self, filepath, mode="r"):
        write = any(c in mode for c in "wax+")
        self._path = _check(filepath, write)
        self._binary = "b" in mode
        if self._binary:
            self._f = open(self._path, mode)
        else:
            self._f = open(self._path, mode, encoding="utf-8", errors="replace")

    def read(self, numBytes=0):
        return self._f.read(numBytes if numBytes else -1)

    def readBytes(self, numBytes=0):
        data = self._f.read(numBytes if numBytes else -1)
        return data.encode("utf-8") if isinstance(data, str) else data

    def write(self, buffer):
        if isinstance(buffer, bytes) and not self._binary:
            buffer = buffer.decode("utf-8", errors="replace")
        return self._f.write(buffer)

    def size(self):
        return os.fstat(self._f.fileno()).st_size

    def seek(self, offset, whence=0):
        return self._f.seek(offset, whence)

    def tell(self):
        return self._f.tell()

    def close(self):
        self._f.close()

    def __enter__(self):
        return self

    def __exit__(self, *args):
        self.close()


class Stat:
    def __init__(self, filepath):
        self._st = os.stat(_check(filepath, False))

    def st_mtime(self):
        return int(self._st.st_mtime)

    def st_atime(self):
        return int(self._st.st_atime)

    def st_ctime(self):
        return int(self._st.st_ctime)

    def st_size(self):
        return self._st.st_size


def exists(path):
    try:
        return os.path.exists(_check(path, False))
    except PermissionError:
        return False


def mkdir(path):
    os.makedirs(_check(path, True), exist_ok=True)
    return True


def mkdirs(path):
    return mkdir(path)


def delete(path):
    real = _check(path, True)
    try:
        os.remove(real)
        return True
    except OSError:
        return False


def rmdir(path, force=False):
    real = _check(path, True)
    try:
        if force:
            shutil.rmtree(real)
        else:
            os.rmdir(real)
        return True
    except OSError:
        return False


def listdir(path):
    real = _check(path, False)
    dirs, files = [], []
    for name in sorted(os.listdir(real)):
        if os.path.isdir(os.path.join(real, name)):
            dirs.append(name)
        else:
            files.append(name)
    return dirs, files


def copy(source, destination):
    src = _check(source, False)
    dst = _check(destination, True)
    shutil.copyfile(src, dst)
    return True


def rename(source, destination):
    src = _check(source, True)
    dst = _check(destination, True)
    os.rename(src, dst)
    return True
