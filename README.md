# Real Gore (Fabric 1.21.11)

Sadece istemci (client) tarafı bir gore modu. Sunucuda hiçbir şey değiştirmez, oynanışı etkilemez,
sunucuya paket göndermez. Sadece kendi ekranında görsel efekt çıkarır, bu yüzden multiplayer'da sorun çıkarmaz.
Sunucuya kurman gerekmez. Sadece kendi `mods` klasörüne at.

Gerekli: Minecraft 1.21.11, Fabric Loader 0.18.1+, Fabric API.

## Jar'ı derleme (kolay yol: GitHub)
1. github.com'da yeni bir repo aç (private olabilir).
2. Bu klasörün İÇİNDEKİ her şeyi (`.github` klasörü dahil) repoya yükle.
3. Repo > Actions sekmesi > "build" çalışır (2-4 dk). Bittiğinde çalışmanın altından
   `realgore-jar` dosyasını indir, zip'ten `realgore-1.0.0.jar` çıkar.
4. Jar'ı `.minecraft/mods` klasörüne at (Fabric API ile birlikte).

## Kendi bilgisayarında derleme
JDK 21 + Gradle 9.2+ kur, sonra klasörde: `gradle build` -> `build/libs/realgore-1.0.0.jar`

## Ayarlar
İlk açılışta `.minecraft/config/realgore.json` oluşur: kan miktarı, ekran kanı, vücut paneli, ceset süresi vb.

## Nasıl çalışır
- Silaha göre yara: tahta < taş < demir < elmas < netherite kılıç/balta; yumruk = morarma,
  yüze 3+ yumruk = burun kanaması; ok/mızrak/kazma = delik; balta/kılıç = kesik; kürek/mace = ezik.
- Vurulan bölgeye göre yara noktası (kafa, gövde, kol, bacak), yara oradan kanamaya devam eder.
- Seni vurunca aynı sistem: ekranda kan, mor morarma vinyeti, sol altta vücut paneli (mor = morluk, kırmızı = kesik),
  altında kıyafet kanı ve silah kanı çubuğu.
- Yakın öldürmede sana kan sıçrar. Kılıç/balta kanlanır ve damlatır.
- Suya girince kıyafet/silah/ekran kanı temizlenir, suda kırmızı bulut oluşur.
- Uyuyup kalkınca morluk ve kesikler gider, kıyafet kanı kalır.
- Ölen mob/oyuncu kaybolmak yerine ceset olarak 10 sn kalır, sonra toz olur.

## 1.1.0
- Yerdeki kan ve vücuttaki yaralar artık parçacık değil, gerçek lekeler (oyunun kendi display varlıkları):
  yere yatık kan lekeleri, vücuda yapışan kesik/morluk izleri, kıyafette kan lekeleri.
- Parçacık efektleri azaltıldı, sadece damlayan kan parçacığı kaldı.
