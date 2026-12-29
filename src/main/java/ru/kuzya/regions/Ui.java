package ru.kuzya.regions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/** Предметы для меню. */
final class Ui {
    private Ui() {}

    static ItemStack item(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta mt = i.getItemMeta();
        mt.displayName(T.c(name));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(T.c(s));
            mt.lore(l);
        }
        i.setItemMeta(mt);
        return i;
    }

    static ItemStack item(Material m, String name, List<String> lore) {
        return item(m, name, lore.toArray(new String[0]));
    }

    static ItemStack glow(ItemStack i) {
        ItemMeta m = i.getItemMeta();
        m.setEnchantmentGlintOverride(true);
        i.setItemMeta(m);
        return i;
    }

    static ItemStack filler() {
        return item(Material.GRAY_STAINED_GLASS_PANE, " ");
    }

    static ItemStack back() {
        return item(Material.ARROW, "&7« Назад");
    }

    static ItemStack head(UUID id, String name, String... lore) {
        ItemStack i = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) i.getItemMeta();
        sm.setOwningPlayer(Bukkit.getOfflinePlayer(id));
        sm.displayName(T.c(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(T.c(s));
        sm.lore(l);
        i.setItemMeta(sm);
        return i;
    }

    static String num(long v) {
        return String.format(java.util.Locale.US, "%,d", v).replace(',', ' ');
    }
}
