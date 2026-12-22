package com.example.pdfrenderer;

import java.util.Objects;

public class OpenPdfService implements HtmlToPdfService {
    @Override
    public byte[] render(String html) {
        Objects.requireNonNull(html, "html");
        try {
            return new YtePdfEngines().openPdf(html);
        } catch (Exception e) {
            throw new PdfRenderingException("YTE OpenPDF conversion failed", e);
        }
    }
}
