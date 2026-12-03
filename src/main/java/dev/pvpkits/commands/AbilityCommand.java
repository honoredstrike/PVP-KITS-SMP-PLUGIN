package dev.pvpkits.commands;

import dev.pvpkits.PvPKits;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

public class AbilityCommand implements TabExecutor {

    private final PvPKits plugin;

    public AbilityCommand(PvPKits plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p) || args.length == 0) return false;
        switch (args[0].toLowerCase()) {
            case "1" -> plugin.kits().use(p, 1);
            case "2" -> plugin.kits().use(p, 2);
            case "ult", "ultimate", "3" -> plugin.kits().use(p, 3);
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        return args.length == 1 ? List.of("1", "2", "ult") : List.of();
    }
}
