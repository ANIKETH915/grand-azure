package com.grandazure.backend.service.operations;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** Dependency-free, paginated A4 PDF. Text is rendered as a page image using installed JVM fonts. */
final class InvoiceDocument {
    private static final int W = 1240, H = 1754, M = 84, LINE = 33;
    private static final Font BODY = new Font(Font.SANS_SERIF, Font.PLAIN, 25);
    private InvoiceDocument() {}
    static byte[] render(String number, String text) {
        try {
            List<byte[]> pages = new ArrayList<>();
            BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            Graphics2D probe = scratch.createGraphics();
            probe.setFont(BODY);
            FontMetrics fm = probe.getFontMetrics();
            List<String> lines = new ArrayList<>();
            for (String raw : text.split("\\R", -1)) {
                String remaining = raw;
                while (fm.stringWidth(remaining)> W - 2 * M) {
                    int end = remaining.offsetByCodePoints(0, 1);
                    while (end<remaining.length()) {
                        int next = remaining.offsetByCodePoints(end, 1);
                        if (fm.stringWidth(remaining.substring(0, next))> W - 2 * M) break;
                        end = next;
                    }
                    int space = remaining.lastIndexOf(' ', end);
                    if (space> 0) end = space;
                    lines.add(remaining.substring(0, end));
                    remaining = remaining.substring(end).stripLeading();
                }
                lines.add(remaining);
            }
            probe.dispose();
            int per = (H - 260) / LINE;
            int count = Math.max(1, (lines.size() + per - 1) / per);
            for (int page = 0; page<count; page++) {
                BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics();
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, W, H);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setColor(new Color(0x0F2942));
                g.setFont(new Font(Font.SERIF, Font.BOLD, 40));
                g.drawString("GRAND AZURE", M, 86);
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 27));
                g.drawString("INVOICE  ·  " + number, M, 130);
                g.setColor(new Color(0xB8862D));
                g.fillRect(M, 153, W - 2 * M, 3);
                g.setColor(new Color(0x0F172A));
                g.setFont(BODY);
                for (int i = page * per; i<Math.min(lines.size(), (page + 1) * per); i++) g.drawString(lines.get(i), M, 201 + (i - page * per) * LINE);
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 20));
                g.drawString("Computer-generated statement  |  Page " + (page + 1) + " / " + count, M, H - 42);
                g.dispose();
                ByteArrayOutputStream jpg = new ByteArrayOutputStream();
                if (!ImageIO.write(image, "jpeg", jpg)) throw new IOException("JPEG encoder unavailable");
                pages.add(jpg.toByteArray());
            }
            ByteArrayOutputStream pdf = new ByteArrayOutputStream();
            List<Integer> offsets = new ArrayList<>();
            offsets.add(0);
            ascii(pdf, "%PDF-1.4\n");
            obj(pdf, offsets, 1, "<< /Type /Catalog /Pages 2 0 R >>");
            StringBuilder kids = new StringBuilder();
            for (int i = 0; i<count; i++) kids.append(3 + i * 3).append(" 0 R ");
            obj(pdf, offsets, 2, "<< /Type /Pages /Count " + count + " /Kids [" + kids + "] >>");
            for (int i = 0; i<count; i++) {
                int n = 3 + i * 3;
                obj(pdf, offsets, n, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595.28 841.89] /Resources << /XObject << /Im0 " + (n + 1) + " 0 R >> >> /Contents " + (n + 2) + " 0 R >>");
                stream(pdf, offsets, n + 1, "/Type /XObject /Subtype /Image /Width " + W + " /Height " + H + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode", pages.get(i));
                stream(pdf, offsets, n + 2, "", "q 595.28 0 0 841.89 0 0 cm /Im0 Do Q\n".getBytes(StandardCharsets.US_ASCII));
            }
            int xref = pdf.size();
            ascii(pdf, "xref\n0 " + offsets.size() + "\n0000000000 65535 f \n");
            for (int i = 1; i<offsets.size(); i++) ascii(pdf, String.format(java.util.Locale.ROOT, "%010d 00000 n \n", offsets.get(i)));
            ascii(pdf, "trailer\n<< /Size " + offsets.size() + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
            return pdf.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Invoice rendering failed", e);
        }
    }
    private static void ascii(ByteArrayOutputStream out, String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.US_ASCII));
    }
    private static void obj(ByteArrayOutputStream out, List<Integer> offsets, int n, String body) throws IOException {
        offsets.add(out.size());
        ascii(out, n + " 0 obj\n" + body + "\nendobj\n");
    }
    private static void stream(ByteArrayOutputStream out, List<Integer> offsets, int n, String fields, byte[] body) throws IOException {
        offsets.add(out.size());
        ascii(out, n + " 0 obj\n<< " + fields + " /Length " + body.length + " >>\nstream\n");
        out.write(body);
        ascii(out, "\nendstream\nendobj\n");
    }
}
