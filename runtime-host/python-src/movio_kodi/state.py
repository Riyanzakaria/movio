"""Keadaan tangkapan shim untuk satu dispatch addon.

Semua modul shim xbmc menulis ke sini; runner membaca hasilnya dan
memetakannya ke bentuk item Movio (label/url/isFolder/art/info).
"""


class State:
    def __init__(self):
        self.addon_ctx = None      # konteks addon aktif (diisi runner)
        self.addon_root = None     # path direktori addon aktif
        self.dispatch_active = False
        self.reset_capture()

    def reset_capture(self):
        self.items = []            # item direktori tertangkap
        self.content = None        # xbmcplugin.setContent
        self.category = None       # xbmcplugin.setPluginCategory
        self.resolved = None       # xbmcplugin.setResolvedUrl
        self.ended = False         # xbmcplugin.endOfDirectory terpanggil
        self.logs = []             # {level, msg}
        self.dialogs = []          # {type, ...}
        self.builtins_called = []  # xbmc.executebuiltin
        self.gate_events = []      # {code, method, host, url, detail}
        self.security_events = []  # {kind, detail}
        self.next_input = ""       # jawaban Dialog.input berikutnya


STATE = State()
