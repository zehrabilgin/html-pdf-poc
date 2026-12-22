# HTML → PDF servisi

Java 25 / Spring Boot 4 ile çalışan bağımsız HTTP servisi. Diğer mikroservisler Maven bağımlılığı eklemez; HTML içeren JSON gönderip `application/pdf` alır.

```text
Mikroservisler → PDF API :8091 ┬→ Playwright container (WebSocket / Chromium)
                             ├→ Gotenberg container (HTTP / Chromium)
                             └→ JVM içi YTE OpenHTMLtoPDF / YTE OpenPDF / Flying Saucer
```

## Kurulum ve Docker ile çalıştırma

Önkoşullar: Java 25, Maven ve Docker Compose. YTE'nin `yte-pdf:5.7.6-next` artefaktı ve parent/transitif bağımlılıkları Maven deponuzda bulunmalıdır. Gerekirse önce yerel YTE kaynaklarından yükleyin:

```bash
cd ~/yte-infra-libraries
JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl yte-pdf -am install -DskipTests
```

Bu projenin kökünde (macOS):

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 25)
mvn clean verify
docker compose up -d --build
```

Linux/CI'da `JAVA_HOME` Java 25 kurulumunuzu göstermelidir. Dockerfile, Maven'in ürettiği `pdf-renderer/target/pdf-renderer-0.0.1-SNAPSHOT.jar` dosyasını paketler; derlemeyi önce yapın. Container'lar non-root çalışır. Playwright Java ve container paketleri `1.56.0` sürümüne sabitlenmiştir; yükseltirken birlikte değiştirin.

Playwright npm paketi image oluşturulurken indirilir; çalışma sırasında `npx` indirmesi yapılmaz. Kapalı ağ için Java bağımlılıklarını, base image'ları ve hazırlanmış servis image'larını önceden kurum depolarına taşıyın. Image/sürüm sabitlemek güvenlik güncellemesi ihtiyacını kaldırmaz.

```bash
docker compose logs -f pdf-renderer
docker compose down
```

`depends_on` başlatma sırasını belirler; tarayıcının hazır olduğunu garanti etmez. İlk istekten önce container loglarını kontrol edin. Yapılandırma güncellendiyse ilgili container'ları yeniden oluşturun.

## API

### PDF oluşturma

```bash
curl --fail-with-body http://localhost:8091/api/pdf/playwright \
  -H 'Content-Type: application/json' \
  -d '{"html":"<!doctype html><html><head><meta charset=\"UTF-8\"></head><body style=\"font-family: DejaVu Sans\"><h1>Türkçe belge</h1><p>Tutar: 125 ₺</p></body></html>"}' \
  --output document.pdf
```

Her motor ayrı bir endpoint metoduyla sunulur; dinamik `/{engine}` eşlemesi yoktur. Tüm uçlar `{"html":"..."}` JSON gövdesi alır. Başarılı cevap Base64/JSON değil, doğrudan PDF baytlarıdır. Dosya adı `document.pdf`; dönüşüm süresi `X-Conversion-Millis` başlığındadır. Cevapta `Cache-Control: no-store` bulunur. Başarısız cevap PDF değil hata JSON'u olabilir; HTTP durumunu kontrol edin.

| Endpoint | İşlem |
| --- | --- |
| `POST /api/pdf/playwright` | Ayrı container'daki Chromium |
| `POST /api/pdf/gotenberg` | Ayrı Gotenberg HTTP servisi |
| `POST /api/pdf/openhtmltopdf` | YTE `HtmlToPdfRenderer` |
| `POST /api/pdf/openpdf` | YTE `PdfReportRenderer`; eski karşılaştırmalarda `librepdf` adıyla geçer |
| `POST /api/pdf/flying-saucer` | JVM içinde Flying Saucer |

Açık motorları sorgulama: `GET /api/pdf/engines`. Bu endpoint yalnızca yapılandırılmış motorları listeler; uzak motorların sağlıklı olduğunu doğrulamaz. Motorlar mevcut `pdf.renderer.<motor>.enabled=false` özellikleriyle kapatılabilir; OpenPDF için özellik adı `pdf.renderer.openpdf.enabled`.

Hata durumları: `400` boş/eksik/geçersiz girdi, `404` bilinmeyen veya kapalı motor, `413` HTML karakter sınırı, `415` yanlış Content-Type, `422` dönüşüm/uzak motor hatası, `429` eşzamanlılık sınırı. Dönüşüm hatasının teknik ayrıntıları sunucu loglarına yazılır; istemciye stack trace gönderilmez.

### Diğer mikroservisten çağırma

Java/Spring `RestClient` örneği (bu modüle bağımlılık gerekmez):

```java
byte[] pdf = RestClient.create("http://pdf-renderer:8091")
    .post()
    .uri("/api/pdf/playwright")
    .contentType(MediaType.APPLICATION_JSON)
    .body(Map.of("html", html))
    .retrieve()
    .body(byte[].class);
```

`pdf-renderer` DNS adı yalnızca aynı Docker ağı içindeki servislerde çözülür. Başka bir Compose projesinden erişmek için ortak ağ veya kurum içi servis adresi yapılandırın. Host üzerinde çalışan istemciler `http://localhost:8091` kullanır. Compose portları varsayılan olarak yalnızca host loopback'ine bağlıdır; uzaktan erişimi gateway/Ingress üzerinden kimlik doğrulama ve TLS ile sağlayın.

## Docker dışında çalıştırma

```bash
docker compose up -d --build playwright gotenberg
mvn -pl pdf-renderer spring-boot:run
```

Alternatif: `java -jar pdf-renderer/target/pdf-renderer-0.0.1-SNAPSHOT.jar`. Java makinesine Chromium kurulmaz; Playwright uzaktaki tarayıcıya bağlanır.

| Ortam değişkeni | Varsayılan (JAR ile çalıştırma) |
| --- | --- |
| `PORT` | `8091` |
| `SERVER_ADDRESS` | `127.0.0.1` (Compose içinde `0.0.0.0`) |
| `PLAYWRIGHT_WS_URL` | `ws://localhost:3001/` |
| `GOTENBERG_URL` | `http://localhost:3000` |
| `PDF_MAX_CONCURRENT_RENDERS` | `2` (servis instance'ı genelinde; aşan istek bekletilmez) |
| `PDF_MAX_HTML_CHARACTERS` | `2000000` (Java String uzunluğu; JSON ayrıştırıldıktan sonra kontrol edilir) |

Compose içinde uzak adresler otomatik olarak `ws://playwright:3000/` ve `http://gotenberg:3000` olur. Her Playwright isteği kendi bağlantısını ve browser context'ini açıp kapatır; bağlantı/tarayıcı havuzu yoktur. Playwright Java nesneleri thread'ler arasında paylaşılmaz. Bağlantı ve varsayılan sayfa işlem zaman aşımı 30 saniyedir; bu, tüm dönüşüm için kesin bir son süre değildir.

## Fontlar ve mevcut motor davranışları

- Playwright, Gotenberg ve Flying Saucer için paketlenmiş DejaVu Sans normal/kalın fontları korunur. Şablonda `font-family: 'DejaVu Sans', sans-serif` seçin. Genel Unicode/emoji desteği garanti edilmez.
- YTE yollarında mevcut font/kodlama davranışı değiştirilmedi: OpenHTMLtoPDF `OpenSans`, OpenPDF `Tahoma` / `Cp1254`. `₺` ve diğer semboller için gerçek çıktı ayrıca doğrulanmalıdır. HTTP servisine dönüşüm bu motorların font sorunlarını çözmez.
- Playwright A4, print CSS, arka plan baskısı ve `document.fonts.ready` bekleyişini kullanır. API şimdilik yalnızca `html` alır; `waitForLoad` veya PDF seçenekleri sunmaz.
- Dış resim/CSS adreslerine API istemcisinden değil, ilgili renderer'ın çalıştığı ortamdan erişilir. Container içindeki `localhost` istemci uygulamanız değildir.

## Test

```bash
mvn verify
docker compose up -d --build playwright gotenberg
mvn test -Dtest.browserEngines=true
```

Varsayılan testler HTTP sözleşmesi, gerçek HTTP üzerinden PDF üretimi, geçersiz girdi, hata yanıtları, kapasite sınırı ve Java motorlarında Türkçe/font gömmeyi kapsar. Uzak Playwright/Gotenberg testleri ikinci komutla etkinleştirilir. Görsel doğruluk ve PDF/A uygunluğu ayrıca test edilmelidir.

## Güvenlik / üretim sınırı

**Bu servis yalnızca güvenilir kurum içi HTML için hazırlanmıştır; doğrudan internete veya güvenilmeyen kullanıcılara açmayın.** Kimlik doğrulama/tenant izolasyonu eklenmedi. HTML/JavaScript dış ağa ve motorun izin verdiği yerel kaynaklara erişebilir. Ayrı container tek başına SSRF veya tarayıcı izolasyonu garantisi değildir.

Üretimde gateway'de kimlik doğrulama, TLS, ham HTTP body boyutu ve süre sınırı; renderer ağında egress/SSRF politikası; kaynak ve çıktı sınırları; tarayıcı sandbox/seccomp politikası ve güncel image'lar gerekir. Uygulamanın karakter kontrolü büyük HTTP gövdelerinin belleğe alınmasını önlemez. Playwright WebSocket portunu güvenilmeyen ağlara açmayın. İçerik ve üçüncü taraf kaynaklar hata loglarına yansıyabileceği için log erişimini sınırlandırın.

Önceki motor karşılaştırmaları ve YTE ayrıntıları: [arşiv notları](docs/library-notes-archive.md) (eski kütüphane mimarisi; güncel çalıştırma rehberi değildir).
