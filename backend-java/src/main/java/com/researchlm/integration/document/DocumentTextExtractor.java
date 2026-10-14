package com.researchlm.integration.document;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.extractor.ExtractorFactory;
import org.apache.poi.extractor.POITextExtractor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;

/** Extracts plain text from the document formats the web client accepts for upload. */
@Component
public class DocumentTextExtractor {

    public enum Format { PDF, OFFICE }

    /** Returns the document format, or null when the content is not a supported document. */
    public Format detect(String contentType, String path) {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (type.contains("application/pdf")) return Format.PDF;
        if (type.contains("application/vnd.openxmlformats-officedocument.")) return Format.OFFICE;

        // Object stores often serve files without a specific content type.
        if (type.isBlank() || type.contains("application/octet-stream")) {
            String name = path == null ? "" : path.toLowerCase(Locale.ROOT);
            if (name.endsWith(".pdf")) return Format.PDF;
            if (name.endsWith(".docx") || name.endsWith(".pptx") || name.endsWith(".xlsx")) return Format.OFFICE;
        }
        return null;
    }

    public String extract(Format format, byte[] content) {
        String text;
        try {
            text = format == Format.PDF ? extractPdf(content) : extractOffice(content);
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Document could not be read", ex);
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Document contains no readable text");
        }
        return text.trim();
    }

    private String extractPdf(byte[] content) throws IOException {
        try (PDDocument document = Loader.loadPDF(content)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private String extractOffice(byte[] content) throws IOException {
        try (POITextExtractor extractor = ExtractorFactory.createExtractor(new ByteArrayInputStream(content))) {
            return extractor.getText();
        }
    }
}
