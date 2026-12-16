package com.shyamstudio.celestCombatPro.messages;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sends the messages defined in {@code messages.yml}.
 *
 * <p>Each key is compiled once per reload into colorized templates, so a send only applies
 * placeholders. Countdown messages go to every tagged player each second, so a send must
 * not do YAML path lookups or colour translation.
 */
public class MessageManager {
    private static final Map<String, String> EMPTY_PLACEHOLDERS = Collections.emptyMap();

    // Templates hold section-sign legacy text, including the §x§r§r§g§g§b§b hex form
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.SECTION_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    // Same timing as the previous sendTitle(title, subtitle, 10, 70, 20)
    private static final Title.Times TITLE_TIMES = Title.Times.times(
            Duration.ofMillis(500), Duration.ofMillis(3500), Duration.ofMillis(1000));

    private static final CompiledMessage MISSING = new CompiledMessage(false, null, null, null, null, null);

    private final JavaPlugin plugin;
    private volatile Snapshot snapshot;

    public MessageManager(JavaPlugin plugin) {
        this.plugin = plugin;
        loadMessages();
    }

    public void loadMessages() {
        File messagesFile = new File(plugin.getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        FileConfiguration config = YamlConfiguration.loadConfiguration(messagesFile);
        // Publish config and its (empty) template cache together so a send never mixes reloads
        this.snapshot = new Snapshot(config, config.getString("prefix", ""), new ConcurrentHashMap<>());
    }

    public void reload() {
        loadMessages();
    }

    public void sendMessage(CommandSender sender, String key) {
        sendMessage(sender, key, EMPTY_PLACEHOLDERS);
    }

    public void sendMessage(Player player, String key) {
        sendMessage(player, key, EMPTY_PLACEHOLDERS);
    }

    public void sendMessage(Player player, String key, Map<String, String> placeholders) {
        sendMessage((CommandSender) player, key, placeholders);
    }

    public void sendMessage(CommandSender sender, String key, Map<String, String> placeholders) {
        if (sender instanceof Player player && !player.isOnline()) {
            return;
        }

        CompiledMessage message = compiled(key);
        if (message == MISSING) {
            sender.sendMessage(translateColors("&c[CelestCombat] &7Message not configured: &e" + key));
            plugin.getLogger().warning("Message key not found: " + key + " - Sent fallback message to player");
            return;
        }
        if (!message.enabled()) {
            return;
        }

        if (message.chat() != null) {
            sender.sendMessage(applyPlaceholders(message.chat(), placeholders));
        }

        if (!(sender instanceof Player player)) {
            return;
        }

        if (message.title() != null || message.subtitle() != null) {
            player.showTitle(Title.title(
                    toComponent(message.title(), placeholders),
                    toComponent(message.subtitle(), placeholders),
                    TITLE_TIMES));
        }

        if (message.actionBar() != null) {
            player.sendActionBar(toComponent(message.actionBar(), placeholders));
        }

        if (message.sound() != null) {
            try {
                player.playSound(player.getLocation(), message.sound(), 1.0f, 1.0f);
            } catch (Exception e) {
                plugin.getLogger().warning("Invalid sound for key " + key + ": " + message.sound());
            }
        }
    }

    private CompiledMessage compiled(String key) {
        Snapshot current = snapshot;
        return current.cache().computeIfAbsent(key, k -> compile(current, k));
    }

    private static CompiledMessage compile(Snapshot snapshot, String key) {
        FileConfiguration config = snapshot.config();
        if (!config.contains(key)) {
            return MISSING;
        }

        boolean enabled = !config.contains(key + ".enabled") || config.getBoolean(key + ".enabled");
        String chat = config.getString(key + ".message");
        return new CompiledMessage(
                enabled,
                chat != null ? translateColors(snapshot.prefix() + chat) : null,
                translateColors(config.getString(key + ".title")),
                translateColors(config.getString(key + ".subtitle")),
                translateColors(config.getString(key + ".action_bar")),
                config.getString(key + ".sound"));
    }

    private static Component toComponent(String template, Map<String, String> placeholders) {
        if (template == null || template.isEmpty()) {
            return Component.empty();
        }
        return LEGACY.deserialize(applyPlaceholders(template, placeholders));
    }

    // Placeholders are applied after colorizing, so values such as player names are never
    // interpreted as colour codes.
    private static String applyPlaceholders(String text, Map<String, String> placeholders) {
        if (text == null || placeholders == null || placeholders.isEmpty() || text.indexOf('%') < 0) {
            return text;
        }
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            String value = entry.getValue();
            text = text.replace('%' + entry.getKey() + '%', value != null ? value : "");
        }
        return text;
    }

    public boolean keyExists(String key) {
        return compiled(key) != MISSING;
    }

    /**
     * Colorizes text with hex ({@code &#RRGGBB}) and legacy ({@code &}) colour codes.
     */
    public String colorize(String text) {
        return translateColors(text);
    }

    private static String translateColors(String text) {
        if (text == null || text.indexOf('&') < 0) {
            return text;
        }

        int length = text.length();
        StringBuilder out = new StringBuilder(length + 16);
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c != '&' || i + 1 >= length) {
                out.append(c);
                continue;
            }

            char next = text.charAt(i + 1);
            if (next == '#' && isHex(text, i + 2, 6)) {
                out.append('§').append('x');
                for (int h = i + 2; h < i + 8; h++) {
                    out.append('§').append(Character.toLowerCase(text.charAt(h)));
                }
                i += 7;
            } else if (isLegacyCode(next)) {
                out.append('§').append(Character.toLowerCase(next));
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean isHex(String text, int start, int count) {
        if (start + count > text.length()) {
            return false;
        }
        for (int i = start; i < start + count; i++) {
            if (Character.digit(text.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLegacyCode(char c) {
        return "0123456789AaBbCcDdEeFfKkLlMmNnOoRrXx".indexOf(c) >= 0;
    }

    private record Snapshot(FileConfiguration config, String prefix, Map<String, CompiledMessage> cache) {
    }

    private record CompiledMessage(boolean enabled, String chat, String title, String subtitle,
                                   String actionBar, String sound) {
    }
}
