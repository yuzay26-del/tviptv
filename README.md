# tviptv — Ulusal kanallar için otomatik IPTV listesi (Termux)

İnternette herkese açık paylaşılan listelerden (iptv-org, Free-TV) yalnızca
Türkiye'nin **ulusal** kanallarını seçer, her kanal için **çalışan** bir yayın
adresi bulur ve listeyi TV stick üzerinde yerel bir adresten sunar.

## Kurulum (Termux)

```bash
curl -sL https://raw.githubusercontent.com/yuzay26-del/tviptv/main/install.sh | bash
```

Açılışta otomatik başlaması için **Termux:Boot** uygulaması kurulu olmalı ve bir
kez açılmış olmalı.

## IPTV uygulamasına ekleme

Uygulamaya (TiviMate, IPTV Smarters, OTT Navigator, Televizo…) **M3U URL** olarak:

- TV'nin kendisinden: `http://127.0.0.1:8091/ulusal.m3u`
- Ağdaki başka cihazdan: `http://<TV-IP>:8091/ulusal.m3u`

Uygulamada "açılışta / periyodik listeyi güncelle" seçeneğini açın.

## Otomatik işler

| İş | Ne zaman |
|---|---|
| Liste yenileme + yayın kontrolü | açılışta (1 saatten eskiyse) ve her 6 saatte |
| Betiğin kendini güncellemesi | açılışta ve her 24 saatte (`update_url`) |
| Çökme sonrası yeniden başlama | 30 sn içinde |

Kanal seçimi: kanal başına en fazla 4 aday adres denenir; HLS listesinde en yüksek
çözünürlüklü alt liste seçilip ilk video parçası gerçekten indirilir. Çalışanlar
arasından en yüksek çözünürlüklü, eşitse en hızlı açılan alınır. Dalgalı CDN'ler
için her adres 4 kez denenir. Paralı/şifreli platformlar (beIN, S Sport, Exxen,
Digiturk…) ve radyolar kaynakta görünse de alınmaz.

Güvenlik önlemleri: yeni betik indirilince önce derlenerek doğrulanır, eski sürüm
`tviptv.py.bak` olarak saklanır. Ağ kesintisinde kanal sayısı %40'ın altına
düşerse eski liste korunur. Geçici olarak açılmayan kanalın son çalışan adresi
3 tur boyunca tutulur.

## Dünya listesi (v1.4)

`http://<TV-IP>:8091/dunya.m3u` — iptv-org (ülkelere göre) ve Free-TV dünya listelerindeki
~12.800 herkese açık ücretsiz yayın taranır; açılanlar ülke gruplarıyla yazılır. Ulusal listede
olanlar tekrar edilmez, paralı platformlar ve radyolar alınmaz. Tarama arka planda haftada bir
yapılır (kanal başına ~10 KB, 16 iş parçacığı). Elle başlatmak: `python ~/tviptv/tviptv.py world`.
Durum: `/status` içindeki `world` bölümü (ilerleme dahil).

## Komutlar

```
tviptv status | start | stop | restart | update | selfupdate | log | url
```

Web: `http://<TV-IP>:8091/` (özet), `/status` (JSON), `/refresh` (dakikada en fazla bir)

## Ayarlar — `~/.tviptv/config.json`

- `sources`: ek açık M3U kaynakları
- `extra_channels`: `[["Grup", "Görünen ad", "anahtar"]]` — anahtar, kanal adı
  veya tvg-id'nin küçük harf, Türkçe karaktersiz, boşluksuz hali (ör. `showtv`)
- `refresh_hours`, `port`, `epg_url`
