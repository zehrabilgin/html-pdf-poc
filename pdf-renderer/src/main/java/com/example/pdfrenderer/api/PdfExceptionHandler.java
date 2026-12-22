package com.example.pdfrenderer.api;

import com.example.pdfrenderer.PdfRenderingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class PdfExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(PdfExceptionHandler.class);

    @ExceptionHandler(PdfRenderingException.class)
    public ProblemDetail renderingFailed(PdfRenderingException exception) {
        LOG.error("PDF conversion failed", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT,
            "PDF conversion failed. Check the service logs for details.");
    }
}
