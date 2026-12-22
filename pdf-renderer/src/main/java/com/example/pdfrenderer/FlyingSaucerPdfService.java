package com.example.pdfrenderer;

import java.io.ByteArrayOutputStream;
import java.util.Objects;

import org.openpdf.text.pdf.BaseFont;
import org.xhtmlrenderer.pdf.ITextRenderer;

public class FlyingSaucerPdfService implements HtmlToPdfService {
    @Override
    public byte[] render(String html) {
        Objects.requireNonNull(html, "html");
        try {
            var output = new ByteArrayOutputStream();
            var renderer = new ITextRenderer();
            renderer.getFontResolver().addFont(BrowserFonts.RESOURCE_PATH + "DejaVuSans.ttf", BaseFont.IDENTITY_H, true);
            renderer.getFontResolver().addFont(BrowserFonts.RESOURCE_PATH + "DejaVuSans-Bold.ttf", BaseFont.IDENTITY_H, true);
            renderer.setDocumentFromString(html);
            renderer.layout();
            renderer.createPDF(output);
            return output.toByteArray();
        } catch (Exception e) {
            throw new PdfRenderingException("Flying Saucer conversion failed", e);
        }
    }
}
