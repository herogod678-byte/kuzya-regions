package ru.kuzya.regions;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** Хранение регионов и быстрый поиск по координатам. */
public final class RegionManager {
    private final KuzyaRegions plugin;
    private final Map<UUID, Region> regions = new LinkedHashMap<>();
    private final Map<Long, List<Region>> index = new HashMap<>();
    private final File file;

    public RegionManager(KuzyaRegions plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "regions.yml");
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }

    private void indexAdd(Region r) {
        int minX = (r.x - r.radius) >> 4, maxX = (r.x + r.radius) >> 4;
        int minZ = (r.z - r.radius) >> 4, maxZ = (r.z + r.radius) >> 4;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                index.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(r);
            }
        }
    }

    private void indexRemove(Region r) {
        int minX = (r.x - r.radius) >> 4, maxX = (r.x + r.radius) >> 4;
        int minZ = (r.z - r.radius) >> 4, maxZ = (r.z + r.radius) >> 4;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                long k = key(cx, cz);
                List<Region> l = index.get(k);
                if (l != null) {
                    l.remove(r);
                    if (l.isEmpty()) index.remove(k);
                }
            }
        }
    }

    public Region at(String world, int x, int z) {
        List<Region> l = index.get(key(x >> 4, z >> 4));
        if (l == null) return null;
        for (Region r : l) {
            if (r.contains(world, x, z)) return r;
        }
        return null;
    }

    public Region at(Location l) {
        if (l == null || l.getWorld() == null) return null;
        return at(l.getWorld().getName(), l.getBlockX(), l.getBlockZ());
    }

    public Region at(Block b) {
        return at(b.getWorld().getName(), b.getX(), b.getZ());
    }

    public java.util.Collection<Region> all() {
        return regions.values();
    }

    public Region get(UUID owner) {
        return regions.get(owner);
    }

    public Region byName(String name) {
        for (Region r : regions.values()) {
            if (!r.clan && r.ownerName.equalsIgnoreCase(name)) return r;
        }
        return null;
    }

    public Region findOverlap(String world, int x, int z, int radius, Region ignore) {
        for (Region r : regions.values()) {
            if (r == ignore || !r.world.equals(world)) continue;
            if (Math.abs(r.x - x) <= r.radius + radius && Math.abs(r.z - z) <= r.radius + radius) return r;
        }
        return null;
    }

    /** Создаёт базу клана: owner = id клана. */
    public Region createClan(UUID clanId, String displayName, Block b, int radius) {
        Region r = new Region(clanId, displayName, b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), radius);
        r.clan = true;
        regions.put(r.owner, r);
        indexAdd(r);
        save();
        return r;
    }

    public Region create(Player p, Block b, int radius) {
        Region r = new Region(p.getUniqueId(), p.getName(), b.getWorld().getName(),
                b.getX(), b.getY(), b.getZ(), radius);
        regions.put(r.owner, r);
        indexAdd(r);
        save();
        return r;
    }

    public void setRadius(Region r, int radius) {
        indexRemove(r);
        r.radius = radius;
        indexAdd(r);
        save();
    }

    public void delete(Region r) {
        regions.remove(r.owner);
        indexRemove(r);
        World w = Bukkit.getWorld(r.world);
        if (w != null) {
            Block b = w.getBlockAt(r.x, r.y, r.z);
            if (b.getType() == Material.TARGET) b.setType(Material.AIR);
        }
        save();
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("regions");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            if (c == null) continue;
            try {
                UUID id = UUID.fromString(k);
                Region r = new Region(id, c.getString("name", "?"), c.getString("world", "world"),
                        c.getInt("x"), c.getInt("y"), c.getInt("z"), c.getInt("radius", 30));
                r.clan = c.getBoolean("clan", false);
                ConfigurationSection u = c.getConfigurationSection("ups");
                if (u != null) {
                    for (String uk : u.getKeys(false)) r.ups.put(uk, u.getInt(uk));
                }
                r.fxOn.addAll(c.getStringList("fx-on"));
                for (String m : c.getStringList("members")) {
                    r.members.add(UUID.fromString(m));
                }
                ConfigurationSection f = c.getConfigurationSection("flags");
                if (f != null) {
                    for (Flag fl : Flag.values()) {
                        if (f.contains(fl.name())) r.set(fl, f.getBoolean(fl.name()));
                    }
                }
                regions.put(id, r);
                indexAdd(r);
            } catch (Exception ex) {
                plugin.getLogger().warning("Не удалось загрузить регион " + k + ": " + ex.getMessage());
            }
        }
        plugin.getLogger().info("Загружено регионов: " + regions.size());
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Region r : regions.values()) {
            String p = "regions." + r.owner;
            y.set(p + ".name", r.ownerName);
            y.set(p + ".world", r.world);
            y.set(p + ".x", r.x);
            y.set(p + ".y", r.y);
            y.set(p + ".z", r.z);
            y.set(p + ".radius", r.radius);
            y.set(p + ".clan", r.clan);
            for (Map.Entry<String, Integer> e : r.ups.entrySet()) y.set(p + ".ups." + e.getKey(), e.getValue());
            y.set(p + ".fx-on", new ArrayList<>(r.fxOn));
            List<String> mem = new ArrayList<>();
            for (UUID u : r.members) mem.add(u.toString());
            y.set(p + ".members", mem);
            for (Flag f : Flag.values()) {
                y.set(p + ".flags." + f.name(), r.get(f));
            }
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить regions.yml: " + ex.getMessage());
        }
    }
}
