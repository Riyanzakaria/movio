"""Shim modul `xbmc` untuk runtime Kodi Movio (PoC dok. 31).

Hanya permukaan yang dipakai addon pluginsource direktori. Tidak ada
akses ke API Android di balik shim ini; semua efek dicatat ke STATE.
"""

import time

from movio_kodi.state import STATE

LOGDEBUG = 0
LOGINFO = 1
LOGNOTICE = 2
LOGWARNING = 3
LOGERROR = 4
LOGSEVERE = 5
LOGFATAL = 6
LOGNONE = 7

ISO_639_1 = 0
ISO_639_2 = 1
ISO_639_2_T = 2

_LEVEL_NAMES = {
    LOGDEBUG: "DEBUG", LOGINFO: "INFO", LOGNOTICE: "NOTICE",
    LOGWARNING: "WARNING", LOGERROR: "ERROR", LOGSEVERE: "SEVERE",
    LOGFATAL: "FATAL", LOGNONE: "NONE",
}


def log(msg, level=LOGNOTICE):
    STATE.logs.append({"level": _LEVEL_NAMES.get(level, str(level)), "msg": str(msg)})


def executebuiltin(function, wait=False):
    STATE.builtins_called.append(str(function))


def getLanguage(format=ISO_639_1, region=False):
    return "en"


def getUserAgent():
    return "Kodi/21.0 (MovioShim; Android) GTV/21.0"


def getCondVisibility(expression):
    return False


_INFO_LABELS = {
    # Addon nyata membaca dua digit pertama sebagai versi mayor Kodi
    # (mis. Netzkino: int(getInfoLabel('System.BuildVersion')[0:2])).
    # Shim menyamar sebagai Kodi 21 (lihat getUserAgent) — jawab konsisten.
    "System.BuildVersion": "21.0 (21.0.0) MovioShim",
}


def getInfoLabel(infotag):
    return _INFO_LABELS.get(infotag, "")


def getRegion(id):
    return "en_US"


def sleep(milliseconds):
    time.sleep(milliseconds / 1000.0)


def abortRequested():
    return False


def getSkinDir():
    return "skin.movio"


class Player:
    def isPlaying(self):
        return False

    def isPlayingVideo(self):
        return False


class Monitor:
    def abortRequested(self):
        return False

    def waitForAbort(self, timeout=0):
        return False
