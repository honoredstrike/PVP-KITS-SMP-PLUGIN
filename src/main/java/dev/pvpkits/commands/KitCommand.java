package dev.pvpkits.commands;

import dev.pvpkits.KitManager;
import dev.pvpkits.PvPKits;
import dev.pvpkits.gui.KitMenu;
import dev.pvpkits.kits.Kit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class KitCommand implements TabExecutor {

    private final PvPKits plugin;

    public KitCommand(PvPKits plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        KitManager km = plugin.kits();
        boolean everyone = plugin.getConfig().getBoolean("settings.menu-for-everyone", true);
        if (args.length == 0) {
            if (s instanceof Player p && !everyone && !p.hasPermission("pvpkits.admin")) {
                s.sendMessage(Component.text("Only admins can hand out abilities.", NamedTextColor.RED));
                return true;
            }
            if (s instanceof Player p) KitMenu.open(plugin, p);
            else s.sendMessage("Usage: /kit <kit> <player>");
            return true;
        }
        String sub = args[0].toLowerCase();
        switch (sub) {
            case "list" -> {
                s.sendMessage(KitManager.PREFIX.append(Component.text("Abilities:", NamedTextColor.GRAY)));
                for (Kit k : km.all()) {
                    s.sendMessage(Component.text(" - ", NamedTextColor.DARK_GRAY)
                            .append(Component.text(k.displayName(), k.color()))
                            .append(Component.text(" (" + k.id() + ")", NamedTextColor.GRAY)));
                }
            }
            case "info" -> {
                Kit k = args.length > 1 ? km.kit(args[1]) : (s instanceof Player p ? km.kitOf(p) : null);
                if (k == null) {
                    s.sendMessage(KitManager.PREFIX.append(Component.text("Usage: /kit info <ability>", NamedTextColor.RED)));
                    return true;
                }
                s.sendMessage(Component.text(k.displayName(), k.color(), TextDecoration.BOLD));
                send(s, KitMenu.describe("Passive", k.passive(), NamedTextColor.GREEN));
                send(s, KitMenu.describe("Ability 1 (" + (int) k.cooldown(1) + "s)", k.ability1(), NamedTextColor.AQUA));
                send(s, KitMenu.describe("Ability 2 (" + (int) k.cooldown(2) + "s)", k.ability2(), NamedTextColor.AQUA));
                send(s, KitMenu.describe("Ultimate", k.ultimate(), NamedTextColor.GOLD));
            }
            case "clear" -> {
                if (s instanceof Player p) km.clear(p);
            }
            case "reload" -> {
                if (!s.hasPermission("pvpkits.admin")) {
                    s.sendMessage(Component.text("No permission.", NamedTextColor.RED));
                    return true;
                }
                plugin.reloadConfig();
                km.writeDefaults();
                s.sendMessage(KitManager.PREFIX.append(Component.text("Config reloaded.", NamedTextColor.GREEN)));
            }
            default -> {
                Kit k = km.kit(sub);
                if (k == null) {
                    s.sendMessage(KitManager.PREFIX.append(Component.text("Unknown ability. Try /kit list", NamedTextColor.RED)));
                    return true;
                }
                Player target;
                if (args.length > 1) {
                    if (!s.hasPermission("pvpkits.admin")) {
                        s.sendMessage(Component.text("No permission.", NamedTextColor.RED));
                        return true;
                    }
                    target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) {
                        s.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
                        return true;
                    }
                } else if (s instanceof Player p) {
                    if (!everyone && !p.hasPermission("pvpkits.admin")) {
                        s.sendMessage(Component.text("Only admins can hand out abilities.", NamedTextColor.RED));
                        return true;
                    }
                    target = p;
                } else {
                    s.sendMessage("Usage: /kit <kit> <player>");
                    return true;
                }
                km.select(target, k);
            }
        }
        return true;
    }

    private void send(CommandSender s, List<Component> lines) {
        lines.forEach(s::sendMessage);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.add("list");
            out.add("info");
            out.add("clear");
            if (s.hasPermission("pvpkits.admin")) out.add("reload");
            for (Kit k : plugin.kits().all()) out.add(k.id());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("info")) {
            for (Kit k : plugin.kits().all()) out.add(k.id());
        } else if (args.length == 2 && plugin.kits().kit(args[0]) != null && s.hasPermission("pvpkits.admin")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        String typed = args[args.length - 1].toLowerCase();
        out.removeIf(o -> !o.toLowerCase().startsWith(typed));
        return out;
    }
}
