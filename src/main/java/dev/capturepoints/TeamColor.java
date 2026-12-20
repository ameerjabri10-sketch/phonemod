package dev.capturepoints;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;

import java.util.Locale;

public enum TeamColor {
    RED(NamedTextColor.RED, BossBar.Color.RED, Color.RED),
    BLUE(NamedTextColor.BLUE, BossBar.Color.BLUE, Color.fromRGB(70, 100, 255)),
    YELLOW(NamedTextColor.YELLOW, BossBar.Color.YELLOW, Color.YELLOW),
    PURPLE(NamedTextColor.DARK_PURPLE, BossBar.Color.PURPLE, Color.PURPLE),
    GREEN(NamedTextColor.GREEN, BossBar.Color.GREEN, Color.LIME);

    public final NamedTextColor text;
    public final BossBar.Color bar;
    public final Color dust;

    TeamColor(NamedTextColor text, BossBar.Color bar, Color dust) {
        this.text = text;
        this.bar = bar;
        this.dust = dust;
    }

    public String label() {
        return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static TeamColor parse(String s) {
        try {
            return valueOf(s.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
