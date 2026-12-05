"""Session minimal untuk shim requests Movio (tanpa cookie persisten)."""

from . import api as _api
from .models import CaseInsensitiveDict


class Session:
    def __init__(self):
        self.headers = CaseInsensitiveDict({
            "User-Agent": "python-requests/2.31.0 (movio-shim)",
            "Accept-Encoding": "gzip, deflate",
            "Accept": "*/*",
            "Connection": "keep-alive",
        })
        self.auth = None
        self.cookies = {}
        self.params = {}
        self.stream = False
        self.verify = True
        self.max_redirects = 30
        self._mounts = {}

    def mount(self, prefix, adapter):
        # Konfigurasi adapter diterima dan disimpan; transport tetap
        # gerbang (lihat requests/adapters.py) — mount tidak mengubah
        # jalur jaringan apa pun.
        self._mounts[prefix] = adapter

    def request(self, method, url, **kwargs):
        headers = CaseInsensitiveDict(self.headers)
        extra = kwargs.pop("headers", None) or {}
        for k, v in extra.items():
            headers[k] = v
        kwargs["headers"] = headers
        if kwargs.get("auth") is None and self.auth is not None:
            kwargs["auth"] = self.auth
        params = dict(self.params)
        params.update(kwargs.pop("params", None) or {})
        kwargs["params"] = params
        return _api.request(method, url, **kwargs)

    def get(self, url, **kwargs):
        return self.request("GET", url, **kwargs)

    def post(self, url, data=None, json=None, **kwargs):
        return self.request("POST", url, data=data, json=json, **kwargs)

    def put(self, url, data=None, **kwargs):
        return self.request("PUT", url, data=data, **kwargs)

    def patch(self, url, data=None, **kwargs):
        return self.request("PATCH", url, data=data, **kwargs)

    def delete(self, url, **kwargs):
        return self.request("DELETE", url, **kwargs)

    def head(self, url, **kwargs):
        return self.request("HEAD", url, **kwargs)

    def options(self, url, **kwargs):
        return self.request("OPTIONS", url, **kwargs)

    def close(self):
        pass

    def __enter__(self):
        return self

    def __exit__(self, *args):
        self.close()


def session():
    return Session()
