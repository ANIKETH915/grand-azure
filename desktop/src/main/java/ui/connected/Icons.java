package ui.connected;

import java.awt.*;
import java.awt.geom.*;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import javax.swing.Icon;

/** Line icons and the hotel's emblem, drawn from outlines so they stay sharp at any display scale. */
final class Icons {
    private Icons() {}

    private static final Properties OUTLINES = new Properties();
    private static final Map<String, Shape> SHAPES = new ConcurrentHashMap<>();
    static {
        try (var in = Icons.class.getResourceAsStream("/connected/icons.properties")) {
            if (in == null) throw new IOException("Icon outlines missing");
            OUTLINES.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static Shape shape(String name) {
        return SHAPES.computeIfAbsent(name, key -> {
            String path = OUTLINES.getProperty(key);
            if (path == null) throw new IllegalArgumentException("Unknown icon " + key);
            return parse(path);
        });
    }

    static Icon of(String name, int size, String tone) { return of(name, size, () -> ConnectedTheme.tone(tone)); }

    static Icon of(String name, int size, Supplier<Color> color) {
        Shape outline = shape(name);
        return new Icon() {
            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) { draw(g, outline, x, y, size, color.get()); }
        };
    }

    static void draw(Graphics g, String name, double x, double y, double size, Color color) { draw(g, shape(name), x, y, size, color); }

    private static void draw(Graphics g, Shape outline, double x, double y, double size, Color color) {
        Graphics2D p = ConnectedUi.pen(g);
        p.translate(x, y);
        p.scale(size / 24, size / 24);
        p.setColor(color);
        p.setStroke(new BasicStroke((float) (size < 18 ? 2 : 1.75), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        p.draw(outline);
        p.dispose();
    }

    /** GA under a doorway arch. */
    static void emblem(Graphics g, double x, double y, double width, Color color) {
        Graphics2D p = ConnectedUi.pen(g);
        p.translate(x, y);
        p.scale(width / 84, width / 84);
        p.setColor(color);
        for (double[] arch : new double[][] {{3, 101, 39, 1.5}, {8, 96, 34, .9}}) {
            Path2D line = new Path2D.Double();
            line.moveTo(arch[0], arch[1]);
            line.lineTo(arch[0], 40);
            line.append(new Arc2D.Double(arch[0], 40 - arch[2], arch[2] * 2, arch[2] * 2, 180, -180, Arc2D.OPEN), true);
            line.lineTo(arch[0] + arch[2] * 2, arch[1]);
            line.closePath();
            p.setStroke(new BasicStroke((float) arch[3]));
            p.draw(line);
        }
        p.setStroke(new BasicStroke(1f));
        p.draw(parse("M3 40h5M76 40h5M39.5 1h5l1.5 5h-8zM3 90h5M76 90h5M14 101v-5M70 101v-5"));
        p.translate(-31, -20);
        p.scale(1.52, 1.52);
        p.fill(shape("monogram"));
        p.dispose();
    }

    static Icon emblem(int width, String tone) {
        return new Icon() {
            @Override public int getIconWidth() { return width; }
            @Override public int getIconHeight() { return (int) Math.ceil(width * 104 / 84.0); }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) { emblem(g, x, y, width, ConnectedTheme.tone(tone)); }
        };
    }

    /** The full crest: a shield with GA inside a laurel. */
    static Icon crest(int size, Supplier<Color> color) {
        return new Icon() {
            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D p = ConnectedUi.pen(g);
                p.translate(x, y);
                p.scale(size / 100.0, size / 100.0);
                p.setColor(color.get());
                for (String part : new String[] {"laurel", "crown", "monogram"}) p.fill(shape(part));
                p.setStroke(new BasicStroke(1.9f));
                p.draw(shape("shield"));
                p.setStroke(new BasicStroke(.7f));
                p.draw(shape("shield-inner"));
                p.dispose();
            }
        };
    }

    /* ---- SVG path data ---- */

    static Path2D parse(String d) { return new Reader(d).read(); }

    private static final class Reader {
        private final String d;
        private int at;
        private final Path2D.Double path = new Path2D.Double(Path2D.WIND_NON_ZERO);
        private double x, y, startX, startY, controlX, controlY;

        Reader(String d) { this.d = d; }

        Path2D read() {
            char command = 0, before = 0;
            while (skip()) {
                if (Character.isLetter(d.charAt(at))) command = d.charAt(at++);
                boolean relative = Character.isLowerCase(command);
                double dx = relative ? x : 0, dy = relative ? y : 0;
                char kind = Character.toUpperCase(command);
                switch (kind) {
                    case 'M' -> {
                        to(dx + number(), dy + number());
                        path.moveTo(x, y);
                        startX = x;
                        startY = y;
                        command = relative ? 'l' : 'L';
                    }
                    case 'L' -> { to(dx + number(), dy + number()); path.lineTo(x, y); }
                    case 'H' -> { to(dx + number(), y); path.lineTo(x, y); }
                    case 'V' -> { to(x, dy + number()); path.lineTo(x, y); }
                    case 'C' -> curve(dx + number(), dy + number(), dx + number(), dy + number(), dx + number(), dy + number());
                    case 'S' -> {
                        boolean smooth = before == 'C' || before == 'S';
                        curve(smooth ? 2 * x - controlX : x, smooth ? 2 * y - controlY : y, dx + number(), dy + number(), dx + number(), dy + number());
                    }
                    case 'Q' -> {
                        controlX = dx + number();
                        controlY = dy + number();
                        to(dx + number(), dy + number());
                        path.quadTo(controlX, controlY, x, y);
                    }
                    case 'A' -> arc(number(), number(), Math.toRadians(number()), flag(), flag(), dx + number(), dy + number());
                    case 'Z' -> { path.closePath(); to(startX, startY); }
                    default -> throw new IllegalArgumentException("Unsupported outline: " + command);
                }
                before = kind;
            }
            return path;
        }

        private void to(double nx, double ny) { x = nx; y = ny; }

        private void curve(double ax, double ay, double bx, double by, double nx, double ny) {
            path.curveTo(ax, ay, bx, by, nx, ny);
            controlX = bx;
            controlY = by;
            to(nx, ny);
        }

        private boolean skip() {
            while (at < d.length() && (d.charAt(at) == ' ' || d.charAt(at) == ',')) at++;
            return at < d.length();
        }

        private boolean flag() {
            skip();
            return d.charAt(at++) == '1';
        }

        private double number() {
            skip();
            int from = at;
            boolean dot = false;
            if (d.charAt(at) == '-' || d.charAt(at) == '+') at++;
            while (at < d.length() && (Character.isDigit(d.charAt(at)) || d.charAt(at) == '.' && !dot)) dot |= d.charAt(at++) == '.';
            return Double.parseDouble(d.substring(from, at));
        }

        /** The end-point form of an ellipse arc, turned into the centre form Java draws. */
        private void arc(double rx, double ry, double turn, boolean large, boolean sweep, double nx, double ny) {
            double cos = Math.cos(turn), sin = Math.sin(turn), hx = (x - nx) / 2, hy = (y - ny) / 2;
            double px = cos * hx + sin * hy, py = cos * hy - sin * hx;
            double grow = Math.sqrt(Math.max(1, px * px / (rx * rx) + py * py / (ry * ry)));
            rx *= grow;
            ry *= grow;
            double below = rx * rx * py * py + ry * ry * px * px;
            double k = below == 0 ? 0 : Math.sqrt(Math.max(0, (rx * rx * ry * ry - below) / below)) * (large == sweep ? -1 : 1);
            double cx = k * rx * py / ry, cy = -k * ry * px / rx;
            double from = Math.toDegrees(Math.atan2((py - cy) / ry, (px - cx) / rx)), until = Math.toDegrees(Math.atan2((-py - cy) / ry, (-px - cx) / rx)), extent = until - from;
            if (sweep && extent < 0) extent += 360;
            if (!sweep && extent > 0) extent -= 360;
            AffineTransform place = AffineTransform.getTranslateInstance(cos * cx - sin * cy + (x + nx) / 2, sin * cx + cos * cy + (y + ny) / 2);
            place.rotate(turn);
            path.append(place.createTransformedShape(new Arc2D.Double(-rx, -ry, 2 * rx, 2 * ry, -from, -extent, Arc2D.OPEN)), true);
            to(nx, ny);
        }
    }
}
