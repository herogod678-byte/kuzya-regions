package ru.kuzya.regions;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Улучшения: дополнительные сердца игрока и эффекты региона (всё настраивается в config.yml). */
public final class Upgrades implements Listener {
    private final KuzyaRegions pl;
    private final Map<UUID, Integer> hearts = new HashMap<>();
    private final File file;

    public Upgrades(KuzyaRegions pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "hearts.yml");
        load();
    }

    // ---------- Сердца ----------

    public int hearts(UUID id) {
        return hearts.getOrDefault(id, 0);
    }

    public void applyHearts(Player p) {
        int h = hearts(p.getUniqueId());
        if (h <= 0) return;
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        if (a != null) a.setBaseValue(20.0 + 2.0 * h);
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("hearts");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                hearts.put(UUID.fromString(k), s.getInt(k));
            } catch (IllegalArgumentException ignored) {
                // пропускаем битую запись
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Integer> e : hearts.entrySet()) y.set("hearts." + e.getKey(), e.getValue());
        try {
            pl.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить hearts.yml: " + ex.getMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        final Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline()) applyHearts(p);
        }, 10L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        final Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(pl, () -> applyHearts(p));
    }

    // ---------- Эффекты: применение ----------

    public void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Region r = pl.mgr().at(p.getLocation());
            if (r == null || r.fxOn.isEmpty() || !r.trusted(p.getUniqueId())) continue;
            for (String id : r.fxOn) {
                ConfigurationSection c = pl.getConfig().getConfigurationSection("effects." + id);
                if (c == null || !r.ups.containsKey("fx_" + id)) continue;
                PotionEffectType t = PotionEffectType.getByKey(NamespacedKey.minecraft(c.getString("type", "speed").toLowerCase()));
                if (t == null) continue;
                p.addPotionEffect(new PotionEffect(t, 100, c.getInt("amp", 0), true, false, false));
            }
        }
    }

    // ---------- Меню улучшений личного региона ----------

    private ClanHolder holder(String type, UUID ref, int size, String title) {
        ClanHolder h = new ClanHolder(type, ref);
        Inventory inv = Bukkit.createInventory(h, size, T.m(title));
        h.setInventory(inv);
        for (int i = 0; i < size; i++) inv.setItem(i, Ui.filler());
        return h;
    }

    public void open(Player p, Region r) {
        ClanHolder h = holder("upgrades", r.owner, 27, "&8Улучшения");
        Inventory inv = h.getInventory();
        int cur = hearts(p.getUniqueId());
        int max = pl.getConfig().getInt("hearts.max", 3);
        List<Long> prices = pl.getConfig().getLongList("hearts.prices");
        String price = cur >= max ? "&aМаксимум!" : "&7Цена: " + pl.coinsText(cur < prices.size() ? prices.get(cur) : 0);
        inv.setItem(11, Ui.item(Material.GOLDEN_APPLE, "&c+1 сердце",
                "&7Постоянно увеличивает здоровье.", "&7Сейчас допсердец: &f" + cur + "/" + max,
                price, "", cur >= max ? "" : "&eКлик — купить (коины)"));
        inv.setItem(15, Ui.item(Material.POTION, "&dЭффекты региона",
                "&7Скорость, регенерация и другое", "&7для тех, кто стоит в твоём регионе.", "", "&eКлик — открыть"));
        inv.setItem(22, Ui.back());
        p.openInventory(inv);
    }

    private boolean canManageRegion(Player p, Region r) {
        if (p.hasPermission("region.bypass")) return true;
        if (!r.clan) return p.getUniqueId().equals(r.owner);
        Clan c = pl.clans().byId(r.owner);
        return c != null && pl.clans().isLeader(p, c);
    }

    public void openFx(Player p, Region r) {
        ConfigurationSection es = pl.getConfig().getConfigurationSection("effects");
        ClanHolder h = holder("fx", r.owner, 36, "&8Эффекты региона");
        Inventory inv = h.getInventory();
        int slot = 10;
        if (es != null) {
            for (String id : es.getKeys(false)) {
                if (slot >= 26) break;
                ConfigurationSection c = es.getConfigurationSection(id);
                if (c == null) continue;
                Material m = Material.matchMaterial(c.getString("icon", "POTION"));
                if (m == null) m = Material.POTION;
                boolean bought = r.ups.containsKey("fx_" + id);
                boolean on = r.fxOn.contains(id);
                long coins = c.getLong("coins", 0);
                long donate = c.getLong("donate", 0);
                List<String> lore = new ArrayList<>();
                lore.add("&7" + c.getString("desc", "Эффект для участников региона."));
                lore.add("");
                if (bought) {
                    lore.add("&7Сейчас: " + (on ? "&aВключён" : "&cВыключен"));
                    lore.add("&eКлик — переключить");
                } else {
                    lore.add("&7Цена: " + pl.coinsText(coins) + (donate > 0 ? " &7или " + pl.donateText(donate) : ""));
                    lore.add("&eЛКМ — за коины" + (donate > 0 ? "&e, ПКМ — за $" : ""));
                }
                h.keys.add(id);
                org.bukkit.inventory.ItemStack it = Ui.item(m, (bought ? (on ? "&a" : "&c") : "&f") + c.getString("name", id), lore);
                if (bought && on) Ui.glow(it);
                inv.setItem(slot++, it);
            }
        }
        inv.setItem(31, Ui.back());
        p.openInventory(inv);
    }

    public void click(Player p, ClanHolder h, int s, ClickType ct) {
        Region r = pl.mgr().get(h.ref);
        if (r == null || !canManageRegion(p, r)) {
            p.closeInventory();
            return;
        }
        if (h.type.equals("upgrades")) {
            if (s == 22) {
                pl.menus().openMain(p, r);
            } else if (s == 15) {
                openFx(p, r);
            } else if (s == 11) {
                buyHeart(p);
                open(p, r);
            }
            return;
        }
        // fx
        if (s == 31) {
            if (r.clan) {
                Clan c = pl.clans().byId(r.owner);
                if (c != null) pl.clanMenus().openBase(p, c);
            } else {
                open(p, r);
            }
            return;
        }
        int idx = s - 10;
        if (idx < 0 || idx >= h.keys.size()) return;
        String id = h.keys.get(idx);
        ConfigurationSection c = pl.getConfig().getConfigurationSection("effects." + id);
        if (c == null) return;
        if (r.ups.containsKey("fx_" + id)) {
            if (!r.fxOn.remove(id)) r.fxOn.add(id);
            pl.mgr().save();
        } else {
            long coins = c.getLong("coins", 0);
            long donate = c.getLong("donate", 0);
            boolean useDonate = ct == ClickType.RIGHT || ct == ClickType.SHIFT_RIGHT;
            if (useDonate && donate <= 0) {
                p.sendMessage(T.m("&cЭтот эффект нельзя купить за $, только за коины."));
                return;
            }
            if (pl.charge(p, coins, donate, useDonate)) {
                r.ups.put("fx_" + id, 1);
                r.fxOn.add(id);
                pl.mgr().save();
                p.sendMessage(T.m("&aЭффект «" + c.getString("name", id) + "» куплен и включён."));
            }
        }
        openFx(p, r);
    }

    private void buyHeart(Player p) {
        int cur = hearts(p.getUniqueId());
        int max = pl.getConfig().getInt("hearts.max", 3);
        if (cur >= max) {
            p.sendMessage(T.m("&aУ тебя уже максимум сердец."));
            return;
        }
        List<Long> prices = pl.getConfig().getLongList("hearts.prices");
        long price = cur < prices.size() ? prices.get(cur) : (prices.isEmpty() ? 100000 : prices.get(prices.size() - 1));
        if (!pl.charge(p, price, 0, false)) return;
        hearts.put(p.getUniqueId(), cur + 1);
        save();
        applyHearts(p);
        p.setHealth(Math.min(p.getHealth() + 2.0, 20.0 + 2.0 * (cur + 1)));
        p.sendMessage(T.m("&a+1 сердце! Теперь допсердец: &f" + (cur + 1)));
    }
}
