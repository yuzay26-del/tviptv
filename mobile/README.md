# UlusalTV Mobil 2.0.1

[APK indir](../apk/UlusalTV-Mobil-2.0.1.apk) · Android 6.0 ve üzeri

Ayrı paket ve imza ile kurulur. 1.9.0'ın VOD, PIN ve otomatik APK güncellemesi bu canlı TV uygulamasına taşınmadı. Telefonun yerleşik MediaPlayer oynatıcısı kullanılır. Codec, bölge ve sunucu kısıtları geçerlidir.

Türkiye, Azerbaycan, Almanya, Fransa ve İtalya için [iptv-org](https://github.com/iptv-org/iptv) listeleri, Türkiye için ayrıca [Free-TV](https://github.com/Free-TV/IPTV) kullanıldı. Paket ilk açılış için liste içerir. Ülke seçildiğinde iptv-org ile birleştirilir. Yerel ve Dünya sekmeleri aynı cihazdaki Termux tviptv sunucusunu kullanır. M3U sekmesine kendi listenizin adresini girin. Yalnızca izleme hakkınız olan güvenilir kaynakları kullanın. HTTP bağlantıları şifrelenmez.

Aynı kanal kimliği için farklı adresler varsa hata veya açılış zaman aşımında sıradaki denenir. Sonraki düğmesi kaynak değiştirir. Yedek + ile bir özel yayın URL'si kaydedilebilir. Favoriler ve girilen adresler uygulamanın yerel tercihlerinde saklanır.

## Derleme

JDK 21, Eclipse ECJ 3.38, Android SDK Platform 33 ve Build Tools 34 ile derlendi. ANDROID_JAR, BUILD_TOOLS, ECJ ve KEYSTORE ortam değişkenlerini ilgili dosya veya dizine ayarlayın. KS_PASS değerini güvenli şekilde sağlayın ve bash mobile/build.sh çalıştırın. Aynı paketin güncellemeleri aynı anahtarla imzalanmalıdır.

## 2.0.1 ile kanal geçişleri

Oynatıcıda sola veya sağa kaydırarak kanal değiştirin. Kumandada kanal tuşları da desteklenir. Birden fazla bağlantı varsa son başarılı adres önce denenir. İlk görüntü 5,5 saniyede gelmezse sıradaki adrese geçilir. Son adrese 11 saniye verilir. Aç ↗ düğmesi seçili adresi harici bir oynatıcıya gönderir.

Tara düğmesi ekranda listelenen kanalları cihazın bağlantısından kontrol eder. Mobil veri tüketebilir. HLS için bir alt liste ve ilk medya parçasının başlangıcı kontrol edilir. Bu kontrol görüntünün çözülebildiğini garanti etmez. Yanıt verenler üstte gösterilir. Başarısız olanlar kaydırırken atlanır ve elle seçilebilir.
