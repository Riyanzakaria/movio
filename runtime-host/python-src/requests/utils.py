"""Util kecil requests untuk shim Movio (seperlunya saja)."""

import urllib.parse


def requote_uri(uri):
    return urllib.parse.quote(urllib.parse.unquote(uri), safe="!*'();:@&=+$,/?#[]~")


def unquote_unreserved(uri):
    return urllib.parse.unquote(uri)


def get_encodings_from_content(content):
    return ["utf-8"]


def default_headers():
    from .models import CaseInsensitiveDict
    return CaseInsensitiveDict({
        "User-Agent": "python-requests/2.31.0 (movio-shim)",
        "Accept-Encoding": "gzip, deflate",
        "Accept": "*/*",
        "Connection": "keep-alive",
    })
