package com.example.pdfrenderer;

import java.util.Objects;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.Media;

public class PlaywrightPdfService implements HtmlToPdfService {
    private final BrowserFonts fonts = new BrowserFonts();
    private final String wsEndpoint;

    public PlaywrightPdfService() {
        this(System.getenv().getOrDefault("PLAYWRIGHT_WS_URL", "ws://localhost:3001/"));
    }

    public PlaywrightPdfService(String wsEndpoint) {
        this.wsEndpoint = Objects.requireNonNull(wsEndpoint, "wsEndpoint");
    }

    @Override
    public byte[] render(String html) {
        Objects.requireNonNull(html, "html");
        try (var playwright = Playwright.create();
             Browser browser = playwright.chromium().connect(wsEndpoint,
                 new BrowserType.ConnectOptions().setTimeout(30_000));
             var context = browser.newContext()) {

            Page page = context.newPage();
            page.setDefaultTimeout(30_000);
            page.setContent(fonts.apply(html));
            page.emulateMedia(
                    new Page.EmulateMediaOptions().setMedia(Media.PRINT)
            );
            page.evaluate("() => document.fonts.ready.then(() => true)");

            return page.pdf(new Page.PdfOptions()
                    .setFormat("A4")
                    .setPrintBackground(true));
        } catch (Exception e) {
            throw new PdfRenderingException("Playwright conversion failed", e);
        }
    }
}
