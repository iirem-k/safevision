# SafeVision

SafeVision, XML ve ViewBinding kullanan bir Android/Kotlin uygulama prototipidir.

## Ekranlar

- Yetkili yakını girişi ve kayıt akışı
- Cihaz durumu, engel mesafeleri ve telefon konumu için ana panel
- Panel üzerinden açılan, adımları ilerletilebilen SOS durumu
- Sensör telemetrisi ve titreşim motoru durumları

## Veri ve konum

- Telemetri, Realtime Database'deki `devices/{deviceId}/telemetry` yolundan canlı dinlenir (`deviceId` varsayılanı `SV-001`). `google-services.json` dosyası `app/` dizininde bulunmalıdır.
- Telemetri alanları: `distance.left_cm/left_status/front_status/right_status`, `ground.distance_cm/calibrated/status`, `acceleration.x/y/z`, `motors.left/right`, `battery.status`, `gps.valid/received_chars`, `sos.available`, `sample_age_ms`, `updated_at` ve `wifi_rssi`. Şemada ön/sağ mesafesi bulunmadığından bu değerler UI'da `—` olarak gösterilir. Eksik veya hatalı alanlar güvenli varsayılan/null değerlerle ele alınır.
- Firebase telemetri okuma/izin hatalarında panel güvenli varsayılan telemetriyi gösterir. **Test** düğmesi telemetri örneğini yerel simüle eder; SOS başladığında olay Firebase'e ayrıca yazılır.
- SOS olayları `devices/{deviceId}/sos` altına telefon Fused Location (`phone_fused`) koordinatı, doğruluk, neden ve tetiklenme/güncellenme zamanı ile kaydedilir. Konum alınamazsa olay zaman/neden bilgisiyle kalır; kayıt panelde ve olay geçmişinde görünür.
- SOS sırasında `getCurrentLocation` ile taze telefon konumu istenir; uygulama ayrıca `LocationRequest` ile canlı güncellemeleri alır. Konum izni uygulama çalışırken istenir. İzin yoksa veya konum hizmeti/cihazı kullanılamıyorsa SOS kaydı koordinatsız sürer.
- Paneldeki **Test** düğmesi acil durum SOS akışını ve DB yazımını sınamak için kullanılabilir. Banner ve olay geçmişi Firebase yazımını bekliyor/kaydedildi/başarısız durumlarını gösterir. Logcat'te `FirebaseTelemetryRepo` etiketi altında başarılı yazım ve hata sonuçları kaydedilir; unit testler null telemetriyi ve kayıt şemasını koordinatlı/koordinatsız doğrular.
- Donanım NEO-6M GPS verisi beklenmez; izin verilmezse uygulama bunu telefon konum izni durumu olarak gösterir.

## Geliştirme

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Giriş, Firebase Authentication e-posta/şifre sağlayıcısını kullanır ve Firebase'de mevcut bir hesap gerektirir. Başarılı girişten sonra Realtime Database dinleyicileri yeniden başlatılır. Kayıt ekranı henüz Firebase Authentication kullanıcı kaydı oluşturmaz.

## Hibrit zemin doğrulama

- Paneldeki **Kamera teyidini aç** düğmesi CameraX önizlemesini ve düşük hızlı (yaklaşık 3 kare/sn) yerel kare analizini kullanıcı izniyle başlatır. Kareler cihaz dışına gönderilmez veya kaydedilmez.
- Kamera izni yoksa, kamera bulunamazsa ya da açılamazsa uygulama yalnızca VL53L1X/ToF telemetrisiyle çalışmaya devam eder. Sensörün `possible_drop` / `possible_rise` durumları doğrulanmamış olası uyarı olarak gösterilir; kalibrasyon kararsızlığında alarm doğrulaması yapılmaz.
- Alt görüntü bölgesindeki tutarlı yatay parlaklık geçişi, ToF yönüyle eşleşirse ve son 1,5 saniye içinde görülmüşse kamera teyidi sayılır. Bu basit görsel ipucu derinlik ölçümü veya güvenlik garantisi değildir; yalnızca eşleşen kamera + ToF sonucu yüksek öncelikli doğrulama ve zemin SOS akışını tetikler.
- Panel, Sensör Detayı ve Olay Geçmişi canlı doğrulama etiketini gösterir. Olay Geçmişi'ndeki bu zemin satırı anlık telemetridir; Firebase geçmiş şeması yalnızca mevcut SOS olayını tuttuğundan eski zemin örnekleri eklenmez.