"""Hierarki exception urllib3 (stub permukaan, dok. 32)."""


class HTTPError(Exception):
    pass


class HTTPWarning(Warning):
    pass


class PoolError(HTTPError):
    pass


class RequestError(PoolError):
    pass


class SSLError(HTTPError):
    pass


class ConnectTimeoutError(HTTPError):
    pass


class ReadTimeoutError(HTTPError):
    pass


class NewConnectionError(ConnectTimeoutError):
    pass


class MaxRetryError(RequestError):
    pass


class InsecureRequestWarning(HTTPWarning):
    pass


class SystemTimeWarning(HTTPWarning):
    pass


class InsecurePlatformWarning(HTTPWarning):
    pass


class SNIMissingWarning(HTTPWarning):
    pass


class DependencyWarning(HTTPWarning):
    pass
