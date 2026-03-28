package com.minh.ticket_booking.booking.service;

import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.minh.ticket_booking.booking.dto.response.RevenueAnalyticsResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PdfReportService {

    private static final Font TITLE_FONT = new Font(Font.HELVETICA, 22, Font.BOLD, new Color(30, 41, 59));
    private static final Font SUBTITLE_FONT = new Font(Font.HELVETICA, 14, Font.BOLD, new Color(71, 85, 105));
    private static final Font HEADER_FONT = new Font(Font.HELVETICA, 10, Font.BOLD, Color.WHITE);
    private static final Font BODY_FONT = new Font(Font.HELVETICA, 9, Font.NORMAL, new Color(51, 65, 85));
    private static final Font LABEL_FONT = new Font(Font.HELVETICA, 10, Font.BOLD, new Color(71, 85, 105));
    private static final Font VALUE_FONT = new Font(Font.HELVETICA, 12, Font.BOLD, new Color(30, 41, 59));
    private static final Color PRIMARY_COLOR = new Color(59, 130, 246);
    private static final Color STRIPE_COLOR = new Color(241, 245, 249);

    /**
     * Generate PDF report for a single event's analytics
     */
    public byte[] generateEventReport(RevenueAnalyticsResponse analytics) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 40, 40, 50, 50);
            PdfWriter.getInstance(doc, out);
            doc.open();

            // Title
            Paragraph title = new Paragraph("Revenue Report", TITLE_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            doc.add(title);

            Paragraph eventTitle = new Paragraph(analytics.getEventName(), SUBTITLE_FONT);
            eventTitle.setAlignment(Element.ALIGN_CENTER);
            eventTitle.setSpacingAfter(5);
            doc.add(eventTitle);

            Paragraph dateP = new Paragraph(
                    "Generated: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                    new Font(Font.HELVETICA, 9, Font.ITALIC, Color.GRAY));
            dateP.setAlignment(Element.ALIGN_CENTER);
            dateP.setSpacingAfter(20);
            doc.add(dateP);

            // Summary cards
            PdfPTable summaryTable = new PdfPTable(4);
            summaryTable.setWidthPercentage(100);
            summaryTable.setSpacingAfter(20);
            addSummaryCell(summaryTable, "Total Tickets", String.valueOf(analytics.getTotalTickets()));
            addSummaryCell(summaryTable, "Tickets Sold", String.valueOf(analytics.getTicketsSold()));
            addSummaryCell(summaryTable, "Check-ins", String.valueOf(analytics.getCheckIns()));
            addSummaryCell(summaryTable, "Occupancy", String.format("%.1f%%", analytics.getOccupancyRate()));
            doc.add(summaryTable);

            // Total Revenue
            Paragraph revLabel = new Paragraph("Total Revenue", LABEL_FONT);
            revLabel.setAlignment(Element.ALIGN_CENTER);
            doc.add(revLabel);
            Paragraph revValue = new Paragraph(
                    "$" + (analytics.getTotalRevenue() != null ? analytics.getTotalRevenue().toPlainString() : "0"),
                    new Font(Font.HELVETICA, 24, Font.BOLD, PRIMARY_COLOR));
            revValue.setAlignment(Element.ALIGN_CENTER);
            revValue.setSpacingAfter(25);
            doc.add(revValue);

            doc.add(new Paragraph(" "));

            // Tier Breakdown
            if (analytics.getTierBreakdown() != null && !analytics.getTierBreakdown().isEmpty()) {
                Paragraph tierHeader = new Paragraph("Ticket Tier Breakdown", SUBTITLE_FONT);
                tierHeader.setSpacingAfter(10);
                doc.add(tierHeader);

                PdfPTable tierTable = new PdfPTable(5);
                tierTable.setWidthPercentage(100);
                tierTable.setWidths(new float[]{3, 2, 2, 2, 3});
                addTableHeader(tierTable, "Tier", "Price", "Sold / Total", "Occupancy", "Revenue");

                boolean stripe = false;
                for (var tier : analytics.getTierBreakdown()) {
                    Color bg = stripe ? STRIPE_COLOR : Color.WHITE;
                    double occ = tier.getTotalQuantity() > 0
                            ? (double) tier.getSoldQuantity() / tier.getTotalQuantity() * 100 : 0;
                    addTableRow(tierTable, bg,
                            tier.getTierName(),
                            "$" + tier.getPrice().toPlainString(),
                            tier.getSoldQuantity() + " / " + tier.getTotalQuantity(),
                            String.format("%.1f%%", occ),
                            "$" + tier.getRevenue().toPlainString());
                    stripe = !stripe;
                }
                doc.add(tierTable);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Error generating event PDF report", e);
            throw new RuntimeException("Failed to generate PDF report", e);
        }
    }

    /**
     * Generate PDF report for category analytics (overview)
     */
    public byte[] generateCategoryReport(RevenueAnalyticsResponse analytics) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 40, 40, 50, 50);
            PdfWriter.getInstance(doc, out);
            doc.open();

            // Title
            Paragraph title = new Paragraph("Revenue Analytics Report", TITLE_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            doc.add(title);

            Paragraph sub = new Paragraph("Overview by Category & Monthly Trends", SUBTITLE_FONT);
            sub.setAlignment(Element.ALIGN_CENTER);
            sub.setSpacingAfter(5);
            doc.add(sub);

            Paragraph dateP = new Paragraph(
                    "Generated: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                    new Font(Font.HELVETICA, 9, Font.ITALIC, Color.GRAY));
            dateP.setAlignment(Element.ALIGN_CENTER);
            dateP.setSpacingAfter(20);
            doc.add(dateP);

            // Overall Revenue
            Paragraph revLabel = new Paragraph("Total Revenue (All Categories)", LABEL_FONT);
            revLabel.setAlignment(Element.ALIGN_CENTER);
            doc.add(revLabel);
            BigDecimal overall = analytics.getOverallRevenue() != null ? analytics.getOverallRevenue() : BigDecimal.ZERO;
            Paragraph revValue = new Paragraph("$" + overall.toPlainString(),
                    new Font(Font.HELVETICA, 28, Font.BOLD, PRIMARY_COLOR));
            revValue.setAlignment(Element.ALIGN_CENTER);
            revValue.setSpacingAfter(25);
            doc.add(revValue);

            // Category breakdown
            if (analytics.getCategoryStats() != null && !analytics.getCategoryStats().isEmpty()) {
                Paragraph catHeader = new Paragraph("Revenue by Category", SUBTITLE_FONT);
                catHeader.setSpacingAfter(10);
                doc.add(catHeader);

                PdfPTable catTable = new PdfPTable(5);
                catTable.setWidthPercentage(100);
                catTable.setWidths(new float[]{3, 2, 2, 2, 2});
                addTableHeader(catTable, "Category", "Events", "Tickets Sold", "Revenue", "Avg. Occupancy");

                boolean stripe = false;
                for (var cs : analytics.getCategoryStats()) {
                    Color bg = stripe ? STRIPE_COLOR : Color.WHITE;
                    addTableRow(catTable, bg,
                            cs.getCategory(),
                            String.valueOf(cs.getEventCount()),
                            String.valueOf(cs.getTicketsSold()),
                            "$" + cs.getRevenue().toPlainString(),
                            String.format("%.1f%%", cs.getAverageOccupancy()));
                    stripe = !stripe;
                }
                doc.add(catTable);
            }

            doc.add(new Paragraph(" "));

            // Monthly revenue
            if (analytics.getMonthlyRevenue() != null && !analytics.getMonthlyRevenue().isEmpty()) {
                Paragraph monthHeader = new Paragraph("Monthly Revenue Trend", SUBTITLE_FONT);
                monthHeader.setSpacingAfter(10);
                doc.add(monthHeader);

                PdfPTable monthTable = new PdfPTable(4);
                monthTable.setWidthPercentage(100);
                monthTable.setWidths(new float[]{3, 2, 2, 2});
                addTableHeader(monthTable, "Month", "Revenue", "Tickets Sold", "Events");

                boolean stripe = false;
                for (var mr : analytics.getMonthlyRevenue()) {
                    Color bg = stripe ? STRIPE_COLOR : Color.WHITE;
                    addTableRow(monthTable, bg,
                            mr.getMonth(),
                            "$" + mr.getRevenue().toPlainString(),
                            String.valueOf(mr.getTicketsSold()),
                            String.valueOf(mr.getEventCount()));
                    stripe = !stripe;
                }
                doc.add(monthTable);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Error generating category PDF report", e);
            throw new RuntimeException("Failed to generate PDF report", e);
        }
    }

    // --- Helper methods ---

    private void addSummaryCell(PdfPTable table, String label, String value) {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(0);
        cell.setPadding(8);
        cell.setBackgroundColor(new Color(248, 250, 252));
        cell.setBorderWidth(0);

        Paragraph labelP = new Paragraph(label, LABEL_FONT);
        labelP.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(labelP);

        Paragraph valueP = new Paragraph(value, VALUE_FONT);
        valueP.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(valueP);

        table.addCell(cell);
    }

    private void addTableHeader(PdfPTable table, String... headers) {
        for (String header : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(header, HEADER_FONT));
            cell.setBackgroundColor(PRIMARY_COLOR);
            cell.setPadding(8);
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setBorderWidth(0);
            table.addCell(cell);
        }
    }

    private void addTableRow(PdfPTable table, Color bg, String... values) {
        for (String value : values) {
            PdfPCell cell = new PdfPCell(new Phrase(value, BODY_FONT));
            cell.setBackgroundColor(bg);
            cell.setPadding(6);
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setBorderColor(new Color(226, 232, 240));
            cell.setBorderWidth(0.5f);
            table.addCell(cell);
        }
    }
}
