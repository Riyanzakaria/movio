"""Stub `urllib3` untuk shim Movio (dok. 32).

Di Kodi, urllib3 datang terbundel di dalam script.module.requests dan
addon mengimpornya hampir selalu hanya untuk utilitas permukaan —
pola yang terbukti di sampel: `urllib3.disable_warnings(
urllib3.exceptions.InsecureRequestWarning)` (plugin.video.netzkino_de).
Stub ini menyediakan permukaan itu. Pool koneksi sungguhan SENGAJA
tidak disediakan: satu-satunya jalur HTTP addon adalah requests shim
yang melewati gerbang. PoolManager di sini menolak dengan jelas.
"""

from . import exceptions  # noqa: F401

__version__ = "2.0.0+movio-stub"


def disable_warnings(category=None):
    pass


class _NoPool:
    def __init__(self, *args, **kwargs):
        raise NotImplementedError(
            "urllib3 stub Movio: gunakan requests (gerbang jaringan companion)")


PoolManager = _NoPool
ProxyManager = _NoPool
HTTPConnectionPool = _NoPool
HTTPSConnectionPool = _NoPool
