package ru.kuzya.regions;

import org.bukkit.Material;

/** Настройки (флаги) региона. */
public enum Flag {
    PVP("PvP в регионе", Material.IRON_SWORD, Tier.DEFAULT, true,
            "Если выключить — в регионе никто",
            "не сможет бить других игроков."),
    ITEMS("Вещи для чужих", Material.HOPPER, Tier.DEFAULT, false,
            "Разрешить посторонним игрокам",
            "подбирать и выбрасывать вещи в регионе."),
    ENTRY("Закрыть вход", Material.IRON_DOOR, Tier.PREMIUM, false,
            "Посторонние игроки не смогут",
            "зайти на территорию региона."),
    NOMOBS("Без враждебных мобов", Material.ZOMBIE_HEAD, Tier.KUZYA, false,
            "Враждебные мобы не будут",
            "появляться в регионе."),
    NODAMAGE("Без урона", Material.TOTEM_OF_UNDYING, Tier.KUZYA, false,
            "Игроки в регионе не получают урон:",
            "ни от мобов, ни от падения, ни от огня."),
    NOHUNGER("Без голода", Material.COOKED_BEEF, Tier.KUZYA, false,
            "Сытость в регионе не уменьшается."),
    DAY("Всегда день", Material.CLOCK, Tier.KUZYA, false,
            "Внутри региона у игроков всегда",
            "стоит полдень (только визуально).");

    public final String title;
    public final Material icon;
    public final Tier minTier;
    public final boolean def;
    public final String[] desc;

    Flag(String title, Material icon, Tier minTier, boolean def, String... desc) {
        this.title = title;
        this.icon = icon;
        this.minTier = minTier;
        this.def = def;
        this.desc = desc;
    }
}
