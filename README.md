# SafeVision

SafeVision, XML ve ViewBinding kullanan bir Android/Kotlin uygulama prototipidir.

## Ekranlar

- Yetkili yakını girişi ve kayıt akışı
- Cihaz durumu, engel mesafeleri ve telefon konumu için ana panel
- Panel üzerinden açılan, adımları ilerletilebilen SOS durumu
- Sensör telemetrisi ve titreşim motoru durumları

## Veri ve konum

- Firebase henüz bağlı değildir; telemetri ve SOS olayları `FakeTelemetryRepository` ile simüle edilir.
- Paneldeki **Test** düğmesi güvenli ve SOS örnek durumları arasında geçiş yapar.
- Konum, Android telefonundaki `FusedLocationProviderClient` ile alınır. Konum izni uygulama çalışırken istenir.
- Donanım NEO-6M GPS verisi beklenmez; izin verilmezse uygulama bunu telefon konum izni durumu olarak gösterir.

## Geliştirme

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Giriş prototipinde geçerli e-posta ve boş olmayan bir parola ile devam edilebilir; kimlik doğrulama sunucusu henüz bağlı değildir.