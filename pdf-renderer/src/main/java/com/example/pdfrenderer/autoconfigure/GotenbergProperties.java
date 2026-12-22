package com.example.pdfrenderer.autoconfigure;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("pdf.renderer.gotenberg")
public record GotenbergProperties(
    @DefaultValue("http://localhost:3000") String url,
    @DefaultValue("5s") Duration connectTimeout,
    @DefaultValue("60s") Duration readTimeout) {
}
