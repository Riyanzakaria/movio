"""Shim `requests` untuk runtime Kodi Movio (PoC dok. 31).

Bukan requests asli: permukaan API yang dipakai addon (fungsi modul
get/post/..., Session, Response, auth, exceptions) diteruskan ke
movio_kodi.gate — gerbang jaringan companion. Host yang tidak diizinkan
atau tidak dipetakan ke fixture ditolak berkode NETWORK_BLOCKED.
"""

from . import adapters, auth, exceptions, models, sessions, utils  # noqa: F401
from .api import delete, get, head, options, patch, post, put, request  # noqa: F401
from .exceptions import *  # noqa: F401,F403
from .models import Response  # noqa: F401
from .sessions import Session, session  # noqa: F401

__version__ = "2.31.0+movio-shim"
__all__ = [
    "get", "post", "put", "patch", "delete", "head", "options", "request",
    "Session", "session", "Response", "auth", "exceptions", "models",
]
