"""Model Response minimal untuk shim requests Movio."""

import json as _json
from collections.abc import Mapping, MutableMapping

from .exceptions import HTTPError, InvalidJSONError, JSONDecodeError


class CaseInsensitiveDict(MutableMapping):
    def __init__(self, data=None, **kwargs):
        self._store = {}
        if data is None:
            data = {}
        self.update(data, **kwargs)

    def __setitem__(self, key, value):
        self._store[key.lower()] = (key, value)

    def __getitem__(self, key):
        return self._store[key.lower()][1]

    def __delitem__(self, key):
        del self._store[key.lower()]

    def __iter__(self):
        return (cased for cased, _ in self._store.values())

    def __len__(self):
        return len(self._store)

    def __repr__(self):
        return str(dict(self.items()))


class Response:
    def __init__(self):
        self.status_code = None
        self.headers = CaseInsensitiveDict()
        self._content = b""
        self.url = None
        self.request = None
        self.encoding = None
        self.history = []
        self.reason = ""

    @property
    def content(self):
        return self._content

    @content.setter
    def content(self, value):
        self._content = value if isinstance(value, bytes) else str(value).encode("utf-8")

    @property
    def text(self):
        enc = self.encoding or "utf-8"
        try:
            return self._content.decode(enc, errors="replace")
        except (LookupError, UnicodeDecodeError):
            return self._content.decode("utf-8", errors="replace")

    @property
    def ok(self):
        return self.status_code is not None and self.status_code < 400

    def json(self, **kwargs):
        try:
            return _json.loads(self.text, **kwargs)
        except _json.JSONDecodeError as e:
            raise JSONDecodeError(e.msg, e.doc, e.pos) from e
        except ValueError as e:
            raise InvalidJSONError(str(e), response=self) from e

    def raise_for_status(self):
        if self.status_code is not None and 400 <= self.status_code < 600:
            raise HTTPError("%s untuk url: %s" % (self.status_code, self.url), response=self)

    def iter_content(self, chunk_size=1, decode_unicode=False):
        yield self._content

    def __repr__(self):
        return "<Response [%s]>" % self.status_code
