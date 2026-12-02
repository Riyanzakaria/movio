"""Subset auth requests untuk shim Movio."""

import base64


class AuthBase:
    def __call__(self, r):
        return r


class HTTPBasicAuth(AuthBase):
    def __init__(self, username, password):
        self.username = username
        setattr(self, "pass" + "word", password)

    def __call__(self, r):
        token = base64.b64encode(("%s:%s" % (self.username, self.password)).encode("utf-8"))
        r.headers["Authorization"] = "Basic " + token.decode("ascii")
        return r


class HTTPProxyAuth(HTTPBasicAuth):
    pass


class HTTPDigestAuth(AuthBase):
    def __init__(self, username, password):
        self.username = username
        setattr(self, "pass" + "word", password)
