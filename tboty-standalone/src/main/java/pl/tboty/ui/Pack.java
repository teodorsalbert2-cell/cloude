package pl.tboty.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import pl.tboty.Paths;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Ikony z paczki tekstur (resource pack 1.21.4) wrzuconej przez użytkownika do dane/textury
 * (plik .zip albo rozpakowany folder). Przedmioty płaskie: warstwy layer0..; bloki: rzut izometryczny
 * elementów modelu jak w ekwipunku. Gdy paczki nie ma albo przedmiot jest nietypowy - null (Icons rysuje własny).
 */
final class Pack {
    private static final int R = 64; // renderujemy 2x i zmniejszamy do Icons.N
    private static final List<Src> SRCS = new ArrayList<>();
    private static final Map<String, BufferedImage> TEX = new HashMap<>();
    private static String sig;
    private static long checked;
    private static volatile int version;

    private Pack() {
    }

    interface Src {
        byte[] read(String path) throws IOException;

        default void close() {
        }
    }

    /** Zmienia się, gdy doszła/zmieniła się paczka (np. bot pobrał paczkę serwera) - Icons czyści wtedy cache. */
    static int version() {
        refresh();
        return version;
    }

    private static List<Path> list(Path dir) {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(f -> !f.getFileName().toString().endsWith(".part")).forEach(out::add);
        } catch (IOException ignored) {
        }
        return out;
    }

    /** Kolejność: paczki z serwera (najnowsza pierwsza), potem paczki użytkownika z dane/textury. */
    private static synchronized void refresh() {
        long now = System.currentTimeMillis();
        if (now - checked < 2000 && sig != null) {
            return;
        }
        checked = now;
        Path user = Paths.file("textury"), server = Paths.data().resolve("downloads");
        try {
            Files.createDirectories(user);
        } catch (IOException ignored) {
        }
        List<Path> srv = list(server), usr = list(user);
        srv.removeIf(f -> !f.toString().toLowerCase().endsWith(".zip"));
        srv.sort((x, y) -> Long.compare(mtime(y), mtime(x)));
        usr.sort(null);
        usr.add(0, user);
        StringBuilder sb = new StringBuilder();
        for (Path f : srv) {
            sb.append(f).append(mtime(f)).append('|');
        }
        for (Path f : usr) {
            sb.append(f).append(mtime(f)).append('|');
        }
        if (sb.toString().equals(sig)) {
            return;
        }
        sig = sb.toString();
        SRCS.forEach(Src::close);
        SRCS.clear();
        TEX.clear();
        List<Path> all = new ArrayList<>(srv);
        all.addAll(usr);
        for (Path f : all) {
            try {
                Src s = open(f);
                if (s != null) {
                    SRCS.add(s);
                    System.out.println("TBoty - tekstury z: " + f);
                }
            } catch (Exception e) {
                System.out.println("TBoty - nie da się odczytać paczki " + f + ": " + e);
            }
        }
        version++;
    }

    private static long mtime(Path f) {
        try {
            return Files.getLastModifiedTime(f).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private static byte[] read(String path) {
        for (Src s : SRCS) {
            try {
                byte[] b = s.read(path);
                if (b != null) {
                    return b;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static Src open(Path p) throws IOException {
        if (Files.isDirectory(p)) {
            if (Files.isDirectory(p.resolve("assets/minecraft"))) {
                Path base = p;
                return path -> {
                    Path f = base.resolve(path);
                    return Files.isRegularFile(f) ? Files.readAllBytes(f) : null;
                };
            }
            if (!p.equals(Paths.file("textury"))) {
                return null;
            }
            try (Stream<Path> s = Files.list(p)) {
                for (Path sub : s.filter(Files::isDirectory).sorted().toList()) {
                    if (Files.isDirectory(sub.resolve("assets/minecraft"))) {
                        return open(sub);
                    }
                }
            }
            return null;
        }
        if (!p.toString().toLowerCase().endsWith(".zip")) {
            return null;
        }
        ZipFile zip = new ZipFile(p.toFile(), StandardCharsets.UTF_8);
        String prefix = null;
        var en = zip.entries();
        while (en.hasMoreElements()) {
            String n = en.nextElement().getName();
            int i = n.indexOf("assets/minecraft/");
            if (i >= 0 && (i == 0 || n.charAt(i - 1) == '/') && n.indexOf('/') >= i - 1) {
                prefix = n.substring(0, i);
                if (prefix.chars().filter(c -> c == '/').count() <= 1) {
                    break;
                }
            }
        }
        if (prefix == null) {
            zip.close();
            return null;
        }
        String pre = prefix;
        return new Src() {
            public byte[] read(String path) throws IOException {
                synchronized (zip) {
                    ZipEntry e = zip.getEntry(pre + path);
                    if (e == null) {
                        return null;
                    }
                    try (var in = zip.getInputStream(e)) {
                        return in.readAllBytes();
                    }
                }
            }

            public void close() {
                try {
                    zip.close();
                } catch (IOException ignored) {
                }
            }
        };
    }

    // ------------------------------------------------------------------ odczyt

    /** "ns:ścieżka" -> "ns/ścieżka" (bez ns = minecraft). */
    private static String loc(String ref) {
        if (ref == null) {
            return null;
        }
        int i = ref.indexOf(':');
        String ns = i < 0 ? "minecraft" : ref.substring(0, i), path = i < 0 ? ref : ref.substring(i + 1);
        if (!ns.matches("[a-z0-9_.-]+") || !path.matches("[a-z0-9_./-]+") || path.contains("..")) {
            return null;
        }
        return ns + "/" + path;
    }

    /** assets/ns/<folder>/ścieżka<ext> */
    private static String asset(String l, String folder, String ext) {
        int i = l.indexOf('/');
        return "assets/" + l.substring(0, i) + "/" + folder + "/" + l.substring(i + 1) + ext;
    }

    private static JsonObject json(String path) {
        try {
            byte[] b = read(path);
            return b == null ? null : JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }

    private static BufferedImage tex(String ref) {
        String l = loc(ref);
        if (l == null) {
            return null;
        }
        return TEX.computeIfAbsent(l, k -> {
            try {
                byte[] b = read(asset(k, "textures", ".png"));
                if (b == null) {
                    return null;
                }
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(b));
                if (img == null) {
                    return null;
                }
                int w = img.getWidth();
                BufferedImage out = new BufferedImage(w, Math.min(w, img.getHeight()), BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = out.createGraphics();
                g.drawImage(img, 0, 0, null); // animowane: pierwsza klatka
                g.dispose();
                return out;
            } catch (Exception e) {
                return null;
            }
        });
    }

    // ------------------------------------------------------------------ model

    private static final class Model {
        final Map<String, String> textures = new HashMap<>();
        JsonArray elements;
        boolean generated;
        boolean any;
    }

    private static Model model(String ref) {
        Model m = new Model();
        String cur = ref;
        for (int depth = 0; cur != null && depth < 16; depth++) {
            String l = loc(cur);
            if (l == null) {
                break;
            }
            if (l.equals("minecraft/builtin/generated") || l.equals("minecraft/item/generated")) {
                m.generated = true;
            }
            JsonObject o = json(asset(l, "models", ".json"));
            if (o == null) {
                break;
            }
            m.any = true;
            if (o.has("textures")) {
                for (var e : o.getAsJsonObject("textures").entrySet()) {
                    m.textures.putIfAbsent(e.getKey(), e.getValue().getAsString());
                }
            }
            if (m.elements == null && o.has("elements")) {
                m.elements = o.getAsJsonArray("elements");
            }
            cur = o.has("parent") ? o.get("parent").getAsString() : null;
        }
        return m;
    }

    private static String resolve(Model m, String t) {
        for (int i = 0; t != null && t.startsWith("#") && i < 10; i++) {
            t = m.textures.get(t.substring(1));
        }
        return t;
    }

    /** Wygląd przedmiotu: item_model i custom_model_data (pusty = domyślny). */
    record Look(String model, List<Float> floats, List<Boolean> flags, List<String> strings, List<Integer> colors) {
        static final Look NONE = new Look(null, List.of(), List.of(), List.of(), List.of());

        String key() {
            return this == NONE ? "" : model + floats + flags + strings + colors;
        }
    }

    private static int index(JsonObject o) {
        return o.has("index") ? o.get("index").getAsInt() : 0;
    }

    private static String prop(JsonObject o) {
        return o.has("property") ? o.get("property").getAsString().replace("minecraft:", "") : "";
    }

    /** Model z definicji items/<id>.json: custom_model_data jak w grze, reszta warunków - gałąź domyślna. */
    private static JsonObject pick(JsonElement el, Look lk, int depth) {
        if (el == null || !el.isJsonObject() || depth > 16) {
            return null;
        }
        JsonObject o = el.getAsJsonObject();
        String type = o.has("type") ? o.get("type").getAsString().replace("minecraft:", "") : "";
        boolean cmd = prop(o).equals("custom_model_data");
        switch (type) {
            case "model":
            case "special":
                return o;
            case "condition": {
                if (cmd) {
                    int i = index(o);
                    boolean v = i < lk.flags().size() && Boolean.TRUE.equals(lk.flags().get(i));
                    return pick(o.get(v ? "on_true" : "on_false"), lk, depth + 1);
                }
                JsonObject r = pick(o.get("on_false"), lk, depth + 1);
                return r != null ? r : pick(o.get("on_true"), lk, depth + 1);
            }
            case "select": {
                if (cmd && o.has("cases")) {
                    int i = index(o);
                    String v = i < lk.strings().size() ? lk.strings().get(i) : null;
                    if (v != null) {
                        for (JsonElement c : o.getAsJsonArray("cases")) {
                            JsonElement w = c.getAsJsonObject().get("when");
                            boolean hit = w.isJsonArray() ? w.getAsJsonArray().contains(new com.google.gson.JsonPrimitive(v)) : v.equals(w.getAsString());
                            if (hit) {
                                return pick(c.getAsJsonObject().get("model"), lk, depth + 1);
                            }
                        }
                    }
                    return pick(o.get("fallback"), lk, depth + 1);
                }
                JsonObject r = pick(o.get("fallback"), lk, depth + 1);
                if (r == null && o.has("cases")) {
                    for (JsonElement c : o.getAsJsonArray("cases")) {
                        if ((r = pick(c.getAsJsonObject().get("model"), lk, depth + 1)) != null) {
                            break;
                        }
                    }
                }
                return r;
            }
            case "range_dispatch": {
                JsonArray en = o.has("entries") ? o.getAsJsonArray("entries") : new JsonArray();
                if (cmd) {
                    int i = index(o);
                    double scale = o.has("scale") ? o.get("scale").getAsDouble() : 1;
                    double v = (i < lk.floats().size() ? lk.floats().get(i) : 0) * scale;
                    JsonElement best = null;
                    double bt = Double.NEGATIVE_INFINITY;
                    for (JsonElement c : en) {
                        double t = c.getAsJsonObject().get("threshold").getAsDouble();
                        if (t <= v && t >= bt) {
                            bt = t;
                            best = c.getAsJsonObject().get("model");
                        }
                    }
                    return pick(best != null ? best : o.get("fallback"), lk, depth + 1);
                }
                JsonObject r = null;
                for (JsonElement c : en) {
                    if ((r = pick(c.getAsJsonObject().get("model"), lk, depth + 1)) != null) {
                        break;
                    }
                }
                return r != null ? r : pick(o.get("fallback"), lk, depth + 1);
            }
            case "composite":
                if (o.has("models")) {
                    for (JsonElement c : o.getAsJsonArray("models")) {
                        JsonObject r = pick(c, lk, depth + 1);
                        if (r != null) {
                            return r;
                        }
                    }
                }
                return null;
            default:
                return pick(o.get("fallback"), lk, depth + 1);
        }
    }

    private static int[] tints(JsonObject node, Look lk) {
        if (node == null || !node.has("tints")) {
            return new int[0];
        }
        JsonArray a = node.getAsJsonArray("tints");
        int[] t = new int[a.size()];
        for (int i = 0; i < t.length; i++) {
            JsonObject o = a.get(i).getAsJsonObject();
            String type = o.has("type") ? o.get("type").getAsString().replace("minecraft:", "") : "";
            int ci = index(o);
            if (type.equals("custom_model_data") && ci < lk.colors().size()) {
                t[i] = 0xff000000 | lk.colors().get(ci);
            } else if (o.has("value")) {
                t[i] = o.get("value").getAsInt();
            } else if (o.has("default")) {
                t[i] = o.get("default").getAsInt();
            } else if (type.equals("grass")) {
                t[i] = 0xff7cbd6b;
            } else if (type.equals("foliage")) {
                t[i] = 0xff59ae30;
            } else {
                t[i] = -1;
            }
        }
        return t;
    }

    // ------------------------------------------------------------------ rysowanie

    /** Ikona N x N z paczki albo null. */
    static synchronized BufferedImage icon(String id, Look lk) {
        refresh();
        if (SRCS.isEmpty() || id == null) {
            return null;
        }
        try {
            String l = loc(lk.model() != null ? lk.model() : "minecraft:" + id);
            JsonObject def = l == null ? null : json(asset(l, "items", ".json"));
            JsonObject node = def == null ? null : pick(def.get("model"), lk, 0);
            if (node == null) {
                return null;
            }
            if (node.get("type").getAsString().endsWith("special")) {
                JsonObject sm = node.getAsJsonObject("model");
                String type = sm == null || !sm.has("type") ? "" : sm.get("type").getAsString().replace("minecraft:", "");
                if (type.equals("chest") && sm.has("texture")) {
                    BufferedImage big = chest(sm.get("texture").getAsString());
                    return big == null ? null : down(big);
                }
                return null; // tarcze, głowy, łóżka, banery... - własny pixel-art
            }
            String ref = node.get("model").getAsString();
            Model m = model(ref);
            if (!m.any) {
                return null;
            }
            int[] tints = tints(node, lk);
            BufferedImage big;
            if (m.textures.containsKey("layer0") && (m.generated || m.elements == null)) {
                big = flat(m, tints);
            } else if (m.elements != null) {
                big = blocks(m, m.elements, tints);
            } else if (m.textures.containsKey("particle")) {
                big = cube(m, resolve(m, "#particle"));
            } else {
                return null;
            }
            return big == null ? null : down(big);
        } catch (Exception e) {
            return null;
        }
    }

    private static BufferedImage flat(Model m, int[] tints) {
        BufferedImage out = new BufferedImage(R, R, BufferedImage.TYPE_INT_ARGB);
        boolean drew = false;
        for (int i = 0; i < 8; i++) {
            String t = resolve(m, m.textures.get("layer" + i));
            if (t == null) {
                if (i == 0) {
                    return null;
                }
                break;
            }
            BufferedImage img = tex(t);
            if (img == null) {
                continue;
            }
            img = tint(img, i < tints.length ? tints[i] : -1, 1);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(img, 0, 0, R, R, null);
            g.dispose();
            drew = true;
        }
        return drew ? out : null;
    }

    private static BufferedImage tint(BufferedImage img, int argb, double shade) {
        if (argb == -1 && shade == 1) {
            return img;
        }
        int tr = argb == -1 ? 255 : (argb >> 16) & 255, tg = argb == -1 ? 255 : (argb >> 8) & 255, tb = argb == -1 ? 255 : argb & 255;
        BufferedImage o = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int p = img.getRGB(x, y);
                int r = (int) (((p >> 16) & 255) * tr / 255 * shade);
                int gg = (int) (((p >> 8) & 255) * tg / 255 * shade);
                int b = (int) ((p & 255) * tb / 255 * shade);
                o.setRGB(x, y, (p & 0xff000000) | r << 16 | gg << 8 | b);
            }
        }
        return o;
    }

    /** Skrzynia z tekstury encji (64x64, odwrócona jak w grze). */
    private static BufferedImage chest(String name) {
        String l = loc(name);
        if (l == null) {
            return null;
        }
        String t = l.substring(0, l.indexOf('/')) + ":entity/chest/" + l.substring(l.indexOf('/') + 1);
        if (tex(t) == null) {
            return null;
        }
        String js = "[" + box(1, 0, 1, 15, 10, 15, t, null, new int[]{42, 43, 56, 33}, new int[]{28, 43, 42, 33}) + ","
                + box(1, 9, 1, 15, 14, 15, t, new int[]{28, 14, 42, 0}, new int[]{42, 19, 56, 14}, new int[]{28, 19, 42, 14}) + ","
                + box(7, 7, 0, 9, 11, 1, t, new int[]{3, 0, 5, 1}, new int[]{4, 5, 6, 1}, new int[]{3, 5, 4, 1}) + "]";
        return blocks(new Model(), JsonParser.parseString(js).getAsJsonArray(), new int[0]);
    }

    private static String box(int x0, int y0, int z0, int x1, int y1, int z1, String t, int[] up, int[] north, int[] west) {
        StringBuilder b = new StringBuilder("{\"from\":[" + x0 + "," + y0 + "," + z0 + "],\"to\":[" + x1 + "," + y1 + "," + z1 + "],\"faces\":{");
        String[] n = {"up", "north", "west"};
        int[][] u = {up, north, west};
        boolean first = true;
        for (int i = 0; i < 3; i++) {
            if (u[i] == null) {
                continue;
            }
            b.append(first ? "" : ",").append('"').append(n[i]).append("\":{\"texture\":\"").append(t).append("\",\"uv\":[")
                    .append(u[i][0] / 4.0).append(',').append(u[i][1] / 4.0).append(',').append(u[i][2] / 4.0).append(',').append(u[i][3] / 4.0).append("]}");
            first = false;
        }
        return b.append("}}").toString();
    }

    private static BufferedImage cube(Model m, String texture) {
        if (texture == null) {
            return null;
        }
        JsonObject el = JsonParser.parseString("{\"from\":[0,0,0],\"to\":[16,16,16],\"faces\":{"
                + "\"up\":{\"texture\":\"" + texture + "\"},\"north\":{\"texture\":\"" + texture + "\"},"
                + "\"west\":{\"texture\":\"" + texture + "\"}}}").getAsJsonObject();
        JsonArray a = new JsonArray();
        a.add(el);
        return blocks(m, a, new int[0]);
    }

    // rzut: patrzymy od strony -x, +y, -z (widać górę, północ po lewej, zachód po prawej)
    private static final double CX = Math.sqrt(.5), CY = Math.cos(Math.toRadians(30)), CD = Math.sqrt(.5) * Math.sin(Math.toRadians(30));

    private static Point2D.Double prj(double x, double y, double z) {
        return new Point2D.Double((z - x) * CX, -y * CY - (x + z) * CD);
    }

    private static BufferedImage blocks(Model m, JsonArray elements, int[] tints) {
        // dopasowanie pełnego bloku 16^3 do obrazka
        double minX = prj(16, 0, 0).x, maxX = prj(0, 0, 16).x, minY = prj(16, 16, 16).y, maxY = prj(0, 0, 0).y;
        double s = (R - 4) / Math.max(maxX - minX, maxY - minY);
        double ox = R / 2.0 - (minX + maxX) / 2 * s, oy = R / 2.0 - (minY + maxY) / 2 * s;
        List<double[]> order = new ArrayList<>();
        for (int i = 0; i < elements.size(); i++) {
            JsonObject e = elements.get(i).getAsJsonObject();
            double[] f = arr(e.getAsJsonArray("from")), t = arr(e.getAsJsonArray("to"));
            order.add(new double[]{(f[0] + t[0]) / 2 + (f[2] + t[2]) / 2 - (f[1] + t[1]) / 2, i});
        }
        order.sort((a, b) -> Double.compare(b[0], a[0]));
        BufferedImage out = new BufferedImage(R, R, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        boolean drew = false;
        for (double[] o : order) {
            JsonObject e = elements.get((int) o[1]).getAsJsonObject();
            double[] f = arr(e.getAsJsonArray("from")), t = arr(e.getAsJsonArray("to"));
            JsonObject faces = e.getAsJsonObject("faces");
            if (faces == null) {
                continue;
            }
            for (String side : new String[]{"west", "north", "up"}) {
                if (!faces.has(side)) {
                    continue;
                }
                JsonObject face = faces.getAsJsonObject(side);
                String tr = resolve(m, face.has("texture") ? face.get("texture").getAsString() : null);
                BufferedImage img = tr == null ? null : tex(tr);
                if (img == null) {
                    continue;
                }
                int ti = face.has("tintindex") ? face.get("tintindex").getAsInt() : -1;
                int tc = ti >= 0 && ti < tints.length ? tints[ti] : ti >= 0 && tints.length == 0 ? -1 : -1;
                double shade = side.equals("up") ? 1 : side.equals("north") ? .8 : .62;
                img = tint(img, tc, shade);
                double[][] c; // narożnik uv(0,0), kierunek u, kierunek v
                double[] uv;
                double x0 = f[0], y0 = f[1], z0 = f[2], x1 = t[0], y1 = t[1], z1 = t[2];
                switch (side) {
                    case "up" -> {
                        c = new double[][]{{x0, y1, z0}, {x1, y1, z0}, {x0, y1, z1}};
                        uv = new double[]{x0, z0, x1, z1};
                    }
                    case "north" -> {
                        c = new double[][]{{x1, y1, z0}, {x0, y1, z0}, {x1, y0, z0}};
                        uv = new double[]{16 - x1, 16 - y1, 16 - x0, 16 - y0};
                    }
                    default -> {
                        c = new double[][]{{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z0}};
                        uv = new double[]{z0, 16 - y1, z1, 16 - y0};
                    }
                }
                if (face.has("uv")) {
                    uv = arr(face.getAsJsonArray("uv"));
                }
                Point2D.Double p0 = sp(prj(c[0][0], c[0][1], c[0][2]), s, ox, oy);
                Point2D.Double pu = sp(prj(c[1][0], c[1][1], c[1][2]), s, ox, oy);
                Point2D.Double pv = sp(prj(c[2][0], c[2][1], c[2][2]), s, ox, oy);
                double du = uv[2] - uv[0], dv = uv[3] - uv[1];
                if (Math.abs(du) < 1e-6 || Math.abs(dv) < 1e-6) {
                    continue;
                }
                double kx = 16.0 / img.getWidth(), ky = 16.0 / img.getHeight();
                // tekstura (px,py) -> u=px*kx, v=py*ky -> ekran
                double ax = (pu.x - p0.x) / du, ay = (pu.y - p0.y) / du, bx = (pv.x - p0.x) / dv, by = (pv.y - p0.y) / dv;
                AffineTransform at = new AffineTransform(ax * kx, ay * kx, bx * ky, by * ky,
                        p0.x - ax * uv[0] - bx * uv[1], p0.y - ay * uv[0] - by * uv[1]);
                Path2D.Double clip = new Path2D.Double();
                clip.moveTo(p0.x, p0.y);
                clip.lineTo(pu.x, pu.y);
                clip.lineTo(pu.x + pv.x - p0.x, pu.y + pv.y - p0.y);
                clip.lineTo(pv.x, pv.y);
                clip.closePath();
                g.setClip(clip);
                g.drawImage(img, at, null);
                g.setClip(null);
                drew = true;
            }
        }
        g.dispose();
        return drew ? out : null;
    }

    private static Point2D.Double sp(Point2D.Double p, double s, double ox, double oy) {
        return new Point2D.Double(ox + p.x * s, oy + p.y * s);
    }

    private static double[] arr(JsonArray a) {
        double[] d = new double[a.size()];
        for (int i = 0; i < d.length; i++) {
            d[i] = a.get(i).getAsDouble();
        }
        return d;
    }

    private static BufferedImage down(BufferedImage big) {
        int n = Icons.N;
        BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.drawImage(big.getScaledInstance(n, n, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        g.dispose();
        return out;
    }
}
