package ru.kuzya.regions;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Один приват: квадрат вокруг мишени, на всю высоту мира. */
public final class Region {
    public final UUID owner;
    public String ownerName;
    public final String world;
    public final int x, y, z;
    public int radius;
    /** true — база клана (owner = id клана). */
    public boolean clan;
    /** Купленные улучшения: ключ -> уровень (эффекты, флаги клана, полёт и т.д.). */
    public final Map<String, Integer> ups = new LinkedHashMap<>();
    /** Включённые эффекты региона. */
    public final Set<String> fxOn = new LinkedHashSet<>();
    public final Set<UUID> members = new LinkedHashSet<>();
    private final EnumMap<Flag, Boolean> flags = new EnumMap<>(Flag.class);

    public Region(UUID owner, String ownerName, String world, int x, int y, int z, int radius) {
        this.owner = owner;
        this.ownerName = ownerName;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = radius;
    }

    public boolean get(Flag f) {
        return flags.getOrDefault(f, f.def);
    }

    public void set(Flag f, boolean v) {
        flags.put(f, v);
    }

    public boolean contains(String w, int bx, int bz) {
        return world.equals(w) && Math.abs(bx - x) <= radius && Math.abs(bz - z) <= radius;
    }

    public boolean trusted(UUID u) {
        return owner.equals(u) || members.contains(u);
    }

    public int size() {
        return radius * 2 + 1;
    }
}
