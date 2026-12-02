"""Stub `requests.adapters` untuk shim Movio (dok. 32).

Addon nyata (mis. plugin.video.netzkino_de) mengimpor HTTPAdapter dan
memasangnya ke Session untuk mengatur pooling. Di shim ini transport
sungguhan selalu movio_kodi.gate — adapter tidak membuka jalur jaringan
apa pun; ia hanya menerima konfigurasi pooling dan mengabaikannya
dengan aman. send() tidak pernah dipakai Session shim (Session.request
langsung ke gate), jadi di sini ia menolak secara eksplisit.
"""


class BaseAdapter:
    def send(self, request, **kwargs):
        raise NotImplementedError(
            "requests.adapters shim Movio: transport hanya lewat gerbang")

    def close(self):
        pass


class HTTPAdapter(BaseAdapter):
    def __init__(self, pool_connections=10, pool_maxsize=10, max_retries=0,
                 pool_block=False, **kwargs):
        self.pool_connections = pool_connections
        self.pool_maxsize = pool_maxsize
        self.max_retries = max_retries
        self.pool_block = pool_block
        self._mounts = {}

    def mount(self, prefix, adapter=None):
        self._mounts[prefix] = adapter or self

    def get_connection(self, url, proxies=None):
        raise NotImplementedError(
            "requests.adapters shim Movio: tidak ada koneksi langsung")
