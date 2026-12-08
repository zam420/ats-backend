package com.deepconnect.ats.aiscreening;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

@Component
public class ResumeTextExtractor {

    public String extract(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) {
            try (var document = Loader.loadPDF(Files.readAllBytes(file))) {
                return new PDFTextStripper().getText(document);
            }
        }
        try (InputStream input = new ByteArrayInputStream(Files.readAllBytes(file))) {
            if (name.endsWith(".docx")) {
                try (var document = new XWPFDocument(input); var extractor = new XWPFWordExtractor(document)) {
                    return extractor.getText();
                }
            }
            if (name.endsWith(".doc")) {
                try (var document = new HWPFDocument(input); var extractor = new WordExtractor(document)) {
                    return extractor.getText();
                }
            }
        }
        throw new IOException("Unsupported resume type");
    }
}
