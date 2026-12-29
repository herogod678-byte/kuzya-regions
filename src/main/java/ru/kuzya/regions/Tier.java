package ru.kuzya.regions;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/** Группа игрока по правам LuckPerms. */
public enum Tier {
    DEFAULT("Игрок", "&7"),
    VIP("VIP", "&a"),
    PREMIUM("Premium", "&6"),
    KUZYA("КУЗЯ", "&d");

    public final String title;
    public final String color;

    Tier(String title, String color) {
        this.title = title;
        this.color = color;
    }

    public boolean atLeast(Tier other) {
        return ordinal() >= other.ordinal();
    }

    public static Tier of(Player p) {
        if (p.hasPermission("region.tier.kuzya")) return KUZYA;
        if (p.hasPermission("region.tier.premium")) return PREMIUM;
        if (p.hasPermission("region.tier.vip")) return VIP;
        return DEFAULT;
    }

    public static boolean staff(Player p) {
        return p.hasPermission("region.staff");
    }

    /** Радиус региона в каждую сторону для этого игрока. */
    public static int radius(Player p, FileConfiguration cfg) {
        int r = cfg.getInt("sizes." + of(p).name().toLowerCase(), 30);
        if (staff(p)) r = Math.max(r, cfg.getInt("sizes.staff", 75));
        return r;
    }

    public static String groupName(Player p) {
        Tier t = of(p);
        if (t == DEFAULT && staff(p)) return "Персонал";
        return t.title;
    }
}
