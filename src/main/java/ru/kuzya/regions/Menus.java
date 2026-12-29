package ru.kuzya.regions;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/** Меню мишени: информация, участники, добавление, настройки, удаление. */
public final class Menus implements Listener {
    private final KuzyaRegions pl;
    private final Set<UUID> pendingAdd = new HashSet<>();

    public Menus(KuzyaRegions pl) {
        this.pl = pl;
    }

    // ---------- Предметы ----------

    private static ItemStack item(Material m, String name, String... lore) {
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

    private static ItemStack filler() {
        return item(Material.GRAY_STAINED_GLASS_PANE, " ");
    }

    private static ItemStack back() {
        return item(Material.ARROW, "&7« Назад");
    }

    private ItemStack head(UUID id, String name, String... lore) {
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

    private MenuHolder holder(String type, Region r, int size, String title) {
        MenuHolder h = new MenuHolder(type, r.owner);
        Inventory inv = Bukkit.createInventory(h, size, T.m(title));
        h.setInventory(inv);
        for (int i = 0; i < size; i++) inv.setItem(i, filler());
        return h;
    }

    private String memberName(UUID u) {
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n != null ? n : u.toString().substring(0, 8);
    }

    // ---------- Открытие меню ----------

    /** Клик по мишени: владелец видит всё, участник — только информацию. */
    public void openFor(Player p, Region r) {
        if (r.clan) {
            Clan c = pl.clans().byId(r.owner);
            if (c != null && c.members.contains(p.getUniqueId())) pl.clanMenus().openBase(p, c);
            else p.sendMessage(T.m("&c⛔ Это база клана &f" + r.ownerName + "&c. У вас нет доступа."));
            return;
        }
        if (pl.canManage(p, r)) {
            openMain(p, r);
        } else if (r.trusted(p.getUniqueId())) {
            openInfo(p, r);
        } else {
            p.sendMessage(T.m("&c⛔ Это чужой регион. Владелец: &f" + r.ownerName + "&c. У вас нет доступа."));
        }
    }

    public void openMain(Player p, Region r) {
        MenuHolder h = holder("main", r, 27, "&8Мишень региона");
        Inventory inv = h.getInventory();
        inv.setItem(10, item(Material.BOOK, "&bИнформация о регионе",
                "&7Размер, центр, настройки.", "", "&eКлик — открыть"));
        inv.setItem(12, item(Material.PLAYER_HEAD, "&aУчастники региона",
                "&7Участников: &f" + r.members.size(), "", "&eКлик — открыть список"));
        inv.setItem(14, item(Material.NAME_TAG, "&eДобавить игрока",
                "&7Дать другу право строить", "&7и ломать в твоём регионе.", "", "&eКлик — выбрать игрока"));
        inv.setItem(16, item(Material.COMPARATOR, "&6Настройки региона",
                "&7PvP, предметы, вход, мобы и другое.", "", "&eКлик — открыть"));
        inv.setItem(20, item(Material.NETHER_STAR, "&dУлучшения",
                "&7Сердца и эффекты региона.", "", "&eКлик — открыть"));
        inv.setItem(22, item(Material.BARRIER, "&cУдалить регион",
                "&7Регион и мишень будут удалены.", "", "&eКлик — удалить"));
        p.openInventory(inv);
    }

    public void openInfo(Player p, Region r) {
        MenuHolder h = holder("info", r, 27, "&8Информация о регионе");
        Inventory inv = h.getInventory();
        List<String> lines = pl.infoLines(r);
        inv.setItem(13, item(Material.BOOK, "&bРегион игрока &f" + r.ownerName, lines.toArray(new String[0])));
        inv.setItem(22, back());
        p.openInventory(inv);
    }

    public void openMembers(Player p, Region r) {
        MenuHolder h = holder("members", r, 54, "&8Участники региона");
        Inventory inv = h.getInventory();
        boolean manage = pl.canManage(p, r);
        int slot = 0;
        for (UUID u : r.members) {
            if (slot >= 45) break;
            h.ids.add(u);
            inv.setItem(slot, manage
                    ? head(u, "&f" + memberName(u), "&7Участник региона", "", "&cКлик — убрать из региона")
                    : head(u, "&f" + memberName(u), "&7Участник региона"));
            slot++;
        }
        if (r.members.isEmpty()) {
            inv.setItem(22, item(Material.PAPER, "&7Участников пока нет",
                    "&7Добавь игроков через меню", "&7или командой &f/region add <ник>"));
        }
        inv.setItem(49, back());
        p.openInventory(inv);
    }

    public void openAdd(Player p, Region r) {
        MenuHolder h = holder("add", r, 54, "&8Добавить игрока");
        Inventory inv = h.getInventory();
        int slot = 0;
        for (Player on : Bukkit.getOnlinePlayers()) {
            if (slot >= 45) break;
            if (on.getUniqueId().equals(r.owner) || r.members.contains(on.getUniqueId())) continue;
            h.ids.add(on.getUniqueId());
            inv.setItem(slot, head(on.getUniqueId(), "&f" + on.getName(), "&eКлик — добавить в регион"));
            slot++;
        }
        inv.setItem(48, item(Material.NAME_TAG, "&eВвести ник в чат",
                "&7Для игрока, которого нет онлайн.", "&7Он должен хоть раз зайти на сервер."));
        inv.setItem(49, back());
        p.openInventory(inv);
    }

    public void openSettings(Player p, Region r) {
        MenuHolder h = holder("settings", r, 27, "&8Настройки региона");
        Inventory inv = h.getInventory();
        Flag[] flags = Flag.values();
        for (int i = 0; i < flags.length; i++) {
            Flag f = flags[i];
            boolean allowed = pl.flagAllowed(p, f);
            boolean on = r.get(f);
            ItemStack it = new ItemStack(f.icon);
            ItemMeta m = it.getItemMeta();
            m.displayName(T.c((on ? "&a" : "&c") + f.title));
            List<Component> lore = new ArrayList<>();
            for (String d : f.desc) lore.add(T.c("&7" + d));
            lore.add(T.c(""));
            lore.add(T.c("&7Сейчас: " + (on ? "&aВключено" : "&cВыключено")));
            if (allowed) {
                lore.add(T.c("&eКлик — переключить"));
            } else {
                lore.add(T.c("&cНедоступно для твоей группы"));
                lore.add(T.c("&7Нужна: " + f.minTier.color + f.minTier.title + " &7и выше"));
            }
            m.lore(lore);
            if (on) m.setEnchantmentGlintOverride(true);
            it.setItemMeta(m);
            inv.setItem(10 + i, it);
        }
        inv.setItem(22, back());
        p.openInventory(inv);
    }

    public void openDelete(Player p, Region r) {
        MenuHolder h = holder("delete", r, 27, "&8Удалить регион?");
        Inventory inv = h.getInventory();
        inv.setItem(11, item(Material.LIME_WOOL, "&aДа, удалить",
                "&7Регион и мишень пропадут.", "&7Потом можно получить новую", "&7мишень командой &f/region"));
        inv.setItem(13, item(Material.PAPER, "&eТочно удалить регион?"));
        inv.setItem(15, item(Material.RED_WOOL, "&cОтмена"));
        p.openInventory(inv);
    }

    // ---------- Клики ----------

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof MenuHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof MenuHolder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != top) return;
        Region r = pl.mgr().get(h.owner);
        if (r == null) {
            p.closeInventory();
            return;
        }
        int s = e.getRawSlot();
        boolean manage = pl.canManage(p, r);
        if (!manage && !r.trusted(p.getUniqueId())) {
            p.closeInventory();
            return;
        }
        click(p);
        switch (h.type) {
            case "main":
                if (!manage) return;
                if (s == 10) openInfo(p, r);
                else if (s == 12) openMembers(p, r);
                else if (s == 14) openAdd(p, r);
                else if (s == 16) openSettings(p, r);
                else if (s == 20) pl.upgrades().open(p, r);
                else if (s == 22) openDelete(p, r);
                break;
            case "info":
                if (s == 22) {
                    if (manage) openMain(p, r);
                    else p.closeInventory();
                }
                break;
            case "members":
                if (s == 49) {
                    if (manage) openMain(p, r);
                    else p.closeInventory();
                } else if (s >= 0 && s < h.ids.size() && s < 45) {
                    if (!manage) return;
                    String err = pl.removeMember(r, h.ids.get(s));
                    if (err != null) p.sendMessage(T.m("&c" + err));
                    openMembers(p, r);
                }
                break;
            case "add":
                if (!manage) return;
                if (s == 49) {
                    openMain(p, r);
                } else if (s == 48) {
                    pendingAdd.add(p.getUniqueId());
                    p.closeInventory();
                    p.sendMessage(T.m("&eНапиши в чат ник игрока, которого хочешь добавить. "
                            + "Для отмены напиши: &cотмена"));
                } else if (s >= 0 && s < h.ids.size() && s < 45) {
                    OfflinePlayer t = Bukkit.getOfflinePlayer(h.ids.get(s));
                    String err = pl.addMember(r, t);
                    if (err != null) p.sendMessage(T.m("&c" + err));
                    else p.sendMessage(T.m("&aИгрок &f" + t.getName() + " &aдобавлен в регион."));
                    openAdd(p, r);
                }
                break;
            case "settings":
                if (s == 22) {
                    openMain(p, r);
                } else if (s >= 10 && s < 10 + Flag.values().length) {
                    Flag f = Flag.values()[s - 10];
                    if (!manage) {
                        p.sendMessage(T.m("&cТолько владелец может менять настройки."));
                        return;
                    }
                    if (!pl.flagAllowed(p, f)) {
                        p.sendMessage(T.m("&cЭта настройка недоступна для твоей группы. Нужна: "
                                + f.minTier.color + f.minTier.title + "&c и выше."));
                        return;
                    }
                    r.set(f, !r.get(f));
                    if (f == Flag.NOMOBS && r.get(f)) pl.purgeHostile(r);
                    pl.mgr().save();
                    pl.modes().refreshRegion(r);
                    openSettings(p, r);
                }
                break;
            case "delete":
                if (!manage) return;
                if (s == 11) {
                    deleteRegion(p, r);
                } else if (s == 15) {
                    openMain(p, r);
                }
                break;
            default:
                break;
        }
    }

    public void deleteRegion(Player actor, Region r) {
        pl.mgr().delete(r);
        pl.modes().refreshRegion(r);
        actor.closeInventory();
        actor.sendMessage(T.m("&aРегион игрока &f" + r.ownerName + " &aудалён."));
        Player owner = Bukkit.getPlayer(r.owner);
        if (owner != null && owner != actor) {
            owner.sendMessage(T.m("&cТвой регион был удалён администратором."));
        }
    }

    private void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    // ---------- Ввод ника в чат ----------

    @EventHandler(priority = EventPriority.LOWEST)
    @SuppressWarnings("deprecation")
    public void onChat(AsyncPlayerChatEvent e) {
        final Player p = e.getPlayer();
        if (!pendingAdd.contains(p.getUniqueId())) return;
        e.setCancelled(true);
        pendingAdd.remove(p.getUniqueId());
        final String msg = e.getMessage().trim();
        Bukkit.getScheduler().runTask(pl, () -> handleNick(p, msg));
    }

    private void handleNick(Player p, String msg) {
        if (msg.equalsIgnoreCase("отмена") || msg.equalsIgnoreCase("cancel")) {
            p.sendMessage(T.m("&7Отменено."));
            return;
        }
        Region r = pl.mgr().get(p.getUniqueId());
        if (r == null) return;
        OfflinePlayer t = pl.findPlayer(msg);
        if (t == null) {
            p.sendMessage(T.m("&cИгрок &f" + msg + " &cне найден. Он должен хотя бы раз зайти на сервер."));
            return;
        }
        String err = pl.addMember(r, t);
        if (err != null) p.sendMessage(T.m("&c" + err));
        else p.sendMessage(T.m("&aИгрок &f" + t.getName() + " &aдобавлен в регион."));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pendingAdd.remove(e.getPlayer().getUniqueId());
    }
}
