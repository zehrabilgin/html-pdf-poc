package com.example.pdfrenderer.api;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.example.pdfrenderer.HtmlToPdfService;
import com.example.pdfrenderer.PdfRenderingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PdfControllerTest {
    private static final byte[] PDF = "%PDF-test".getBytes(StandardCharsets.UTF_8);

    @ParameterizedTest
    @CsvSource({
        "playwright,playwrightPdfService",
        "gotenberg,gotenbergPdfService",
        "openhtmltopdf,openHtmlToPdfService",
        "openpdf,openPdfService",
        "flying-saucer,flyingSaucerPdfService"
    })
    void eachEndpointCallsItsOwnEngine(String endpoint, String beanName) throws Exception {
        var services = new java.util.HashMap<String, HtmlToPdfService>();
        for (String name : new String[]{"playwrightPdfService", "gotenbergPdfService",
                "openHtmlToPdfService", "openPdfService", "flyingSaucerPdfService"}) {
            services.put(name, html -> { throw new AssertionError("Wrong engine: " + name); });
        }
        services.put(beanName, html -> {
            assertEquals("test", html);
            return PDF;
        });
        var mvc = MockMvcBuilders.standaloneSetup(new PdfController(services, 2, 100)).build();
        mvc.perform(post("/api/pdf/" + endpoint).contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"test\"}"))
            .andExpect(status().isOk()).andExpect(content().bytes(PDF));
    }

    @Test
    void unknownEndpointIsNotMapped() throws Exception {
        api(html -> { throw new AssertionError("Must not render unknown engine"); }, 100)
            .perform(post("/api/pdf/unknown").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"test\"}"))
            .andExpect(status().isNotFound());
    }

    private MockMvc api(HtmlToPdfService renderer, int limit) {
        return MockMvcBuilders.standaloneSetup(
                new PdfController(Map.of("playwrightPdfService", renderer), 1, limit))
            .setControllerAdvice(new PdfExceptionHandler()).build();
    }

    @Test
    void returnsRawPdfAndHeaders() throws Exception {
        api(html -> {
            assertEquals("Türkçe ₺", html);
            return PDF;
        }, 100).perform(post("/api/pdf/playwright").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"Türkçe ₺\"}".getBytes(StandardCharsets.UTF_8)))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andExpect(content().bytes(PDF))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("Content-Disposition", "attachment; filename=\"document.pdf\""))
            .andExpect(header().exists("X-Conversion-Millis"));
    }

    @Test
    void listsOnlyEnabledEnginesAndRejectsUnknownEngine() throws Exception {
        var mvc = api(html -> PDF, 100);
        mvc.perform(get("/api/pdf/engines"))
            .andExpect(status().isOk()).andExpect(content().json("[\"playwright\"]"));
        mvc.perform(post("/api/pdf/openpdf").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"test\"}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void rejectsBlankMissingMalformedAndOversizedInput() throws Exception {
        var mvc = api(html -> { throw new AssertionError("Must not render invalid input"); }, 10);
        for (String body : new String[]{"{}", "{\"html\":null}", "{\"html\":\"  \"}", "not json"}) {
            mvc.perform(post("/api/pdf/playwright").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/pdf/playwright").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"12345678901\"}"))
            .andExpect(status().is(413));
        mvc.perform(post("/api/pdf/playwright").contentType(MediaType.TEXT_PLAIN).content("html"))
            .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void renderingFailureDoesNotLeakDetailsAndReleasesPermit() throws Exception {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var mvc = api(html -> {
            if (calls.getAndIncrement() == 0) {
                throw new PdfRenderingException("secret internal path", new IllegalStateException());
            }
            return PDF;
        }, 100);
        mvc.perform(post("/api/pdf/playwright").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"test\"}"))
            .andExpect(status().is(422))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(result -> assertFalse(result.getResponse().getContentAsString().contains("secret")));
        mvc.perform(post("/api/pdf/playwright").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"test\"}"))
            .andExpect(status().isOk());
    }

    @Test
    void rejectsExcessConcurrentRenders() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var mvc = api(html -> {
            entered.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("Timed out waiting for test");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
            return PDF;
        }, 100);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var first = executor.submit(() -> mvc.perform(post("/api/pdf/playwright")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"html\":\"test\"}"))
                .andReturn());
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                mvc.perform(post("/api/pdf/playwright").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"html\":\"test\"}"))
                    .andExpect(status().isTooManyRequests());
            } finally {
                release.countDown();
            }
            assertEquals(200, first.get(5, TimeUnit.SECONDS).getResponse().getStatus());
        }
    }
}
