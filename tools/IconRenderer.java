import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders every res/drawable/ic_*.xml vector icon to PNG preview sheets
 * (light + dark theme colors) using java.awt. Pure desktop tool - not part of the APK.
 */
public class IconRenderer {

    static final int PX = 96;
    static final int SS = 4;

    public static void main(String[] args) throws Exception {
        String root = new File(".").getAbsoluteFile().getParentFile().getAbsolutePath();
        if (args.length > 0) root = args[0];
        File drawableDir = new File(root, "res/drawable");
        Map<String, Integer> light = loadColors(new File(root, "res/values/colors.xml"));
        Map<String, Integer> dark = loadColors(new File(root, "res/values-night/colors.xml"));

        File outDir = new File(root, "build/icon_preview");
        File lightDir = new File(outDir, "light");
        File darkDir = new File(outDir, "dark");
        lightDir.mkdirs();
        darkDir.mkdirs();

        File[] files = drawableDir.listFiles((d, n) -> n.startsWith("ic_") && n.endsWith(".xml"));
        if (files == null) files = new File[0];
        Arrays.sort(files, new Comparator<File>() {
            public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
        });

        List<String> names = new ArrayList<String>();
        for (File f : files) {
            String name = f.getName().replace(".xml", "");
            names.add(name);
            String xml = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            renderVector(xml, light, new File(lightDir, name + ".png"));
            renderVector(xml, dark, new File(darkDir, name + ".png"));
        }

        buildSheet(names, outDir);
        System.out.println("rendered " + files.length + " icons -> " + outDir.getAbsolutePath());
    }

    // ================= colors =================

    static Map<String, Integer> loadColors(File f) throws Exception {
        Map<String, Integer> m = new HashMap<String, Integer>();
        if (!f.exists()) return m;
        String xml = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        Matcher mat = Pattern.compile("<color name=\"([^\"]+)\">([^<]+)</color>").matcher(xml);
        while (mat.find()) m.put(mat.group(1), parseColor(mat.group(2).trim()));
        return m;
    }

    static int parseColor(String s) {
        if (s.startsWith("#")) {
            String hex = s.substring(1);
            if (hex.length() == 3) {
                int r = Integer.parseInt(hex.substring(0, 1), 16) * 17;
                int g = Integer.parseInt(hex.substring(1, 2), 16) * 17;
                int b = Integer.parseInt(hex.substring(2, 3), 16) * 17;
                return 0xFF000000 | (r << 16) | (g << 8) | b;
            }
            if (hex.length() == 6) return 0xFF000000 | (int) Long.parseLong(hex, 16);
            if (hex.length() == 8) return (int) Long.parseLong(hex, 16);
        }
        return 0xFFFF00FF;
    }

    static int resolve(String colorRef, Map<String, Integer> colors) {
        if (colorRef == null || colorRef.isEmpty()) return 0;
        String c = colorRef.trim();
        if (c.startsWith("@color/")) {
            Integer v = colors.get(c.substring(7));
            return v == null ? 0xFFFF00FF : v;
        }
        return parseColor(c);
    }

    // ================= vector rendering =================

    static void renderVector(String xml, Map<String, Integer> colors, File out) throws Exception {
        Matcher vp = Pattern.compile("android:viewportWidth=\"(\\d+)\"").matcher(xml);
        int viewport = vp.find() ? Integer.parseInt(vp.group(1)) : 24;

        int img = PX * SS;
        BufferedImage bi = new BufferedImage(img, img, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bi.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(img / (double) viewport, img / (double) viewport);

        Matcher pm = Pattern.compile("<path\\b([^>]*)/>").matcher(xml);
        while (pm.find()) {
            String attrs = pm.group(1);
            String pathData = attr(attrs, "android:pathData");
            if (pathData == null) continue;
            Path2D p = parsePath(pathData);
            String fill = attr(attrs, "android:fillColor");
            if (fill != null) {
                int c = resolve(fill, colors);
                if (((c >>> 24) & 0xFF) != 0) {
                    g.setColor(new Color(c, true));
                    g.fill(p);
                }
            }
            String stroke = attr(attrs, "android:strokeColor");
            if (stroke != null) {
                int c = resolve(stroke, colors);
                if (((c >>> 24) & 0xFF) != 0) {
                    float w = parseFloat(attr(attrs, "android:strokeWidth"), 1f);
                    int cap = "round".equals(attr(attrs, "android:strokeLineCap"))
                            ? BasicStroke.CAP_ROUND : BasicStroke.CAP_BUTT;
                    int join = "round".equals(attr(attrs, "android:strokeLineJoin"))
                            ? BasicStroke.JOIN_ROUND : BasicStroke.JOIN_MITER;
                    g.setColor(new Color(c, true));
                    g.setStroke(new BasicStroke(w, cap, join));
                    g.draw(p);
                }
            }
        }
        g.dispose();

        BufferedImage down = new BufferedImage(PX, PX, BufferedImage.TYPE_INT_ARGB);
        Graphics2D dg = down.createGraphics();
        dg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        dg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        dg.drawImage(bi, 0, 0, PX, PX, null);
        dg.dispose();
        javax.imageio.ImageIO.write(down, "png", out);
    }

    static String attr(String attrs, String key) {
        Matcher m = Pattern.compile(key + "=\"([^\"]*)\"").matcher(attrs);
        return m.find() ? m.group(1) : null;
    }

    static float parseFloat(String s, float def) {
        if (s == null) return def;
        try { return Float.parseFloat(s.replace("dp", "").replace("px", "")); } catch (Exception e) { return def; }
    }

    static void buildSheet(List<String> names, File outDir) throws Exception {
        int cell = PX + 24;
        int w = 230 + PX * 2;
        int h = 44 + names.size() * cell;
        BufferedImage sheet = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x0F172A));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0xE2E8F0));
        g.setFont(new Font("Dialog", Font.PLAIN, 12));
        int y = 0;
        for (String name : names) {
            g.setColor(new Color(0x0F172A));
            g.fillRect(0, y + 4, w, cell - 4);
            g.setColor(new Color(0xE2E8F0));
            g.drawString(name, 8, y + PX / 2 + 4);
            BufferedImage light = javax.imageio.ImageIO.read(new File(outDir, "light/" + name + ".png"));
            BufferedImage dark = javax.imageio.ImageIO.read(new File(outDir, "dark/" + name + ".png"));
            g.setColor(Color.WHITE);
            g.fillRect(230, y + 4, PX, PX);
            g.drawImage(light, 230, y + 4, null);
            g.setColor(new Color(0x0B1020));
            g.fillRect(230 + PX + 16, y + 4, PX, PX);
            g.drawImage(dark, 230 + PX + 16, y + 4, null);
            y += cell;
        }
        g.dispose();
        javax.imageio.ImageIO.write(sheet, "png", new File(outDir, "sheet.png"));
    }

    // ================= SVG path parser =================

    static final Pattern TOKEN = Pattern.compile(
            "([MmLlHhVvCcSsQqTtAaZz])|(-?\\d*\\.?\\d+(?:[eE][-+]?\\d+)?)");

    static Path2D parsePath(String d) {
        GeneralPath path = new GeneralPath(Path2D.WIND_NON_ZERO);
        Matcher m = TOKEN.matcher(d);
        List<Double> nums = new ArrayList<Double>();
        char cmd = 0;
        boolean any = false;
        double x = 0, y = 0, startX = 0, startY = 0;
        double lastCX = 0, lastCY = 0;
        boolean prevCubic = false, prevQuad = false;
        int i = 0;
        while (m.find()) {
            if (m.group(1) != null) {
                if (any && !nums.isEmpty()) {
                    double[] out = exec(cmd, nums, path, x, y, lastCX, lastCY, prevCubic, prevQuad);
                    x = out[0]; y = out[1];
                    lastCX = out[2]; lastCY = out[3];
                    prevCubic = out[4] > 0.5; prevQuad = out[5] > 0.5;
                }
                cmd = m.group(1).charAt(0);
                nums.clear();
                any = true;
                if (cmd == 'Z' || cmd == 'z') {
                    path.closePath();
                    x = startX; y = startY;
                    prevCubic = prevQuad = false;
                    any = false;
                }
            } else {
                if (cmd == 0) continue;
                nums.add(Double.parseDouble(m.group(2)));
                int need = segmentParams(cmd);
                if (nums.size() >= need) {
                    double[] out = exec(cmd, nums, path, x, y, lastCX, lastCY, prevCubic, prevQuad);
                    x = out[0]; y = out[1];
                    lastCX = out[2]; lastCY = out[3];
                    prevCubic = out[4] > 0.5; prevQuad = out[5] > 0.5;
                    for (int k = 0; k < need; k++) nums.remove(0);
                    if (cmd == 'M' || cmd == 'm') {
                        cmd = (cmd == 'M') ? 'L' : 'l';
                    }
                }
            }
        }
        return path;
    }

    /** number of parameters consumed by one segment of the given command */
    static int segmentParams(char cmd) {
        switch (cmd) {
            case 'H': case 'h': case 'V': case 'v': return 1;
            case 'M': case 'm': case 'L': case 'l': case 'T': case 't': return 2;
            case 'S': case 's': case 'Q': case 'q': return 4;
            case 'C': case 'c': return 6;
            case 'A': case 'a': return 7;
            default: return 0;
        }
    }

    /** executes one segment; returns {x,y,lastCX,lastCY,prevCubic,prevQuad} */
    static double[] exec(char cmd, List<Double> ns, GeneralPath path,
                         double x, double y, double lastCX, double lastCY,
                         boolean prevCubic, boolean prevQuad) {
        boolean rel = Character.isLowerCase(cmd);
        double x0 = x, y0 = y;
        switch (Character.toUpperCase(cmd)) {
            case 'M': {
                double nx = ns.get(0) + (rel ? x0 : 0);
                double ny = ns.get(1) + (rel ? y0 : 0);
                path.moveTo(nx, ny);
                x = nx; y = ny;
                break;
            }
            case 'L': {
                double nx = ns.get(0) + (rel ? x0 : 0);
                double ny = ns.get(1) + (rel ? y0 : 0);
                path.lineTo(nx, ny);
                x = nx; y = ny;
                break;
            }
            case 'H': {
                double nx = ns.get(0) + (rel ? x0 : 0);
                path.lineTo(nx, y);
                x = nx;
                break;
            }
            case 'V': {
                double ny = ns.get(0) + (rel ? y0 : 0);
                path.lineTo(x, ny);
                y = ny;
                break;
            }
            case 'C': {
                double x1 = ns.get(0) + (rel ? x0 : 0), y1 = ns.get(1) + (rel ? y0 : 0);
                double x2 = ns.get(2) + (rel ? x0 : 0), y2 = ns.get(3) + (rel ? y0 : 0);
                double nx = ns.get(4) + (rel ? x0 : 0), ny = ns.get(5) + (rel ? y0 : 0);
                path.curveTo(x1, y1, x2, y2, nx, ny);
                lastCX = x2; lastCY = y2;
                x = nx; y = ny;
                prevCubic = true; prevQuad = false;
                break;
            }
            case 'S': {
                double x1, y1;
                if (prevCubic) {
                    x1 = 2 * x0 - lastCX;
                    y1 = 2 * y0 - lastCY;
                } else { x1 = x0; y1 = y0; }
                double x2 = ns.get(0) + (rel ? x0 : 0), y2 = ns.get(1) + (rel ? y0 : 0);
                double nx = ns.get(2) + (rel ? x0 : 0), ny = ns.get(3) + (rel ? y0 : 0);
                path.curveTo(x1, y1, x2, y2, nx, ny);
                lastCX = x2; lastCY = y2;
                x = nx; y = ny;
                prevCubic = true; prevQuad = false;
                break;
            }
            case 'Q': {
                double x1 = ns.get(0) + (rel ? x0 : 0), y1 = ns.get(1) + (rel ? y0 : 0);
                double nx = ns.get(2) + (rel ? x0 : 0), ny = ns.get(3) + (rel ? y0 : 0);
                path.quadTo(x1, y1, nx, ny);
                lastCX = x1; lastCY = y1;
                x = nx; y = ny;
                prevCubic = false; prevQuad = true;
                break;
            }
            case 'T': {
                double x1, y1;
                if (prevQuad) {
                    x1 = 2 * x0 - lastCX;
                    y1 = 2 * y0 - lastCY;
                } else { x1 = x0; y1 = y0; }
                double nx = ns.get(0) + (rel ? x0 : 0), ny = ns.get(1) + (rel ? y0 : 0);
                path.quadTo(x1, y1, nx, ny);
                lastCX = x1; lastCY = y1;
                x = nx; y = ny;
                prevCubic = false; prevQuad = true;
                break;
            }
            case 'A': {
                double rx = ns.get(0), ry = ns.get(1);
                double phi = Math.toRadians(ns.get(2));
                boolean large = ns.get(3) > 0.5;
                boolean sweep = ns.get(4) > 0.5;
                double nx = ns.get(5) + (rel ? x0 : 0), ny = ns.get(6) + (rel ? y0 : 0);
                double[] out = arcToCubics(x0, y0, rx, ry, phi, large, sweep, nx, ny);
                for (int i = 0; i < out.length; i += 6) {
                    path.curveTo(out[i], out[i + 1], out[i + 2], out[i + 3], out[i + 4], out[i + 5]);
                }
                lastCX = out[out.length - 4]; lastCY = out[out.length - 3];
                x = nx; y = ny;
                prevCubic = false; prevQuad = false;
                break;
            }
            default:
                break;
        }
        return new double[]{x, y, lastCX, lastCY, prevCubic ? 1 : 0, prevQuad ? 1 : 0};
    }

    /** SVG endpoint arc -> series of cubic beziers (flattened as float[] sextuplets) */
    static double[] arcToCubics(double x1, double y1, double rx, double ry,
                                double phi, boolean large, boolean sweep,
                                double x2, double y2) {
        if (x1 == x2 && y1 == y2) return new double[0];
        rx = Math.abs(rx); ry = Math.abs(ry);
        if (rx == 0 || ry == 0) {
            return new double[]{x1, y1, x1, y1, x2, y2};
        }
        double cosP = Math.cos(phi), sinP = Math.sin(phi);
        double dx = (x1 - x2) / 2, dy = (y1 - y2) / 2;
        double x1p = cosP * dx + sinP * dy;
        double y1p = -sinP * dx + cosP * dy;

        double lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);
        if (lam > 1) {
            double s = Math.sqrt(lam);
            rx *= s; ry *= s;
        }

        double num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p;
        double den = rx * rx * y1p * y1p + ry * ry * x1p * x1p;
        double coef = (large == sweep) ? -1 : 1;
        double sq = Math.sqrt(Math.max(0, num / den)) * coef;
        double cxp = sq * (rx * y1p) / ry;
        double cyp = sq * -(ry * x1p) / rx;

        double cx = cosP * cxp - sinP * cyp + (x1 + x2) / 2;
        double cy = sinP * cxp + cosP * cyp + (y1 + y2) / 2;

        double ux = (x1p - cxp) / rx, uy = (y1p - cyp) / ry;
        double vx = (-x1p - cxp) / rx, vy = (-y1p - cyp) / ry;
        double theta1 = Math.atan2(uy, ux);
        double dTheta = Math.atan2(uy * vx - ux * vy, ux * vx + uy * vy);
        if (!sweep && dTheta > 0) dTheta -= 2 * Math.PI;
        if (sweep && dTheta < 0) dTheta += 2 * Math.PI;

        int segs = (int) Math.ceil(Math.abs(dTheta) / (Math.PI / 2));
        double seg = dTheta / segs;
        double k = 4.0 / 3.0 * Math.tan(seg / 4);
        List<Double> out = new ArrayList<Double>();
        for (int i = 0; i < segs; i++) {
            double t1 = theta1 + i * seg;
            double t2 = theta1 + (i + 1) * seg;
            double cos1 = Math.cos(t1), sin1 = Math.sin(t1);
            double cos2 = Math.cos(t2), sin2 = Math.sin(t2);
            double e1x = rx * cos1, e1y = ry * sin1;
            double e2x = rx * cos2, e2y = ry * sin2;
            double c1x = e1x - k * ry * sin1, c1y = e1y + k * rx * cos1;
            double c2x = e2x + k * ry * sin2, c2y = e2y - k * rx * cos2;
            out.add(cosP * c1x - sinP * c1y + cx);
            out.add(sinP * c1x + cosP * c1y + cy);
            out.add(cosP * c2x - sinP * c2y + cx);
            out.add(sinP * c2x + cosP * c2y + cy);
            out.add(cosP * e2x - sinP * e2y + cx);
            out.add(sinP * e2x + cosP * e2y + cy);
        }
        double[] arr = new double[out.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
        return arr;
    }
}