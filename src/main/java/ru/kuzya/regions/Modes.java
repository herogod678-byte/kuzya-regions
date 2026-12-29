package ru.kuzya.regions;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

/** Полёт, неуязвимость, защита от падения и «вечный день» внутри региона. */
public final class Modes {
    private final KuzyaRegions pl;
    private final Set<UUID> flyers = new HashSet<>();
    private final Set<UUID> invuln = new HashSet<>();
    private final Set<UUID> noFall = new HashSet<>();
    private final Set<UUID> dayPlayers = new HashSet<>();

    public Modes(KuzyaRegions pl) {
        this.pl = pl;
    }

    public boolean isInvuln(Player p) {
        return invuln.contains(p.getUniqueId());
    }

    public boolean consumeNoFall(Player p) {
        return noFall.remove(p.getUniqueId());
    }

    public void clearNoFall(Player p) {
        noFall.remove(p.getUniqueId());
    }

    public boolean hasNoFall(Player p) {
        return noFall.contains(p.getUniqueId());
    }

    private boolean inOwnRegion(Player p) {
        Region own = pl.mgr().get(p.getUniqueId());
        if (own == null) return false;
        return own.contains(p.getWorld().getName(), p.getLocation().getBlockX(), p.getLocation().getBlockZ());
    }

    private boolean clanPerk(Player p, String key) {
        Region r = pl.mgr().at(p.getLocation());
        return r != null && r.clan && r.trusted(p.getUniqueId()) && r.ups.containsKey(key);
    }

    private boolean canFlyHere(Player p) {
        return (flightAllowed(p) && inOwnRegion(p)) || clanPerk(p, "fly");
    }

    private boolean canInvulnHere(Player p) {
        return (invulnAllowed(p) && inOwnRegion(p)) || clanPerk(p, "invuln");
    }

    private boolean flightAllowed(Player p) {
        return p.hasPermission("region.bypass") || Tier.of(p).atLeast(Tier.PREMIUM);
    }

    private boolean invulnAllowed(Player p) {
        return p.hasPermission("region.bypass") || Tier.of(p).atLeast(Tier.KUZYA);
    }

    // ---------- Полёт ----------

    public void toggleFly(Player p) {
        if (flyers.contains(p.getUniqueId())) {
            disableFly(p, "&eПолёт выключен.");
            return;
        }
        if (!canFlyHere(p)) {
            if (!flightAllowed(p) && !clanPerk(p, "fly")) {
                p.sendMessage(T.m("&cПолёт доступен с группы &6Premium &cи выше в своём регионе, "
                        + "либо на базе клана, если лидер купил полёт."));
            } else {
                p.sendMessage(T.m("&cПолёт работает только на территории твоего региона или базы клана."));
            }
            return;
        }
        flyers.add(p.getUniqueId());
        p.setAllowFlight(true);
        p.sendMessage(T.m("&aПолёт включён. Он пропадёт, как только ты выйдешь из своего региона."));
    }

    public void disableFly(Player p, String msg) {
        if (!flyers.remove(p.getUniqueId())) return;
        GameMode gm = p.getGameMode();
        if (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) {
            if (p.isFlying()) {
                p.setFlying(false);
                markNoFall(p);
            }
            p.setAllowFlight(false);
        }
        if (msg != null) p.sendMessage(T.m(msg));
    }

    private void markNoFall(Player p) {
        final UUID id = p.getUniqueId();
        noFall.add(id);
        Bukkit.getScheduler().runTaskLater(pl, () -> noFall.remove(id), 200L);
    }

    // ---------- Неуязвимость ----------

    public void toggleInvuln(Player p) {
        if (invuln.contains(p.getUniqueId())) {
            disableInvuln(p, "&eНеуязвимость выключена.");
            return;
        }
        if (!canInvulnHere(p)) {
            if (!invulnAllowed(p) && !clanPerk(p, "invuln")) {
                p.sendMessage(T.m("&cНеуязвимость доступна группе &dКУЗЯ&c в своём регионе, "
                        + "либо на базе клана, если лидер её купил."));
            } else {
                p.sendMessage(T.m("&cНеуязвимость работает только на территории твоего региона или базы клана."));
            }
            return;
        }
        invuln.add(p.getUniqueId());
        p.sendMessage(T.m("&aНеуязвимость включена. Урон по тебе не проходит, но ты не можешь бить игроков. "
                + "Если ударишь — неуязвимость пропадёт."));
    }

    public void disableInvuln(Player p, String msg) {
        if (!invuln.remove(p.getUniqueId())) return;
        if (msg != null) p.sendMessage(T.m(msg));
    }

    // ---------- Проверки ----------

    /** Проверяет, что режимы всё ещё разрешены там, где игрок стоит. */
    public void recheck(Player p) {
        UUID id = p.getUniqueId();
        if (flyers.contains(id) && !canFlyHere(p)) {
            disableFly(p, "&eПолёт отключён: ты вне своего региона.");
        }
        if (invuln.contains(id) && !canInvulnHere(p)) {
            disableInvuln(p, "&eНеуязвимость отключена: ты вне своего региона.");
        }
    }

    public void tick() {
        for (UUID id : new ArrayList<>(flyers)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) flyers.remove(id);
            else recheck(p);
        }
        for (UUID id : new ArrayList<>(invuln)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) invuln.remove(id);
            else recheck(p);
        }
    }

    public void clear(Player p) {
        UUID id = p.getUniqueId();
        flyers.remove(id);
        invuln.remove(id);
        noFall.remove(id);
        dayPlayers.remove(id);
    }

    public void disableAll() {
        for (UUID id : new ArrayList<>(flyers)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) disableFly(p, null);
        }
        flyers.clear();
        invuln.clear();
        for (UUID id : new ArrayList<>(dayPlayers)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.resetPlayerTime();
        }
        dayPlayers.clear();
    }

    // ---------- Всегда день ----------

    public void updateTime(Player p, Region r) {
        if (r != null && r.get(Flag.DAY)) {
            p.setPlayerTime(6000L, false);
            dayPlayers.add(p.getUniqueId());
        } else if (dayPlayers.remove(p.getUniqueId())) {
            p.resetPlayerTime();
        }
    }

    public void refreshRegion(Region r) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (pl.mgr().at(p.getLocation()) == r) updateTime(p, r);
        }
    }
}
