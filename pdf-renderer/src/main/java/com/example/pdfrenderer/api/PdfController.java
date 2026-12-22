package com.example.pdfrenderer.api;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;

import com.example.pdfrenderer.HtmlToPdfService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/pdf")
public class PdfController {
    private final Map<String, HtmlToPdfService> engines = new LinkedHashMap<>();
    private final Semaphore permits;
    private final int maxHtmlCharacters;

    public PdfController(Map<String, HtmlToPdfService> services,
                         @Value("${pdf.api.max-concurrent-renders:2}") int maxConcurrentRenders,
                         @Value("${pdf.api.max-html-characters:2000000}") int maxHtmlCharacters) {
        if (maxConcurrentRenders < 1 || maxHtmlCharacters < 1) {
            throw new IllegalArgumentException("PDF API limits must be positive");
        }
        this.permits = new Semaphore(maxConcurrentRenders);
        this.maxHtmlCharacters = maxHtmlCharacters;
        register(services, "playwright", "playwrightPdfService");
        register(services, "openhtmltopdf", "openHtmlToPdfService");
        register(services, "openpdf", "openPdfService");
        register(services, "flying-saucer", "flyingSaucerPdfService");
        register(services, "gotenberg", "gotenbergPdfService");
    }

    private void register(Map<String, HtmlToPdfService> services, String engine, String beanName) {
        if (services.containsKey(beanName)) {
            engines.put(engine, services.get(beanName));
        }
    }

    @GetMapping("/engines")
    public Set<String> engines() {
        return Set.copyOf(engines.keySet());
    }

    @PostMapping(value = "/playwright", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> playwright(@RequestBody PdfRequest request) {
        return render("playwright", request);
    }

    @PostMapping(value = "/gotenberg", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> gotenberg(@RequestBody PdfRequest request) {
        return render("gotenberg", request);
    }

    @PostMapping(value = "/openhtmltopdf", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> openHtmlToPdf(@RequestBody PdfRequest request) {
        return render("openhtmltopdf", request);
    }

    @PostMapping(value = "/openpdf", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> openPdf(@RequestBody PdfRequest request) {
        return render("openpdf", request);
    }

    @PostMapping(value = "/flying-saucer", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> flyingSaucer(@RequestBody PdfRequest request) {
        return render("flying-saucer", request);
    }

    private ResponseEntity<byte[]> render(String engine, PdfRequest request) {
        HtmlToPdfService renderer = engines.get(engine);
        if (renderer == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown or disabled PDF engine");
        }
        if (request.html() == null || request.html().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "html must not be blank");
        }
        if (request.html().length() > maxHtmlCharacters) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "HTML character limit exceeded");
        }
        if (!permits.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "PDF service is busy; retry later");
        }
        long started = System.nanoTime();
        try {
            byte[] pdf = renderer.render(request.html());
            return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"document.pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Conversion-Millis", Long.toString((System.nanoTime() - started) / 1_000_000))
                .body(pdf);
        } finally {
            permits.release();
        }
    }

    public record PdfRequest(String html) {
    }
}
