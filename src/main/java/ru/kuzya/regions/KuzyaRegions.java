package ru.kuzya.regions;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.PluginCommand;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class KuzyaRegions extends JavaPlugin {
    private RegionManager mgr;
    private Menus menus;
    private Modes modes;
    private ClanManager clans;
    private ClanMenus clanMenus;
    private Upgrades upgrades;
    private Eco eco;
    private boolean ecoTried;
    private NamespacedKey ownerKey;
    private final Map<UUID, Integer> growWarned = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ownerKey = new NamespacedKey(this, "target_owner");
        mgr = new RegionManager(this);
        mgr.load();
        modes = new Modes(this);
        menus = new Menus(this);
        clans = new ClanManager(this);
        clans.load();
        clans.syncAllRegions();
        clanMenus = new ClanMenus(this);
        upgrades = new Upgrades(this);

        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(clanMenus, this);
        getServer().getPluginManager().registerEvents(upgrades, this);
        ClanCommand cc = new ClanCommand(this);
        PluginCommand clanCmd = getCommand("clan");
        if (clanCmd != null) {
            clanCmd.setExecutor(cc);
            clanCmd.setTabCompleter(cc);
        }

        RegionCommand cmd = new RegionCommand(this);
        for (String n : List.of("region", "polet", "neuyaz")) {
            PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(cmd);
                pc.setTabCompleter(cmd);
            }
        }

        long iv = Math.max(2, getConfig().getInt("sync-interval-seconds", 5)) * 20L;
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) sync(p);
        }, 100L, iv);
        getServer().getScheduler().runTaskTimer(this, () -> modes.tick(), 20L, 20L);
        getServer().getScheduler().runTaskTimer(this, () -> upgrades.tick(), 40L, 40L);
        // раз в секунду вычищаем врагов из регионов с включённой настройкой «Без враждебных мобов»
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Region r : mgr.all()) {
                if (r.get(Flag.NOMOBS)) purgeHostile(r);
            }
        }, 40L, 20L);
        getLogger().info("KuzyaRegions включён.");
    }

    @Override
    public void onDisable() {
        if (modes != null) modes.disableAll();
        if (mgr != null) mgr.save();
        if (clans != null) clans.save();
        if (upgrades != null) upgrades.save();
    }

    public RegionManager mgr() { return mgr; }
    public Menus menus() { return menus; }
    public Modes modes() { return modes; }
    public ClanManager clans() { return clans; }
    public ClanMenus clanMenus() { return clanMenus; }
    public Upgrades upgrades() { return upgrades; }

    // ---------- Экономика (KuzyaShop через рефлексию) ----------

    public Eco eco() {
        if (eco == null && !ecoTried) {
            org.bukkit.plugin.Plugin shop = Bukkit.getPluginManager().getPlugin("KuzyaShop");
            if (shop != null && shop.isEnabled()) {
                ecoTried = true;
                try {
                    eco = new Eco(shop);
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    getLogger().warning("Не удалось подключить экономику KuzyaShop: " + ex.getMessage());
                }
            }
        }
        return eco;
    }

    public String coinsText(long v) {
        Eco e = eco();
        return e != null ? e.coinsText(v) : "&6" + Ui.num(v);
    }

    public String donateText(long cents) {
        Eco e = eco();
        return e != null ? e.donateText(cents) : "&a$" + String.format(java.util.Locale.US, "%.2f", cents / 100.0);
    }

    /** Списывает коины или донат. Пишет игроку причину, если не вышло. */
    public boolean charge(Player p, long coins, long cents, boolean donate) {
        Eco e = eco();
        if (e == null) {
            p.sendMessage(T.m("&cЭкономика недоступна (нужен плагин KuzyaShop)."));
            return false;
        }
        if (donate) {
            if (cents <= 0) {
                p.sendMessage(T.m("&cЭто нельзя купить за $, только за коины."));
                return false;
            }
            if (!e.takeDonate(p.getUniqueId(), cents)) {
                p.sendMessage(T.m("&cНедостаточно донат-баланса. Нужно: " + donateText(cents)));
                return false;
            }
        } else {
            if (!e.takeCoins(p.getUniqueId(), coins)) {
                p.sendMessage(T.m("&cНедостаточно коинов. Нужно: " + coinsText(coins)));
                return false;
            }
        }
        return true;
    }

    // ---------- API для других плагинов (через рефлексию) ----------

    /** Множитель денег с мобов от клана (1.0 — клана нет). */
    public double clanMoneyMult(UUID id) {
        return clans == null ? 1.0 : clans.moneyMult(id);
    }

    /** Цветное имя клана игрока или пустая строка. */
    public String clanTag(UUID id) {
        return clans == null ? "" : clans.tag(id);
    }

    /** Центр личного региона игрока или null. */
    public org.bukkit.Location homeLocation(UUID id) {
        Region r = mgr.get(id);
        if (r == null) return null;
        World w = Bukkit.getWorld(r.world);
        if (w == null) return null;
        return new org.bukkit.Location(w, r.x + 0.5, r.y + 1, r.z + 0.5);
    }

    public World mainWorld() {
        World w = Bukkit.getWorld(getConfig().getString("main-world", "world"));
        return w != null ? w : Bukkit.getWorlds().get(0);
    }

    /** Мгновенно удаляет (без дропа) всех враждебных мобов внутри региона. Боссы и мобы с именем не трогаются. */
    public void purgeHostile(Region r) {
        World w = Bukkit.getWorld(r.world);
        if (w == null) return;
        int minCx = (r.x - r.radius) >> 4;
        int maxCx = (r.x + r.radius) >> 4;
        int minCz = (r.z - r.radius) >> 4;
        int maxCz = (r.z + r.radius) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!w.isChunkLoaded(cx, cz)) continue;
                for (Entity e : w.getChunkAt(cx, cz).getEntities()) {
                    if (!(e instanceof Enemy) || e instanceof Boss || e instanceof Player) continue;
                    if (e.customName() != null) continue;
                    if (r.contains(r.world, e.getLocation().getBlockX(), e.getLocation().getBlockZ())) e.remove();
                }
            }
        }
    }

    public boolean isCenter(Region r, Block b) {
        return b.getX() == r.x && b.getY() == r.y && b.getZ() == r.z
                && b.getWorld().getName().equals(r.world);
    }

    public boolean canManage(Player p, Region r) {
        if (r.clan) {
            Clan c = clans.byId(r.owner);
            return p.hasPermission("region.bypass") || (c != null && clans.isLeader(p, c));
        }
        return p.getUniqueId().equals(r.owner) || p.hasPermission("region.bypass");
    }

    public boolean flagAllowed(Player p, Flag f) {
        return p.hasPermission("region.bypass") || Tier.of(p).atLeast(f.minTier);
    }

    public boolean overlapsSpawn(World w, int x, int z, int radius) {
        int s = getConfig().getInt("spawn-protection-radius", 30);
        if (s <= 0) return false;
        org.bukkit.Location sp = w.getSpawnLocation();
        return Math.abs(x - sp.getBlockX()) <= radius + s && Math.abs(z - sp.getBlockZ()) <= radius + s;
    }

    // ---------- Мишень (предмет) ----------

    public List<String> instructionLines() {
        int d = getConfig().getInt("sizes.default", 30);
        int v = getConfig().getInt("sizes.vip", 40);
        int p = getConfig().getInt("sizes.premium", 50);
        int k = getConfig().getInt("sizes.kuzya", 75);
        int s = getConfig().getInt("sizes.staff", 75);
        List<String> l = new ArrayList<>();
        l.add("&7Мишень твоего привата.");
        l.add("");
        l.add("&e1. &fПоставь мишень на землю — это будет");
        l.add("&fцентр региона. Он займёт в каждую");
        l.add("&fсторону от мишени (в блоках):");
        l.add("&7Игрок: &f" + d + " &8| &aVIP: &f" + v + " &8| &6Premium: &f" + p);
        l.add("&dКУЗЯ: &f" + k + " &8| &cПерсонал: &f" + s);
        l.add("&fПриват идёт от самого низа до самого");
        l.add("&fверха мира.");
        l.add("");
        l.add("&e2. &fНажми &aЛКМ &fили &aПКМ &fпо мишени —");
        l.add("&fоткроется меню: добавить игрока,");
        l.add("&fинформация, участники и настройки.");
        l.add("");
        l.add("&e3. &fОдин регион на игрока и только");
        l.add("&fв основном мире (не в Незере и Энде).");
        l.add("&7Все команды: &f/region help");
        return l;
    }

    public ItemStack createTargetItem(Player p) {
        return createTargetItem(p.getUniqueId(), "&c&lМишень региона");
    }

    public ItemStack createTargetItem(UUID owner, String title) {
        ItemStack it = new ItemStack(Material.TARGET);
        ItemMeta m = it.getItemMeta();
        m.displayName(T.c(title));
        List<Component> lore = new ArrayList<>();
        for (String s : instructionLines()) lore.add(T.c(s));
        m.lore(lore);
        m.addEnchant(Enchantment.UNBREAKING, 1, true);
        m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        m.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.toString());
        it.setItemMeta(m);
        return it;
    }

    /** Возвращает владельца мишени, если предмет — мишень региона. */
    public UUID targetOwner(ItemStack it) {
        if (it == null || it.getType() != Material.TARGET || !it.hasItemMeta()) return null;
        String s = it.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (s == null) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private boolean hasTargetItem(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            UUID o = targetOwner(it);
            if (o != null && o.equals(p.getUniqueId())) return true;
        }
        return false;
    }

    /** Мишень базы клана (выдаёт лидеру). */
    public void giveClanTarget(Player p, Clan c) {
        if (clans.base(c) != null) {
            p.sendMessage(T.m("&cБаза клана уже стоит."));
            return;
        }
        for (ItemStack it : p.getInventory().getContents()) {
            UUID o = targetOwner(it);
            if (o != null && o.equals(c.id)) {
                p.sendMessage(T.m("&cМишень базы уже есть у тебя в инвентаре."));
                return;
            }
        }
        if (p.getInventory().firstEmpty() == -1) {
            p.sendMessage(T.m("&cИнвентарь полон."));
            return;
        }
        p.getInventory().addItem(createTargetItem(c.id, "&6&lМишень базы клана"));
        p.sendMessage(T.m("&aМишень базы клана получена. Поставь её в основном мире — радиус &f"
                + getConfig().getInt("clan.base-radius", 50) + "&a."));
    }

    public void giveTarget(Player p) {
        Region r = mgr.get(p.getUniqueId());
        if (r != null) {
            p.sendMessage(T.m("&cУ тебя уже стоит регион: &f" + r.x + " " + r.y + " " + r.z
                    + "&c. Больше одного региона нельзя. Меню: &f/region menu"));
            return;
        }
        if (hasTargetItem(p)) {
            p.sendMessage(T.m("&cМишень уже есть у тебя в инвентаре. Поставь её на землю."));
            return;
        }
        if (p.getInventory().firstEmpty() == -1) {
            p.sendMessage(T.m("&cИнвентарь полон. Освободи слот и напиши &f/region &cещё раз."));
            return;
        }
        p.getInventory().addItem(createTargetItem(p));
        p.showTitle(Title.title(T.m("&6Мишень получена!"),
                T.m("&fИнструкция — в описании предмета и в чате"),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(600))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        p.sendMessage(T.m("&6&l▶ Мишень региона получена!"));
        for (String s : instructionLines()) p.sendMessage(T.m(s));
    }

    // ---------- Участники ----------

    public OfflinePlayer findPlayer(String name) {
        Player on = Bukkit.getPlayerExact(name);
        if (on != null) return on;
        @SuppressWarnings("deprecation")
        OfflinePlayer op = Bukkit.getOfflinePlayer(name);
        if (op.isOnline() || op.hasPlayedBefore()) return op;
        return null;
    }

    /** Возвращает текст ошибки или null, если всё хорошо. */
    public String addMember(Region r, OfflinePlayer t) {
        if (t.getUniqueId().equals(r.owner)) return "Ты уже владелец этого региона.";
        if (r.members.contains(t.getUniqueId())) return "Этот игрок уже добавлен в регион.";
        int max = getConfig().getInt("max-members", 36);
        if (r.members.size() >= max) return "Достигнут лимит участников (" + max + ").";
        r.members.add(t.getUniqueId());
        mgr.save();
        Player on = t.getPlayer();
        if (on != null) {
            on.sendMessage(T.m("&aТебя добавили в регион игрока &f" + r.ownerName
                    + "&a. Теперь ты можешь там строить."));
        }
        return null;
    }

    public String removeMember(Region r, UUID u) {
        if (!r.members.remove(u)) return "Этого игрока нет в регионе.";
        mgr.save();
        Player on = Bukkit.getPlayer(u);
        if (on != null) {
            on.sendMessage(T.m("&cТебя убрали из региона игрока &f" + r.ownerName + "&c."));
        }
        return null;
    }

    // ---------- Информация ----------

    public List<String> infoLines(Region r) {
        List<String> l = new ArrayList<>();
        l.add("&7Владелец: &f" + r.ownerName);
        l.add("&7Размер: &f" + r.size() + "×" + r.size() + " &7(радиус " + r.radius + ")");
        l.add("&7Высота: &fот самого низа до самого верха мира");
        l.add("&7Центр: &f" + r.x + " " + r.y + " " + r.z);
        l.add("&7Участников: &f" + r.members.size());
        l.add("");
        l.add("&7Настройки:");
        for (Flag f : Flag.values()) {
            l.add("&8 • &7" + f.title + ": " + (r.get(f) ? "&aвкл" : "&cвыкл"));
        }
        return l;
    }

    // ---------- Смена группы ----------

    public void sync(Player p) {
        Region r = mgr.get(p.getUniqueId());
        if (r == null) return;
        boolean changed = false;
        if (!r.ownerName.equals(p.getName())) {
            r.ownerName = p.getName();
            changed = true;
        }
        Tier t = Tier.of(p);
        if (!p.hasPermission("region.bypass")) {
            for (Flag f : Flag.values()) {
                if (!t.atLeast(f.minTier) && r.get(f) != f.def) {
                    r.set(f, f.def);
                    changed = true;
                    p.sendMessage(T.m("&eНастройка региона «" + f.title
                            + "» сброшена: она недоступна для твоей группы."));
                    modes.refreshRegion(r);
                }
            }
        }
        int want = Tier.radius(p, getConfig());
        if (want != r.radius) {
            int target = want;
            Region blocker = null;
            if (want > r.radius) {
                // растём до наибольшего радиуса, который не пересекает чужие регионы, базы кланов и спавн
                target = r.radius;
                World w = Bukkit.getWorld(r.world);
                for (int cand = want; cand > r.radius; cand--) {
                    Region c = mgr.findOverlap(r.world, r.x, r.z, cand, r);
                    boolean spawn = w != null && overlapsSpawn(w, r.x, r.z, cand);
                    if (c == null && !spawn) {
                        target = cand;
                        break;
                    }
                    if (blocker == null) blocker = c;
                }
            }
            if (target != r.radius) {
                mgr.setRadius(r, target);
                changed = true;
                if (target == want) {
                    growWarned.remove(r.owner);
                    p.sendMessage(T.m("&aТвоя группа: &f" + Tier.groupName(p) + "&a. Размер региона изменён: &f"
                            + r.size() + "×" + r.size() + " &a(радиус " + target + ")."));
                } else {
                    p.sendMessage(T.m("&eРегион расширен только до радиуса &f" + target + "&e из &f" + want
                            + "&e: дальше мешает чужой регион или спавн. Когда место освободится, он вырастет сам."));
                    growWarned.put(r.owner, want);
                }
            } else if (want > r.radius) {
                Integer warned = growWarned.get(r.owner);
                if (warned == null || warned != want) {
                    growWarned.put(r.owner, want);
                    p.sendMessage(T.m("&eТвоя группа даёт больший регион (радиус " + want
                            + "), но рядом "
                            + (blocker != null ? "регион &f" + blocker.ownerName : "территория спавна")
                            + "&e. Размер пока не изменён, вырастет сам, когда место освободится."));
                }
            }
        }
        if (changed) mgr.save();
    }
}
