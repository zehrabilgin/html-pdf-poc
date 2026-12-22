package com.example.pdfrenderer;

import java.io.IOException;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;

final class BrowserFonts {
    static final String RESOURCE_PATH = "com/example/pdfrenderer/fonts/";
    private static final Pattern HEAD_END = Pattern.compile("</head\\s*>", Pattern.CASE_INSENSITIVE);
    private final String style;

    BrowserFonts() {
        try {
            style = "<style>" + fontFace("DejaVuSans.ttf", 400)
                + fontFace("DejaVuSans-Bold.ttf", 700) + "</style>";
        } catch (IOException e) {
            throw new PdfRenderingException("Cannot load bundled PDF fonts", e);
        }
    }

    String apply(String html) {
        var head = HEAD_END.matcher(html);
        return head.find() ? head.replaceFirst(Matcher.quoteReplacement(style + "</head>")) : style + html;
    }

    private static String fontFace(String name, int weight) throws IOException {
        byte[] bytes;
        try (var input = new ClassPathResource(RESOURCE_PATH + name).getInputStream()) {
            bytes = input.readAllBytes();
        }
        return "@font-face{font-family:'DejaVu Sans';font-style:normal;font-weight:" + weight
            + ";src:url(data:font/ttf;base64," + Base64.getEncoder().encodeToString(bytes)
            + ") format('truetype');}";
    }
}
