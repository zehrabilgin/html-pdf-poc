package com.example.pdfrenderer;

@FunctionalInterface
public interface HtmlToPdfService {
    byte[] render(String html);
}
