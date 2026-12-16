package me.cedricrev.mclaims.locale;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mseries.core.text.Arg;
import me.cedricrev.mseries.core.text.Text;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class LocaleManager implements AutoCloseable {

    private final Plugin plugin;
    private final File langDir;
    private final BukkitAudiences audiences;
    private volatile String defaultLocale;
    private volatile boolean perPlayerLocale;
    private volatile Map<String, Map<String, String>> bundles = Map.of();

    public LocaleManager(Plugin plugin, Settings.LocaleRules rules) {
        this.plugin = plugin;
        this.langDir = new File(plugin.getDataFolder(), "lang");
        this.audiences = BukkitAudiences.create(plugin);
        reload(rules);
    }

    public static LocaleManager forTesting(Map<String, Map<String, String>> bundles, String defaultLocale,
                                           boolean perPlayerLocale) {
        return new LocaleManager(bundles, defaultLocale, perPlayerLocale);
    }

    private LocaleManager(Map<String, Map<String, String>> bundles, String defaultLocale, boolean perPlayerLocale) {
        this.plugin = null;
        this.langDir = null;
        this.audiences = null;
        this.defaultLocale = normalizeLocale(defaultLocale);
        this.perPlayerLocale = perPlayerLocale;
        Map<String, Map<String, String>> normalized = new HashMap<>();
        bundles.forEach((loc, map) -> normalized.put(normalizeLocale(loc), Map.copyOf(map)));
        this.bundles = Map.copyOf(normalized);
    }

    public void reload(Settings.LocaleRules rules) {
        this.defaultLocale = normalizeLocale(rules.defaultLocale());
        this.perPlayerLocale = rules.perPlayerLocale();
        if (this.plugin == null) {
            return;
        }
        File dataDir = this.plugin.getDataFolder();
        if (!dataDir.exists()) {
            dataDir.mkdirs();
        }
        File messagesFile = new File(dataDir, "messages.yml");
        File legacyFile = new File(this.langDir, "en_us.yml");
        if (!messagesFile.exists()) {
            if (legacyFile.exists()) {
                try {
                    Files.copy(legacyFile.toPath(), messagesFile.toPath());
                } catch (Exception e) {
                    this.plugin.getLogger().warning("Could not migrate lang/en_us.yml to messages.yml: " + e.getMessage());
                }
            }
            if (!messagesFile.exists()) {
                this.plugin.saveResource("messages.yml", false);
            }
        }
        Map<String, String> bundledDefault = readBundledDefaults("messages.yml");
        Map<String, Map<String, String>> loaded = new HashMap<>();
        Map<String, String> merged = new HashMap<>(bundledDefault);
        merged.putAll(flatten(YamlConfiguration.loadConfiguration(messagesFile)));
        loaded.put("en_us", Map.copyOf(merged));
        File[] files = this.langDir.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                String code = normalizeLocale(file.getName().substring(0, file.getName().length() - 4));
                if (code.equals("en_us")) {
                    continue;
                }
                loaded.put(code, flatten(YamlConfiguration.loadConfiguration(file)));
            }
        }
        this.bundles = Map.copyOf(loaded);
    }

    public String resolveLocale(CommandSender sender) {
        if (!this.perPlayerLocale || !(sender instanceof Player player)) {
            return this.defaultLocale;
        }
        String client = normalizeLocale(player.getLocale());
        if (this.bundles.containsKey(client)) {
            return client;
        }
        int sep = client.indexOf('_');
        if (sep > 0) {
            String langOnly = client.substring(0, sep);
            if (this.bundles.containsKey(langOnly)) {
                return langOnly;
            }
        }
        return this.defaultLocale;
    }

    public String raw(String locale, String key) {
        String loc = normalizeLocale(locale);
        Map<String, String> map = this.bundles.get(loc);
        if (map != null && map.containsKey(key)) {
            return map.get(key);
        }
        Map<String, String> def = this.bundles.get(this.defaultLocale);
        if (def != null && def.containsKey(key)) {
            return def.get(key);
        }
        Map<String, String> en = this.bundles.get("en_us");
        if (en != null && en.containsKey(key)) {
            return en.get(key);
        }
        return key;
    }

    public String raw(CommandSender sender, String key) {
        return raw(resolveLocale(sender), key);
    }

    public String rawForForm(CommandSender sender, String key, boolean bedrock) {
        String loc = resolveLocale(sender);
        if (bedrock) {
            String overrideKey = "bedrock-forms." + key;
            if (hasKey(loc, overrideKey)) {
                return raw(loc, overrideKey);
            }
        }
        return raw(loc, key);
    }

    public Component get(CommandSender sender, String key, Arg... args) {
        return Text.parse(raw(sender, key), args);
    }

    public Component getForLocale(String locale, String key, Arg... args) {
        return Text.parse(raw(locale, key), args);
    }

    public String plain(CommandSender sender, String key, Arg... args) {
        return Text.plain(get(sender, key, args));
    }

    public void send(CommandSender to, String key, Arg... args) {
        if (this.audiences == null || to == null) {
            return;
        }
        String text = raw(to, key);
        if (text.isEmpty()) {
            return;
        }
        Component prefix = Text.parse(raw(to, "prefix"));
        this.audiences.sender(to).sendMessage(prefix.append(Text.parse(text, args)));
    }

    public void sendRaw(CommandSender to, String key, Arg... args) {
        if (this.audiences == null || to == null) {
            return;
        }
        String text = raw(to, key);
        if (!text.isEmpty()) {
            this.audiences.sender(to).sendMessage(Text.parse(text, args));
        }
    }

    public void sendActionBar(Player to, String key, Arg... args) {
        if (this.audiences == null || to == null) {
            return;
        }
        String text = raw(to, key);
        if (!text.isEmpty()) {
            sendActionBarComponent(to, Text.parse(text, args));
        }
    }

    public void sendActionBarComponent(Player to, Component component) {
        if (this.audiences == null || to == null) {
            return;
        }
        this.audiences.player(to).sendActionBar(component);
    }

    @Override
    public void close() {
        if (this.audiences != null) {
            this.audiences.close();
        }
    }

    private boolean hasKey(String locale, String key) {
        Map<String, String> map = this.bundles.get(locale);
        if (map != null && map.containsKey(key)) {
            return true;
        }
        Map<String, String> def = this.bundles.get(this.defaultLocale);
        if (def != null && def.containsKey(key)) {
            return true;
        }
        Map<String, String> en = this.bundles.get("en_us");
        return en != null && en.containsKey(key);
    }

    private Map<String, String> readBundledDefaults(String resourcePath) {
        try (InputStream in = this.plugin.getResource(resourcePath)) {
            if (in == null) {
                return Map.of();
            }
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
            return flatten(yaml);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static Map<String, String> flatten(YamlConfiguration yaml) {
        Map<String, String> map = new HashMap<>();
        for (String key : yaml.getKeys(true)) {
            if (!yaml.isConfigurationSection(key)) {
                String value = yaml.getString(key);
                if (value != null) {
                    map.put(key, value);
                }
            }
        }
        return Map.copyOf(map);
    }

    public static String normalizeLocale(String raw) {
        if (raw == null || raw.isBlank()) {
            return "en_us";
        }
        return raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }
}
