package com.example.pdfrenderer;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

public class GotenbergPdfService implements HtmlToPdfService {
    private final RestClient client;
    private final BrowserFonts fonts = new BrowserFonts();

    public GotenbergPdfService(String url) {
        this(url, Duration.ofSeconds(5), Duration.ofSeconds(60));
    }

    public GotenbergPdfService(String url, Duration connectTimeout, Duration readTimeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        client = RestClient.builder().baseUrl(Objects.requireNonNull(url, "url")).requestFactory(factory).build();
    }

    @Override
    public byte[] render(String html) {
        Objects.requireNonNull(html, "html");
        try {
            var file = new ByteArrayResource(fonts.apply(html).getBytes(StandardCharsets.UTF_8)) {
                @Override
                public String getFilename() {
                    return "index.html";
                }
            };
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("files", file);
            body.add("printBackground", "true");
            byte[] pdf = client.post().uri("/forms/chromium/convert/html")
                .contentType(MediaType.MULTIPART_FORM_DATA).body(body).retrieve().body(byte[].class);
            if (pdf == null || pdf.length == 0) {
                throw new IllegalStateException("Gotenberg returned an empty response");
            }
            return pdf;
        } catch (Exception e) {
            throw new PdfRenderingException("Gotenberg conversion failed", e);
        }
    }
}
