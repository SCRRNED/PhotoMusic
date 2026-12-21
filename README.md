# Minimal Editör

Kotlin ve Jetpack Compose ile yazılmış, tamamen çevrimdışı çalışan Android video düzenleme uygulaması. Kullanıcı videoyu seçer, keser, kadrajını değiştirir, isterse çözünürlük veya ses ayarına dokunur ve tek bir **KAYDET** butonuyla videoyu galeriye kaydeder. Teknik kalite ayarları kullanıcıya sorulmaz; uygulama kaynak videoyu analiz edip kendisi belirler.

- **Hazır APK:** `MinimalEditor.apk` (release, R8 ile küçültülmüş, imzalı)
- **Paket:** `com.buffy.minimaleditor`
- **Sürüm:** 1.0.0 (versionCode 1)
- **Android:** minimum 8.0 (API 26), hedef API 35
- **APK SHA-256:** `0ee36d4347992cc6837ddc3be82ea074a76c76135dc26b7a808d04569c847713`

> Buradaki APK, bu çalışma ortamında üretilmiş bir test/imza anahtarıyla imzalanmıştır. Google Play'e yüklemek için kendi upload anahtarınızla `bundleRelease` üretin (aşağıya bakın).

---

## 1. Özellikler

### Ana ekran
- **Video Seç** kartı: Android'in yerel fotoğraf/galeri seçicisini (`PickVisualMedia`, VideoOnly) açar.
- **Son Düzenlenenler**: son 12 dışa aktarmanın küçük önizlemesi, adı, tarihi, süresi ve çözünürlüğü. Kayıtlar yalnızca cihazda tutulur.
- Çevrimdışı çalışır; hesap, üyelik, bulut, reklam, filigran veya internet izni yoktur.

### Video düzenleme ekranı
- **Önizleme:** ExoPlayer + `TextureView` ile gerçek zamanlı oynatma; oynat/duraklat, ses aç/kapat ve tam ekran. Tam ekranda sistem çubukları gizlenir, geri tuşu veya kapatma düğmesi çıkar.
- **Kes:** Küçük resimli zaman çizelgesi, sürüklenebilir başlangıç/bitiş tutamaçları, canlı oynatma çizgisi, seçilen bölümün döngüde önizlemesi ve `±1 sn` hassas ayar düğmeleri. Seçim en az 1 saniye (çok kısa videolarda sürenin tamamı) olabilir. Orijinal dosyaya hiçbir zaman yazılmaz.
- **Kadraj:** Hazır oranlar: Orijinal, 16:9, 9:16, 1:1, 4:5, Serbest. Sabit oranlarda iki parmakla yakınlaştırma (8×'e kadar) ve sürükleyerek kaydırma; önizleme çerçevesi dışa aktarılacak kadrajı birebir gösterir. **Serbest** modda tüm video görünür; köşe tutamaçlarıyla alan boyutlandırılır, içeriden sürüklenerek taşınır.
- **Çözünürlük:** Varsayılan **Otomatik (Orijinal)**. İstenirse 480p, 720p HD, 1080p Full HD, 1440p, 2160p 4K seçilebilir. Bu bir dışa aktarma sihirbazı değildir; hiçbir kalite sorusu sorulmaz.
- **Ses:** Orijinal ses, Sessiz ve %0–%200 arası ses seviyesi kaydırıcısı. Önizleme sesi ve dışa aktarma sesi ayrı ayrı yönetilir; önizlemedeki hoparlör düğmesi yalnızca dinlemeyi etkiler.

### Kaydetme ve dışa aktarma
- Tek **KAYDET** butonu; başka işlem gerekmez.
- Yüzde, ilerleme çubuğu, tahmini kalan süre ve **İptal Et** düğmesi gösterilir.
- Başarı ekranında dosya adı, çözünürlük, süre, boyut ve kullanılan yöntem görünür. Düğmeler: **Videoyu Aç**, **Paylaş**, **Galeride Görüntüle**, **Kapat**.
- Çıktı, Android MediaStore üzerinden **`Movies/MinimalEditor`** klasörüne kaydedilir (`MinimalEdit_yyyyMMdd_HHmmss.mp4`). Uygulamanın özel klasörüne kaydedilmez; galeride ve Dosyalar uygulamasında görünür.
- Hata durumunda kullanıcıya Türkçe, anlaşılır bir mesaj ve **Tekrar Dene / Vazgeç** seçenekleri sunulur.

---

## 2. Otomatik kalite kuralları

Kaynak analiz edilir: görünen çözünürlük (dönüş uygulanmış), dönüş açısı, süre, FPS, video bit hızı, ses bit hızı, kanal sayısı, örnekleme hızı, ses varlığı ve MIME türleri.

| Kaynak | Varsayılan ("Otomatik (Orijinal)") çıktı | Not |
|---|---|---|
| 1920×1080, orijinal oran | 1920×1080 | Yükseltme/düşürme yok |
| 3840×2160, orijinal oran | 3840×2160 | Yükseltme/düşürme yok |
| 1280×720, orijinal oran | 1280×720 | 1080p'ye yükseltilmez |
| 1920×1080 → 16:9 | 1920×1080 | Oran zaten kaynakla aynı |
| 1920×1080 → 9:16 | 1080×1920 | Kaynağın kısa kenarı (1080) korunur |
| 1920×1080 → 1:1 | 1080×1080 | Kaynağın kısa kenarı korunur |
| 1920×1080 → 4:5 | 1080×1350 | Kaynağın kısa kenarı korunur |
| 3840×2160 → 9:16 | 2160×3840 | 4K kaynak 4K kalır |
| Serbest kırpma | Kırpılan gerçek piksel (çift sayıya yuvarlanır) | Yükseltme yapılmaz |

- **FPS:** Kaynağın FPS değeri korunur (29,97 gibi kesirli değerler dahil). Cihaz kodlayıcısı kaynak kare hızını desteklemiyorsa Media3'ün güvenli geri dönüşü devreye girer.
- **Video bit hızı:** H.264 için yüksek kaliteli bir hedef kullanılır (piksel başına ~0,10–0,12 bit/kare). Kaynak bit hızı yüksekse kalite bütçesi korunur ve H.264 kodlayıcı için küçük bir pay eklenir. Çıktı küçüldüğünde bütçe çıktı piksel sayısıyla ölçeklenir. Toplam bit hızı 150 Mbps ile sınırlıdır.
- **Ses bit hızı:** Kaynak ses bit hızı AAC sınırları içinde korunur (mono 96–192 kbps, stereo 128–320 kbps; çok kanallı kaynaklarda daha yüksek sınır). Bilinmiyorsa mono 128 kbps, stereo 192 kbps kullanılır.
- **Ses kanalları / örnekleme hızı:** Kaynak ses akışı korunur; Media3 yeniden kodlarken kaynak kanal düzenini ve örnekleme hızını esas alır. Cihaz AAC kodlayıcısı çok kanallı sesi desteklemiyorsa geri dönüş uygulanabilir.
- **Kodlayıcı:** Media3 varsayılan olarak MP4 + H.264 video + AAC ses üretir. Kaynakta ses yoksa veya ses kapatıldıysa çıktı sessizdir.

Elle çözünürlük seçilirse kısa kenar seçilen değere eşitlenir ve oran korunur (ör. 9:16 + 1080p → 1080×1920; 16:9 + 720p → 1280×720; 4:5 + 1080p → 1080×1350).

---

## 3. Akıllı işleme kararları

1. **Yalnızca kesme (kayıpsız akış kopyalama):** Kadraj, çözünürlük ve ses ayarlarına dokunulmadıysa ve kesim başlangıcı bir anahtar kareye (keyframe) 50 ms içindeyse `MediaExtractor` + `MediaMuxer` ile görüntü ve ses örnekleri **hiç çözülüp yeniden kodlanmadan** kopyalanır. Orijinal çözünürlük, FPS, ses ve kodlayıcı akışları korunur. Dönüş açısı (`setOrientationHint`) korunur. Başarı ekranında "Akıllı kesim: orijinal görüntü ve ses akışları korundu." yazar ve son düzenlenenlerde "Akıllı kesim" rozeti görünür.
2. **Dosya başından kesme, başka bir noktadan:** Akış kopyalama hizalanamıyorsa Media3 Transformer'ın deneysel kesme optimizasyonu açılır (tek varlıklı MP4, başlangıç > 0). Yalnızca başlangıçtan ilk anahtar kareye kadar olan kısa bölüm yeniden kodlanır, kalanı kopyalanır. Optimizasyon başarısız olursa dışa aktarma normal, tam hassas kodlamaya otomatik geri döner.
3. **Kadraj / yeniden boyutlandırma:** Media3 efekt zinciri: önce `Crop` (normalize edilmiş kadraj), sonra `Presentation` (tam hedef çözünürlük). Kaynak FPS korunur. Çıktı H.264 VBR ve planlayıcının belirlediği bit hızıyla kodlanır; ses AAC olarak kodlanır.
4. **Ses düzenlemesi:** Sessiz seçilirse ses akışı tamamen kaldırılır. Ses seviyesi seçilirse 16 bit PCM üzerinde çalışan `GainAudioProcessor` uygulanır; ses bit hızı kaynak değere göre korunur. Görüntü tarafında değişiklik yoksa Media3 görüntüyü yeniden kodlamadan aktarabilir.
5. **Güvenli kayıt:** Dışa aktarma önce uygulamanın önbelleğindeki geçici dosyaya yazılır. Başarıyla tamamlanınca MediaStore'a kopyalanır (`IS_PENDING` → tamamlandı). İptal veya hatada geçici dosya silinir. Orijinal videoya hiçbir aşamada yazılmaz. Eski geçici dosyalar bir sonraki açılışta temizlenir.

Android 10 ve üzerinde depolama izni istenmez. Android 8–9'da `WRITE_EXTERNAL_STORAGE` yalnızca kaydetmeye basıldığında istenir; izin verilmezse kullanıcıya açıklama gösterilir.

---

## 4. Mimari ve dosya düzeni

```
minimal-editor/
├── MinimalEditor.apk                 # Hazır imzalı release APK
├── README.md
├── build.sh                          # Android Studio'suz derleme betiği
├── gradle.properties, settings.gradle.kts, build.gradle.kts
├── gradle/wrapper/                   # Gradle 8.9 wrapper
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/buffy/minimaleditor/
        │   │   ├── MainActivity.kt
        │   │   ├── MinimalEditorApp.kt        # Ekran yönlendirme, seçici, snackbar
        │   │   ├── model/Models.kt            # VideoInfo, EditorState, ExportPlan, ...
        │   │   ├── data/
        │   │   │   ├── VideoRepository.kt     # Kaynak analizi, MediaStore kaydı
        │   │   │   └── RecentStore.kt         # Yerel son düzenlenenler
        │   │   ├── media/
        │   │   │   ├── ExportPlanner.kt       # Tüm otomatik kalite kararları (saf Kotlin)
        │   │   │   ├── StreamCopyTrimmer.kt   # Kayıpsız kesme (MediaExtractor + MediaMuxer)
        │   │   │   ├── VideoExporter.kt       # Media3 Transformer orkestrasyonu
        │   │   │   └── GainAudioProcessor.kt  # Ses seviyesi
        │   │   ├── viewmodel/EditorViewModel.kt
        │   │   └── ui/
        │   │       ├── theme/Theme.kt
        │   │       ├── HomeScreen.kt
        │   │       ├── EditorScreen.kt        # Düzenleme ekranı + ilerleme/başarı/hata katmanı
        │   │       ├── PreviewPlayer.kt       # TextureView, kadraj matrisi, tam ekran
        │   │       ├── Timeline.kt            # Küçük resimli kesme çubuğu
        │   │       ├── Panels.kt              # Kes / Kadraj / Çözünürlük / Ses panelleri
        │   │       ├── Components.kt
        │   │       ├── Thumbnails.kt
        │   │       └── IntentUtils.kt         # Aç / Paylaş / Galeride Görüntüle
        │   └── res/                           # Tema, uyarlanabilir ikon, metinler
        └── test/java/.../ExportPlannerTest.kt # 16 JVM birim testi
```

Kullanılan temel sürümler: AGP 8.7.3, Gradle 8.9, Kotlin 2.0.21, Compose BOM 2024.12.01, Media3 1.5.1, Coroutines 1.9.0. Ekstra görüntü yükleme kütüphanesi kullanılmadı; küçük resimler `MediaMetadataRetriever` ile üretilir.

Ekran görüntüsü referansı çalışma alanında bulunmadığı için tarif edilen "üstte büyük önizleme, altta işlem paneli" düzeni koyu tema, yuvarlatılmış köşeler, mavi–mor vurgular ve büyük ikonlarla sıfırdan uygulandı.

---

## 5. Derleme

### Android Studio (önerilen)
1. Android Studio Ladybug veya daha yeni bir sürümle `minimal-editor` klasörünü açın.
2. Gerekirse JDK 17'yi ve Android SDK 35'i seçin.
3. `assembleDebug` veya `assembleRelease` çalıştırın.

### Komut satırı
Gereksinimler: JDK 17+, Android SDK 35 (`platforms;android-35`, `build-tools;35.0.0`), `ANDROID_HOME` veya `local.properties` içinde `sdk.dir`.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./build.sh assembleDebug
```

Release imzalama (ortam değişkenleriyle):

```bash
export MINIMAL_EDITOR_KEYSTORE=/mutlak/yol/upload-keystore.jks
export MINIMAL_EDITOR_KEY_ALIAS=minimaleditor
export MINIMAL_EDITOR_STORE_PASSWORD='...'
export MINIMAL_EDITOR_KEY_PASSWORD='...'
./build.sh bundleRelease    # Play Store için AAB
./build.sh assembleRelease  # İmzalı APK
```

Bu değişkenler yoksa release çıktısı imzasız üretilir. Play Store'a kendi upload anahtarınızla imzalanmış AAB yüklenmelidir; bu depodaki test anahtarı yalnızca yan yüklemelidir ve `.work/` altında saklanır (`.gitignore` kapsamında).

### Termux notu
Termux'da Android SDK'nın x86_64 `aapt2` ikilisi çalışmadığı için `build.sh`, `$PREFIX/bin/aapt2` varsa `-Pandroid.aapt2FromMavenOverride=...` seçeneğini otomatik ekler. `gradle.properties` içinde makineye özel yol yoktur. Bu ortamda derleme Gradle 8.9 + JDK 21 + Android SDK 35 ile yapıldı.

---

## 6. Test durumu

### Otomatik olarak çalıştırılan ve geçen kontroller
- **16 JVM birim testi** (`ExportPlannerTest`): 1080p/4K/720p kaynağın korunması, 720p'nin 1080p'ye yükseltilmemesi, FPS koruma, 9:16 / 1:1 / 4:5 otomatik boyutları, 480p/720p/1080p/2160p manuel boyutları, ses kısma/özel ses, ses bit hızı sınırları, yüksek kalite video bit hızı, serbest kırpmanın yükseltilmemesi, yakınlaştırılmış kadrajın kaynak sınırlarında kalması, akıllı kesim adaylığı ve NDC dönüşümü. Sonuç: **16/16 geçti**.
- **Release derlemesi**: `assembleRelease` (Kotlin derleme, R8 küçültme, kaynak küçültme, `lintVitalRelease`, paketleme, imzalama) **başarılı**.
- **Debug derlemesi**: `assembleDebug` daha önce başarıyla tamamlandı; son kaynaklar `testDebugUnitTest` derlemesinden geçti.
- **APK imzası**: `apksigner verify` → `Verifies` (APK Signature Scheme v2).
- **Manifest / izinler**: `aapt2 dump badging` → paket `com.buffy.minimaleditor`, `targetSdkVersion 35`, etiket "Minimal Editör"; izinler yalnızca `WRITE_EXTERNAL_STORAGE (maxSdk 28)`, `READ_EXTERNAL_STORAGE (maxSdk 28)` ve AndroidX'in imza düzeyindeki `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`'ı. **İnternet veya ağ izni yok.**
- **APK boyutu:** ~1,7 MB (release, R8).

### Cihazda çalıştırılamayan testler
Bu ortamda Android emülatörü, adb veya fiziksel cihaz yoktur. Bu nedenle aşağıdaki 10 senaryo **gerçek cihazda çalıştırılmadı**. Medya kodlama/kod çözme, dokunma hareketleri, galeri kaydı ve paylaşım akışları yalnızca kod incelemesi ve derleme ile doğrulandı; "çalışıyor" olarak işaretlenmedi. Yayından önce bir cihazda aşağıdaki liste uygulanmalıdır.

| # | Senaryo | Nasıl denenir | Beklenen sonuç |
|---|---|---|---|
| 1 | Galeriden video seçme | Ana ekran → Video Seç → bir video seç | "Video hazırlanıyor" sonrası düzenleme ekranı açılır; süre ve önizleme yüklenir |
| 2 | Doğru görüntüleme | Oynat/Duraklat, ses düğmesi, tam ekran; dikey kayıtlı (rotation 90°) video dene | Görüntü doğru yönde; kontroller çalışır; tam ekranda sistem çubukları gizlenir |
| 3 | Başı ve sonu kesme | Tutamaçları sürükle, `±1 sn` düğmelerini kullan | Seçim dışı karartılır; önizleme seçim içinde döner; çıktı süresi seçilen süreye eşittir |
| 4 | 16:9 ve 9:16 kadraj | Kadraj → 16:9, sonra 9:16; iki parmakla yakınlaştır, sürükle | Önizleme çerçevesi oranı değişir; 1080p kaynakta çıktı 16:9'da 1920×1080, 9:16'da 1080×1920 olur; kadraj kaymaz |
| 5 | 720p ve 1080p dışa aktarma | Çözünürlük → 720p HD, kaydet; sonra 1080p Full HD, kaydet | Çıktı sırasıyla 1280×720 ve 1920×1080; dosya galeride açılır |
| 6 | Otomatik kalite seçimi | 720p kaynakta hiçbir çözünürlük seçmeden kaydet; 4K kaynakta tekrarla | 720p kaynak 1280×720 kalır; 4K kaynak 3840×2160 kalır; hiçbir kalite sorusu çıkmaz |
| 7 | Ses kapatma | Ses → Sessiz → kaydet; önizlemede sesin kesildiğini duy | Çıktı sessizdir; ses parçası yoktur; görüntü kalitesi düşmez |
| 8 | Galeriye kaydetme | Kaydet → başarı ekranı → Galeride Görüntüle | Video, galeride ve `Movies/MinimalEditor` altında `MinimalEdit_...mp4` olarak görünür |
| 9 | Başka uygulamada açma | Başarı ekranında Videoyu Aç ve Paylaş | Video başka bir oynatıcıda açılır; paylaşım sayfası videoyu ekler |
| 10 | Büyük dosya kararlılığı | Uzun/4K videoda kadraj + kesme uygula, kaydet, işlem sırasında İptal Et'i dene | İlerleme ve süre güncellenir; arayüz donmaz; iptalde geçici dosya kalmaz, orijinal bozulmaz; 4K kodlayıcı yoksa anlaşılır hata + Tekrar Dene çıkar |

Kurulum için: `adb install -r MinimalEditor.apk`

---

## 7. Bilinen sınırlar ve dikkat edilecekler

- **Akış kopyalama hizalaması:** Kayıpsız kesme yalnızca başlangıç isteği bir anahtar kareye 50 ms içindeyse kullanılır. Aksi halde hassas kesim için Media3 yeniden kodlar. Bu bir hata değil, doğruluk tercihidir.
- **Media3 kesme optimizasyonu deneysel bir API'dir** (`experimentalSetTrimOptimizationEnabled`). Başarısız olursa kod otomatik olarak optimizasyonsuz tam kodlamaya geri döner.
- **Cihaz kodlayıcı sınırları:** 4K veya yüksek FPS kodlama her cihazda desteklenmeyebilir. Bu durumda Media3 fallback dener; yine olmazsa kullanıcıya daha düşük çözünürlük seçmesini söyleyen bir hata gösterilir.
- **VFR kaynaklar:** Değişken kare hızlı kaynaklarda hedef FPS, kaynaktan okunan tekil değerdir; Media3 kodlayıcı sabit kare hızı üretebilir.
- **"Galeride Görüntüle":** Android'de belirli bir videoyu doğrudan galeri uygulamasında açan standart bir intent yoktur. Uygulama bilinen galeri paketlerini (Google Photos, Samsung, Xiaomi, OPPO, OnePlus, Huawei, AOSP vb.) dener; hiçbiri kabul etmezse uygulama seçiciyi açar.
- **Çok kanallı ses:** AAC kodlayıcı cihazda 2 kanaldan fazlasını desteklemiyorsa Media3'ün geri dönüşü devreye girebilir.
- **R8 ve runtime:** Release APK R8 ile küçültüldü ve `lintVitalRelease` geçti; ancak R8 sonrası sürüm de cihazda çalıştırılmadı. Sorun görülürse `isMinifyEnabled = false` ile release alınıp cihazda karşılaştırma yapılabilir.
- **Referans görsel:** Mesajda sözü edilen ekran görüntüsü çalışma alanına ulaşmadı; tasarım yazılı tarife göre yapıldı.

---

## 8. Lisanslar

- AndroidX / Jetpack Compose / Media3 / ExoPlayer: Apache License 2.0
- Kotlin ve kotlinx.coroutines: Apache License 2.0
- JUnit (yalnızca test): Eclipse Public License 1.0
- GPL/AGPL bağımlılığı veya kapalı kaynak medya kütüphanesi yoktur.
