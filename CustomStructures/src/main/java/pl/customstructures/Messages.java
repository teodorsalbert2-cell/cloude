package pl.customstructures;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashMap;
import java.util.Map;

/** Teksty wiadomości z config.yml (format MiniMessage). */
public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Map<String, String> texts = new HashMap<>();
    private String prefix = "";

    public void load(FileConfiguration config) {
        texts.clear();
        ConfigurationSection section = config.getConfigurationSection("wiadomosci");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                texts.put(key, section.getString(key, ""));
            }
        }
        prefix = texts.getOrDefault("prefix", "");
    }

    public String raw(String key) {
        return texts.getOrDefault(key, "<red>[brak tekstu: " + key + "]");
    }

    /** Wiadomość bez prefiksu. */
    public Component get(String key, TagResolver... resolvers) {
        return MM.deserialize(raw(key), resolvers);
    }

    /** Wiadomość z prefiksem z configu. */
    public Component prefixed(String key, TagResolver... resolvers) {
        return MM.deserialize(prefix + raw(key), resolvers);
    }
}
