# Arşiv: önceki kütüphane mimarisi ve motor değerlendirmeleri

> Bu belge eski kütüphane sürümünün notlarıdır. Güncel proje bağımsız HTTP servisidir; kurulum, API ve mevcut sınırlar için kökteki README.md dosyasını kullanın. Aşağıdaki kütüphane kurulum adımları ve yerel Playwright açıklamaları artık güncel değildir.

Java 25, Maven 3.6.3+ ve Spring Boot 4.0.0. Beş teknoloji başka uygulamalara bağımlılık olarak eklenebilen ayrı Java servisleri olarak kullanılır. Bu proje controller veya çalıştırılabilir demo uygulaması içermez. Örnek yalnızca güvenilir yerel girdiler içindir; kaynak erişimi sınırlandırılmadığı için güvenilmeyen HTML'e açmayın.

## Modül yapısı

| Modül | Amaç |
| --- | --- |
| `pdf-renderer` | Başka mikroservislerin Maven bağımlılığı olarak ekleyeceği normal JAR. Controller, `main` metodu veya gömülü HTTP sunucusu içermez; Spring Boot executable JAR olarak paketlenmez. |
| Kök `pom.xml` | Kütüphane modülünü derleyen parent/aggregator; çalıştırılabilir uygulama değildir. |

### Başka mikroservisten kullanım

YTE bağımlılığı aşağıdaki Kurulum adımında kurulduktan sonra proje kökünde kütüphaneyi yerel Maven deposuna yükleyin:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 25)
mvn -pl pdf-renderer -am install
```

Tüketen uygulamanın `pom.xml` dosyasına yalnızca şunu ekleyin:

```xml
<dependency>
    <groupId>com.example</groupId>
    <artifactId>pdf-renderer</artifactId>
    <version>0.0.1-SNAPSHOT</version>
</dependency>
```

Farklı bilgisayar/CI ortamında hem bu kütüphane ve parent POM'u hem de `yte-pdf:5.7.6-next` ve onun parent POM'u erişilebilir bir Maven deposunda bulunmalıdır. Yalnızca yerel `install` diğer makinelerde bağımlılık çözümlemesi sağlamaz. Mevcut artefakt Java 25 hedefler; Spring Boot 4.0.0 ile test edildi. Daha eski Java/Boot sürümleri için uyumluluk ayrıca ele alınmalıdır.

Spring Boot auto-configuration, tüketici uygulamanın paketinden bağımsız olarak keşfedilir; ek `@ComponentScan` gerekmez. **Beş servis de varsayılan olarak doğrudan enjekte edilebilir.** `enabled=true` ayarı eklemeniz gerekmez; bağımlılığı ekleyip istediğiniz somut servisi constructor üzerinden alın:

```java
import com.example.pdfrenderer.OpenPdfService;
import org.springframework.stereotype.Service;

@Service
public class DocumentService {
    private final OpenPdfService pdfService;

    public DocumentService(OpenPdfService pdfService) {
        this.pdfService = pdfService;
    }

    public byte[] createPdf(String html) {
        return pdfService.render(html);
    }
}
```

| Enjekte edilecek sınıf (`com.example.pdfrenderer`) | İsteğe bağlı kapatma ayarı | Gerçek motor |
| --- | --- | --- |
| `OpenHtmlToPdfService` | `pdf.renderer.openhtmltopdf.enabled=false` | YTE OpenHTMLtoPDF |
| `OpenPdfService` | `pdf.renderer.openpdf.enabled=false` | YTE OpenPDF HTML |
| `FlyingSaucerPdfService` | `pdf.renderer.flying-saucer.enabled=false` | Flying Saucer |
| `PlaywrightPdfService` | `pdf.renderer.playwright.enabled=false` | Yerel Chromium |
| `GotenbergPdfService` | `pdf.renderer.gotenberg.enabled=false` | Uzak Gotenberg HTTP servisi |

Hepsi `HtmlToPdfService` arayüzündeki **`byte[] render(String html)`** metodunu uygular; JSON, Base64 veya `ResponseEntity` döndürmez. Dönüşüm hataları asıl neden korunarak `PdfRenderingException` ile iletilir; `null` HTML reddedilir. Girdi güvenilir HTML olmalıdır; güvenlik izolasyonu bu refaktörle eklenmedi.

Birden fazla motor açıksa doğrudan ilgili somut sınıfı enjekte edin. Ortak arayüz kullanılacaksa örneğin `@Qualifier("playwrightPdfService")` ile seçim yapın; varsayılan/primary motor yoktur. Tüketici aynı somut tipte kendi `@Bean` tanımını verirse auto-configuration onu değiştirmez.

Spring olmadan da doğrudan kullanılabilir:

```java
HtmlToPdfService renderer = new OpenPdfService();
byte[] pdf = renderer.render(html);
```

Gotenberg için yapılandırma:

```properties
pdf.renderer.gotenberg.url=http://localhost:3000
pdf.renderer.gotenberg.connect-timeout=5s
pdf.renderer.gotenberg.read-timeout=60s
```

Servisler oluşturulurken tarayıcı başlatılmaz veya Gotenberg'e bağlantı kurulmaz; bunlar ilgili `render` çağrısında gerçekleşir. Sadece Java motorlarını kullanıyorsanız Chromium kurulumu/Gotenberg servisi gerekmez. Bu ilk sürüm beş motorun Java bağımlılıklarını aynı JAR'ın transitif bağımlılıkları olarak getirir; ayarlar bağımlılık indirmesini değil Spring bean oluşturulmasını kontrol eder. Gerekirse sonraki adımda motorlar ayrı artefaktlara bölünebilir.

Yerel motorlar tüketici mikroservisin JVM/konteyner kaynaklarını kullanır; ayrı bir PDF mikroservisine HTTP çağrısı yapılmaz. **Gotenberg istisnadır:** Java servisini enjekte etseniz de dönüşüm harici Gotenberg sunucusunda gerçekleşir. Playwright seçildiğinde Chromium tüketicinin çalıştığı ortamda kurulmalıdır. Mevcut Playwright uygulaması her çağrıda kendi tarayıcısını açıp kapatır; tarayıcı havuzu veya genel eşzamanlılık sınırı eklenmedi.

## Kurulum

Önce yerel `yte-pdf:5.7.6-next` bağımlılığını kurun (YTE kaynakları değiştirilmez):

```bash
cd ~/yte-infra-libraries
JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl yte-pdf -am install -DskipTests
cd ~/Downloads/html-pdf-poc
```

1. `java -version` ile Java 25 ve `mvn -version` ile Maven'i doğrulayın.
2. Gotenberg için: `docker compose up -d`.
3. Playwright Chromium kurulumu için proje dizininde terminalden çalıştırın (macOS/Linux):

   ```bash
    mvn -pl pdf-renderer compile exec:java -Dexec.mainClass=com.microsoft.playwright.CLI '-Dexec.args=install chromium'
   ```

   `install chromium` tek bir Maven parametresinin değeri olmalıdır. `Unknown lifecycle phase "chromium&quot;"` hatası alırsanız komuta HTML tırnak kodu (`&quot;`) karışmış olabilir. Yukarıdaki komutu doğrudan terminale kopyalayın; `&quot;` veya tipografik tırnak (`“ ”`) kullanmayın. Linux sistem bağımlılıkları ayrıca gerekebilir: Playwright Java kurulum dokümantasyonuna bakın.
4. Proje kökünde `mvn install` ile kütüphaneyi derleyip yerel Maven deposuna yükleyin; ardından tüketici uygulamanıza bağımlılık olarak ekleyin. Bu projede `spring-boot:run` veya `java -jar` ile başlatılacak bir uygulama yoktur.

## Deneme

Tüketici uygulamanızda yukarıdaki `DocumentService` örneğiyle ilgili servisi çağırın ve dönen baytları PDF dosyasına yazın. Otomatik testlerde kullanılan HTML `pdf-renderer/src/test/resources/sample.html` içindedir; kütüphanenin üretim JAR'ına dahil edilmez.

Kütüphane HTTP endpoint'i veya `X-Conversion-Millis` başlığı sağlamaz. Süre ölçümünü tüketici uygulamada `render(html)` çağrısının etrafında yapabilirsiniz; tek çağrı süresi benchmark değildir. PDF dosyalarında Türkçe karakterleri, tabloları, sayfa sonlarını ve CSS'i karşılaştırın. YTE yolları altyapının kendi fontlarını, diğer üç motor DejaVu Sans kullanır.

## Araç değerlendirmesi ve senaryoya göre tercih

**Kısa görüş:** Tarayıcıda görünen HTML'i olabildiğince aynı şekilde PDF'e aktarmak, modern CSS/JavaScript kullanmak ve hazır olma koşullarını yönetmek için **Playwright** ilk tercihim. Kontrollü, statik rapor şablonlarında ve mevcut Java/YTE altyapısından yararlanmak istediğimizde **YTE OpenHTMLtoPDF** güçlü bir adaydır. Mevcut XML/XSL raporlarını sürdürmek için **YTE OpenPDF**, eski Flying Saucer şablonlarıyla uyumluluk için **Flying Saucer** anlamlıdır.

Bu öneriler teknik uygunluk değerlendirmesidir; ölçülmüş bir hız sıralaması değildir. Aşağıdaki dört JSON örneği bu PoC'de henüz karşılaştırmalı olarak çalıştırılmadı. Türkçe/font testleri bu senaryoların tamamının doğrulandığı anlamına gelmez.

### Beş aracın artıları ve sınırları

| Araç / mevcut entegrasyon | Güçlü tarafı | Dikkat edilmesi gereken | Tercih edeceğim durum |
| --- | --- | --- | --- |
| **Playwright / Chromium** | Modern HTML/CSS, JavaScript, tarayıcıya yakın görünüm; yükleme ve uygulama hazır olma koşullarını ayrıntılı yönetme | Chromium kurulumu, bellek/işlem maliyeti ve tarayıcı yaşam döngüsü yönetimi gerekir. Mevcut PoC her istekte tarayıcı açıyor; üretim için bu tasarım ve eşzamanlılık ayrıca ele alınmalı. | Preview, modern web şablonları, dinamik veya görsel ağırlıklı belgeler |
| **Gotenberg / Chromium** | Chromium dönüşümünü ayrı HTTP servisine taşır; merkezi kullanım ve bağımsız kapasite yönetimi sağlar | Ek konteyner/servis işletimi, HTTP aktarımı, kuyruk ve kaynak sınırları gerekir. Ağ erişimi konteynerden gerçekleşir. Bu PoC'de hazır olma seçenekleri ayrıca bağlanmış değil. | Birden fazla uygulamaya hizmet veren merkezi PDF servisi |
| **OpenHTMLtoPDF / YTE** | Tarayıcı çalıştırmadan Java içinde statik XHTML/CSS raporları üretir; sayfalı rapor şablonlarına uygundur | JavaScript çalıştırmaz; modern tarayıcı CSS kapsamını beklememek gerekir. YTE'nin fontları ve PDF/A isteği sonucu etkiler. | Kontrolümüzdeki statik tablo/form/raporlar; YTE ile devam etmek istediğimiz işler |
| **OpenPDF HTML / YTE** | Mevcut XML/XSL raporlama akışını yeniden kullanır; ek tarayıcı süreci gerektirmez | Burada genel OpenPDF API'sini değil YTE'nin `PdfReportRenderer` yolunu ölçüyoruz. JavaScript yok; HTML/CSS kapsamı tarayıcıyla aynı değil. Tahoma/Cp1254 genel Unicode kapsamı sağlamaz. | Mevcut YTE XML/XSL raporlarını sürdürme ve uyumluluk |
| **Flying Saucer** | Kontrollü XHTML/CSS şablonlarında Java içi dönüşüm; mevcut şablonlarla devam etme | JavaScript yok; modern CSS sınırlı. OpenPDF HTML ile ortak kökeni ve bu PoC'de ortak PDF altyapısı var; tamamen bağımsız beş motor karşılaştırması değil. | Mevcut Flying Saucer raporları; yeni modern web şablonlarında ilk tercihim değil |

Tarayıcısız çözümün her belgede daha hızlı, Chromium'un da her raporda daha doğru olduğu varsayılmamalı. Gerçek şablonlarla soğuk/sıcak başlangıç, eşzamanlılık, bellek ve görsel doğruluk birlikte ölçülmeli. Lisans değerlendirmesinde motorların yanında transitif bağımlılıklar ve fontlar da incelenmeli; burada genel bir “tümü ücretsiz ve koşulsuz kullanılabilir” sonucu çıkarılmıyor.

### Verilen dört kullanım senaryosu

| Senaryo | Öncelikli tercihim | Alternatif / karar koşulu | Uygulama notu |
| --- | --- | --- | --- |
| **Preview Modu** — basit başlık/paragraflar, `waitForLoad=false` | Mevcut DOM yükleme semantiğini korumak için **Playwright + `DOMContentLoaded`** | Bu örnek gibi tamamen statik ve kontrolümüzdeki HTML için **YTE OpenHTMLtoPDF** de yeterli olabilir; DOM olayı semantiği sunmaz. Merkezi servis istenirse Gotenberg değerlendirilir. | Dış kaynakları gerçekten istemiyorsak ayrıca ağ isteklerini engellemeliyiz. Hız kazancı ölçülmeli; bu örnekte dış kaynak zaten yok. |
| **EBYS Modu** — dış URL'den logo, `waitForLoad=true` | **Playwright + `load`**, ardından gerekli logo/font doğrulaması | Merkezi hizmet için **Gotenberg**, uygun bekleme koşulları ve konteyner ağ erişimiyle. Logo ve stil yapısı basitse **YTE OpenHTMLtoPDF** de adaydır; önceden indirilen/gömülen logo daha kontrollü olur. | Dış logo isteği 404 veya ağ hatasıyla bitse de belge yükleme olayı tamamlanabilir. Başarılı görsel yüklemesi ayrıca kontrol edilmeli. EBYS adı tek başına arşiv, imza veya mevzuat uygunluğu sağlamaz. |
| **Görsellerle Belge** — Base64 PNG, `waitForLoad=false` | Yalnızca statik metin ve PNG/JPEG içeren kontrollü şablonda **YTE OpenHTMLtoPDF** | Tarayıcıyla aynı görünüm, farklı görsel biçimleri, JavaScript veya mevcut tarayıcı akışı gerekiyorsa **Playwright**; servis tercihi varsa Gotenberg. Diğer Java motorlarında gerçek görsellerle uyumluluk testi gerekir. | Veri URL'si dış ağa ihtiyaç duymaz; yine de görselin çözülmesi gerekir. Verilen örnek 1×1 pikseldir; gerçek logo/fotoğraf kalitesini ve yerleşimini değerlendirmeye yetmez. Base64 yükü yaklaşık %33 artırır; boyut/piksel sınırı konmalı. |
| **Kompleks Belge** — verilen CSS tablosu, `waitForLoad=false` | **Bu örnek özelinde YTE OpenHTMLtoPDF** | Örnek yalnızca temel tablo ve CSS içeriyor; flex/grid, JavaScript, grafik veya tarayıcıya birebir görünüm eklenirse **Playwright** tercih ederim. Merkezi servis için Gotenberg. Mevcut XML/XSL raporuysa YTE OpenPDF ile devam etmek makuldür. | “Kompleks” etiketi tek başına Chromium gerektirmez. Çok sayfalı uzun tablo, tekrarlayan başlık, taşma ve satır/sayfa bölünmesi ayrıca denenmeli. |

**Tek motorla dört senaryoyu karşılamak zorundaysak:** Davranışları değişken HTML ve yükleme modu gereksinimleri nedeniyle **Playwright** seçerim. PDF dönüşümünü uygulamadan ayırmak işletim açısından daha uygunsa **Gotenberg** seçerim. Şablonlar tamamen statik ve kurumun kontrolündeyse, JavaScript/modern CSS beklentisi yoksa, YTE OpenHTMLtoPDF ile başlayıp gerçek belgelerle uygunluğu doğrulamak ek servis işletimini önleyebilir. Birden fazla motoru aynı anda üretimde tutmak test ve bakım yükü yaratır; yalnızca somut ihtiyaç varsa tercih edilmeli.

### `waitForLoad` sözleşmesi: önemli ayrımlar

- **`DOMContentLoaded` dış kaynakları engellemez.** HTML ayrıştırma aşamasındaki bir hazır olma sinyalidir; görsellerin tamamlanmasını beklemez. `waitForLoad=false` açıklamasındaki “external resource'lar yüklenmez” ifadesi yerine “external resource'ların tamamlanması beklenmez” kullanılmalı. Gerçek engelleme için Playwright request routing ve/veya ağ politikası gerekir.
- **`load`, eksiksiz belge garantisi değildir.** İlk yüklemenin tamamlanmasını bekler; sonradan başlayan JavaScript/fetch işleri, lazy-load görseller ve uygulamaya özel içerikler için ek sinyal gerekir. Sürekli trafik olabileceğinden `networkidle` da tek başına genel çözüm değildir.
- PDF öncesinde gerekliyse `document.fonts.ready`, ilgili görseller için `decode()` ve `naturalWidth > 0` kontrolü, ayrıca uygulamaya özel bir “hazır” işareti beklenmeli. `img.complete` tek başına yeterli değildir; bozuk görselde de doğru olabilir. Görselin beklenen kaynak olup olmadığı gerekiyorsa ayrıca doğrulanmalı.
- EBYS logosu için izinli host listesi, özel/yerel IP erişimini engelleme, yönlendirme kontrolleri, zaman aşımı ve başarısızlık politikası belirlenmeli. Kimlik doğrulama gerektiren kaynaklar ayrıca ele alınmalı. Üretimde mümkünse onaylı logo önceden alınıp belgeye gömülmeli; aynı girdi için dış URL'nin değişmesi önlenmeli.
- Gotenberg'de bu boolean doğrudan Playwright seçeneği gibi varsayılmamalı; kullanılan sürümün HTTP API'sindeki bekleme seçenekleriyle açık bir eşleme yapılmalı. Sabit bekleme süresi tek başına doğruluk garantisi değildir.

**Kütüphanenin mevcut sınırı:** API yalnızca `render(String html)` sunar; `{ "html": "...", "waitForLoad": ... }` JSON sözleşmesini tüketici uygulama yönetmelidir. Playwright kodu şu anda `page.setContent(html)` varsayılan yükleme bekleyişini ve font bekleyişini kullanır; `waitForLoad=false/true` ayrımı yoktur. Gotenberg'e de özel bir hazır olma koşulu gönderilmez. YTE/Flying Saucer yollarının DOM olayları yoktur; kaynak okuma ve hata davranışları farklıdır. Dolayısıyla bu tablo mevcut kodda dört modun uygulanmış olduğu iddiası değil, uygulama ve seçim önerisidir.

### Sunumda gösterilecek kabul kontrolleri

1. Her senaryoda aynı HTML, kontrollü kaynaklar ve açık font politikası kullanın. YTE'nin mevcut fontları ile diğer motorların fontlarının farklı olduğunu belirtin.
2. Preview için geciken bir görsel URL'siyle “beklememe” ve “ağdan engelleme” davranışlarını ayrı gösterin.
3. EBYS için başarılı, yavaş, 404 dönen ve erişilemeyen logo senaryolarını deneyin; eksik logoyla PDF üretme veya hata dönme kararını açıklaştırın.
4. Base64 için geçerli/geçersiz ve gerçek boyutlu görseller; tablo için çok sayfalı, uzun hücreli ve Türkçe içerikli belgeler kullanın.
5. Son paylaşılan YTE PDF'lerinde Türkçe harfler doğrudur; başlıktaki `→` bir çıktıda `?`, diğerinde `#` olmuştur. Bunu “Türkçe desteği yok” değil, **mevcut font/kodlama yapılandırmasında özel sembol sınırlaması** olarak raporlayın. Mevcut testler ok sembolünü doğrulamıyor. Tam Unicode/simge desteği gerekiyorsa font ve kodlama politikası genişletilmelidir.
6. EBYS/arşiv gereksinimi varsa PDF/A seviyesini, imza ve uzun dönem saklama şartlarını ayrıca netleştirin. YTE'nin PDF/A seçeneğinin açık olması tek başına uygunluk kanıtı değildir; bağımsız doğrulama gerekir.
7. Isınma sonrası seri/eşzamanlı yükte p50/p95, bellek/CPU, hata oranı, çıktı boyutu ve görsel doğruluk ölçün. YTE OpenPDF'nin XHTML/XSL hazırlığını, Gotenberg'in HTTP maliyetini ve mevcut Playwright tarayıcı başlatma maliyetini ayrı not edin.

## YTE ve font ayrıntıları

### YTE-PDF entegrasyonu

`openhtmltopdf` ve `librepdf` yolları artık doğrudan motor oluşturmak yerine **yerel `yte-pdf:5.7.6-next` API'lerini** çağırır. Uyarlama `YtePdfEngines.java` içindedir; `yte-infra-libraries` kaynak kodu değiştirilmedi.

| Servis | Gerçek çağrı / sürüm |
| --- | --- |
| `OpenHtmlToPdfService` | YTE `HtmlToPdfRenderer.render` → OpenHTMLtoPDF 1.0.10 |
| `OpenPdfService` | YTE `PdfReportRenderer.createPdfReport` → OpenPDF HTML / OpenPDF 4.0.0 |
| `FlyingSaucerPdfService` | Doğrudan Flying Saucer 10.0.0; ortak OpenPDF 4.0.0 |

YTE OpenPDF API'si XML/XSL beklediği için gelen HTML Jsoup ile XHTML'e çevrilir ve belgeyi değiştirmeyen bir identity XSL ile API'ye verilir. Bu hazırlık, XSL dönüşümü ve YTE'nin kendi normalizasyonu ölçülen süreye dahildir. OpenHTMLtoPDF yolunda YTE'nin A4 ve PDF/A-3A isteği korunur; PDF/A uygunluğu ayrı bir doğrulayıcıyla test edilmedi. Dolayısıyla sonuçlar yalnızca ham motor hızını değil, **YTE entegrasyonunun maliyetini** de gösterir.

YTE yollarına artık DejaVu veya `@font-face` eklenmez. PoC adaptörü HTML'i XHTML'e normalleştirir ve başlığın sonuna gövde fontunu seçen bir CSS kuralı ekler: OpenHTMLtoPDF için `OpenSans`, OpenPDF için `Tahoma`. Font dosyaları, kayıt ve kodlama tamamen YTE'den gelir; Tahoma'nın `Cp1254` kodlaması korunur. İç öğelerdeki açık font seçimleri ve daha öncelikli CSS kuralları bu gövde ayarını geçersiz kılabilir.

**Sunum notu:** Bu mod altyapının mevcut font yapılandırmasını gösterir. Beş motor artık aynı fontla çalışmadığından yazı genişliği, satır kırılımı, sayfa sayısı, dosya boyutu ve süre farkları yalnızca motor farkı olarak yorumlanmamalıdır. Normal/kalın/italik desteği YTE'nin mevcut font kayıtlarıyla sınırlıdır; ek font varyantı kaydedilmez.

Flying Saucer'ın transitif eski OpenPDF bağımlılığı dışlandı; aksi halde YTE OpenPDF HTML 4.0.0 ile `BaseFont.getTables()` sürüm çakışması oluşuyordu. Gerçek çözümleme `mvn dependency:tree -Dincludes=com.github.librepdf,com.openhtmltopdf,org.xhtmlrenderer` ile görülebilir. Proje Spring Boot 4.0.0 sürümünde kaldı; YTE'nin tüm API'leriyle genel uyumluluk iddiası değil, bu iki PDF API'si için test yapılmıştır.

İlk denemede Playwright dışındaki dört motorda Türkçe karakter sorunu gözlemlendi. Bu, bu motorların Türkçe desteklemediği anlamına gelmez: UTF-8 tanımı tek başına yeterli değildir; seçilen fontun ilgili karakterleri içermesi ve PDF'e doğru kodlamayla gömülmesi gerekir. Gotenberg ayrı bir konteynerde çalıştığından bilgisayardaki fontlara güvenilemez.

`pdf-renderer/src/main/resources/com/example/pdfrenderer/fonts/` altındaki **DejaVu Sans normal ve kalın**, Flying Saucer, Playwright ve Gotenberg için korunur. `pdf-renderer/src/test/resources/sample.html` bu aileyi seçer; YTE adaptörü gövde seçimini kendi kayıtlı fontuna göre değiştirir. Font kaynakları tüketici uygulamanın genel `fonts/` diziniyle çakışmaması için paket adının altında tutulur.

| Motor | Eklenen font ayarı |
| --- | --- |
| OpenHTMLtoPDF (YTE) | YTE'nin kendi `font/open-sans.ttf` dosyası, `OpenSans` aile adıyla kullanılır. |
| LibrePDF (`openpdf-html`, YTE) | YTE'nin kendi `font/TAHOMA.TTF` dosyası, `Tahoma` ve `Cp1254` ile kullanılır. |
| Flying Saucer | Normal/kalın fontlar `Identity-H` Unicode kodlaması ve gömme açık olacak şekilde kaydedilir. |
| Playwright | Aynı fontlar HTML'e veri URL'li `@font-face` olarak eklenir; PDF öncesi `document.fonts.ready` beklenir. |
| Gotenberg | Aynı `@font-face` tanımları gönderilen HTML'e eklenir; konteynere font kurmak veya dışarıdan font indirmek gerekmez. |

**Maliyet:** DejaVu font düzenlemesi ek servis veya ücretli font lisansı gerektirmez. İki TTF dosyası toplam yaklaşık **1,46 MB** ekler. Yalnızca Playwright ve Gotenberg'e verilen HTML'e Base64 ile yaklaşık **1,95 MB** eklenir; Gotenberg'e her istekte bu veri de gönderilir. YTE yollarında bu Base64 yükü yoktur. Font gömme PDF boyutunu ve işleme süresini artırabilir; miktar motora ve belgeye bağlıdır, performans ölçümünde dahil edilmelidir. YTE'nin içerdiği diğer fontların dağıtım hakları ve beş teknolojinin genel lisans/işletim maliyeti ayrıca değerlendirilmelidir.

**Lisans/kaynak:** Fontlar Matplotlib `v3.10.8` deposunun `lib/matplotlib/mpl-data/fonts/ttf/` dizininden alınmıştır. Yeniden dağıtımda kütüphane kaynaklarındaki `com/example/pdfrenderer/fonts/LICENSE_DEJAVU` dosyasını koruyun.

**Kapsam:** YTE dışındaki motorlarda kendi şablonunuz için de `font-family: 'DejaVu Sans', sans-serif` kullanın. DejaVu örneği normal/kalın içindir; italik için ayrıca ilgili font dosyalarını kaydedin. Kullanılan fontlar ve `Cp1254` tüm Unicode karakterlerini veya emojileri kapsamaz. Türkçe desteği, genel Unicode desteği anlamına gelmez.

### Doğrulama

`TurkishFontTest` beş motorun dönüşüm metotlarını ve font gömmeyi kontrol eder. Playwright/Gotenberg testleri `test.browserEngines=true` ile açılır. Tüketici uygulamanın controller ve HTTP sözleşmesi testleri o uygulamada yazılmalıdır.

```bash
# Üç Java tabanlı motor; harici servis gerekmez:
mvn test

# Beş motor; Playwright Chromium kurulu, Gotenberg çalışıyor olmalı:
mvn test -Dtest.browserEngines=true

# Kütüphane JAR'ını da üretip doğrula:
mvn verify -Dtest.browserEngines=true
```

`TurkishFontTest` örnek PDF'lerden `ç Ç ğ Ğ ı İ ö Ö ş Ş ü Ü` dizisini ve Türkçe başlığı okuyarak kontrol eder; sayfa fontlarının gömülü olduğunu doğrular. YTE yollarında DejaVu kullanılmadığını ve OpenSans/Tahoma seçildiğini de kontrol eder. `PdfRendererAutoConfigurationTest` beş servisin ayarsız oluşturulmasını, bağımsız kapatılmasını ve tüketicinin bean'ine öncelik verilmesini kontrol eder. `ServiceContractTest` hata sözleşmesini ve sahte bir HTTP sunucusuyla Gotenberg aktarımını doğrular. Görsel incelemenin yerini tutmaz. Toplam 17 kütüphane testi vardır.

Gerçekçi karşılaştırmada aynı şablon, font, sayfa boyutu, kenar boşlukları, görseller, dış kaynaklar ve JavaScript hazır olma koşulu kullanılmalı. Önce ısınma yapın, sonra seri ve eşzamanlı isteklerde p50/p95 gecikme, bellek, çıktı boyutu ve görsel doğruluğu kaydedin. Playwright örneği her istek için yeni tarayıcı açar; bu mimari üretim performansını temsil etmez. Dinamik içerik için ayrıca uygulamaya özgü hazır olma sinyali ekleyin.

OpenHTMLtoPDF ve Flying Saucer için XHTML uyumlu girdi kullanın. YTE OpenHTMLtoPDF çalışma dizinini base URL olarak kullanır; LibrePDF adaptörü HTML'i XHTML'e normalleştirir. Dosya yükleme özelliği yoktur. Gotenberg ayrı HTTP servisidir; Playwright yerel Chromium çalıştırır. LibrePDF burada `openpdf-html` olarak kullanılır ve Flying Saucer kökenlidir. Flying Saucer da PDF üretiminde OpenPDF kullanır. Bağımlılıkları `mvn dependency:tree -Dincludes=com.github.librepdf` ile kontrol edin; sürüm yükseltmelerinde uyumluluğu ayrıca test edin.

`java -version` ve `mvn -version` farklı Java sürümleri gösterebilir. `release version 25 not supported` hatasında Maven'in de Java 25 kullandığını kontrol edin. macOS'ta gerekirse `export JAVA_HOME=$(/usr/libexec/java_home -v 25)` çalıştırın.

Üretim öncesinde güvenilmeyen HTML, JavaScript, yerel dosyalar ve dış URL'ler için izolasyon, SSRF/ağ erişimi engeli, boyut/süre sınırları, eşzamanlılık kontrolü ve motor bazında güvenlik incelemesi gerekir. Bu örnek bunları sağlamaz.
