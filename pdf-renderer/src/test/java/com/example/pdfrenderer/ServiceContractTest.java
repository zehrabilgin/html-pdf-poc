package com.example.pdfrenderer;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServiceContractTest {
    @Test
    void invalidXhtmlIsReportedAsPdfRenderingException() {
        var error = assertThrows(PdfRenderingException.class,
            () -> new FlyingSaucerPdfService().render("<html><body><p>Unclosed"));
        assertNotNull(error.getCause());
    }

    @Test
    void nullHtmlIsRejectedBeforeRendering() {
        assertThrows(NullPointerException.class, () -> new OpenPdfService().render(null));
        assertThrows(NullPointerException.class, () -> new OpenHtmlToPdfService().render(null));
        assertThrows(NullPointerException.class, () -> new FlyingSaucerPdfService().render(null));
        assertThrows(NullPointerException.class, () -> new PlaywrightPdfService().render(null));
        assertThrows(NullPointerException.class,
            () -> new GotenbergPdfService("http://localhost:3000").render(null));
    }

    @Test
    void gotenbergSendsMultipartAndReturnsBytes() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var requestBody = new AtomicReference<String>();
        var contentType = new AtomicReference<String>();
        byte[] expected = "%PDF-test-response".getBytes(StandardCharsets.UTF_8);
        server.createContext("/forms/chromium/convert/html", exchange -> {
            try (exchange) {
                contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.getResponseHeaders().set("Content-Type", "application/pdf");
                exchange.sendResponseHeaders(200, expected.length);
                exchange.getResponseBody().write(expected);
            }
        });
        server.start();
        try {
            byte[] actual = new GotenbergPdfService("http://127.0.0.1:" + server.getAddress().getPort())
                .render("<html><head></head><body>Türkçe</body></html>");
            assertArrayEquals(expected, actual);
            assertTrue(contentType.get().startsWith("multipart/form-data"));
            assertTrue(requestBody.get().contains("filename=\"index.html\""));
            assertTrue(requestBody.get().contains("Türkçe"));
            assertTrue(requestBody.get().contains("data:font/ttf;base64,"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void gotenbergRejectsEmptyResponsesAndWrapsHttpErrors() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/forms/chromium/convert/html", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(204, -1);
            }
        });
        server.start();
        try {
            var service = new GotenbergPdfService("http://127.0.0.1:" + server.getAddress().getPort());
            assertThrows(PdfRenderingException.class, () -> service.render("<html/>"));
            server.removeContext("/forms/chromium/convert/html");
            assertThrows(PdfRenderingException.class, () -> service.render("<html/>"));
        } finally {
            server.stop(0);
        }
    }
}
