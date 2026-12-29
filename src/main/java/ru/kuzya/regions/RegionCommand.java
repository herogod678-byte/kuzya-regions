package ru.kuzya.regions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class RegionCommand implements CommandExecutor, TabCompleter {
    private final KuzyaRegions pl;
    private final Map<UUID, Long> confirmDelete = new HashMap<>();

    public RegionCommand(KuzyaRegions pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "polet":
                pl.modes().toggleFly(p);
                return true;
            case "neuyaz":
                pl.modes().toggleInvuln(p);
                return true;
            default:
                break;
        }
        if (args.length == 0) {
            pl.giveTarget(p);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        Region r = pl.mgr().get(p.getUniqueId());
        switch (sub) {
            case "help":
            case "помощь":
                help(p);
                return true;
            case "info":
                if (r == null) {
                    noRegion(p);
                    return true;
                }
                p.sendMessage(T.m("&6&l=== Твой регион ==="));
                for (String s : pl.infoLines(r)) p.sendMessage(T.m(s));
                return true;
            case "menu":
                if (r == null) {
                    noRegion(p);
                    return true;
                }
                pl.menus().openMain(p, r);
                return true;
            case "add":
                if (r == null) {
                    noRegion(p);
                    return true;
                }
                if (args.length < 2) {
                    p.sendMessage(T.m("&eИспользуй: &f/region add <ник>"));
                    return true;
                }
                OfflinePlayer t = pl.findPlayer(args[1]);
                if (t == null) {
                    p.sendMessage(T.m("&cИгрок &f" + args[1] + " &cне найден. Он должен хотя бы раз зайти на сервер."));
                    return true;
                }
                String err = pl.addMember(r, t);
                if (err != null) p.sendMessage(T.m("&c" + err));
                else p.sendMessage(T.m("&aИгрок &f" + t.getName() + " &aдобавлен в регион."));
                return true;
            case "remove":
                if (r == null) {
                    noRegion(p);
                    return true;
                }
                if (args.length < 2) {
                    p.sendMessage(T.m("&eИспользуй: &f/region remove <ник>"));
                    return true;
                }
                UUID found = null;
                for (UUID u : r.members) {
                    String n = Bukkit.getOfflinePlayer(u).getName();
                    if (n != null && n.equalsIgnoreCase(args[1])) found = u;
                }
                if (found == null) {
                    p.sendMessage(T.m("&cИгрока &f" + args[1] + " &cнет в твоём регионе."));
                    return true;
                }
                pl.removeMember(r, found);
                p.sendMessage(T.m("&aИгрок &f" + args[1] + " &aубран из региона."));
                return true;
            case "delete":
                if (r == null) {
                    noRegion(p);
                    return true;
                }
                if (args.length >= 2 && args[1].equalsIgnoreCase("confirm")) {
                    Long t0 = confirmDelete.remove(p.getUniqueId());
                    if (t0 == null || System.currentTimeMillis() - t0 > 30_000L) {
                        p.sendMessage(T.m("&cСначала напиши &f/region delete&c."));
                        return true;
                    }
                    pl.menus().deleteRegion(p, r);
                } else {
                    confirmDelete.put(p.getUniqueId(), System.currentTimeMillis());
                    p.sendMessage(T.m("&eТочно удалить регион? Напиши &c/region delete confirm &eв течение 30 секунд."));
                }
                return true;
            case "admin":
                admin(p, args);
                return true;
            default:
                p.sendMessage(T.m("&cНеизвестная команда. Список команд: &f/region help"));
                return true;
        }
    }

    private void noRegion(Player p) {
        p.sendMessage(T.m("&cУ тебя нет региона. Получи мишень командой &f/region"));
    }

    private void help(Player p) {
        p.sendMessage(T.m("&6&l=== Приват-регионы: помощь ==="));
        p.sendMessage(T.m("&e/region &7— получить мишень для привата"));
        p.sendMessage(T.m("&e/region help &7— эта справка"));
        p.sendMessage(T.m("&e/region info &7— информация о твоём регионе"));
        p.sendMessage(T.m("&e/region menu &7— открыть меню региона из любого места"));
        p.sendMessage(T.m("&e/region add <ник> &7— добавить игрока в регион"));
        p.sendMessage(T.m("&e/region remove <ник> &7— убрать игрока из региона"));
        p.sendMessage(T.m("&e/region delete &7— удалить регион (с подтверждением)"));
        p.sendMessage(T.m("&e/polet &7— полёт в своём регионе (&6Premium &7и выше)"));
        p.sendMessage(T.m("&e/neuyaz &7— неуязвимость в своём регионе (&dКУЗЯ&7)"));
        p.sendMessage(T.m("&7Меню также открывается кликом ЛКМ/ПКМ по мишени."));
        p.sendMessage(T.m("&7Размер региона зависит от группы и меняется автоматически."));
        if (p.hasPermission("region.bypass")) {
            p.sendMessage(T.m("&c/region admin delete <ник> &7— удалить чужой регион"));
            p.sendMessage(T.m("&c/region admin tp <ник> &7— телепорт к региону"));
        }
    }

    private void admin(Player p, String[] args) {
        if (!p.hasPermission("region.bypass")) {
            p.sendMessage(T.m("&cУ тебя нет прав на это."));
            return;
        }
        if (args.length < 3) {
            p.sendMessage(T.m("&eИспользуй: &f/region admin delete <ник> &eили &f/region admin tp <ник>"));
            return;
        }
        Region r = pl.mgr().byName(args[2]);
        if (r == null) {
            p.sendMessage(T.m("&cУ игрока &f" + args[2] + " &cнет региона."));
            return;
        }
        String act = args[1].toLowerCase(Locale.ROOT);
        if (act.equals("delete")) {
            pl.menus().deleteRegion(p, r);
        } else if (act.equals("tp")) {
            org.bukkit.World w = Bukkit.getWorld(r.world);
            if (w == null) {
                p.sendMessage(T.m("&cМир региона не найден."));
                return;
            }
            p.teleport(new Location(w, r.x + 0.5, r.y + 1, r.z + 0.5));
            p.sendMessage(T.m("&aТелепорт к региону игрока &f" + r.ownerName + "&a."));
        } else {
            p.sendMessage(T.m("&cНеизвестное действие."));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!cmd.getName().equalsIgnoreCase("region") || !(sender instanceof Player p)) return out;
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("help", "info", "menu", "add", "remove", "delete"));
            if (p.hasPermission("region.bypass")) subs.add("admin");
            for (String s : subs) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (args.length == 2) {
            String a = args[0].toLowerCase(Locale.ROOT);
            String pre = args[1].toLowerCase(Locale.ROOT);
            if (a.equals("add")) {
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (o.getName().toLowerCase(Locale.ROOT).startsWith(pre)) out.add(o.getName());
                }
            } else if (a.equals("remove")) {
                Region r = pl.mgr().get(p.getUniqueId());
                if (r != null) {
                    for (UUID u : r.members) {
                        String n = Bukkit.getOfflinePlayer(u).getName();
                        if (n != null && n.toLowerCase(Locale.ROOT).startsWith(pre)) out.add(n);
                    }
                }
            } else if (a.equals("admin") && p.hasPermission("region.bypass")) {
                for (String s : List.of("delete", "tp")) if (s.startsWith(pre)) out.add(s);
            }
        }
        return out;
    }
}
