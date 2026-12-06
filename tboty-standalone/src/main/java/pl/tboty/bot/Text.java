package pl.tboty.bot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.KeybindComponent;
import net.kyori.adventure.text.ScoreComponent;
import net.kyori.adventure.text.SelectorComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;

/** Zamiana komponentów tekstu na zwykły tekst (jak Component.getString() w grze), z tłumaczeniami MC. */
public final class Text {
    private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");
    private static final Pattern CODES = Pattern.compile("(?i)§[0-9A-FK-OR]");
    private static volatile Map<String, String> base;
    public static String language = "pl_pl";

    private Text() {
    }

    public static Map<String, String> base() {
        Map<String, String> b = base;
        if (b == null) {
            synchronized (Text.class) {
                if (base == null) {
                    Map<String, String> m = new HashMap<>(40000);
                    read("/lang/en_us.json", m);
                    if (!"en_us".equals(language)) {
                        read("/lang/" + language + ".json", m);
                    }
                    base = m;
                }
                b = base;
            }
        }
        return b;
    }

    private static void read(String res, Map<String, String> into) {
        try (InputStream in = Text.class.getResourceAsStream(res)) {
            if (in != null) {
                JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                o.entrySet().forEach(e -> into.put(e.getKey().intern(), e.getValue().getAsString()));
            }
        } catch (Exception ignored) {
        }
    }

    public static String plain(Component c) {
        return plain(c, null);
    }

    /** extra - dodatkowe tłumaczenia (z paczki zasobów serwera), może być null. */
    public static String plain(Component c, Map<String, String> extra) {
        if (c == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        append(c, sb, extra, 0);
        return sb.toString();
    }

    private static void append(Component c, StringBuilder sb, Map<String, String> extra, int depth) {
        if (depth > 64) {
            return;
        }
        if (c instanceof TextComponent t) {
            sb.append(t.content());
        } else if (c instanceof TranslatableComponent t) {
            String pattern = extra != null ? extra.get(t.key()) : null;
            if (pattern == null) {
                pattern = base().get(t.key());
            }
            if (pattern == null) {
                pattern = t.fallback() != null ? t.fallback() : t.key();
            }
            format(pattern, t.arguments(), sb, extra, depth);
        } else if (c instanceof KeybindComponent k) {
            sb.append(k.keybind());
        } else if (c instanceof ScoreComponent s) {
            sb.append("");
        } else if (c instanceof SelectorComponent s) {
            sb.append(s.pattern());
        }
        for (Component child : c.children()) {
            append(child, sb, extra, depth + 1);
        }
    }

    private static void format(String pattern, List<TranslationArgument> args, StringBuilder sb, Map<String, String> extra, int depth) {
        Matcher m = FORMAT.matcher(pattern);
        int last = 0;
        int next = 0;
        while (m.find()) {
            sb.append(pattern, last, m.start());
            last = m.end();
            String conv = m.group(2);
            if ("%".equals(conv)) {
                sb.append('%');
                continue;
            }
            if (!"s".equals(conv) && !"d".equals(conv)) {
                sb.append(m.group());
                continue;
            }
            int idx = m.group(1) != null ? Integer.parseInt(m.group(1)) - 1 : next++;
            if (idx >= 0 && idx < args.size()) {
                TranslationArgument a = args.get(idx);
                Object v = a.value();
                if (v instanceof Component comp) {
                    append(comp, sb, extra, depth + 1);
                } else {
                    sb.append(v);
                }
            }
        }
        sb.append(pattern.substring(last));
    }

    /** Odpowiednik ChatFormatting.stripFormatting. */
    public static String strip(String s) {
        return s == null ? null : CODES.matcher(s).replaceAll("");
    }

    public static Component json(String json) {
        try {
            return GsonComponentSerializer.gson().deserialize(json);
        } catch (Exception e) {
            return Component.text(json);
        }
    }
}
