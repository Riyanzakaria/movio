"""API requests untuk shim Movio — semua panggilan lewat gerbang.

Addon Kodi mengimpor `requests` dan mengira ini requests asli; padahal
setiap panggilan diteruskan ke movio_kodi.gate yang menegakkan allowlist
per host dan (di PoC ini) hanya melayani lewat server fixture lokal.
"""

import base64
import urllib.parse

from movio_kodi import gate
from movio_kodi.gate import NetworkBlocked

from . import exceptions
from .auth import AuthBase, HTTPBasicAuth
from .models import CaseInsensitiveDict, Response

_DEFAULT_TIMEOUT = 15


class _Prepared:
    """Objek mirip PreparedRequest untuk diteruskan ke auth callable."""

    def __init__(self, method, url, headers, body):
        self.method = method
        self.url = url
        self.headers = headers
        self.body = body


def request(method, url, **kwargs):
    params = kwargs.pop("params", None)
    data = kwargs.pop("data", None)
    json_data = kwargs.pop("json", None)
    headers = CaseInsensitiveDict(kwargs.pop("headers", None) or {})
    auth = kwargs.pop("auth", None)
    timeout = kwargs.pop("timeout", _DEFAULT_TIMEOUT)
    if isinstance(timeout, (tuple, list)):
        timeout = max(timeout)
    kwargs.pop("verify", None)
    kwargs.pop("stream", None)
    kwargs.pop("allow_redirects", None)
    kwargs.pop("cookies", None)
    kwargs.pop("files", None)
    kwargs.pop("proxies", None)
    kwargs.pop("cert", None)
    kwargs.pop("hooks", None)

    body = data
    if json_data is not None:
        import json as _json
        body = _json.dumps(json_data)
        headers.setdefault("Content-Type", "application/json")
    elif isinstance(data, dict):
        headers.setdefault("Content-Type", "application/x-www-form-urlencoded")

    if auth is not None:
        if isinstance(auth, (tuple, list)) and len(auth) == 2:
            auth = HTTPBasicAuth(auth[0], auth[1])
        if isinstance(auth, AuthBase) or callable(auth):
            prepared = _Prepared(method.upper(), url, headers, body)
            prepared = auth(prepared) or prepared
            headers = prepared.headers
            body = prepared.body

    try:
        status, resp_headers, resp_body = gate.http_request(
            method.upper(), url, params=params, data=body,
            headers=dict(headers), timeout=timeout or _DEFAULT_TIMEOUT,
        )
    except NetworkBlocked as e:
        err = exceptions.ConnectionError(str(e))
        err.code = gate.NetworkBlocked.code
        raise err
    except TimeoutError as e:
        raise exceptions.ConnectTimeout(str(e))
    except OSError as e:
        raise exceptions.ConnectionError(str(e))

    resp = Response()
    resp.status_code = status
    resp.headers = CaseInsensitiveDict(resp_headers)
    resp.content = resp_body
    resp.url = url
    return resp


def get(url, params=None, **kwargs):
    kwargs.setdefault("allow_redirects", True)
    return request("get", url, params=params, **kwargs)


def head(url, **kwargs):
    kwargs.setdefault("allow_redirects", False)
    return request("head", url, **kwargs)


def post(url, data=None, json=None, **kwargs):
    return request("post", url, data=data, json=json, **kwargs)


def put(url, data=None, **kwargs):
    return request("put", url, data=data, **kwargs)


def patch(url, data=None, **kwargs):
    return request("patch", url, data=data, **kwargs)


def delete(url, **kwargs):
    return request("delete", url, **kwargs)


def options(url, **kwargs):
    kwargs.setdefault("allow_redirects", True)
    return request("options", url, **kwargs)
