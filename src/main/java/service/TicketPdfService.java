package service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import model.BookingDetails;
import model.Passenger;

import java.awt.Color;
import java.io.ByteArrayOutputStream;

/**
 * Generates downloadable PDF railway e-tickets using OpenPDF.
 */
public class TicketPdfService {

    public byte[] generateTicketPdf(BookingDetails b) {
        if (b == null) {
            throw new IllegalArgumentException("Booking details cannot be null.");
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 41, 66));
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, new Color(15, 41, 66));
            Font cellHeaderFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            Paragraph title = new Paragraph("RailReserve India — Electronic Reservation Slip (E-Ticket)", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            doc.add(title);

            Paragraph subtitle = new Paragraph("Simulated Railway Reservation Management System | Generated E-Ticket", subFont);
            subtitle.setAlignment(Element.ALIGN_CENTER);
            subtitle.setSpacingAfter(14);
            doc.add(subtitle);

            // Summary Info Table
            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setSpacingAfter(14);
            addKvCell(metaTable, "PNR Number", b.getPnr(), cellFont);
            addKvCell(metaTable, "Booking ID", "#" + b.getBookingId(), cellFont);
            addKvCell(metaTable, "Booking Status", b.getBookingStatus(), cellFont);
            addKvCell(metaTable, "Payment Status", (b.getPaymentStatus() != null ? b.getPaymentStatus() : "PENDING")
                    + (b.getTransactionId() != null ? " (" + b.getTransactionId() + ")" : ""), cellFont);
            addKvCell(metaTable, "Train", b.getTrainNumber() + " - " + b.getTrainName() + " (" + b.getTrainType() + ")", cellFont);
            addKvCell(metaTable, "Travel Class", b.getTravelClass() != null ? b.getTravelClass() : "-", cellFont);
            addKvCell(metaTable, "From", b.getSourceCode() + " - " + b.getSourceStation(), cellFont);
            addKvCell(metaTable, "To", b.getDestinationCode() + " - " + b.getDestinationStation(), cellFont);
            addKvCell(metaTable, "Journey Date", b.getJourneyDate(), cellFont);
            addKvCell(metaTable, "Departure / Arrival", b.getDepartureTime() + " / " + b.getArrivalTime(), cellFont);
            addKvCell(metaTable, "Total Fare", "INR " + b.getTotalFare(), cellFont);
            addKvCell(metaTable, "Payment Method", b.getPaymentMethod() != null ? b.getPaymentMethod() : "-", cellFont);
            doc.add(metaTable);

            Paragraph paxHeading = new Paragraph("Passenger & Seat Allocation Details", sectionFont);
            paxHeading.setSpacingAfter(8);
            doc.add(paxHeading);

            PdfPTable paxTable = new PdfPTable(new float[]{0.8f, 3.0f, 1.0f, 1.3f, 1.4f, 1.2f, 2.0f});
            paxTable.setWidthPercentage(100);
            String[] headers = {"#", "Passenger Name", "Age", "Gender", "Coach", "Seat No.", "Seat Type"};
            for (String h : headers) {
                PdfPCell c = new PdfPCell(new Phrase(h, cellHeaderFont));
                c.setBackgroundColor(new Color(15, 41, 66));
                c.setPadding(6);
                paxTable.addCell(c);
            }

            int idx = 1;
            if (b.getPassengers() != null) {
                for (Passenger p : b.getPassengers()) {
                    paxTable.addCell(paddedCell(String.valueOf(idx++), cellFont));
                    paxTable.addCell(paddedCell(p.getPassengerName(), cellFont));
                    paxTable.addCell(paddedCell(String.valueOf(p.getAge()), cellFont));
                    paxTable.addCell(paddedCell(p.getGender(), cellFont));
                    paxTable.addCell(paddedCell(p.getCoachNumber() != null ? p.getCoachNumber() : "-", cellFont));
                    paxTable.addCell(paddedCell(p.getSeatNumber() != null ? String.valueOf(p.getSeatNumber()) : "-", cellFont));
                    paxTable.addCell(paddedCell(p.getSeatType() != null ? p.getSeatType() : "-", cellFont));
                }
            }
            doc.add(paxTable);

            Paragraph note = new Paragraph(
                    "\nNote: This e-ticket was generated by RailReserve India (academic DBMS simulation).", subFont);
            note.setSpacingBefore(12);
            doc.add(note);

            doc.close();
            return out.toByteArray();
        } catch (DocumentException | java.io.IOException ex) {
            throw new IllegalStateException("Failed to generate e-ticket PDF: " + ex.getMessage(), ex);
        }
    }

    private void addKvCell(PdfPTable table, String key, String value, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(key + ": " + (value != null ? value : "-"), font));
        cell.setPadding(6);
        cell.setBorderColor(new Color(226, 232, 240));
        table.addCell(cell);
    }

    private PdfPCell paddedCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setPadding(5);
        cell.setBorderColor(new Color(226, 232, 240));
        return cell;
    }
}
