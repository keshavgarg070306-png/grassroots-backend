package com.grassroots.service;

import com.grassroots.dto.AthleteProfileResponse;
import com.grassroots.dto.ShortlistResponse;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.awt.Color;
import java.time.LocalDate;
import java.util.List;

@Service
public class PdfGeneratorService {

    // Athletic branding colors
    private final Color primaryColor = new Color(15, 23, 42); // Deep Slate/Navy (#0F172A)
    private final Color accentColor = new Color(13, 148, 136); // Teal (#0D9488)
    private final Color textDarkColor = new Color(30, 41, 59); // Charcoal (#1E293B)
    private final Color tableHeaderBg = new Color(241, 245, 249); // Slate 100 (#F1F5F9)
    private final Color lightBorderColor = new Color(226, 232, 240); // Slate 200 (#E2E8F0)

    public byte[] generateAthleteProfilePdf(AthleteProfileResponse athlete) {
        Document document = new Document(PageSize.A4, 36, 36, 40, 40);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        try {
            PdfWriter.getInstance(document, out);
            document.open();

            // Font configurations
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 22, primaryColor);
            Font sectionHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, accentColor);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, primaryColor);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 10, textDarkColor);
            Font bioFont = FontFactory.getFont(FontFactory.HELVETICA, 10, textDarkColor);
            Font tableHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);

            // Top Header Branding Block
            PdfPTable headerTable = new PdfPTable(1);
            headerTable.setWidthPercentage(100);
            PdfPCell headerCell = new PdfPCell();
            headerCell.setBackgroundColor(primaryColor);
            headerCell.setPadding(15f);
            headerCell.setBorder(PdfPCell.NO_BORDER);

            Paragraph brandName = new Paragraph("GRASSROOTS RADAR", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, accentColor));
            brandName.setSpacingAfter(2f);
            headerCell.addElement(brandName);

            Paragraph docTitle = new Paragraph("ATHLETE SCOUT SHEET", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.WHITE));
            headerCell.addElement(docTitle);
            headerTable.addCell(headerCell);
            document.add(headerTable);

            // Athlete Name & Sport
            Paragraph nameParagraph = new Paragraph(athlete.getName(), titleFont);
            nameParagraph.setSpacingBefore(15f);
            nameParagraph.setSpacingAfter(2f);
            document.add(nameParagraph);

            Paragraph sportParagraph = new Paragraph(athlete.getSport().toUpperCase(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, accentColor));
            sportParagraph.setSpacingAfter(10f);
            document.add(sportParagraph);

            // Accent line divider
            PdfPTable divider = new PdfPTable(1);
            divider.setWidthPercentage(100);
            PdfPCell divCell = new PdfPCell();
            divCell.setFixedHeight(2f);
            divCell.setBackgroundColor(accentColor);
            divCell.setBorder(PdfPCell.NO_BORDER);
            divider.addCell(divCell);
            document.add(divider);

            // Two-column details grid
            PdfPTable detailsTable = new PdfPTable(2);
            detailsTable.setWidthPercentage(100);
            detailsTable.setSpacingBefore(15f);
            detailsTable.setWidths(new float[]{1f, 1f});

            // Column 1: Athlete Details
            PdfPCell leftCell = new PdfPCell();
            leftCell.setBorder(PdfPCell.NO_BORDER);
            leftCell.setPaddingRight(10f);
            
            Paragraph leftHeader = new Paragraph("ATHLETIC PROFILE", sectionHeaderFont);
            leftHeader.setSpacingAfter(8f);
            leftCell.addElement(leftHeader);
            
            leftCell.addElement(createKeyValuePair("Age Group: ", athlete.getAgeGroup() != null ? athlete.getAgeGroup().name() : "N/A", labelFont, valueFont));
            leftCell.addElement(createKeyValuePair("Location: ", (athlete.getCity() != null ? athlete.getCity() : "N/A") + ", " + (athlete.getState() != null ? athlete.getState() : "N/A"), labelFont, valueFont));
            leftCell.addElement(createKeyValuePair("Joined: ", athlete.getCreatedAt() != null ? athlete.getCreatedAt().toLocalDate().toString() : "N/A", labelFont, valueFont));

            // Column 2: Contact/Links Details
            PdfPCell rightCell = new PdfPCell();
            rightCell.setBorder(PdfPCell.NO_BORDER);
            rightCell.setPaddingLeft(10f);

            Paragraph rightHeader = new Paragraph("CONTACT & MEDIA", sectionHeaderFont);
            rightHeader.setSpacingAfter(8f);
            rightCell.addElement(rightHeader);

            if (athlete.getEmail() != null && !athlete.getEmail().isBlank()) {
                rightCell.addElement(createKeyValuePair("Email Address: ", athlete.getEmail(), labelFont, valueFont));
            }
            if (athlete.getVideoUrl() != null && !athlete.getVideoUrl().isEmpty()) {
                rightCell.addElement(createKeyValuePair("Highlight Video: ", athlete.getVideoUrl(), labelFont, valueFont));
            }
            if (athlete.getPhotoUrl() != null && !athlete.getPhotoUrl().isEmpty()) {
                rightCell.addElement(createKeyValuePair("Photo URL: ", athlete.getPhotoUrl(), labelFont, valueFont));
            }

            detailsTable.addCell(leftCell);
            detailsTable.addCell(rightCell);
            document.add(detailsTable);

            // Biography Section
            if (athlete.getBio() != null && !athlete.getBio().trim().isEmpty()) {
                PdfPTable bioCard = new PdfPTable(1);
                bioCard.setWidthPercentage(100);
                bioCard.setSpacingBefore(15f);

                PdfPCell bioCell = new PdfPCell();
                bioCell.setBackgroundColor(tableHeaderBg);
                bioCell.setPadding(12f);
                bioCell.setBorderColor(lightBorderColor);
                bioCell.setBorderWidth(1f);

                Paragraph bioHeader = new Paragraph("BIOGRAPHY", sectionHeaderFont);
                bioHeader.setSpacingAfter(5f);
                bioCell.addElement(bioHeader);

                Paragraph bioContent = new Paragraph(athlete.getBio(), bioFont);
                bioCell.addElement(bioContent);

                bioCard.addCell(bioCell);
                document.add(bioCard);
            }

            // Performance Metrics Section
            if (athlete.getMetrics() != null && !athlete.getMetrics().isEmpty()) {
                Paragraph metricsHeader = new Paragraph("PERFORMANCE METRICS", sectionHeaderFont);
                metricsHeader.setSpacingBefore(20f);
                metricsHeader.setSpacingAfter(8f);
                document.add(metricsHeader);

                PdfPTable metricsTable = new PdfPTable(3);
                metricsTable.setWidthPercentage(100);
                metricsTable.setWidths(new float[]{2f, 1.5f, 2f});

                // Headers
                String[] headers = {"Metric Type", "Value", "Recorded Date"};
                for (String h : headers) {
                    PdfPCell cell = new PdfPCell(new Paragraph(h, tableHeaderFont));
                    cell.setBackgroundColor(accentColor);
                    cell.setPadding(8f);
                    cell.setBorderColor(lightBorderColor);
                    cell.setHorizontalAlignment(PdfPCell.ALIGN_CENTER);
                    metricsTable.addCell(cell);
                }

                boolean alternate = false;
                for (var m : athlete.getMetrics()) {
                    Color rowBg = alternate ? tableHeaderBg : Color.WHITE;

                    PdfPCell cellType = new PdfPCell(new Paragraph(m.getType(), valueFont));
                    cellType.setBackgroundColor(rowBg);
                    cellType.setPadding(8f);
                    cellType.setBorderColor(lightBorderColor);
                    metricsTable.addCell(cellType);

                    PdfPCell cellVal = new PdfPCell(new Paragraph(String.valueOf(m.getValue()), valueFont));
                    cellVal.setBackgroundColor(rowBg);
                    cellVal.setPadding(8f);
                    cellVal.setBorderColor(lightBorderColor);
                    cellVal.setHorizontalAlignment(PdfPCell.ALIGN_CENTER);
                    metricsTable.addCell(cellVal);

                    String dateStr = m.getTimestamp() != null ? m.getTimestamp().toLocalDate().toString() : "N/A";
                    PdfPCell cellDate = new PdfPCell(new Paragraph(dateStr, valueFont));
                    cellDate.setBackgroundColor(rowBg);
                    cellDate.setPadding(8f);
                    cellDate.setBorderColor(lightBorderColor);
                    cellDate.setHorizontalAlignment(PdfPCell.ALIGN_CENTER);
                    metricsTable.addCell(cellDate);

                    alternate = !alternate;
                }
                document.add(metricsTable);
            }

            // Footer Page Detail
            Paragraph footer = new Paragraph("Report generated on " + LocalDate.now() + " via Grassroots Radar Platform.", 
                    FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, Color.GRAY));
            footer.setSpacingBefore(30f);
            footer.setAlignment(Paragraph.ALIGN_CENTER);
            document.add(footer);

            document.close();
        } catch (Exception e) {
            throw new RuntimeException("Error generating athlete profile PDF", e);
        }

        return out.toByteArray();
    }

    public byte[] generateShortlistPdf(String scoutName, List<ShortlistResponse> shortlist) {
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 40, 40); // Horizontal orientation fits more columns
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        try {
            PdfWriter.getInstance(document, out);
            document.open();

            // Fonts
            Font sectionHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, accentColor);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, primaryColor);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 10, textDarkColor);
            Font noteFont = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 9, textDarkColor);
            Font tableHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);

            // Top Header Branding Block
            PdfPTable headerTable = new PdfPTable(1);
            headerTable.setWidthPercentage(100);
            PdfPCell headerCell = new PdfPCell();
            headerCell.setBackgroundColor(primaryColor);
            headerCell.setPadding(15f);
            headerCell.setBorder(PdfPCell.NO_BORDER);

            Paragraph brandName = new Paragraph("GRASSROOTS RADAR", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, accentColor));
            brandName.setSpacingAfter(2f);
            headerCell.addElement(brandName);

            Paragraph docTitle = new Paragraph("SCOUT SHORTLIST REPORT", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.WHITE));
            headerCell.addElement(docTitle);
            headerTable.addCell(headerCell);
            document.add(headerTable);

            // Report Information
            Paragraph infoParagraph = new Paragraph();
            infoParagraph.setSpacingBefore(15f);
            infoParagraph.setSpacingAfter(10f);
            
            Chunk scoutLabel = new Chunk("Prepared For: ", labelFont);
            Chunk scoutVal = new Chunk(scoutName + "\n", valueFont);
            Chunk dateLabel = new Chunk("Date Generated: ", labelFont);
            Chunk dateVal = new Chunk(LocalDate.now().toString() + "\n", valueFont);
            Chunk countLabel = new Chunk("Total Athletes Shortlisted: ", labelFont);
            Chunk countVal = new Chunk(String.valueOf(shortlist.size()), valueFont);

            infoParagraph.add(scoutLabel);
            infoParagraph.add(scoutVal);
            infoParagraph.add(dateLabel);
            infoParagraph.add(dateVal);
            infoParagraph.add(countLabel);
            infoParagraph.add(countVal);
            document.add(infoParagraph);

            // Accent line divider
            PdfPTable divider = new PdfPTable(1);
            divider.setWidthPercentage(100);
            PdfPCell divCell = new PdfPCell();
            divCell.setFixedHeight(2f);
            divCell.setBackgroundColor(accentColor);
            divCell.setBorder(PdfPCell.NO_BORDER);
            divider.addCell(divCell);
            document.add(divider);

            // Shortlist Summary Table
            if (shortlist.isEmpty()) {
                Paragraph emptyMsg = new Paragraph("No athletes currently in your shortlist.", valueFont);
                emptyMsg.setSpacingBefore(20f);
                document.add(emptyMsg);
            } else {
                PdfPTable shortlistTable = new PdfPTable(5);
                shortlistTable.setWidthPercentage(100);
                shortlistTable.setSpacingBefore(20f);
                shortlistTable.setWidths(new float[]{2f, 1.5f, 1.5f, 2f, 3.5f});

                // Headers
                String[] headers = {"Athlete Name", "Sport", "Age Group", "Location", "Scout's Private Notes"};
                for (String h : headers) {
                    PdfPCell cell = new PdfPCell(new Paragraph(h, tableHeaderFont));
                    cell.setBackgroundColor(accentColor);
                    cell.setPadding(8f);
                    cell.setBorderColor(lightBorderColor);
                    cell.setHorizontalAlignment(PdfPCell.ALIGN_CENTER);
                    shortlistTable.addCell(cell);
                }

                boolean alternate = false;
                for (var item : shortlist) {
                    Color rowBg = alternate ? tableHeaderBg : Color.WHITE;

                    PdfPCell cellName = new PdfPCell(new Paragraph(item.getAthleteName(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, primaryColor)));
                    cellName.setBackgroundColor(rowBg);
                    cellName.setPadding(8f);
                    cellName.setBorderColor(lightBorderColor);
                    shortlistTable.addCell(cellName);

                    PdfPCell cellSport = new PdfPCell(new Paragraph(item.getSport(), valueFont));
                    cellSport.setBackgroundColor(rowBg);
                    cellSport.setPadding(8f);
                    cellSport.setBorderColor(lightBorderColor);
                    shortlistTable.addCell(cellSport);

                    String ageGroupStr = item.getAgeGroup() != null ? item.getAgeGroup().name() : "N/A";
                    PdfPCell cellAge = new PdfPCell(new Paragraph(ageGroupStr, valueFont));
                    cellAge.setBackgroundColor(rowBg);
                    cellAge.setPadding(8f);
                    cellAge.setBorderColor(lightBorderColor);
                    cellAge.setHorizontalAlignment(PdfPCell.ALIGN_CENTER);
                    shortlistTable.addCell(cellAge);

                    String locationStr = (item.getCity() != null ? item.getCity() : "N/A") + ", " + (item.getState() != null ? item.getState() : "N/A");
                    PdfPCell cellLoc = new PdfPCell(new Paragraph(locationStr, valueFont));
                    cellLoc.setBackgroundColor(rowBg);
                    cellLoc.setPadding(8f);
                    cellLoc.setBorderColor(lightBorderColor);
                    shortlistTable.addCell(cellLoc);

                    String notesStr = (item.getNote() != null && !item.getNote().isEmpty()) ? item.getNote() : "No notes added.";
                    PdfPCell cellNotes = new PdfPCell(new Paragraph(notesStr, noteFont));
                    cellNotes.setBackgroundColor(rowBg);
                    cellNotes.setPadding(8f);
                    cellNotes.setBorderColor(lightBorderColor);
                    shortlistTable.addCell(cellNotes);

                    alternate = !alternate;
                }
                document.add(shortlistTable);
            }

            // Footer Page Detail
            Paragraph footer = new Paragraph("Report generated on " + LocalDate.now() + " via Grassroots Radar Scout System.", 
                    FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, Color.GRAY));
            footer.setSpacingBefore(30f);
            footer.setAlignment(Paragraph.ALIGN_CENTER);
            document.add(footer);

            document.close();
        } catch (Exception e) {
            throw new RuntimeException("Error generating shortlist PDF", e);
        }

        return out.toByteArray();
    }

    private Paragraph createKeyValuePair(String label, String value, Font labelFont, Font valueFont) {
        Paragraph p = new Paragraph();
        p.setSpacingAfter(4f);
        p.add(new Chunk(label, labelFont));
        p.add(new Chunk(value != null ? value : "N/A", valueFont));
        return p;
    }
}
