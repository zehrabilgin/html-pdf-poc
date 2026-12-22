package com.example.pdfrenderer.autoconfigure;

import com.example.pdfrenderer.FlyingSaucerPdfService;
import com.example.pdfrenderer.GotenbergPdfService;
import com.example.pdfrenderer.OpenHtmlToPdfService;
import com.example.pdfrenderer.OpenPdfService;
import com.example.pdfrenderer.PlaywrightPdfService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Value;

@AutoConfiguration
@EnableConfigurationProperties(GotenbergProperties.class)
public class PdfRendererAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean(OpenHtmlToPdfService.class)
    @ConditionalOnProperty(prefix = "pdf.renderer.openhtmltopdf", name = "enabled", havingValue = "true", matchIfMissing = true)
    public OpenHtmlToPdfService openHtmlToPdfService() {
        return new OpenHtmlToPdfService();
    }

    @Bean
    @ConditionalOnMissingBean(OpenPdfService.class)
    @ConditionalOnProperty(prefix = "pdf.renderer.openpdf", name = "enabled", havingValue = "true", matchIfMissing = true)
    public OpenPdfService openPdfService() {
        return new OpenPdfService();
    }

    @Bean
    @ConditionalOnMissingBean(FlyingSaucerPdfService.class)
    @ConditionalOnProperty(prefix = "pdf.renderer.flying-saucer", name = "enabled", havingValue = "true", matchIfMissing = true)
    public FlyingSaucerPdfService flyingSaucerPdfService() {
        return new FlyingSaucerPdfService();
    }

    @Bean
    @ConditionalOnMissingBean(PlaywrightPdfService.class)
    @ConditionalOnProperty(prefix = "pdf.renderer.playwright", name = "enabled", havingValue = "true", matchIfMissing = true)
    public PlaywrightPdfService playwrightPdfService(
            @Value("${pdf.renderer.playwright.ws-endpoint:ws://localhost:3001/}") String wsEndpoint) {
        return new PlaywrightPdfService(wsEndpoint);
    }

    @Bean
    @ConditionalOnMissingBean(GotenbergPdfService.class)
    @ConditionalOnProperty(prefix = "pdf.renderer.gotenberg", name = "enabled", havingValue = "true", matchIfMissing = true)
    public GotenbergPdfService gotenbergPdfService(GotenbergProperties properties) {
        return new GotenbergPdfService(properties.url(), properties.connectTimeout(), properties.readTimeout());
    }
}
