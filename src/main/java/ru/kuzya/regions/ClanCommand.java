package ru.kuzya.regions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /clan — меню кланов, /clan accept, /clan invite, /clan leave. */
public final class ClanCommand implements CommandExecutor, TabCompleter {
    private final KuzyaRegions pl;

    public ClanCommand(KuzyaRegions pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) {
            s.sendMessage("Только для игроков.");
            return true;
        }
        if (a.length == 0) {
            pl.clanMenus().open(p);
            return true;
        }
        Clan c = pl.clans().of(p.getUniqueId());
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "accept":
            case "принять":
                pl.clanMenus().accept(p);
                break;
            case "invite":
            case "пригласить": {
                if (c == null || !pl.clans().isLeader(p, c)) {
                    p.sendMessage(T.m("&cПриглашать может только лидер клана."));
                    break;
                }
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) {
                    p.sendMessage(T.m("&cИгрок не найден или не в сети. &7Используй: /clan invite <ник>"));
                    break;
                }
                pl.clanMenus().sendInvite(p, t, c);
                break;
            }
            case "leave":
            case "выйти":
                if (c == null) {
                    p.sendMessage(T.m("&cТы не в клане."));
                } else if (pl.clans().isLeader(p, c)) {
                    p.sendMessage(T.m("&cЛидер не может выйти. Распусти клан через &f/clan"));
                } else {
                    pl.clans().leave(p.getUniqueId());
                    p.sendMessage(T.m("&eТы покинул клан."));
                }
                break;
            default:
                p.sendMessage(T.m("&e/clan &7— меню | &e/clan invite <ник> &7| &e/clan accept &7| &e/clan leave"));
                break;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            for (String x : List.of("invite", "accept", "leave")) {
                if (x.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(x);
            }
        } else if (a.length == 2 && a[0].equalsIgnoreCase("invite")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
            }
        }
        return out;
    }
}
