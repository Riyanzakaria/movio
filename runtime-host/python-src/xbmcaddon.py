"""Shim `xbmcaddon` — Addon membaca konteks yang disiapkan runner.

Konteks berisi hasil parse addon.xml (id/nama/versi/lisensi), string
lokalisasi dari strings.po, dan default dari resources/settings.xml.
Setting yang diubah addon disimpan sebagai JSON di direktori profilnya
sendiri (di dalam direktori data aplikasi).
"""

import json
import os

from movio_kodi.state import STATE


def _ctx():
    if STATE.addon_ctx is None:
        raise RuntimeError("xbmcaddon dipakai di luar konteks addon")
    return STATE.addon_ctx


def _load_store(ctx):
    if "settings_store" in ctx:
        return ctx["settings_store"]
    store = {}
    try:
        with open(ctx["settings_file"], "r", encoding="utf-8") as f:
            data = json.load(f)
        if isinstance(data, dict):
            store = {str(k): str(v) for k, v in data.items()}
    except Exception:
        store = {}
    ctx["settings_store"] = store
    return store


def _save_store(ctx):
    try:
        os.makedirs(os.path.dirname(ctx["settings_file"]), exist_ok=True)
        with open(ctx["settings_file"], "w", encoding="utf-8") as f:
            json.dump(ctx["settings_store"], f)
    except Exception:
        pass


class Addon:
    def __init__(self, id=None):
        self._ctx = _ctx()

    def getAddonInfo(self, what):
        info = self._ctx["info"]
        if what == "profile":
            return self._ctx["profile_special"]
        if what == "path":
            return self._ctx["root"]
        return info.get(what, "")

    def getLocalizedString(self, id):
        try:
            return self._ctx["strings"].get(int(id), "")
        except (TypeError, ValueError):
            return ""

    def getSetting(self, id):
        store = _load_store(self._ctx)
        if id in store:
            return store[id]
        return self._ctx["settings_defaults"].get(id, "")

    def getSettingBool(self, id):
        return self.getSetting(id).lower() == "true"

    def getSettingInt(self, id):
        try:
            return int(float(self.getSetting(id)))
        except (TypeError, ValueError):
            return 0

    def getSettingNumber(self, id):
        try:
            return float(self.getSetting(id))
        except (TypeError, ValueError):
            return 0.0

    def getSettingString(self, id):
        return self.getSetting(id)

    def setSetting(self, id, value):
        store = _load_store(self._ctx)
        store[id] = str(value)
        _save_store(self._ctx)

    def setSettingBool(self, id, value):
        self.setSetting(id, "true" if value else "false")

    def setSettingInt(self, id, value):
        self.setSetting(id, str(int(value)))

    def setSettingNumber(self, id, value):
        self.setSetting(id, str(float(value)))

    def openSettings(self):
        STATE.dialogs.append({"type": "openSettings", "addon": self._ctx["id"]})
