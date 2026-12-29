package ru.kuzya.regions;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** Хранение кланов, приглашения, слоты и бонусы. */
public final class ClanManager {
    private static final Pattern COLOR = Pattern.compile("(?i)&[0-9a-fk-or]");
    private static final Pattern NAME_OK = Pattern.compile("^[\\p{L}\\p{N}_]+$");

    private final KuzyaRegions pl;
    private final Map<UUID, Clan> clans = new LinkedHashMap<>();
    private final Map<UUID, UUID> byPlayer = new HashMap<>();
    /** приглашённый -> клан */
    private final Map<UUID, UUID> invites = new HashMap<>();
    private final File file;

    public ClanManager(KuzyaRegions pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "clans.yml");
    }

    public static String strip(String s) {
        return COLOR.matcher(s).replaceAll("");
    }

    // ---------- Поиск ----------

    public Clan of(UUID player) {
        UUID id = byPlayer.get(player);
        return id == null ? null : clans.get(id);
    }

    public Clan byId(UUID id) {
        return clans.get(id);
    }

    public Clan byPlain(String plain) {
        for (Clan c : clans.values()) {
            if (c.plain().equalsIgnoreCase(plain)) return c;
        }
        return null;
    }

    public Region base(Clan c) {
        return pl.mgr().get(c.id);
    }

    public boolean isLeader(Player p, Clan c) {
        return c != null && c.leader.equals(p.getUniqueId());
    }

    // ---------- Конфиг ----------

    public int maxSlots() { return pl.getConfig().getInt("clan.max-slots", 40); }
    public int startSlots() { return pl.getConfig().getInt("clan.start-slots", 5); }
    public int maxMoneyLevel() { return pl.getConfig().getInt("clan.money-perk.max-level", 5); }
    public double moneyStep() { return pl.getConfig().getDouble("clan.money-perk.step", 0.05); }

    public double moneyMult(UUID player) {
        Clan c = of(player);
        if (c == null) return 1.0;
        return 1.0 + c.moneyLevel * moneyStep();
    }

    // ---------- Имя ----------

    /** Возвращает текст ошибки или null. */
    public String checkName(String raw) {
        String plain = strip(raw);
        int max = pl.getConfig().getInt("clan.name-max", 8);
        if (plain.isEmpty()) return "Имя клана пустое.";
        if (plain.length() > max) return "Имя клана — не больше " + max + " символов (цветовые коды не считаются).";
        if (!NAME_OK.matcher(plain).matches()) return "В имени можно только буквы, цифры и _ .";
        if (raw.toLowerCase(Locale.ROOT).contains("&k")) return "Код &k (мигающий текст) запрещён.";
        if (byPlain(plain) != null) return "Клан с таким именем уже есть.";
        return null;
    }

    // ---------- Действия ----------

    public Clan create(Player leader, String raw) {
        Clan c = new Clan(UUID.randomUUID(), raw, leader.getUniqueId());
        c.slots = startSlots();
        clans.put(c.id, c);
        byPlayer.put(leader.getUniqueId(), c.id);
        save();
        return c;
    }

    public void invite(Player from, Player to, Clan c) {
        invites.put(to.getUniqueId(), c.id);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (c.id.equals(invites.get(to.getUniqueId()))) invites.remove(to.getUniqueId());
        }, 20L * 120);
    }

    public Clan pendingInvite(UUID player) {
        UUID id = invites.get(player);
        return id == null ? null : clans.get(id);
    }

    public void clearInvite(UUID player) {
        invites.remove(player);
    }

    /** Возвращает ошибку или null. */
    public String join(Player p, Clan c) {
        if (of(p.getUniqueId()) != null) return "Ты уже в клане.";
        if (c.members.size() >= c.slots) return "В клане нет свободных мест.";
        c.members.add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), c.id);
        invites.remove(p.getUniqueId());
        syncRegion(c);
        save();
        return null;
    }

    public void leave(UUID player) {
        Clan c = of(player);
        if (c == null) return;
        c.members.remove(player);
        byPlayer.remove(player);
        syncRegion(c);
        save();
        Player on = Bukkit.getPlayer(player);
        if (on != null) pl.modes().recheck(on);
    }

    public void disband(Clan c) {
        Region r = base(c);
        if (r != null) {
            pl.mgr().delete(r);
            pl.modes().refreshRegion(r);
        }
        for (UUID u : new ArrayList<>(c.members)) {
            byPlayer.remove(u);
            Player on = Bukkit.getPlayer(u);
            if (on != null) {
                on.sendMessage(T.m("&cКлан &f" + c.name + " &cраспущен."));
                pl.modes().recheck(on);
            }
        }
        clans.remove(c.id);
        save();
    }

    /** Приводит список участников региона базы в соответствие с кланом. */
    public void syncRegion(Clan c) {
        Region r = base(c);
        if (r == null) return;
        r.members.clear();
        r.members.addAll(c.members);
        r.ownerName = "Клан " + c.plain();
        pl.mgr().save();
    }

    // ---------- Тег для других плагинов ----------

    public String tag(UUID player) {
        Clan c = of(player);
        return c == null ? "" : c.name;
    }

    // ---------- Файл ----------

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("clans");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            if (c == null) continue;
            try {
                UUID id = UUID.fromString(k);
                Clan cl = new Clan(id, c.getString("name", "?"), UUID.fromString(c.getString("leader", "")));
                cl.members.clear();
                for (String m : c.getStringList("members")) cl.members.add(UUID.fromString(m));
                cl.members.add(cl.leader);
                cl.slots = c.getInt("slots", startSlots());
                cl.moneyLevel = c.getInt("money-level", 0);
                clans.put(id, cl);
                for (UUID m : cl.members) byPlayer.put(m, id);
            } catch (RuntimeException ex) {
                pl.getLogger().warning("Не удалось загрузить клан " + k + ": " + ex.getMessage());
            }
        }
        pl.getLogger().info("Загружено кланов: " + clans.size());
    }

    public void syncAllRegions() {
        for (Clan c : clans.values()) syncRegion(c);
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Clan c : clans.values()) {
            String p = "clans." + c.id;
            y.set(p + ".name", c.name);
            y.set(p + ".leader", c.leader.toString());
            List<String> mem = new ArrayList<>();
            for (UUID u : c.members) mem.add(u.toString());
            y.set(p + ".members", mem);
            y.set(p + ".slots", c.slots);
            y.set(p + ".money-level", c.moneyLevel);
        }
        try {
            pl.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить clans.yml: " + ex.getMessage());
        }
    }
}
