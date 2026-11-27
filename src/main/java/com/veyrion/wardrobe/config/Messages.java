package com.veyrion.wardrobe.config;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** messages.yml (MiniMessage). Placeholder dikirim sebagai pasangan kunci,nilai dan diperlakukan sebagai teks biasa. */
public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    private volatile YamlConfiguration yaml;
    private volatile YamlConfiguration defaults;

    public Messages(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        yaml = YamlConfiguration.loadConfiguration(file);
        try (var in = plugin.getResource("messages.yml")) {
            if (in != null) {
                Reader r = new InputStreamReader(in, StandardCharsets.UTF_8);
                defaults = YamlConfiguration.loadConfiguration(r);
            } else {
                defaults = new YamlConfiguration();
            }
        } catch (Exception e) {
            defaults = new YamlConfiguration();
        }
    }

    public String raw(String key) {
        String v = yaml.getString(key);
        if (v == null) {
            v = defaults.getString(key);
        }
        return v == null ? "<red>Pesan hilang: " + key : v;
    }

    public Component component(String key, String... kv) {
        return MM.deserialize(raw(key), resolvers(kv));
    }

    public String plain(String key, String... kv) {
        return PlainTextComponentSerializer.plainText().serialize(component(key, kv));
    }

    public void send(CommandSender to, String key, String... kv) {
        to.sendMessage(MM.deserialize(raw("prefix")).append(component(key, kv)));
    }

    public void sendRaw(CommandSender to, String key, String... kv) {
        to.sendMessage(component(key, kv));
    }

    public void actionBar(Player to, String key, String... kv) {
        to.sendActionBar(component(key, kv));
    }

    private static TagResolver resolvers(String... kv) {
        TagResolver.Builder b = TagResolver.builder();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            b.resolver(Placeholder.unparsed(kv[i], kv[i + 1] == null ? "" : kv[i + 1]));
        }
        return b.build();
    }
}
