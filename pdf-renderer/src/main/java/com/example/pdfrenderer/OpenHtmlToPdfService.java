package com.example.pdfrenderer;

import java.util.Objects;

public class OpenHtmlToPdfService implements HtmlToPdfService {
    @Override
    public byte[] render(String html) {
        Objects.requireNonNull(html, "html");
        try {
            return new YtePdfEngines().openHtmlToPdf(html);
        } catch (Exception e) {
            throw new PdfRenderingException("YTE OpenHTMLtoPDF conversion failed", e);
        }
    }
}
