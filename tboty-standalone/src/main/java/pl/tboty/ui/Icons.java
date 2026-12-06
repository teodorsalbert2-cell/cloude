package pl.tboty.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Ikony przedmiotów: z paczki tekstur w dane/textury (Pack), a bez niej własny pixel-art 32x32 generowany z id. */
final class Icons {
    static final int N = 32;
    private static final Map<String, BufferedImage[]> CACHE = new ConcurrentHashMap<>();

    private Icons() {
    }

    /** [0] zwykła, [1] z połyskiem enchantu. */
    static BufferedImage get(String id, boolean block, boolean glint) {
        return get(id, block, glint, Pack.Look.NONE);
    }

    private static int packVersion = -1;

    static BufferedImage get(String id, boolean block, boolean glint, Pack.Look look) {
        int v = Pack.version();
        if (v != packVersion) {
            packVersion = v;
            CACHE.clear();
        }
        String key = (id == null ? "?" : id) + (block ? "#b" : "") + look.key();
        BufferedImage[] ic = CACHE.computeIfAbsent(key, k -> {
            BufferedImage fromPack = Pack.icon(id, look);
            return fromPack != null ? withGlint(fromPack) : make(id == null ? "?" : id, block);
        });
        return ic[glint ? 1 : 0];
    }

    // ------------------------------------------------------------------ wzory 16x16 (wypełnienie; obrys dodawany automatycznie)

    private static String[] t(String... rows) {
        String[] r = new String[16];
        for (int i = 0; i < 16; i++) {
            String s = i < rows.length ? rows[i] : "";
            StringBuilder b = new StringBuilder(s);
            while (b.length() < 16) {
                b.append('.');
            }
            r[i] = b.substring(0, 16).replace(' ', '.');
        }
        return r;
    }

    private static final Map<String, String[]> ART = new HashMap<>();

    static {
        ART.put("ingot", t("", "", "", "", "", "......11111111", ".....1111111113", "....22222222233", "...222222222233", "...22222222233", "...3333333333"));
        ART.put("gem", t("", "", ".....111122", "....11w111222", "...1111111222", "...2222222233", "....22222233", ".....222233", "......2233", ".......33"));
        ART.put("dust", t("", "", "", "", "......1112", ".....1w11122", "....111111222", "....111112222", "....222222233", ".....2222333", "......3333"));
        ART.put("apple", t("", "........h", ".......h.11", ".....1h11", "....1w11112", "...111111122", "...111111122", "...111112222", "...222222223", "....22222233", ".....222333", "......3..3"));
        ART.put("bread", t("", "", "", "", "", ".....111111", "...1111w11111", "..111111111122", "..222222222223", "...2222222233", "....33333333"));
        ART.put("meat", t("", "", "", "", ".....1111", "...1111w111", "..11111111122ww", "..2222222222www", "...22222223.ww", "....333333"));
        ART.put("star", t("", ".......1", ".......1", "......121", "......121", ".1111w12221111", "...1222222221", ".....122221", ".....12..21", "....12....21", "....1......1"));
        ART.put("helmet", t("", "", "", ".....111111", "....11w111112", "...11111111122", "...1112222222", "...22......22", "...22......23", "...33......33"));
        ART.put("chestplate", t("", "", "...111....111", "..11w11..11112", "..11111111112", "...1111111112", "...1111111112", "....11111112", "....22222222", "....22222222", "....22222223", "....33333333"));
        ART.put("leggings", t("", "", "....11111111", "....11w11112", "....11111112", "....111..112", "....111..112", "....111..112", "....222..222", "....222..222", "....222..223", "....333..333"));
        ART.put("boots", t("", "", "", "", "", "", "...111....111", "...1w1....111", "...111....111", "...1122...1122", "..22223..22223", "..33333..33333"));
        ART.put("book", t("", "", "...3111111112", "...31w1111112", "...3111111112", "...3111111112", "...3111111112", "...3111111112", "...3111111112", "...3111111112", "...3wwwwwwww2", "...3333333333"));
        ART.put("paper", t("", "", "....11111111", "....1w111111", "....12222221", "....11111111", "....12222221", "....11111111", "....12222221", "....11111111", "....11111111", "....22222222"));
        ART.put("bucket", t("", "", "", "...1111111111", "...1333333331", "...1w11111112", "....11111112", "....11111112", "....12222222", ".....222222", ".....222223", ".....333333"));
        ART.put("potion", t("", "......hh", ".......w", ".......w", "......1w2", ".....11122", "....1w11222", "....11112222", "....22222233", ".....222233", "......3333"));
        ART.put("orb", t("", "", "", ".....1112", "....1w11122", "...111111222", "...111112222", "...112222222", "...222222223", "....2222233", ".....33333"));
    }

    private static String[] toolArt(String kind) {
        char[][] g = new char[16][16];
        for (char[] row : g) {
            Arrays.fill(row, '.');
        }
        switch (kind) {
            case "sword" -> {
                line(g, 2, 13, 4, 11, 'h');
                put(g, 1, 14, '3');
                line(g, 3, 9, 7, 13, '3');
                line(g, 5, 10, 13, 2, '1');
                line(g, 6, 10, 14, 2, '2');
                line(g, 5, 9, 13, 1, '1');
                put(g, 14, 1, '1');
                put(g, 13, 1, 'w');
            }
            case "pickaxe" -> {
                line(g, 2, 13, 10, 5, 'h');
                cells(g, '1', 3, 4, 4, 3, 5, 2, 6, 1, 7, 1, 8, 1, 9, 1, 10, 2, 11, 3, 12, 4, 13, 5, 14, 6, 14, 7);
                cells(g, '2', 4, 4, 5, 3, 6, 2, 7, 2, 8, 2, 9, 2, 10, 3, 11, 4, 12, 5, 13, 6, 13, 7);
                put(g, 14, 8, '3');
                put(g, 3, 5, '3');
            }
            case "axe" -> {
                line(g, 2, 13, 11, 4, 'h');
                cells(g, '1', 8, 0, 9, 0, 7, 1, 8, 1, 9, 1, 10, 1, 6, 2, 7, 2, 8, 2, 9, 2, 10, 2, 11, 2, 6, 3, 7, 3, 8, 3, 9, 3, 10, 3);
                cells(g, '2', 6, 4, 7, 4, 8, 4, 9, 4, 7, 5, 8, 5, 12, 3, 12, 4, 13, 4, 12, 5, 13, 5, 13, 6);
                cells(g, '3', 7, 6, 8, 6, 14, 6, 14, 7);
                put(g, 8, 1, 'w');
            }
            case "shovel" -> {
                line(g, 2, 13, 8, 7, 'h');
                cells(g, '1', 11, 0, 12, 0, 13, 0, 10, 1, 11, 1, 12, 1, 13, 1, 14, 1, 9, 2, 10, 2, 11, 2, 12, 2, 13, 2, 14, 2, 9, 3, 10, 3, 11, 3, 12, 3, 13, 3);
                cells(g, '2', 9, 4, 10, 4, 11, 4, 12, 4, 9, 5, 10, 5, 11, 5, 14, 3, 13, 4);
                cells(g, '3', 9, 6, 10, 6);
                put(g, 11, 1, 'w');
            }
            case "hoe" -> {
                line(g, 2, 13, 11, 4, 'h');
                cells(g, '1', 7, 1, 8, 1, 9, 1, 10, 1, 11, 1, 7, 2, 8, 2, 9, 2, 10, 2, 11, 2, 12, 2);
                cells(g, '2', 11, 3, 12, 3, 13, 3, 12, 4);
                put(g, 13, 4, '3');
            }
            case "stick" -> {
                line(g, 3, 13, 12, 4, 'h');
                line(g, 4, 13, 13, 4, 'H');
            }
            case "bone" -> {
                line(g, 3, 12, 12, 3, '1');
                line(g, 4, 12, 13, 3, '2');
                cells(g, '1', 2, 12, 3, 13, 12, 2, 13, 3);
            }
            case "arrow" -> {
                line(g, 3, 12, 11, 4, 'h');
                cells(g, '2', 12, 3, 13, 2, 12, 2, 11, 2, 13, 3, 13, 4);
                put(g, 13, 2, '1');
                cells(g, 'w', 2, 11, 2, 12, 3, 13, 4, 13, 1, 12, 3, 14);
            }
            case "bow" -> {
                cells(g, 'h', 4, 2, 5, 2, 6, 2, 7, 3, 8, 4, 9, 5, 10, 6, 11, 7, 12, 8, 13, 9, 13, 10, 13, 11, 13, 12);
                line(g, 4, 3, 12, 11, 'w');
                cells(g, 'H', 3, 2, 13, 13);
            }
            default -> {
                return ART.get("orb");
            }
        }
        String[] out = new String[16];
        for (int i = 0; i < 16; i++) {
            out[i] = new String(g[i]);
        }
        return out;
    }

    private static void put(char[][] g, int x, int y, char c) {
        if (x >= 0 && x < 16 && y >= 0 && y < 16) {
            g[y][x] = c;
        }
    }

    private static void line(char[][] g, int x0, int y0, int x1, int y1, char c) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            put(g, Math.round(x0 + (x1 - x0) * (float) i / n), Math.round(y0 + (y1 - y0) * (float) i / n), c);
        }
    }

    private static void cells(char[][] g, char c, int... xy) {
        for (int i = 0; i + 1 < xy.length; i += 2) {
            put(g, xy[i], xy[i + 1], c);
        }
    }

    // ------------------------------------------------------------------ rodzaj i kolor

    private static final List<String> TOOLS = List.of("sword", "pickaxe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots");

    static String kind(String id, boolean block) {
        for (String k : TOOLS) {
            if (id.endsWith("_" + k)) {
                return k;
            }
        }
        if (id.endsWith("_axe")) {
            return "axe";
        }
        if (id.endsWith("_ingot") || id.endsWith("_nugget") || id.equals("brick") || id.equals("nether_brick") || id.contains("scrap")) {
            return "ingot";
        }
        if (Set.of("diamond", "emerald", "lapis_lazuli", "quartz", "amethyst_shard", "prismarine_crystals", "prismarine_shard", "echo_shard").contains(id)) {
            return "gem";
        }
        if (id.endsWith("_dye") || Set.of("ink_sac", "glow_ink_sac", "glowstone_dust", "redstone", "gunpowder", "sugar", "bone_meal", "blaze_powder").contains(id)) {
            return "dust";
        }
        if (id.endsWith("apple")) {
            return "apple";
        }
        if (Set.of("bread", "cookie", "pumpkin_pie", "baked_potato", "potato", "carrot", "golden_carrot", "cake").contains(id)) {
            return "bread";
        }
        if (id.matches(".*(beef|porkchop|chicken|mutton|rabbit$|cod$|salmon$|steak).*")) {
            return "meat";
        }
        if (Set.of("stick", "blaze_rod", "breeze_rod").contains(id)) {
            return "stick";
        }
        if (id.equals("bone")) {
            return "bone";
        }
        if (id.equals("nether_star")) {
            return "star";
        }
        if (id.endsWith("arrow")) {
            return "arrow";
        }
        if (id.equals("bow") || id.equals("crossbow")) {
            return "bow";
        }
        if (id.contains("book")) {
            return "book";
        }
        if (id.equals("paper") || id.contains("map")) {
            return "paper";
        }
        if (id.endsWith("bucket")) {
            return "bucket";
        }
        if (id.contains("potion") || id.endsWith("bottle")) {
            return "potion";
        }
        return block ? "cube" : "orb";
    }

    private static final Object[][] ICOL = {
            {"netherite", 0x4a3f45}, {"diamond", 0x4ee4d8}, {"emerald", 0x2ecc71}, {"gold", 0xf2c230}, {"iron", 0xd0d0d0}, {"copper", 0xc8714a}, {"nether_star", 0xfff6c8},
            {"red", 0xd23b3b}, {"orange", 0xef8a2a}, {"yellow", 0xf3d33a}, {"lime", 0x8bd23a}, {"green", 0x4f9a2f}, {"cyan", 0x2fb3b3}, {"light_blue", 0x6cb6f0}, {"blue", 0x3d5bd6},
            {"purple", 0x8e44c8}, {"magenta", 0xc44fc4}, {"pink", 0xf09ac0}, {"white", 0xeeeeee}, {"light_gray", 0xaaaaaa}, {"gray", 0x666666}, {"black", 0x2a2a2a}, {"brown", 0x7a4f2a},
            {"oak", 0xb08850}, {"spruce", 0x7a5a35}, {"birch", 0xd8c88a}, {"jungle", 0xb07a50}, {"acacia", 0xc06a3a}, {"dark_oak", 0x5a3a1e}, {"mangrove", 0x7a3030}, {"cherry", 0xe8b0b0},
            {"bamboo", 0xc8c050}, {"crimson", 0x8a3050}, {"warped", 0x2a8a7a}, {"planks", 0xb08850}, {"log", 0x8a6a3a}, {"wood", 0x8a6a3a}, {"stick", 0x9a7040}, {"stone", 0x8a8a8a},
            {"cobble", 0x777777}, {"dirt", 0x8a5a3a}, {"grass", 0x5a9a3a}, {"sand", 0xe0d090}, {"glass", 0xbfe3ef}, {"bread", 0xc89040}, {"netherrack", 0x8a3030}, {"crafting", 0xa0703a},
            {"furnace", 0x777777}, {"obsidian", 0x2a1a40}, {"ice", 0x9ac8f0}, {"snow", 0xf4f8ff}, {"water", 0x3d6bd6}, {"lava", 0xef6a1a}, {"wheat", 0xd8c050}, {"seeds", 0x6a9a3a},
            {"pearl", 0x1f6e5f}, {"apple", 0xd23b3b}, {"beef", 0xb04a3a}, {"pork", 0xe89a8a}, {"chicken", 0xe8c8a0}, {"carrot", 0xef8a2a}, {"potato", 0xd0b060}, {"book", 0x8a5a30},
            {"paper", 0xf0f0e0}, {"compass", 0xb0b0b0}, {"clock", 0xf2c230}, {"bow", 0x9a7040}, {"arrow", 0xcfcfcf}, {"shield", 0x9a7040}, {"torch", 0xf2c230}, {"coal", 0x2a2a2a},
            {"redstone", 0xc81e1e}, {"lapis", 0x2a4ad0}, {"quartz", 0xeee8de}, {"ender", 0x1f6e5f}, {"slime", 0x7ad05a}, {"bone", 0xe8e4d0}, {"string", 0xeeeeee}, {"leather", 0x9a5a30},
            {"chest", 0xa87a3a}, {"barrel", 0x8a6a3a}, {"bed", 0xd23b3b}, {"tnt", 0xd23b3b}, {"concrete", 0x999999}, {"wool", 0xeeeeee}, {"dye", 0x999999}};

    private static int itemColor(String id) {
        for (Object[] e : ICOL) {
            if (id.contains((String) e[0])) {
                return (Integer) e[1];
            }
        }
        int h = 0;
        for (char c : id.toCharArray()) {
            h = h * 31 + c;
        }
        return 0x505050 + ((h & 0x7f) << 16) + (((h >> 7) & 0x7f) << 8) + ((h >> 14) & 0x7f);
    }

    private static final String[][] MATS = {{"wooden", "b08850"}, {"stone_", "8a8a8a"}, {"chainmail", "a8a8a8"}, {"golden", "f2c230"}, {"leather", "9a5a30"}, {"turtle", "4f9a2f"}};
    private static final Set<String> MAT_KINDS = Set.of("sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots", "ingot");

    private static int baseColor(String id, String kind) {
        if (MAT_KINDS.contains(kind)) {
            for (String[] m : MATS) {
                if (id.startsWith(m[0])) {
                    return Integer.parseInt(m[1], 16);
                }
            }
        }
        if (id.equals("bread")) {
            return 0xc89040;
        }
        if (kind.equals("book")) {
            return 0x8a3a2a;
        }
        if (id.equals("water_bucket")) {
            return 0x3d6bd6;
        }
        if (id.equals("lava_bucket")) {
            return 0xef6a1a;
        }
        if (kind.equals("bucket")) {
            return 0xc8c8c8;
        }
        if (kind.equals("potion")) {
            return id.equals("glass_bottle") ? 0xbfe3ef : 0xc44fc4;
        }
        if (kind.equals("paper")) {
            return 0xeeeee0;
        }
        if (id.equals("nether_star")) {
            return 0xf4f4ff;
        }
        return itemColor(id);
    }

    // ------------------------------------------------------------------ kolory

    static int mix(int a, int b, double t) {
        int o = 0;
        for (int s : new int[]{24, 16, 8, 0}) {
            int x = (a >>> s) & 255;
            int y = (b >>> s) & 255;
            o |= ((int) (x + (y - x) * t) & 255) << s;
        }
        return o;
    }

    private static int shade(int c, double t) {
        return t >= 0 ? mix(0xff000000 | c, 0xffffffff, t) : mix(0xff000000 | c, 0xff000000, -t);
    }

    private static final class Rnd {
        private int x;

        Rnd(int seed) {
            this.x = seed == 0 ? 1 : seed;
        }

        double next() {
            this.x ^= this.x << 13;
            this.x ^= this.x >>> 17;
            this.x ^= this.x << 5;
            return (Integer.toUnsignedLong(this.x) % 1000) / 1000.0;
        }
    }

    private static int hash(String s) {
        int h = 0x811c9dc5;
        for (int i = 0; i < s.length(); i++) {
            h = (h ^ s.charAt(i)) * 16777619;
        }
        return h;
    }

    private static String[] scale2x(String[] art) {
        int n = art.length;
        char[][] o = new char[n * 2][n * 2];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                char p = at(art, x, y), a = at(art, x, y - 1), b = at(art, x + 1, y), c = at(art, x - 1, y), d = at(art, x, y + 1);
                o[2 * y][2 * x] = c == a && c != d && a != b ? a : p;
                o[2 * y][2 * x + 1] = a == b && a != c && b != d ? b : p;
                o[2 * y + 1][2 * x] = d == c && d != b && c != a ? c : p;
                o[2 * y + 1][2 * x + 1] = b == d && b != a && d != c ? d : p;
            }
        }
        String[] r = new String[n * 2];
        for (int i = 0; i < n * 2; i++) {
            r[i] = new String(o[i]);
        }
        return r;
    }

    private static char at(String[] a, int x, int y) {
        return x < 0 || y < 0 || y >= a.length || x >= a[y].length() ? '.' : a[y].charAt(x);
    }

    private static boolean inPoly(double x, double y, double[][] p) {
        boolean c = false;
        for (int i = 0, j = p.length - 1; i < p.length; j = i++) {
            double a = p[i][0], b = p[i][1], e = p[j][0], f = p[j][1];
            if ((b > y) != (f > y) && x < (e - a) * (y - b) / (f - b) + a) {
                c = !c;
            }
        }
        return c;
    }

    private static double[][] sc(double[][] p) {
        double k = N / 16.0;
        double[][] r = new double[p.length][];
        for (int i = 0; i < p.length; i++) {
            r[i] = new double[]{p[i][0] * k, p[i][1] * k};
        }
        return r;
    }

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    // ------------------------------------------------------------------ generowanie

    private static BufferedImage[] make(String id, boolean block) {
        String kind = kind(id, block);
        int base = baseColor(id, kind);
        Rnd r = new Rnd(hash(id));
        int[][] px = new int[N][N];
        if (kind.equals("cube")) {
            boolean ore = id.endsWith("_ore"), glass = id.contains("glass");
            boolean noisy = id.matches(".*(stone|cobble|dirt|gravel|sand|ore|netherrack|deepslate|andesite|diorite|granite|wool|leaves|grass|moss|tuff|basalt).*");
            boolean log = id.matches(".*(_log|_wood|_stem)$");
            int body = ore ? (id.startsWith("deepslate") ? 0x4a4a50 : 0x8a8a8a) : id.equals("grass_block") ? 0x8a5a3a : base;
            int top = id.equals("grass_block") ? 0x5a9a3a : log ? mix(0xff000000 | base, 0xffffffff, .25) & 0xffffff : body;
            double[][] tp = sc(new double[][]{{8, .3}, {15.7, 4.2}, {8, 8}, {.3, 4.2}});
            double[][] lf = sc(new double[][]{{.3, 4.2}, {8, 8}, {8, 15.7}, {.3, 11.8}});
            double[][] rt = sc(new double[][]{{8, 8}, {15.7, 4.2}, {15.7, 11.8}, {8, 15.7}});
            int[][] face = new int[N][N];
            double[][] coarse = new double[N / 2][N / 2];
            boolean[][] spots = new boolean[N / 2][N / 2];
            for (int y = 0; y < N / 2; y++) {
                for (int x = 0; x < N / 2; x++) {
                    coarse[y][x] = r.next() - .5;
                }
            }
            for (int y = 0; y < N / 2; y++) {
                for (int x = 0; x < N / 2; x++) {
                    spots[y][x] = r.next() < .14;
                }
            }
            for (int y = 0; y < N; y++) {
                for (int x = 0; x < N; x++) {
                    double cx = x + .5, cy = y + .5, t;
                    int c, f;
                    if (inPoly(cx, cy, tp)) {
                        c = top;
                        t = .18;
                        f = 1;
                    } else if (inPoly(cx, cy, lf)) {
                        c = body;
                        t = -.08;
                        f = 2;
                    } else if (inPoly(cx, cy, rt)) {
                        c = body;
                        t = -.32;
                        f = 3;
                    } else {
                        continue;
                    }
                    double v = t + (noisy ? coarse[y >> 1][x >> 1] * .24 + (r.next() - .5) * .08 : (r.next() - .5) * .05);
                    if (id.contains("planks") && f != 1 && (y + (f == 3 ? 0 : Math.round(x / 2f))) % 8 == 0) {
                        v -= .14;
                    }
                    if (id.contains("planks") && f == 1 && (x + y) % 8 == 0) {
                        v -= .1;
                    }
                    if (log && f != 1 && x % 5 == 1) {
                        v -= .16;
                    }
                    if (log && f == 1 && Math.round(Math.hypot((cx - 16) / 2, cy - 8.2)) % 3 == 0) {
                        v -= .12;
                    }
                    int col = shade(c, v);
                    if (ore && spots[y >> 1][x >> 1]) {
                        col = shade(base, t + .08 + (r.next() - .5) * .15);
                    }
                    px[y][x] = col;
                    face[y][x] = f;
                }
            }
            for (int y = 0; y < N; y++) {
                for (int x = 0; x < N; x++) {
                    int f = face[y][x];
                    if (f == 0) {
                        continue;
                    }
                    boolean seam = false, edge = false;
                    for (int[] d : DIRS) {
                        int xx = x + d[0], yy = y + d[1];
                        if (xx < 0 || yy < 0 || xx >= N || yy >= N || face[yy][xx] == 0) {
                            edge = true;
                        } else if (face[yy][xx] != f) {
                            seam = true;
                        }
                    }
                    if (glass) {
                        px[y][x] = seam || edge ? shade(0xe6f7fb, f == 1 ? .2 : f == 3 ? -.25 : 0) : (f == 1 ? 0x70d8f0f8 : 0x58b8dce8);
                        if (!seam && !edge && (x + y) % 13 == 0 && f != 3) {
                            px[y][x] = 0xa0ffffff;
                        }
                    } else if (seam) {
                        px[y][x] = mix(px[y][x], 0xff000000, .12);
                    }
                }
            }
        } else {
            String[] a = ART.containsKey(kind) ? ART.get(kind) : toolArt(kind);
            String[] art = scale2x(a);
            Map<Character, Integer> pal = new HashMap<>();
            pal.put('1', shade(base, .22));
            pal.put('2', shade(base, -.05));
            pal.put('3', shade(base, -.35));
            pal.put('w', kind.equals("paper") || kind.equals("book") ? 0xfff4f0e0 : shade(base, .6));
            pal.put('h', 0xff8a5a2b);
            pal.put('H', 0xff5a3a1a);
            for (int y = 0; y < N; y++) {
                for (int x = 0; x < N; x++) {
                    char ch = art[y].charAt(x);
                    Integer c = pal.get(ch);
                    if (c == null) {
                        continue;
                    }
                    int v = c;
                    if (!filled(art, x - 1, y) || !filled(art, x, y - 1)) {
                        v = mix(v, 0xffffffff, .16);
                    } else if (!filled(art, x + 1, y) || !filled(art, x, y + 1)) {
                        v = mix(v, 0xff000000, .2);
                    } else {
                        v = mix(v, r.next() < .5 ? 0xffffffff : 0xff000000, r.next() * .06);
                    }
                    px[y][x] = v;
                }
            }
            int out = shade(base, -.7), hout = 0xff3a2612;
            for (int y = 0; y < N; y++) {
                for (int x = 0; x < N; x++) {
                    if (filled(art, x, y)) {
                        continue;
                    }
                    boolean any = false, allHandle = true;
                    for (int[] d : DIRS) {
                        if (filled(art, x + d[0], y + d[1])) {
                            any = true;
                            char c = art[y + d[1]].charAt(x + d[0]);
                            allHandle &= c == 'h' || c == 'H';
                        }
                    }
                    if (any) {
                        px[y][x] = allHandle ? hout : out;
                    }
                }
            }
            for (int y = N - 1; y > 0; y--) {
                for (int x = N - 1; x > 0; x--) {
                    int p = px[y - 1][x - 1];
                    if (px[y][x] == 0 && (p == out || p == hout)) {
                        px[y][x] = 0x50000000;
                    }
                }
            }
        }
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                img.setRGB(x, y, px[y][x]);
            }
        }
        return withGlint(img);
    }

    private static BufferedImage[] withGlint(BufferedImage img) {
        BufferedImage gl = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = gl.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.setComposite(AlphaComposite.SrcAtop);
        g.setPaint(new GradientPaint(0, 0, new Color(170, 90, 255, 90), N, N, new Color(210, 150, 255, 140), true));
        g.fillRect(0, 0, N, N);
        g.dispose();
        return new BufferedImage[]{img, gl};
    }

    private static boolean filled(String[] art, int x, int y) {
        return x >= 0 && x < N && y >= 0 && y < N && art[y].charAt(x) != '.';
    }
}
