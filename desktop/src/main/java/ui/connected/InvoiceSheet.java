package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.print.PageFormat;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The issued invoice as the server made it: read, printed or saved. */
final class InvoiceSheet {
    private static final Pattern PICTURE = Pattern.compile("<<[^<>]*/Filter /DCTDecode[^<>]*/Length (\\d+)[^<>]*>>\\s*?stream\\r?\\n"), COUNT = Pattern.compile("/Type\\s*/Pages\\b[^>]*?/Count (\\d+)");

    private InvoiceSheet() {}

    record Pdf(byte[] bytes, List<BufferedImage> pages) {}

    static Pdf read(ConnectedWorkspace desk, long booking) throws IOException, InterruptedException {
        byte[] bytes = desk.api.invoicePdf(booking);
        return new Pdf(bytes, pages(bytes));
    }

    /** The hotel's invoices hold one picture for each page. Anything else can be saved but not shown here. */
    static List<BufferedImage> pages(byte[] pdf) throws IOException {
        String text = new String(pdf, StandardCharsets.ISO_8859_1);
        List<BufferedImage> pages = new ArrayList<>();
        Matcher m = PICTURE.matcher(text);
        for (int at = 0; m.find(at); ) {
            int length = Integer.parseInt(m.group(1));
            if (m.end() + length > pdf.length) return List.of();
            BufferedImage page = ImageIO.read(new ByteArrayInputStream(pdf, m.end(), length));
            if (page == null) return List.of();
            pages.add(page);
            at = m.end() + length;
        }
        Matcher count = COUNT.matcher(text);
        return count.find() && Integer.parseInt(count.group(1)) == pages.size() ? pages : List.of();
    }

    static void open(Page page, long booking) {
        page.say("");
        page.fetch("invoice", () -> read(page.desk, booking), pdf -> show(page, booking, pdf));
    }

    private static void show(Page page, long booking, Pdf pdf) {
        Sheet s = new Sheet(page.desk, "Invoice", "Booking #" + booking, 800);
        for (BufferedImage p : pdf.pages()) s.put(picture(p, 730));
        if (pdf.pages().isEmpty()) s.put(note("This invoice can't be shown here. Download the PDF to read it.", "info"));
        else s.button(main("Print", "printer", () -> print(s, pdf.pages())));
        s.button(outline("Download PDF", "download", () -> { s.dispose(); save(page, booking, pdf.bytes()); }));
        s.button(outline("Close", null, s::dispose));
        s.open();
    }

    static JComponent picture(BufferedImage image, int width) {
        JComponent c = new Drawing() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = pen(g);
                double k = Math.min(getWidth() / (double) image.getWidth(), getHeight() / (double) image.getHeight());
                int w = (int) (image.getWidth() * k), h = (int) (image.getHeight() * k), x = (getWidth() - w) / 2;
                p.drawImage(smooth(image, (int) Math.ceil(w * p.getTransform().getScaleX())), x, 0, w, h, null);
                p.setColor(tone("border-strong"));
                p.drawRect(x, 0, w - 1, h - 1);
                p.dispose();
            }
        };
        c.setPreferredSize(new Dimension(width, width * image.getHeight() / image.getWidth()));
        c.getAccessibleContext().setAccessibleName("Invoice page");
        return c;
    }

    /** Halving step by step keeps small print readable; one large jump would drop its thin strokes. */
    private static BufferedImage smooth(BufferedImage image, int width) {
        BufferedImage now = image;
        while (now.getWidth() / 2 >= width && width > 0) {
            BufferedImage half = new BufferedImage(now.getWidth() / 2, now.getHeight() / 2, BufferedImage.TYPE_INT_RGB);
            Graphics2D p = half.createGraphics();
            p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            p.drawImage(now, 0, 0, half.getWidth(), half.getHeight(), null);
            p.dispose();
            now = half;
        }
        return now;
    }

    static Printable paper(List<BufferedImage> pages) {
        return (g, format, index) -> {
            if (index >= pages.size()) return Printable.NO_SUCH_PAGE;
            BufferedImage image = pages.get(index);
            double k = Math.min(format.getImageableWidth() / image.getWidth(), format.getImageableHeight() / image.getHeight());
            Graphics2D p = pen(g);
            p.translate(format.getImageableX() + (format.getImageableWidth() - image.getWidth() * k) / 2, format.getImageableY());
            p.scale(k, k);
            p.drawImage(image, 0, 0, null);
            p.dispose();
            return Printable.PAGE_EXISTS;
        };
    }

    private static void print(Sheet s, List<BufferedImage> pages) {
        PrinterJob job = PrinterJob.getPrinterJob();
        job.setJobName("Grand Azure invoice");
        PageFormat format = job.defaultPage();
        java.awt.print.Paper sheet = format.getPaper();
        // The invoice has its own margins.
        sheet.setImageableArea(0, 0, sheet.getWidth(), sheet.getHeight());
        format.setPaper(sheet);
        job.setPrintable(paper(pages), job.validatePage(format));
        if (!job.printDialog()) return;
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws PrinterException { job.print(); return null; }
            @Override protected void done() {
                try {
                    get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException ex) {
                    if (s.isShowing()) s.trouble("The invoice could not be printed. Check the printer and try again.");
                }
            }
        }.execute();
    }

    static void download(Page page, long booking) {
        page.say("");
        page.fetch("invoice", () -> page.desk.api.invoicePdf(booking), bytes -> save(page, booking, bytes));
    }

    private static void save(Page page, long booking, byte[] bytes) { page.saveFile("GrandAzure-invoice-booking-" + booking + ".pdf", bytes); }
}
