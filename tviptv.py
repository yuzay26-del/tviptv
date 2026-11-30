#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tviptv - Halka acik ulusal TV yayinlarindan otomatik M3U listesi (Termux).

Internette paylasilan acik listeleri (iptv-org, Free-TV) indirir, yalnizca
ulusal kanallari secer, her kanalin calisan bir yayin adresini bulur ve
listeyi yerel HTTP sunucusundan sunar:

    http://127.0.0.1:8091/ulusal.m3u   (TV'nin kendisinden)
    http://<TV-IP>:8091/ulusal.m3u     (ag icinden)

Komutlar:  daemon | update | selfupdate | status
Python 3.8+ uyumlu, yalnizca standart kutuphane.
"""
import concurrent.futures as cf
import hashlib
import http.server
import json
import os
import re
import socketserver
import ssl
import sys
import threading
import time
import unicodedata
import urllib.error
import urllib.request

VERSION = "1.2.0"
HOME = os.path.expanduser("~")
DATA = os.path.join(HOME, ".tviptv")
WWW = os.path.join(DATA, "www")
CONF_FILE = os.path.join(DATA, "config.json")
STATE_FILE = os.path.join(DATA, "state.json")
LOG_FILE = os.path.join(DATA, "tviptv.log")
SELF = os.path.abspath(__file__)

DEFAULTS = {
    "port": 8091,
    "bind": "0.0.0.0",
    "refresh_hours": 6,          # liste yenileme araligi
    "selfupdate_hours": 24,      # betik guncelleme araligi
    "check_timeout": 7,          # yayin kontrol zaman asimi (sn)
    "check_workers": 8,
    "playlist_name": "ulusal.m3u",
    "sdcard_copy": True,         # ~/storage varsa Download klasorune de kopyala
    "epg_url": "",               # istege bagli XMLTV adresi
    "update_url": "https://raw.githubusercontent.com/yuzay26-del/tviptv/main/tviptv.py",
    "sources": [
        "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_turkey.m3u8",
        "https://iptv-org.github.io/iptv/countries/tr.m3u",
        "https://iptv-org.github.io/iptv/languages/tur.m3u",
    ],
    "extra_channels": [],        # [["Grup", "Ad", "anahtar1", "anahtar2"], ...]
}

UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

# (grup, gorunen ad, anahtarlar). Anahtar = tvg-id kokunun veya kanal adinin
# sadelestirilmis hali (kucuk harf, Turkce harfsiz, yalnizca harf/rakam).
CHANNELS = [
    ("Genel", "TRT 1", ["trt1"]),
    ("Genel", "ATV", ["atv", "atvturkiye"]),
    ("Genel", "Kanal D", ["kanald", "kanaldturkiye"]),
    ("Genel", "Show TV", ["showtv"]),
    ("Genel", "Star TV", ["startv", "startvturkiye"]),
    ("Genel", "NOW", ["now", "nowtv", "foxtv", "fox"]),
    ("Genel", "TV8", ["tv8", "tv8turkiye"]),
    ("Genel", "TV8.5", ["tv85", "tv8bucuk"]),
    ("Genel", "Kanal 7", ["kanal7"]),
    ("Genel", "Beyaz TV", ["beyaztv"]),
    ("Genel", "Teve2", ["teve2", "tv2"]),
    ("Genel", "360", ["360", "tv360"]),
    ("Genel", "TRT 2", ["trt2"]),
    ("Genel", "TRT 3", ["trt3"]),
    ("Genel", "A2", ["a2", "a2tv"]),
    ("Genel", "Show Türk", ["showturk"]),
    ("Haber", "TRT Haber", ["trthaber"]),
    ("Haber", "A Haber", ["ahaber"]),
    ("Haber", "CNN Türk", ["cnnturk"]),
    ("Haber", "NTV", ["ntv", "ntvturkiye"]),
    ("Haber", "Habertürk", ["haberturk", "haberturktv"]),
    ("Haber", "Haber Global", ["haberglobal"]),
    ("Haber", "Halk TV", ["halktv", "halktvsd"]),
    ("Haber", "Sözcü TV", ["sozcutv"]),
    ("Haber", "TGRT Haber", ["tgrthaber"]),
    ("Haber", "Tele 1", ["tele1"]),
    ("Haber", "TV100", ["tv100"]),
    ("Haber", "24", ["24tv", "24"]),
    ("Haber", "Ülke TV", ["ulketv"]),
    ("Haber", "TVNET", ["tvnet", "tvnetturkiye"]),
    ("Haber", "Ekol TV", ["ekoltv"]),
    ("Haber", "Flash Haber", ["flashhabertv", "flashhaber"]),
    ("Haber", "TBMM TV", ["tbmmtv"]),
    ("Ekonomi", "Bloomberg HT", ["bloomberght"]),
    ("Ekonomi", "CNBC-e", ["cnbce"]),
    ("Ekonomi", "Ekotürk", ["ekoturk"]),
    ("Spor", "TRT Spor", ["trtspor"]),
    ("Spor", "TRT Spor Yıldız", ["trtsporyildiz", "trtspor2"]),
    ("Spor", "A Spor", ["aspor", "asporsd"]),
    ("Spor", "HT Spor", ["htspor", "htsportv"]),
    ("Spor", "TJK TV", ["tjktv"]),
    ("Belgesel", "TRT Belgesel", ["trtbelgesel"]),
    ("Belgesel", "TGRT Belgesel", ["tgrtbelgesel"]),
    ("Belgesel", "DMAX", ["dmax", "dmaxturkiye"]),
    ("Belgesel", "TLC", ["tlc", "tlcturkiye"]),
    ("Çocuk", "TRT Çocuk", ["trtcocuk"]),
    ("Çocuk", "TRT Diyanet Çocuk", ["trtdiyanetcocuk"]),
    ("Çocuk", "Minika Çocuk", ["minikacocuk"]),
    ("Çocuk", "Minika Go", ["minikago"]),
    ("Eğitim", "TRT EBA", ["trteba"]),
    ("Eğitim", "TRT EBA İlkokul", ["trtebailkokul"]),
    ("Eğitim", "TRT EBA Ortaokul", ["trtebaortaokul"]),
    ("Eğitim", "TRT EBA Lise", ["trtebalise"]),
    ("Müzik", "TRT Müzik", ["trtmuzik"]),
    ("Müzik", "Power Türk", ["powerturktv", "powerturk"]),
    ("Müzik", "Kral Pop", ["kralpoptv", "kralpop"]),
    ("Müzik", "Number1 TV", ["number1tv"]),
    ("Müzik", "Dream Türk", ["dreamturk"]),
    ("Diğer", "TRT Avaz", ["trtavaz"]),
    ("Diğer", "TRT Türk", ["trtturk"]),
    ("Diğer", "TRT Kurdî", ["trtkurdi"]),
    ("Diğer", "TRT Arabi", ["trtarabi"]),
    ("Diğer", "TRT World", ["trtworld"]),
    ("Diğer", "Diyanet TV", ["diyanettv"]),
    # v1.2: Antigravity karsilastirmasindan eklenenler
    ("Genel", "TV4", ["tv4"]),
    ("Genel", "Bi Kanal", ["bikanal"]),
    ("Haber", "KRT TV", ["krt", "krttv"]),
    ("Haber", "İlke TV", ["ilketv"]),
    ("Haber", "GZT", ["gzt", "gzttv"]),
    ("Haber", "Bengütürk", ["benguturk", "benguturktv"]),
    ("Haber", "Ulusal Kanal", ["ulusalkanal"]),
    ("Haber", "Lider Haber", ["liderhaber", "liderhabertv"]),
    ("Ekonomi", "A Para", ["apara"]),
    ("Spor", "beIN Sports Haber", ["beinsportshaber"]),
    ("Spor", "Sports TV", ["sportstv"]),
    ("Spor", "FB TV", ["fbtv"]),
    ("Spor", "TJK TV 2", ["tjktv2"]),
    ("Belgesel", "Vav TV", ["vavtv"]),
    ("Belgesel", "Yaban TV", ["yabantv"]),
    ("Belgesel", "Tarih TV", ["tarihtv"]),
    ("Belgesel", "Agro TV", ["agrotv"]),
    ("Çocuk", "TRT Genç", ["trtgenc"]),
    ("Çocuk", "Spacetoon Türkiye", ["spacetoonturkey", "spacetoonturkiye", "spacetoon"]),
    ("Müzik", "Power TV", ["powertv"]),
    ("Müzik", "PowerTürk Akustik", ["powerturkakustik"]),
    ("Müzik", "PowerTürk Slow", ["powerturkslow"]),
    ("Müzik", "PowerTürk Taptaze", ["powerturktaptaze"]),
    ("Müzik", "Number1 Türk", ["number1turk", "number1turktv"]),
    ("Müzik", "Number1 Aşk", ["number1ask"]),
    ("Müzik", "Number1 Damar", ["number1damar"]),
    ("Müzik", "Number1 Dance", ["number1dance"]),
    ("Müzik", "Kral TV", ["kraltv"]),
    ("Müzik", "TMB TV", ["tmb", "tmbtv"]),
    ("Müzik", "Tatlıses TV", ["tatlisestv"]),
    # Ulusal kanallarin Avrupa yayinlari (ana kanalla karistirilmasin diye ayri)
    ("Avrupa Yayınları", "Kanal 7 Avrupa", ["kanal7avrupa"]),
    ("Avrupa Yayınları", "ATV Avrupa", ["atvavrupa"]),
    ("Avrupa Yayınları", "Euro D", ["eurod"]),
    ("Avrupa Yayınları", "Euro Star", ["eurostar"]),
]

_lock = threading.Lock()
_busy = threading.Lock()


# --------------------------------------------------------------- yardimcilar
def log(msg):
    line = time.strftime("%Y-%m-%d %H:%M:%S ") + msg
    with _lock:
        print(line, flush=True)
        try:
            with open(LOG_FILE, "a", encoding="utf-8") as f:
                f.write(line + "\n")
            if os.path.getsize(LOG_FILE) > 512 * 1024:
                os.replace(LOG_FILE, LOG_FILE + ".1")
        except OSError:
            pass


def load_json(path, default):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return default


def save_json(path, obj):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
    os.replace(tmp, path)


def conf():
    c = dict(DEFAULTS)
    c.update(load_json(CONF_FILE, {}))
    return c


_NOVERIFY = ssl.create_default_context()
_NOVERIFY.check_hostname = False
_NOVERIFY.verify_mode = ssl.CERT_NONE


def fetch(url, timeout=25, limit=None, headers=None, verify=True):
    h = {"User-Agent": UA}
    h.update(headers or {})
    req = urllib.request.Request(url, headers=h)
    ctx = None if verify else _NOVERIFY
    with urllib.request.urlopen(req, timeout=timeout, context=ctx) as r:
        data = r.read(limit) if limit else r.read()
        return r.status, r.geturl(), data


TR_MAP = str.maketrans("çğıöşüÇĞİÖŞÜâîûÂÎÛ", "cgiosuCGIOSUaiuAIU")


def norm(s):
    s = s.translate(TR_MAP)
    s = unicodedata.normalize("NFKD", s)
    s = "".join(ch for ch in s if not unicodedata.combining(ch))
    return re.sub(r"[^a-z0-9]", "", s.lower())


def keys_of(entry):
    """Bir liste kaydindan eslesme anahtarlari uret."""
    out = set()
    tid = entry["attrs"].get("tvg-id", "")
    if tid:
        out.add(norm(tid.split("@")[0].rsplit(".", 1)[0] if "." in tid else tid))
    name = re.sub(r"\[[^\]]*\]|\([^)]*\)", " ", entry["name"])
    name = re.sub(r"\b(HD|SD|FHD|UHD|4K)\b", " ", name, flags=re.I)
    name = name.replace("Ⓖ", " ").replace("Ⓨ", " ")
    n = norm(name)
    if n:
        out.add(n)
    return out


# ------------------------------------------------------------------ m3u okuma
ATTR_RE = re.compile(r'([\w-]+)="([^"]*)"')


def parse_m3u(text):
    entries, cur, opts = [], None, []
    for raw in text.splitlines():
        line = raw.strip()
        if not line:
            continue
        if line.startswith("#EXTINF"):
            head, _, name = line.partition(",")
            cur = {"attrs": dict(ATTR_RE.findall(head)), "name": name.strip()}
            opts = []
        elif line.startswith("#EXTVLCOPT") or line.startswith("#KODIPROP"):
            opts.append(line)
        elif line.startswith("#"):
            continue
        elif cur is not None:
            cur["url"] = line
            cur["opts"] = opts
            entries.append(cur)
            cur, opts = None, []
    return entries


def stream_headers(entry):
    h = {}
    for o in entry.get("opts", []):
        m = re.match(r"#EXTVLCOPT:http-(user-agent|referrer|referer)=(.*)", o, re.I)
        if m:
            k = "User-Agent" if m.group(1).lower() == "user-agent" else "Referer"
            h[k] = m.group(2).strip()
    if entry["attrs"].get("http-referrer"):
        h["Referer"] = entry["attrs"]["http-referrer"]
    if entry["attrs"].get("http-user-agent"):
        h["User-Agent"] = entry["attrs"]["http-user-agent"]
    return h


def _probe(entry, timeout, verify):
    hdr = stream_headers(entry)
    st, final, data = fetch(entry["url"], timeout=timeout, limit=4096, headers=hdr, verify=verify)
    if st >= 400 or not data:
        return False
    if b"#EXTM3U" in data[:64]:
        # ana liste ise ilk alt listeye / parcaya da bak
        for ln in data.decode("utf-8", "ignore").splitlines():
            ln = ln.strip()
            if ln and not ln.startswith("#"):
                sub = urllib.request.urljoin(final, ln)
                st2, _, d2 = fetch(sub, timeout=timeout, limit=1024, headers=hdr, verify=verify)
                return st2 < 400 and bool(d2)
        return False
    lower = data[:200].lower()
    return b"<html" not in lower and b"<!doctype" not in lower


def is_alive(entry, timeout, tries=4):
    if not entry["url"].startswith("http"):
        return False
    verify = True
    for n in range(tries):
        try:
            return _probe(entry, timeout, verify)
        except urllib.error.HTTPError as e:
            if e.code in (401, 403, 404, 410):
                return False       # kalici hata, tekrar deneme
        except urllib.error.URLError as e:
            if isinstance(e.reason, ssl.SSLError) and verify:
                verify = False     # oynaticilar genelde sertifikaya takilmaz
                continue
            if "Name or service" in str(e.reason) or "No address" in str(e.reason):
                return False
        except Exception:
            pass
        time.sleep(1 + n)
    return False


# ------------------------------------------------------------ liste uretimi
def build(c, last_good):
    started = time.time()
    table = list(CHANNELS) + [(x[0], x[1], [norm(k) for k in x[2:]]) for x in c["extra_channels"]]
    key_to_idx = {}
    for i, (_, _, keys) in enumerate(table):
        for k in keys:
            key_to_idx.setdefault(k, i)

    cands = {i: [] for i in range(len(table))}
    seen_urls = set()
    ok_sources = 0
    for src in c["sources"]:
        try:
            _, _, data = fetch(src)
            entries = parse_m3u(data.decode("utf-8", "ignore"))
            ok_sources += 1
        except Exception as e:
            log("kaynak alinamadi: %s (%s)" % (src, e))
            continue
        hit = 0
        for e in entries:
            idx = next((key_to_idx[k] for k in keys_of(e) if k in key_to_idx), None)
            if idx is not None and (idx, e["url"]) not in seen_urls:
                seen_urls.add((idx, e["url"]))
                cands[idx].append(e)
                hit += 1
        log("kaynak: %s -> %d kayit, %d eslesme" % (src, len(entries), hit))
    if not ok_sources:
        raise RuntimeError("hicbir kaynak indirilemedi")

    # her kanal icin adaylari sirayla dene, ilk calisani al
    def pick(i):
        for e in cands[i]:
            if is_alive(e, c["check_timeout"]):
                return i, e
        return i, None

    chosen = {}
    with cf.ThreadPoolExecutor(max_workers=c["check_workers"]) as ex:
        for i, e in ex.map(pick, [i for i in cands if cands[i]]):
            if e:
                chosen[i] = e

    # gecici olarak dusen kanalin son calisan adresini 3 tur koru
    good = {}
    for i, (_, title, _) in enumerate(table):
        old = last_good.get(title)
        if i in chosen:
            good[title] = {"e": chosen[i], "miss": 0}
        elif old and old["miss"] < 3:
            chosen[i] = old["e"]
            good[title] = {"e": old["e"], "miss": old["miss"] + 1}

    head = "#EXTM3U"
    if c.get("epg_url"):
        head += ' x-tvg-url="%s"' % c["epg_url"]
    lines = [head]
    for i, (group, title, _) in enumerate(table):
        e = chosen.get(i)
        if not e:
            continue
        a = e["attrs"]
        attrs = 'tvg-id="%s" tvg-name="%s" tvg-logo="%s" group-title="%s"' % (
            a.get("tvg-id", ""), title, a.get("tvg-logo", ""), group)
        lines.append("#EXTINF:-1 %s,%s" % (attrs, title))
        lines.extend(e.get("opts", []))
        lines.append(e["url"])
    missing = [table[i][1] for i in range(len(table)) if i not in chosen]
    return "\n".join(lines) + "\n", len(chosen), missing, time.time() - started, good


def update():
    if not _busy.acquire(blocking=False):
        log("guncelleme zaten calisiyor")
        return False
    try:
        c = conf()
        state = load_json(STATE_FILE, {})
        log("liste guncelleniyor...")
        text, count, missing, took, good = build(c, state.get("last_good", {}))
        prev = state.get("count", 0)
        # ag kesintisinde iyi listeyi bozma
        if prev and count < prev * 0.4:
            log("yalnizca %d kanal calisiyor (onceki %d) - eski liste korundu" % (count, prev))
            state["last_try"] = time.time()
            save_json(STATE_FILE, state)
            return False
        os.makedirs(WWW, exist_ok=True)
        out = os.path.join(WWW, c["playlist_name"])
        with open(out + ".tmp", "w", encoding="utf-8") as f:
            f.write(text)
        os.replace(out + ".tmp", out)
        if c.get("sdcard_copy") and os.path.isdir(os.path.join(HOME, "storage", "downloads")):
            try:
                with open(os.path.join(HOME, "storage", "downloads", c["playlist_name"]), "w", encoding="utf-8") as f:
                    f.write(text)
            except OSError as e:
                log("sdcard kopyasi yazilamadi: %s" % e)
        state.update({"count": count, "missing": missing, "updated": time.time(), "last_good": good,
                      "last_try": time.time(), "took": round(took)})
        save_json(STATE_FILE, state)
        log("hazir: %d kanal (%d sn). Bulunamayan: %s" % (count, took, ", ".join(missing) or "-"))
        return True
    except Exception as e:
        log("guncelleme hatasi: %s" % e)
        return False
    finally:
        _busy.release()


# ------------------------------------------------------- kendini guncelleme
def selfupdate():
    """Yeni surum varsa indirir, dogrular, yerine yazar. Degistiyse True."""
    url = conf().get("update_url")
    if not url:
        return False
    try:
        _, _, new = fetch(url, timeout=30)
        with open(SELF, "rb") as f:
            old = f.read()
        new = new.replace(b"\r\n", b"\n")
        if hashlib.sha256(new).digest() == hashlib.sha256(old).digest():
            log("betik guncel (v%s)" % VERSION)
            return False
        compile(new, SELF, "exec")  # bozuk dosyayi asla yazma
        if b"def selfupdate" not in new:
            raise ValueError("beklenmeyen icerik")
        with open(SELF + ".bak", "wb") as f:
            f.write(old)
        with open(SELF + ".new", "wb") as f:
            f.write(new)
        os.replace(SELF + ".new", SELF)
        m = re.search(rb'VERSION = "([^"]+)"', new)
        log("betik guncellendi: v%s -> v%s" % (VERSION, m.group(1).decode() if m else "?"))
        return True
    except Exception as e:
        log("kendini guncelleme atlandi: %s" % e)
        return False


# ---------------------------------------------------------------- web sunucu
class Handler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a, **kw):
        super().__init__(*a, directory=WWW, **kw)

    def log_message(self, fmt, *args):
        pass

    def end_headers(self):
        self.send_header("Cache-Control", "no-cache")
        super().end_headers()

    def guess_type(self, path):
        if path.endswith((".m3u", ".m3u8")):
            return "audio/x-mpegurl; charset=utf-8"
        return super().guess_type(path)

    def do_GET(self):
        p = self.path.split("?")[0]
        if p == "/refresh":
            threading.Thread(target=update, daemon=True).start()
            return self._text("guncelleme baslatildi\n")
        if p in ("/", "/status"):
            s = load_json(STATE_FILE, {})
            name = conf()["playlist_name"]
            when = time.strftime("%d.%m.%Y %H:%M", time.localtime(s["updated"])) if s.get("updated") else "-"
            return self._text(
                "tviptv v%s\nListe: /%s\nKanal: %s\nSon guncelleme: %s\nBulunamayan: %s\n/refresh ile yenile\n"
                % (VERSION, name, s.get("count", 0), when, ", ".join(s.get("missing", [])) or "-"))
        return super().do_GET()

    def _text(self, t):
        b = t.encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)


class Server(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True


def daemon():
    c = conf()
    os.makedirs(WWW, exist_ok=True)
    srv = Server((c["bind"], int(c["port"])), Handler)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    log("tviptv v%s calisiyor: http://127.0.0.1:%s/%s" % (VERSION, c["port"], c["playlist_name"]))

    state = load_json(STATE_FILE, {})
    last_self = 0.0
    # acilista: once betik guncellemesi, sonra liste
    time.sleep(15)  # acilista agin gelmesini bekle
    if selfupdate():
        srv.server_close()
        os.execv(sys.executable, [sys.executable, SELF, "daemon"])
    last_self = time.time()
    if not os.path.exists(os.path.join(WWW, c["playlist_name"])) or \
            time.time() - state.get("updated", 0) > 3600:
        update()
    last_list = time.time()
    fails = 0
    while True:
        time.sleep(60)
        c = conf()
        if time.time() - last_self > c["selfupdate_hours"] * 3600:
            last_self = time.time()
            if selfupdate():
                srv.server_close()
                os.execv(sys.executable, [sys.executable, SELF, "daemon"])
        wait = c["refresh_hours"] * 3600 if fails == 0 else min(3600, 300 * fails)
        if time.time() - last_list > wait:
            last_list = time.time()
            fails = 0 if update() else fails + 1


def main():
    os.makedirs(DATA, exist_ok=True)
    if not os.path.exists(CONF_FILE):
        save_json(CONF_FILE, {k: v for k, v in DEFAULTS.items() if k in ("port", "refresh_hours", "sources", "extra_channels", "epg_url")})
    cmd = sys.argv[1] if len(sys.argv) > 1 else "status"
    if cmd == "daemon":
        daemon()
    elif cmd == "update":
        sys.exit(0 if update() else 1)
    elif cmd == "selfupdate":
        selfupdate()
    elif cmd == "status":
        s = load_json(STATE_FILE, {})
        print("tviptv v%s | kanal: %s | bulunamayan: %s" % (VERSION, s.get("count", 0), ", ".join(s.get("missing", [])) or "-"))
    else:
        print(__doc__)


if __name__ == "__main__":
    main()
