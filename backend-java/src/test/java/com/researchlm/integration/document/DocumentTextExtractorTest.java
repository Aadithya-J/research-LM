package com.researchlm.integration.document;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static com.researchlm.integration.document.DocumentTextExtractor.Format.OFFICE;
import static com.researchlm.integration.document.DocumentTextExtractor.Format.PDF;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentTextExtractorTest {

    private final DocumentTextExtractor extractor = new DocumentTextExtractor();

    @Test
    void extractsPdfText() throws Exception {
        var out = new ByteArrayOutputStream();
        try (var document = new PDDocument()) {
            var page = new PDPage();
            document.addPage(page);
            try (var stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Solar panels convert light");
                stream.endText();
            }
            document.save(out);
        }
        assertEquals("Solar panels convert light", extractor.extract(PDF, out.toByteArray()));
    }

    @Test
    void extractsOfficeText() throws Exception {
        var docx = new ByteArrayOutputStream();
        try (var document = new XWPFDocument()) {
            document.createParagraph().createRun().setText("Word content");
            document.write(docx);
        }
        assertTrue(extractor.extract(OFFICE, docx.toByteArray()).contains("Word content"));

        var xlsx = new ByteArrayOutputStream();
        try (var workbook = new XSSFWorkbook()) {
            workbook.createSheet("Data").createRow(0).createCell(0).setCellValue("Sheet content");
            workbook.write(xlsx);
        }
        assertTrue(extractor.extract(OFFICE, xlsx.toByteArray()).contains("Sheet content"));

        var pptx = new ByteArrayOutputStream();
        try (var show = new XMLSlideShow()) {
            show.createSlide().createTextBox().setText("Slide content");
            show.write(pptx);
        }
        assertTrue(extractor.extract(OFFICE, pptx.toByteArray()).contains("Slide content"));
    }

    @Test
    void detectsFormatFromContentTypeThenExtension() {
        assertEquals(PDF, extractor.detect("application/pdf", "/file"));
        assertEquals(PDF, extractor.detect("application/octet-stream", "/uploads/Paper.PDF"));
        assertEquals(OFFICE, extractor.detect(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "/file"));
        assertNull(extractor.detect("text/html", "/paper.pdf"));
        assertNull(extractor.detect("image/png", "/a.png"));
    }

    @Test
    void rejectsCorruptDocuments() {
        byte[] junk = "not a document".getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> extractor.extract(PDF, junk));
        assertThrows(IllegalArgumentException.class, () -> extractor.extract(OFFICE, junk));
    }
}
