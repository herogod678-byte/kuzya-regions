package ru.kuzya.regions;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;

/** Меню кланов. ЛКМ — платим коинами, ПКМ — донатом ($). */
public final class ClanMenus implements Listener {
    private final KuzyaRegions pl;
    private final Set<UUID> pendingName = new HashSet<>();
    private final Map<UUID, Long> confirm = new HashMap<>();

    public ClanMenus(KuzyaRegions pl) {
        this.pl = pl;
    }

    private ClanManager cm() {
        return pl.clans();
    }

    private ClanHolder holder(String type, UUID ref, int size, String title) {
        ClanHolder h = new ClanHolder(type, ref);
        Inventory inv = Bukkit.createInventory(h, size, T.m(title));
        h.setInventory(inv);
        for (int i = 0; i < size; i++) inv.setItem(i, Ui.filler());
        return h;
    }

    private String priceLore(String path) {
        return "&7Цена: " + pl.coinsText(pl.getConfig().getLong(path + ".coins", 0))
                + " &7или " + pl.donateText(pl.getConfig().getLong(path + ".donate", 0));
    }

    private boolean pay(Player p, String path, ClickType ct) {
        long c = pl.getConfig().getLong(path + ".coins", 0);
        long d = pl.getConfig().getLong(path + ".donate", 0);
        boolean donate = ct == ClickType.RIGHT || ct == ClickType.SHIFT_RIGHT;
        return pl.charge(p, c, d, donate);
    }

    // ---------- Вход ----------

    public void open(Player p) {
        Clan c = cm().of(p.getUniqueId());
        if (c == null) openNone(p);
        else openMain(p, c);
    }

    public void openNone(Player p) {
        ClanHolder h = holder("none", p.getUniqueId(), 27, "&8Кланы");
        Inventory inv = h.getInventory();
        long cost = pl.getConfig().getLong("clan.create-cost", 250000);
        inv.setItem(11, Ui.item(Material.WHITE_BANNER, "&aСоздать клан",
                "&7Цена: " + pl.coinsText(cost),
                "&7Имя — до " + pl.getConfig().getInt("clan.name-max", 8) + " символов,",
                "&7можно с цветами (&f&&7-коды).", "", "&eКлик — создать"));
        Clan inv2 = cm().pendingInvite(p.getUniqueId());
        if (inv2 != null) {
            inv.setItem(15, Ui.glow(Ui.item(Material.LIME_BANNER, "&aПринять приглашение в клан " + inv2.name,
                    "&7Участников: &f" + inv2.members.size() + "/" + inv2.slots, "", "&eКлик — вступить")));
        } else {
            inv.setItem(15, Ui.item(Material.PAPER, "&7Приглашений нет",
                    "&7Попроси лидера клана пригласить тебя", "&7через &f/clan &7→ Участники."));
        }
        inv.setItem(13, Ui.item(Material.BOOK, "&bО кланах",
                "&7Своя большая база от " + pl.getConfig().getInt("clan.base-radius", 50) + " блоков,",
                "&7общий полёт и неуязвимость на базе,",
                "&7бонус к деньгам с мобов для всех.", "&6Война кланов — скоро!"));
        p.openInventory(inv);
    }

    public void openMain(Player p, Clan c) {
        ClanHolder h = holder("main", c.id, 36, "&8Клан " + c.name);
        Inventory inv = h.getInventory();
        boolean leader = cm().isLeader(p, c);
        inv.setItem(10, Ui.item(Material.PLAYER_HEAD, "&aУчастники",
                "&7Мест занято: &f" + c.members.size() + "/" + c.slots, "", "&eКлик — открыть"));
        inv.setItem(12, Ui.item(Material.RED_BED, "&6База клана",
                cm().base(c) == null ? "&7Базы ещё нет." : "&7Радиус: &f" + cm().base(c).radius, "", "&eКлик — открыть"));
        inv.setItem(14, Ui.item(Material.EMERALD, "&bБонус клана",
                "&7Множитель денег с мобов: &fx" + String.format(java.util.Locale.US, "%.2f", 1.0 + c.moneyLevel * cm().moneyStep()),
                "", "&eКлик — открыть"));
        inv.setItem(16, Ui.item(Material.IRON_SWORD, "&cВойна кланов", "&7Скоро!"));
        if (leader) {
            inv.setItem(31, Ui.item(Material.BARRIER, "&cРаспустить клан", "&7Клан и его база будут удалены.", "", "&eКлик дважды — подтвердить"));
        } else {
            inv.setItem(31, Ui.item(Material.OAK_DOOR, "&cПокинуть клан", "", "&eКлик дважды — подтвердить"));
        }
        p.openInventory(inv);
    }

    public void openMembers(Player p, Clan c) {
        ClanHolder h = holder("members", c.id, 54, "&8Участники клана");
        Inventory inv = h.getInventory();
        boolean leader = cm().isLeader(p, c);
        int slot = 0;
        for (UUID u : c.members) {
            if (slot >= 45) break;
            h.ids.add(u);
            String n = Bukkit.getOfflinePlayer(u).getName();
            if (n == null) n = u.toString().substring(0, 8);
            boolean isL = u.equals(c.leader);
            if (leader && !isL) {
                inv.setItem(slot, Ui.head(u, "&f" + n, "&7Участник", "", "&cКлик — исключить"));
            } else {
                inv.setItem(slot, Ui.head(u, "&f" + n, isL ? "&6Лидер" : "&7Участник"));
            }
            slot++;
        }
        if (leader) {
            inv.setItem(47, Ui.item(Material.NAME_TAG, "&aПригласить игрока", "&7Из тех, кто сейчас онлайн.", "", "&eКлик — выбрать"));
            inv.setItem(51, Ui.item(Material.CHEST, "&6Купить место (+1)",
                    "&7Сейчас мест: &f" + c.slots + "/" + cm().maxSlots(),
                    priceLore("clan.slot-price"), "", "&eЛКМ — за коины", "&eПКМ — за $"));
        }
        inv.setItem(49, Ui.back());
        p.openInventory(inv);
    }

    public void openInvite(Player p, Clan c) {
        ClanHolder h = holder("invite", c.id, 54, "&8Пригласить в клан");
        Inventory inv = h.getInventory();
        int slot = 0;
        for (Player on : Bukkit.getOnlinePlayers()) {
            if (slot >= 45) break;
            if (cm().of(on.getUniqueId()) != null) continue;
            h.ids.add(on.getUniqueId());
            inv.setItem(slot++, Ui.head(on.getUniqueId(), "&f" + on.getName(), "&eКлик — отправить приглашение"));
        }
        inv.setItem(49, Ui.back());
        p.openInventory(inv);
    }

    public void openPerks(Player p, Clan c) {
        ClanHolder h = holder("perks", c.id, 27, "&8Бонус клана");
        Inventory inv = h.getInventory();
        int max = cm().maxMoneyLevel();
        double step = cm().moneyStep();
        boolean full = c.moneyLevel >= max;
        inv.setItem(13, Ui.item(Material.EMERALD, "&bМножитель денег с мобов",
                "&7Для всех участников клана, складывается", "&7с бонусом привилегии (умножается).",
                "&7Сейчас: &fx" + String.format(java.util.Locale.US, "%.2f", 1.0 + c.moneyLevel * step)
                        + " &8(уровень " + c.moneyLevel + "/" + max + ")",
                full ? "&aМаксимум!" : "&7Следующий: &fx" + String.format(java.util.Locale.US, "%.2f", 1.0 + (c.moneyLevel + 1) * step),
                priceLore("clan.money-perk.price"), "", cm().isLeader(p, c) ? "&eЛКМ — за коины, ПКМ — за $" : "&7Покупает лидер"));
        inv.setItem(22, Ui.back());
        p.openInventory(inv);
    }

    public void openBase(Player p, Clan c) {
        Region r = cm().base(c);
        ClanHolder h = holder("base", c.id, 45, "&8База клана");
        Inventory inv = h.getInventory();
        boolean leader = cm().isLeader(p, c);
        if (r == null) {
            inv.setItem(22, Ui.item(Material.TARGET, "&aПолучить мишень базы",
                    "&7Поставь её в основном мире —", "&7появится база радиусом &f" + pl.getConfig().getInt("clan.base-radius", 50) + "&7.",
                    "&7База не может пересекаться с чужими", "&7регионами и кланами.", "",
                    leader ? "&eКлик — получить" : "&7Получает лидер"));
        } else {
            inv.setItem(4, Ui.item(Material.BOOK, "&bБаза клана",
                    "&7Радиус: &f" + r.radius + " &7(" + r.size() + "×" + r.size() + ")",
                    "&7Центр: &f" + r.x + " " + r.y + " " + r.z));
            if (leader) {
                String[] lines = {priceLore("clan.expand-price"), "", "&eЛКМ — за коины", "&eПКМ — за $"};
                inv.setItem(10, Ui.item(Material.GREEN_STAINED_GLASS_PANE, "&aРасширить на +1", lines));
                inv.setItem(11, Ui.item(Material.LIME_STAINED_GLASS_PANE, "&aРасширить на +5",
                        "&7Цена ×5 от цены за 1 блок.", "", "&eЛКМ — за коины", "&eПКМ — за $"));
                inv.setItem(13, Ui.item(Material.COMPARATOR, "&6Настройки базы", "&7PvP, предметы, вход, мобы...", "", "&eКлик — открыть"));
                inv.setItem(15, Ui.item(Material.ELYTRA, "&bПолёт на базе " + (r.ups.containsKey("fly") ? "&a(куплен)" : ""),
                        "&7Команда &f/polet &7для всех участников", "&7внутри базы.", priceLore("clan.fly-price"), "",
                        r.ups.containsKey("fly") ? "&aУже куплено" : "&eЛКМ — за коины, ПКМ — за $"));
                inv.setItem(16, Ui.item(Material.TOTEM_OF_UNDYING, "&dНеуязвимость на базе " + (r.ups.containsKey("invuln") ? "&a(куплена)" : ""),
                        "&7Команда &f/neuyaz &7для всех участников", "&7внутри базы.", priceLore("clan.invuln-price"), "",
                        r.ups.containsKey("invuln") ? "&aУже куплено" : "&eЛКМ — за коины, ПКМ — за $"));
                inv.setItem(31, Ui.item(Material.TNT, "&cУдалить базу", "&7Мишень пропадёт. Клан останется.", "", "&eКлик дважды — подтвердить"));
                inv.setItem(29, Ui.item(Material.POTION, "&dЭффекты базы", "&7Скорость, регенерация и другое", "&7для участников клана на базе.", "", "&eКлик — открыть"));
            } else {
                inv.setItem(22, Ui.item(Material.PAPER, "&7Управляет лидер клана"));
            }
        }
        inv.setItem(40, Ui.back());
        p.openInventory(inv);
    }

    public void openFlags(Player p, Clan c) {
        Region r = cm().base(c);
        if (r == null) {
            openBase(p, c);
            return;
        }
        ClanHolder h = holder("flags", c.id, 27, "&8Настройки базы клана");
        Inventory inv = h.getInventory();
        Flag[] fl = Flag.values();
        for (int i = 0; i < fl.length; i++) {
            Flag f = fl[i];
            boolean un = r.ups.containsKey("flag_" + f.name());
            boolean on = r.get(f);
            java.util.List<String> lore = new java.util.ArrayList<>();
            for (String d : f.desc) lore.add("&7" + d);
            lore.add("");
            if (un) {
                lore.add("&7Сейчас: " + (on ? "&aВключено" : "&cВыключено"));
                lore.add("&eКлик — переключить");
            } else {
                lore.add("&cНе куплено");
                lore.add(priceLore("clan.flag-price"));
                lore.add("&eЛКМ — за коины, ПКМ — за $");
            }
            org.bukkit.inventory.ItemStack it = Ui.item(f.icon, (un ? (on ? "&a" : "&c") : "&8") + f.title, lore);
            if (un && on) Ui.glow(it);
            inv.setItem(10 + i, it);
        }
        inv.setItem(22, Ui.back());
        p.openInventory(inv);
    }

    // ---------- Клики ----------

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ClanHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof ClanHolder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != top) return;
        int s = e.getRawSlot();
        ClickType ct = e.getClick();
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
        if (h.type.equals("none") || h.type.equals("upgrades") || h.type.equals("fx")) {
            if (h.type.equals("none")) clickNone(p, s);
            else pl.upgrades().click(p, h, s, ct);
            return;
        }
        Clan c = cm().byId(h.ref);
        if (c == null || !c.members.contains(p.getUniqueId())) {
            p.closeInventory();
            return;
        }
        boolean leader = cm().isLeader(p, c);
        switch (h.type) {
            case "main":
                if (s == 10) openMembers(p, c);
                else if (s == 12) openBase(p, c);
                else if (s == 14) openPerks(p, c);
                else if (s == 16) p.sendMessage(T.m("&eВойна кланов — скоро!"));
                else if (s == 31) {
                    if (twice(p, "leave")) {
                        if (leader) cm().disband(c);
                        else {
                            cm().leave(p.getUniqueId());
                            p.sendMessage(T.m("&eТы покинул клан &f" + c.name + "&e."));
                        }
                        p.closeInventory();
                    }
                }
                break;
            case "members":
                if (s == 49) openMain(p, c);
                else if (s == 47 && leader) openInvite(p, c);
                else if (s == 51 && leader) {
                    if (c.slots >= cm().maxSlots()) {
                        p.sendMessage(T.m("&cДостигнут максимум мест."));
                    } else if (pay(p, "clan.slot-price", ct)) {
                        c.slots++;
                        cm().save();
                        p.sendMessage(T.m("&aКуплено место. Теперь мест: &f" + c.slots));
                    }
                    openMembers(p, c);
                } else if (leader && s >= 0 && s < h.ids.size() && s < 45) {
                    UUID u = h.ids.get(s);
                    if (!u.equals(c.leader)) {
                        cm().leave(u);
                        Player t = Bukkit.getPlayer(u);
                        if (t != null) t.sendMessage(T.m("&cТебя исключили из клана &f" + c.name + "&c."));
                    }
                    openMembers(p, c);
                }
                break;
            case "invite":
                if (s == 49) openMembers(p, c);
                else if (leader && s >= 0 && s < h.ids.size() && s < 45) {
                    Player t = Bukkit.getPlayer(h.ids.get(s));
                    if (t != null) sendInvite(p, t, c);
                }
                break;
            case "perks":
                if (s == 22) openMain(p, c);
                else if (s == 13 && leader) {
                    if (c.moneyLevel >= cm().maxMoneyLevel()) {
                        p.sendMessage(T.m("&aУже максимальный уровень."));
                    } else if (pay(p, "clan.money-perk.price", ct)) {
                        c.moneyLevel++;
                        cm().save();
                        p.sendMessage(T.m("&aБонус клана повышен!"));
                    }
                    openPerks(p, c);
                }
                break;
            case "base":
                clickBase(p, c, s, ct);
                break;
            case "flags":
                clickFlags(p, c, s, ct);
                break;
            default:
                break;
        }
    }

    private void clickNone(Player p, int s) {
        if (s == 11) {
            long cost = pl.getConfig().getLong("clan.create-cost", 250000);
            if (pl.eco() == null) {
                p.sendMessage(T.m("&cЭкономика недоступна."));
                return;
            }
            if (pl.eco().coins(p.getUniqueId()) < cost) {
                p.sendMessage(T.m("&cНужно " + pl.coinsText(cost) + "&c, у тебя меньше."));
                return;
            }
            pendingName.add(p.getUniqueId());
            p.closeInventory();
            p.sendMessage(T.m("&6&l▶ Напиши в чат название клана."));
            p.sendMessage(T.m("&7До &f" + pl.getConfig().getInt("clan.name-max", 8)
                    + " &7символов (цветовые коды не считаются). Можно с цветом:"));
            p.sendMessage(T.m("&f&&7+код: &0&0 &1&1 &2&2 &3&3 &4&4 &5&5 &6&6 &7&7 &8&8 &9&9 &a&a &b&b &c&c &d&d &e&e &f&f &7| &l&l"));
            p.sendMessage(T.m("&7Пример: &f&6Кузя&c! &7→ " + "&6Кузя&c!"));
            p.sendMessage(T.m("&7Для отмены напиши: &cотмена"));
        } else if (s == 15) {
            Clan inv = cm().pendingInvite(p.getUniqueId());
            if (inv == null) return;
            String err = cm().join(p, inv);
            if (err != null) {
                p.sendMessage(T.m("&c" + err));
                return;
            }
            p.sendMessage(T.m("&aТы вступил в клан &f" + inv.name + "&a!"));
            for (UUID u : inv.members) {
                Player m = Bukkit.getPlayer(u);
                if (m != null && m != p) m.sendMessage(T.m("&a" + p.getName() + " вступил в клан."));
            }
            openMain(p, inv);
        }
    }

    private boolean twice(Player p, String what) {
        long now = System.currentTimeMillis();
        String key = p.getUniqueId() + what;
        Long t = confirm.get(p.getUniqueId());
        if (t != null && now - t < 8000 && confirmKey.equals(key)) {
            confirm.remove(p.getUniqueId());
            return true;
        }
        confirm.put(p.getUniqueId(), now);
        confirmKey = key;
        p.sendMessage(T.m("&eНажми ещё раз в течение 8 секунд, чтобы подтвердить."));
        return false;
    }

    private String confirmKey = "";

    private void clickBase(Player p, Clan c, int s, ClickType ct) {
        Region r = cm().base(c);
        boolean leader = cm().isLeader(p, c);
        if (s == 40) {
            openMain(p, c);
            return;
        }
        if (!leader) return;
        if (r == null) {
            if (s == 22) pl.giveClanTarget(p, c);
            return;
        }
        if (s == 10 || s == 11) {
            int n = s == 10 ? 1 : 5;
            expand(p, c, r, n, ct);
            openBase(p, c);
        } else if (s == 13) {
            openFlags(p, c);
        } else if (s == 29) {
            pl.upgrades().openFx(p, r);
        } else if (s == 15 || s == 16) {
            String k = s == 15 ? "fly" : "invuln";
            if (r.ups.containsKey(k)) {
                p.sendMessage(T.m("&aУже куплено."));
            } else if (pay(p, s == 15 ? "clan.fly-price" : "clan.invuln-price", ct)) {
                r.ups.put(k, 1);
                pl.mgr().save();
                p.sendMessage(T.m("&aКуплено! Участники клана могут использовать &f" + (s == 15 ? "/polet" : "/neuyaz") + " &aна базе."));
            }
            openBase(p, c);
        } else if (s == 31) {
            if (twice(p, "base")) {
                pl.mgr().delete(r);
                pl.modes().refreshRegion(r);
                p.sendMessage(T.m("&eБаза клана удалена."));
                openBase(p, c);
            }
        }
    }

    private void expand(Player p, Clan c, Region r, int n, ClickType ct) {
        int max = pl.getConfig().getInt("clan.base-max-radius", 150);
        int nr = r.radius + n;
        if (nr > max) {
            p.sendMessage(T.m("&cМаксимальный радиус базы: &f" + max));
            return;
        }
        Region o = pl.mgr().findOverlap(r.world, r.x, r.z, nr, r);
        if (o != null) {
            p.sendMessage(T.m("&cРасширение пересекается с регионом &f" + o.ownerName + "&c. Нельзя."));
            return;
        }
        org.bukkit.World w = Bukkit.getWorld(r.world);
        if (w != null && pl.overlapsSpawn(w, r.x, r.z, nr)) {
            p.sendMessage(T.m("&cРасширение заходит на территорию спавна. Нельзя."));
            return;
        }
        long coins = pl.getConfig().getLong("clan.expand-price.coins", 10000) * n;
        long cents = pl.getConfig().getLong("clan.expand-price.donate", 25) * n;
        boolean donate = ct == ClickType.RIGHT || ct == ClickType.SHIFT_RIGHT;
        if (!pl.charge(p, coins, cents, donate)) return;
        pl.mgr().setRadius(r, nr);
        p.sendMessage(T.m("&aБаза расширена: радиус &f" + nr + " &a(" + r.size() + "×" + r.size() + ")."));
    }

    private void clickFlags(Player p, Clan c, int s, ClickType ct) {
        Region r = cm().base(c);
        if (s == 22) {
            openBase(p, c);
            return;
        }
        if (r == null || !cm().isLeader(p, c)) return;
        Flag[] fl = Flag.values();
        if (s < 10 || s >= 10 + fl.length) return;
        Flag f = fl[s - 10];
        String k = "flag_" + f.name();
        if (r.ups.containsKey(k)) {
            r.set(f, !r.get(f));
            if (f == Flag.NOMOBS && r.get(f)) pl.purgeHostile(r);
            pl.mgr().save();
            pl.modes().refreshRegion(r);
        } else if (pay(p, "clan.flag-price", ct)) {
            r.ups.put(k, 1);
            pl.mgr().save();
            p.sendMessage(T.m("&aНастройка «" + f.title + "» куплена."));
        }
        openFlags(p, c);
    }

    // ---------- Приглашения ----------

    public void sendInvite(Player from, Player to, Clan c) {
        if (cm().of(to.getUniqueId()) != null) {
            from.sendMessage(T.m("&cИгрок уже в клане."));
            return;
        }
        if (c.members.size() >= c.slots) {
            from.sendMessage(T.m("&cВ клане нет свободных мест. Купи место в меню участников."));
            return;
        }
        cm().invite(from, to, c);
        from.sendMessage(T.m("&aПриглашение отправлено игроку &f" + to.getName() + "&a."));
        Component msg = T.m("&6" + from.getName() + " &fприглашает тебя в клан &f" + c.name + "&f. ")
                .append(T.m("&a&l[ПРИНЯТЬ]").clickEvent(ClickEvent.runCommand("/clan accept")))
                .append(T.m(" &7(или &f/clan accept&7, действует 2 минуты)"));
        to.sendMessage(msg);
    }

    public void accept(Player p) {
        Clan inv = cm().pendingInvite(p.getUniqueId());
        if (inv == null) {
            p.sendMessage(T.m("&cУ тебя нет приглашений."));
            return;
        }
        String err = cm().join(p, inv);
        if (err != null) {
            p.sendMessage(T.m("&c" + err));
            return;
        }
        p.sendMessage(T.m("&aТы вступил в клан &f" + inv.name + "&a!"));
        for (UUID u : inv.members) {
            Player m = Bukkit.getPlayer(u);
            if (m != null && m != p) m.sendMessage(T.m("&a" + p.getName() + " вступил в клан."));
        }
    }

    // ---------- Ввод названия ----------

    @EventHandler(priority = EventPriority.LOWEST)
    @SuppressWarnings("deprecation")
    public void onChat(AsyncPlayerChatEvent e) {
        final Player p = e.getPlayer();
        if (!pendingName.remove(p.getUniqueId())) return;
        e.setCancelled(true);
        final String msg = e.getMessage().trim();
        Bukkit.getScheduler().runTask(pl, () -> handleName(p, msg));
    }

    private void handleName(Player p, String raw) {
        if (raw.equalsIgnoreCase("отмена") || raw.equalsIgnoreCase("cancel")) {
            p.sendMessage(T.m("&7Отменено."));
            return;
        }
        if (cm().of(p.getUniqueId()) != null) return;
        String err = cm().checkName(raw);
        if (err != null) {
            p.sendMessage(T.m("&c" + err + " &7Попробуй ещё раз через &f/clan"));
            return;
        }
        long cost = pl.getConfig().getLong("clan.create-cost", 250000);
        if (!pl.charge(p, cost, 0, false)) return;
        Clan c = cm().create(p, raw);
        p.sendMessage(T.m("&a&lКлан создан! &fНазвание: " + c.name));
        p.sendMessage(T.m("&7Открой &f/clan &7→ База клана, чтобы получить мишень базы."));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pendingName.remove(e.getPlayer().getUniqueId());
        confirm.remove(e.getPlayer().getUniqueId());
    }
}
