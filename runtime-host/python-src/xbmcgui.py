"""Shim `xbmcgui` — ListItem sebagai wadah data murni + Dialog pencatat.

Tidak ada UI sungguhan: ListItem hanya menyimpan label/art/info/properti
untuk ditangkap xbmcplugin; Dialog mencatat permintaan dan mengembalikan
jawaban netral (input dari STATE.next_input bila disiapkan penguji).
"""

from movio_kodi.state import STATE

NOTIFICATION_INFO = "info"
NOTIFICATION_WARNING = "warning"
NOTIFICATION_ERROR = "error"

INPUT_ALPHANUM = 0
INPUT_NUMERIC = 1
INPUT_DATE = 2
INPUT_TIME = 3
INPUT_IPADDRESS = 4
INPUT_PASSWORD = 5

ALPHANUM_HIDE_INPUT = 2


class InfoTagVideo:
    """Stub InfoTag (API Kodi >= 20): addon memanggil set*(...) pada tag
    dari ListItem.getVideoInfoTag(). Semua setter diterima; judul dan
    durasi dicatat ke info ListItem agar ikut tertangkap hasil dispatch.
    Getter menjawab None (companion tidak punya basis data media)."""

    def __init__(self, item):
        self._item = item

    def __getattr__(self, name):
        if name.startswith("set"):
            def recorder(*args, **kwargs):
                if name == "setTitle" and args:
                    self._item._info["title"] = args[0]
                elif name == "setDuration" and args:
                    self._item._info["duration"] = args[0]
            return recorder
        if name.startswith("get"):
            return lambda *args, **kwargs: None
        raise AttributeError(name)


class ListItem:
    def __init__(self, label="", label2="", path="", iconImage="", thumbnailImage="",
                 offscreen=False, **kwargs):
        self._label = label or ""
        self._label2 = label2 or ""
        self._path = path or ""
        self._art = {}
        if thumbnailImage:
            self._art["thumb"] = thumbnailImage
        if iconImage:
            self._art["icon"] = iconImage
        self._info = {}
        self._info_type = None
        self._props = {}
        self._context = []
        self._subtitles = []
        self._cast = []
        self._stream_info = {}
        self._selected = False

    # --- label & path ---
    def setLabel(self, label):
        self._label = label or ""

    def getLabel(self):
        return self._label

    def setLabel2(self, label2):
        self._label2 = label2 or ""

    def getLabel2(self):
        return self._label2

    def setPath(self, path):
        self._path = path or ""

    def getPath(self):
        return self._path

    # --- art & info ---
    def setArt(self, art):
        if art:
            self._art.update(art)

    def getArt(self, key):
        return self._art.get(key, "")

    def setInfo(self, type, infoLabels):
        self._info_type = type
        if infoLabels:
            self._info.update(infoLabels)

    def setProperty(self, key, value):
        self._props[key] = value

    def getProperty(self, key):
        return self._props.get(key, "")

    def addContextMenuItems(self, items, replaceExisting=False):
        self._context.extend(items or [])

    def setSubtitles(self, subtitles):
        self._subtitles = list(subtitles or [])

    def setCast(self, cast):
        self._cast = list(cast or [])

    def addStreamInfo(self, type, values):
        self._stream_info[type] = values

    def setContentLookup(self, enable):
        pass

    def getVideoInfoTag(self):
        return InfoTagVideo(self)

    def getMusicInfoTag(self):
        return InfoTagVideo(self)

    def getPictureInfoTag(self):
        return InfoTagVideo(self)

    def setMimeType(self, mimetype):
        self._props["mimetype"] = mimetype

    def select(self, selected):
        self._selected = bool(selected)

    def isSelected(self):
        return self._selected

    def setUniqueIDs(self, ids, default=""):
        self._props["uniqueids"] = ids


class Dialog:
    def ok(self, heading, message, *args):
        STATE.dialogs.append({"type": "ok", "heading": str(heading), "message": str(message)})
        return True

    def notification(self, heading, message, icon=NOTIFICATION_INFO, time=5000, sound=True):
        STATE.dialogs.append({
            "type": "notification", "heading": str(heading),
            "message": str(message), "icon": str(icon),
        })
        return True

    def input(self, heading, defaultt="", type=INPUT_ALPHANUM, option=0, autoclose=0):
        STATE.dialogs.append({"type": "input", "heading": str(heading)})
        return STATE.next_input

    def select(self, heading, list, autoclose=0, preselect=-1, useDetails=False):
        STATE.dialogs.append({"type": "select", "heading": str(heading)})
        return -1

    def multiselect(self, heading, options, autoclose=0, preselect=None, useDetails=False):
        # Tidak ada pengguna di companion: batal adalah jawaban aman
        # (Kodi: None berarti pengguna membatalkan).
        STATE.dialogs.append({"type": "multiselect", "heading": str(heading)})
        return None

    def textviewer(self, heading, text, usemono=False):
        STATE.dialogs.append({"type": "textviewer", "heading": str(heading),
                              "chars": len(str(text))})

    def yesno(self, heading, message, *args, **kwargs):
        STATE.dialogs.append({"type": "yesno", "heading": str(heading), "message": str(message)})
        return False

    def browse(self, type, heading, shares, mask="", useThumbs=False, treatAsFolder=False,
               defaultt="", enableMultiple=False):
        STATE.dialogs.append({"type": "browse", "heading": str(heading)})
        return ""

    def numeric(self, type, heading, defaultt=""):
        STATE.dialogs.append({"type": "numeric", "heading": str(heading)})
        return STATE.next_input

    def contextmenu(self, list):
        return -1


class DialogProgress:
    def create(self, heading, message=""):
        STATE.dialogs.append({"type": "progress", "heading": str(heading)})

    def update(self, percent, message=""):
        pass

    def iscanceled(self):
        return False

    def close(self):
        pass


class DialogProgressBG:
    def create(self, heading, message=""):
        STATE.dialogs.append({"type": "progressbg", "heading": str(heading)})

    def update(self, percent=0, heading=None, message=None):
        pass

    def close(self):
        pass


class DialogBusy:
    pass


class Window:
    pass


class Control:
    pass
