package ru.kuzya.regions;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Один клан. */
public final class Clan {
    public final UUID id;
    /** Имя с цветовыми кодами (&c...). */
    public String name;
    public UUID leader;
    public final Set<UUID> members = new LinkedHashSet<>();
    public int slots = 5;
    /** Уровень бонуса к деньгам с мобов: 0..max. */
    public int moneyLevel = 0;

    public Clan(UUID id, String name, UUID leader) {
        this.id = id;
        this.name = name;
        this.leader = leader;
        this.members.add(leader);
    }

    public String plain() {
        return ClanManager.strip(name);
    }
}
