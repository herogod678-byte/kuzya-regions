package ru.kuzya.regions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Вся защита регионов и их настройки. */
public final class ProtectionListener implements Listener {
    private final KuzyaRegions pl;
    private final RegionManager mgr;
    private final Map<UUID, Long> lastMsg = new HashMap<>();
    private final Map<UUID, Long> recentDeath = new HashMap<>();

    public ProtectionListener(KuzyaRegions pl) {
        this.pl = pl;
        this.mgr = pl.mgr();
    }

    // ---------- Помощники ----------

    private boolean bypass(Player p) {
        return p.hasPermission("region.bypass");
    }

    private boolean trusted(Player p, Region r) {
        return r.trusted(p.getUniqueId()) || bypass(p);
    }

    private void deny(Player p, String msg) {
        long now = System.currentTimeMillis();
        Long l = lastMsg.get(p.getUniqueId());
        if (l != null && now - l < 1000) return;
        lastMsg.put(p.getUniqueId(), now);
        p.sendMessage(T.m(msg));
    }

    private void denyForeign(Player p, Region r) {
        deny(p, "&c⛔ Это чужой регион, у вас нет доступа. &7Владелец: &f" + r.ownerName);
    }

    private boolean spawnZone(Location l) {
        int rad = pl.getConfig().getInt("spawn-protection-radius", 30);
        if (rad <= 0 || l.getWorld() == null) return false;
        World w = pl.mainWorld();
        if (!l.getWorld().equals(w)) return false;
        Location s = w.getSpawnLocation();
        return Math.abs(l.getBlockX() - s.getBlockX()) <= rad && Math.abs(l.getBlockZ() - s.getBlockZ()) <= rad;
    }

    /** Можно ли строить/ломать в этой точке. */
    private boolean canBuild(Player p, Location l) {
        Region r = mgr.at(l);
        if (r != null) {
            if (trusted(p, r)) return true;
            denyForeign(p, r);
            return false;
        }
        if (spawnZone(l) && !bypass(p)) {
            deny(p, "&c⛔ Это территория спавна, здесь нельзя строить.");
            return false;
        }
        return true;
    }

    private Player playerOf(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player sp) return sp;
        return null;
    }

    // ---------- Блоки ----------

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Region r = mgr.at(b);
        if (r != null && pl.isCenter(r, b)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(T.m("&eЭто мишень региона. Нажми по ней, чтобы открыть меню."));
            return;
        }
        if (!canBuild(e.getPlayer(), b.getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        UUID owner = pl.targetOwner(e.getItemInHand());
        if (owner != null) {
            placeTarget(e, owner);
            return;
        }
        if (!canBuild(p, e.getBlock().getLocation())) e.setCancelled(true);
    }

    private void placeClanTarget(BlockPlaceEvent e, Clan c) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (!pl.clans().isLeader(p, c)) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cМишень базы может поставить только лидер клана."));
            return;
        }
        World w = b.getWorld();
        if (!w.equals(pl.mainWorld())) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cБаза клана ставится только в основном мире."));
            return;
        }
        if (pl.clans().base(c) != null) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cБаза клана уже стоит."));
            return;
        }
        int rad = pl.getConfig().getInt("clan.base-radius", 50);
        Region o = mgr.findOverlap(w.getName(), b.getX(), b.getZ(), rad, null);
        if (o != null) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cБаза (радиус " + rad + ") пересекается с регионом &f" + o.ownerName
                    + "&c. Отойди дальше от чужих регионов и баз."));
            return;
        }
        if (pl.overlapsSpawn(w, b.getX(), b.getZ(), rad)) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cСлишком близко к спавну: база не должна заходить на территорию спавна."));
            return;
        }
        Region r = mgr.createClan(c.id, "Клан " + c.plain(), b, rad);
        pl.clans().syncRegion(c);
        p.sendMessage(T.m("&a&lБаза клана создана! &fРазмер: &e" + r.size() + "×" + r.size()
                + " &f(радиус " + rad + "). Клик по мишени — меню базы."));
        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    private void placeTarget(BlockPlaceEvent e, UUID owner) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Clan clan = pl.clans().byId(owner);
        if (clan != null) {
            placeClanTarget(e, clan);
            return;
        }
        if (!p.getUniqueId().equals(owner)) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cЭто мишень другого игрока."));
            return;
        }
        World w = b.getWorld();
        if (!w.equals(pl.mainWorld())) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cВ Незере, Энде и других мирах приваты не работают. "
                    + "Поставь мишень в основном мире."));
            return;
        }
        if (mgr.get(p.getUniqueId()) != null) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cУ тебя уже стоит регион."));
            return;
        }
        int rad = Tier.radius(p, pl.getConfig());
        Region c = mgr.findOverlap(w.getName(), b.getX(), b.getZ(), rad, null);
        if (c != null) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cРегион пересекается с регионом игрока &f" + c.ownerName
                    + "&c. Отойди дальше от чужих регионов."));
            return;
        }
        if (pl.overlapsSpawn(w, b.getX(), b.getZ(), rad)) {
            e.setCancelled(true);
            p.sendMessage(T.m("&cСлишком близко к спавну: регион не должен заходить на территорию спавна. "
                    + "Отойди подальше."));
            return;
        }
        Region r = mgr.create(p, b, rad);
        p.sendMessage(T.m("&a&lРегион создан! &fРазмер: &e" + r.size() + "×" + r.size()
                + " &f(радиус " + rad + ", группа " + Tier.groupName(p) + "&f)."));
        p.sendMessage(T.m("&fНажми &aЛКМ &fили &aПКМ &fпо мишени, чтобы открыть меню региона."));
        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        Block b = e.getClickedBlock();
        Action a = e.getAction();
        if (b == null) return;

        if (a == Action.PHYSICAL) {
            Region r = mgr.at(b);
            if (r != null && !trusted(p, r)) e.setCancelled(true);
            return;
        }
        if (a != Action.RIGHT_CLICK_BLOCK && a != Action.LEFT_CLICK_BLOCK) return;

        Region r = mgr.at(b);
        if (r == null) return;

        if (b.getType() == Material.TARGET && pl.isCenter(r, b)) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND) pl.menus().openFor(p, r);
            return;
        }
        if (a == Action.RIGHT_CLICK_BLOCK && !trusted(p, r)) {
            e.setUseInteractedBlock(Event.Result.DENY);
            e.setUseItemInHand(Event.Result.DENY);
            e.setCancelled(true);
            denyForeign(p, r);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (!canBuild(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!canBuild(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        Player p = e.getPlayer();
        if (p != null && !canBuild(p, e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Player p = playerOf(e.getRemover());
        if (p == null) return;
        Region r = mgr.at(e.getEntity().getLocation());
        if (r != null && !trusted(p, r)) {
            e.setCancelled(true);
            denyForeign(p, r);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof Player) return;
        Region r = mgr.at(e.getRightClicked().getLocation());
        if (r != null && !trusted(e.getPlayer(), r)) {
            e.setCancelled(true);
            denyForeign(e.getPlayer(), r);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        Region r = mgr.at(e.getRightClicked().getLocation());
        if (r != null && !trusted(e.getPlayer(), r)) {
            e.setCancelled(true);
            denyForeign(e.getPlayer(), r);
        }
    }

    // ---------- Взрывы, огонь, жидкости, поршни ----------

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> mgr.at(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> mgr.at(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (mgr.at(e.getBlock()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        BlockIgniteEvent.IgniteCause c = e.getCause();
        if (c == BlockIgniteEvent.IgniteCause.SPREAD || c == BlockIgniteEvent.IgniteCause.LAVA
                || c == BlockIgniteEvent.IgniteCause.LIGHTNING) {
            if (mgr.at(e.getBlock()) != null) e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        Region to = mgr.at(e.getToBlock());
        if (to != null && to != mgr.at(e.getBlock())) e.setCancelled(true);
    }

    private boolean pistonCrosses(Block piston, List<Block> blocks, BlockFace dir, boolean extend) {
        Region base = mgr.at(piston);
        if (extend && mgr.at(piston.getRelative(dir)) != base) return true;
        for (Block b : blocks) {
            if (mgr.at(b) != base) return true;
            if (extend && mgr.at(b.getRelative(dir)) != base) return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (pistonCrosses(e.getBlock(), e.getBlocks(), e.getDirection(), true)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (pistonCrosses(e.getBlock(), e.getBlocks(), e.getDirection(), false)) e.setCancelled(true);
    }

    // ---------- Урон, PvP, режимы ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        Player attacker = playerOf(e.getDamager());
        Entity victim = e.getEntity();

        if (attacker != null && pl.modes().isInvuln(attacker)) {
            pl.modes().disableInvuln(attacker, "&eНеуязвимость отключена: ты нанёс удар.");
            if (victim instanceof Player) {
                e.setCancelled(true);
                return;
            }
        }
        if (victim instanceof Player v) {
            Region r = mgr.at(v.getLocation());
            if (r != null && !r.get(Flag.PVP) && attacker != null && !attacker.equals(v)) {
                e.setCancelled(true);
                deny(attacker, "&cPvP в этом регионе отключено.");
            }
            return;
        }
        if (attacker == null || victim instanceof Enemy) return;
        Region r = mgr.at(victim.getLocation());
        if (r != null && !trusted(attacker, r)) {
            e.setCancelled(true);
            denyForeign(attacker, r);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        EntityDamageEvent.DamageCause c = e.getCause();
        if (c == EntityDamageEvent.DamageCause.VOID || c == EntityDamageEvent.DamageCause.SUICIDE
                || c == EntityDamageEvent.DamageCause.KILL) return;
        if (pl.modes().isInvuln(p)) {
            e.setCancelled(true);
            return;
        }
        if (c == EntityDamageEvent.DamageCause.FALL && pl.modes().consumeNoFall(p)) {
            e.setCancelled(true);
            return;
        }
        Region r = mgr.at(p.getLocation());
        if (r != null && r.get(Flag.NODAMAGE)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getFoodLevel() >= p.getFoodLevel()) return;
        Region r = mgr.at(p.getLocation());
        if (r != null && r.get(Flag.NOHUNGER)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (!(e.getEntity() instanceof Enemy)) return;
        String reason = e.getSpawnReason().name();
        if (reason.equals("SPAWNER_EGG") || reason.equals("SPAWN_EGG") || reason.equals("COMMAND")
                || reason.equals("CUSTOM") || reason.equals("DISPENSE_EGG")) return;
        Region r = mgr.at(e.getLocation());
        if (r != null && r.get(Flag.NOMOBS)) e.setCancelled(true);
    }

    // ---------- Предметы ----------

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        recentDeath.put(e.getEntity().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        Region r = mgr.at(p.getLocation());
        if (r != null && !r.get(Flag.ITEMS) && !trusted(p, r)) {
            e.setCancelled(true);
            deny(p, "&cВ этом регионе владелец запретил чужим выбрасывать вещи.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Region r = mgr.at(e.getItem().getLocation());
        if (r == null || r.get(Flag.ITEMS) || trusted(p, r)) return;
        UUID thrower = e.getItem().getThrower();
        if (thrower != null && thrower.equals(p.getUniqueId())) return;
        Long d = recentDeath.get(p.getUniqueId());
        if (d != null && System.currentTimeMillis() - d < 300_000L) return;
        e.setCancelled(true);
    }

    // ---------- Движение и телепорт ----------

    private void enterMessage(Player p, Region r) {
        if (r.owner.equals(p.getUniqueId())) {
            p.sendActionBar(T.m("&aТвой регион"));
        } else if (r.members.contains(p.getUniqueId())) {
            p.sendActionBar(T.m("&aРегион игрока &f" + r.ownerName + " &7(ты участник)"));
        } else {
            p.sendActionBar(T.m("&eВладелец региона: &f" + r.ownerName));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location f = e.getFrom();
        Location t = e.getTo();
        if (t == null) return;
        if (f.getBlockX() == t.getBlockX() && f.getBlockZ() == t.getBlockZ()) return;
        Player p = e.getPlayer();
        Region rf = mgr.at(f);
        Region rt = mgr.at(t);
        if (rf == rt) return;
        if (rt != null && rt.get(Flag.ENTRY) && !trusted(p, rt)) {
            e.setCancelled(true);
            p.sendActionBar(T.m("&c⛔ Вход в регион игрока " + rt.ownerName + " закрыт владельцем."));
            return;
        }
        if (rt != null) enterMessage(p, rt);
        pl.modes().updateTime(p, rt);
        pl.modes().recheck(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        final Player p = e.getPlayer();
        Location t = e.getTo();
        if (t == null) return;
        Region rt = mgr.at(t);
        if (rt != null && rt.get(Flag.ENTRY) && !trusted(p, rt) && mgr.at(e.getFrom()) != rt) {
            e.setCancelled(true);
            p.sendMessage(T.m("&c⛔ Вход в регион игрока " + rt.ownerName + " закрыт владельцем."));
            return;
        }
        Bukkit.getScheduler().runTask(pl, () -> {
            if (!p.isOnline()) return;
            pl.modes().recheck(p);
            pl.modes().updateTime(p, mgr.at(p.getLocation()));
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        final Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline()) return;
            pl.sync(p);
            pl.modes().recheck(p);
            pl.modes().updateTime(p, mgr.at(p.getLocation()));
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pl.modes().clear(e.getPlayer());
        lastMsg.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        pl.modes().recheck(e.getPlayer());
        pl.modes().updateTime(e.getPlayer(), mgr.at(e.getPlayer().getLocation()));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        final Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(pl, () -> pl.modes().recheck(p));
    }
}
