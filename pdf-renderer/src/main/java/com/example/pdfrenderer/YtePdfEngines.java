package com.example.pdfrenderer;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import tr.gov.tubitak.bilgem.yte.infra.ytepdf.PdfReportRenderer;
import tr.gov.tubitak.bilgem.yte.infra.ytepdf.html.HtmlToPdfRenderer;

final class YtePdfEngines {
    private static final String IDENTITY_XSL = """
        <xsl:stylesheet version="1.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform">
          <xsl:output method="xml" encoding="UTF-8" omit-xml-declaration="yes"/>
          <xsl:template match="@*|node()">
            <xsl:copy><xsl:apply-templates select="@*|node()"/></xsl:copy>
          </xsl:template>
        </xsl:stylesheet>
        """;

    byte[] openHtmlToPdf(String html) {
        return new HtmlToPdfRenderer().render(withFont(html, "OpenSans").html());
    }

    byte[] openPdf(String html) throws Exception {
        Document document = withFont(html, "Tahoma");
        try (var xsl = new ByteArrayInputStream(IDENTITY_XSL.getBytes(StandardCharsets.UTF_8));
             var xml = new ByteArrayInputStream(document.html().getBytes(StandardCharsets.UTF_8));
             var output = new PdfReportRenderer().createPdfReport(xsl, xml)) {
            return output.toByteArray();
        }
    }

    private Document withFont(String html, String family) {
        Document document = Jsoup.parse(html);
        document.outputSettings().syntax(Document.OutputSettings.Syntax.xml)
            .charset(StandardCharsets.UTF_8);
        document.head().appendElement("style").text("body { font-family: '" + family + "'; }");
        return document;
    }
}
