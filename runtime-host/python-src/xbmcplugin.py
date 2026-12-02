"""Shim `xbmcplugin` — menangkap model direktori Kodi ke STATE.

Inilah penerjemah inti model direktori -> kontrak Movio: setiap
addDirectoryItem(s) menjadi satu item {label, url, isFolder, art, info,
properties} yang dikembalikan runner ke proses utama.
"""

import urllib.parse

from movio_kodi.state import STATE

SORT_METHOD_NONE = 0
SORT_METHOD_LABEL = 1
SORT_METHOD_LABEL_IGNORE_THE = 2
SORT_METHOD_DATE = 3
SORT_METHOD_TITLE = 9
SORT_METHOD_TITLE_IGNORE_THE = 10
SORT_METHOD_UNSORTED = 40


def _capture(url, listitem, is_folder):
    item = {
        "url": url,
        "isFolder": bool(is_folder),
        "label": getattr(listitem, "_label", ""),
        "label2": getattr(listitem, "_label2", ""),
        "art": dict(getattr(listitem, "_art", {})),
        "info": dict(getattr(listitem, "_info", {})),
        "properties": dict(getattr(listitem, "_props", {})),
    }
    path = getattr(listitem, "_path", "")
    if path:
        item["path"] = path
    return item


def addDirectoryItem(handle, url, listitem, isFolder=False, totalItems=0):
    STATE.items.append(_capture(url, listitem, isFolder))
    return True


def addDirectoryItems(handle, items, totalItems=0):
    for entry in items:
        if len(entry) == 3:
            url, listitem, is_folder = entry
        else:
            url, listitem = entry
            is_folder = False
        STATE.items.append(_capture(url, listitem, is_folder))
    return True


def endOfDirectory(handle, succeeded=True, updateListing=False, cacheToDisc=True):
    STATE.ended = True


def setContent(handle, content):
    STATE.content = content


def setPluginCategory(handle, category):
    STATE.category = category


def setPluginFanart(handle, image=None, color1=None, color2=None, color3=None):
    pass


def _parse_pipe_headers(path):
    """Urai sintaks header Kodi pada path ListItem: "url|K1=V1&K2=V2".

    Nilai header lazimnya ter-URL-encode (mis. Vimeo menambahkan
    |User-Agent=...). Kembalikan (url_bersih, dict_header_terurai).
    """
    if "|" not in path:
        return path, {}
    url, _, rest = path.partition("|")
    headers = {}
    for pair in rest.split("&"):
        if "=" in pair:
            key, value = pair.split("=", 1)
            headers[urllib.parse.unquote(key.strip())] = urllib.parse.unquote(value.strip())
    return url, headers


def setResolvedUrl(handle, succeeded, listitem):
    # Tangkapan penuh untuk jalur putar (dok. 32): URL + header pipa
    # terurai + subtitle + metadata ListItem — inilah bahan paket
    # playback model Movio (url, headers, subtitles).
    raw_path = getattr(listitem, "_path", "") or ""
    url, headers = _parse_pipe_headers(raw_path)
    STATE.resolved = {
        "succeeded": bool(succeeded),
        "url": url,
        "rawPath": raw_path,
        "headers": headers,
        "label": getattr(listitem, "_label", ""),
        "label2": getattr(listitem, "_label2", ""),
        "art": dict(getattr(listitem, "_art", {})),
        "info": dict(getattr(listitem, "_info", {})),
        "properties": dict(getattr(listitem, "_props", {})),
        "subtitles": list(getattr(listitem, "_subtitles", [])),
    }


def addSortMethod(handle, sortMethod):
    pass


def setProperty(handle, key, value):
    pass
