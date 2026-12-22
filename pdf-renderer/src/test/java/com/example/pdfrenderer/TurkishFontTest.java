package com.example.pdfrenderer;

import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

import static org.junit.jupiter.api.Assertions.*;

class TurkishFontTest {
    @ParameterizedTest
    @ValueSource(strings = {"openhtmltopdf", "librepdf", "flying-saucer", "playwright", "gotenberg"})
    void embedsTurkishFontAndPreservesText(String engine) throws Exception {
        if (engine.equals("playwright") || engine.equals("gotenberg")) {
            Assumptions.assumeTrue(Boolean.getBoolean("test.browserEngines"),
                "Enable with -Dtest.browserEngines=true; remote Playwright and Gotenberg are required");
        }
        String html;
        try (var input = new ClassPathResource("sample.html").getInputStream()) {
            html = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        HtmlToPdfService service = switch (engine) {
            case "openhtmltopdf" -> new OpenHtmlToPdfService();
            case "librepdf" -> new OpenPdfService();
            case "flying-saucer" -> new FlyingSaucerPdfService();
            case "playwright" -> new PlaywrightPdfService();
            case "gotenberg" -> new GotenbergPdfService(System.getProperty("gotenberg.url", "http://localhost:3000"));
            default -> throw new IllegalArgumentException(engine);
        };
        byte[] pdf = service.render(html);
        assertNotNull(pdf);
        try (var document = PDDocument.load(pdf)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("ç Ç ğ Ğ ı İ ö Ö ş Ş ü Ü"), text);
            assertTrue(text.contains("karşılaştırması"), text);
            boolean expectedFontFound = false;
            String expectedFont = switch (engine) {
                case "openhtmltopdf" -> "opensans";
                case "librepdf" -> "tahoma";
                default -> "dejavusans";
            };
            for (var page : document.getPages()) {
                for (var name : page.getResources().getFontNames()) {
                    var font = page.getResources().getFont(name);
                    String fontName = font.getName().toLowerCase(java.util.Locale.ROOT).replace("-", "");
                    assertFalse((engine.equals("openhtmltopdf") || engine.equals("librepdf"))
                        && fontName.contains("dejavu"), "YTE must use its own fonts");
                    expectedFontFound |= fontName.contains(expectedFont);
                    assertTrue(font.isEmbedded(),
                        "Font must be embedded: " + name);
                }
            }
            assertTrue(expectedFontFound, "Expected font: " + expectedFont);
        }
    }
}
