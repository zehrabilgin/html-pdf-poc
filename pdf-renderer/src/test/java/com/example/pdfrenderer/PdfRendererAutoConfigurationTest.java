package com.example.pdfrenderer;

import com.example.pdfrenderer.autoconfigure.PdfRendererAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class PdfRendererAutoConfigurationTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(PdfRendererAutoConfiguration.class));

    @Test
    void allEnginesAreInjectableByDefault() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeansOfType(HtmlToPdfService.class)).hasSize(5);
            assertThat(context).hasSingleBean(OpenHtmlToPdfService.class);
            assertThat(context).hasSingleBean(OpenPdfService.class);
            assertThat(context).hasSingleBean(FlyingSaucerPdfService.class);
            assertThat(context).hasSingleBean(PlaywrightPdfService.class);
            assertThat(context).hasSingleBean(GotenbergPdfService.class);
        });
    }

    @ParameterizedTest
    @CsvSource({
        "openhtmltopdf, com.example.pdfrenderer.OpenHtmlToPdfService",
        "openpdf, com.example.pdfrenderer.OpenPdfService",
        "flying-saucer, com.example.pdfrenderer.FlyingSaucerPdfService",
        "playwright, com.example.pdfrenderer.PlaywrightPdfService",
        "gotenberg, com.example.pdfrenderer.GotenbergPdfService"
    })
    void eachEngineCanBeDisabledIndependently(String engine, String className) throws Exception {
        Class<?> type = Class.forName(className);
        contextRunner.withPropertyValues("pdf.renderer." + engine + ".enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBeansOfType(HtmlToPdfService.class)).hasSize(4);
                assertThat(context.getBeansOfType(type)).isEmpty();
            });
    }

    @Test
    void defaultEnginesDoNotConnectToExternalServicesAtStartup() {
        contextRunner.withPropertyValues(
            "pdf.renderer.gotenberg.url=http://127.0.0.1:1",
            "pdf.renderer.gotenberg.connect-timeout=1s", "pdf.renderer.gotenberg.read-timeout=2s")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBeansOfType(HtmlToPdfService.class)).hasSize(5);
            });
    }

    @Test
    void consumerCanProvideItsOwnServiceBean() {
        var custom = new OpenPdfService();
        contextRunner.withBean(OpenPdfService.class, () -> custom)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(OpenPdfService.class);
                assertThat(context.getBean(OpenPdfService.class)).isSameAs(custom);
            });
    }
}
