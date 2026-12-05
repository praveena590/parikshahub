package com.parikshahub.allocationservice.admitcard;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;

/**
 * Builds a single-page admit card PDF. Deliberately plain: candidate id,
 * seat/centre details, and the QR image - no layout library, nothing that
 * would be hard to explain line by line.
 */
@Component
public class AdmitCardPdfGenerator {

    public byte[] generatePdf(long candidateId, String centreName, String district, String seatNumber, byte[] qrPng) {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);

            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
                PDType1Font bodyFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

                float margin = 50;
                float y = page.getMediaBox().getHeight() - margin;

                content.beginText();
                content.setFont(font, 18);
                content.newLineAtOffset(margin, y);
                content.showText("ParikshaHub Admit Card");
                content.endText();

                y -= 40;
                content.beginText();
                content.setFont(bodyFont, 12);
                content.newLineAtOffset(margin, y);
                content.showText("Candidate ID: " + candidateId);
                content.endText();

                y -= 20;
                content.beginText();
                content.setFont(bodyFont, 12);
                content.newLineAtOffset(margin, y);
                content.showText("Centre: " + centreName + " (" + district + ")");
                content.endText();

                y -= 20;
                content.beginText();
                content.setFont(bodyFont, 12);
                content.newLineAtOffset(margin, y);
                content.showText("Seat Number: " + seatNumber);
                content.endText();

                PDImageXObject qrImage = PDImageXObject.createFromByteArray(document, qrPng, "qr-code");
                float qrDrawSize = 150;
                content.drawImage(qrImage, margin, y - qrDrawSize - 20, qrDrawSize, qrDrawSize);
            }

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate admit card PDF for candidate " + candidateId, ex);
        }
    }
}
