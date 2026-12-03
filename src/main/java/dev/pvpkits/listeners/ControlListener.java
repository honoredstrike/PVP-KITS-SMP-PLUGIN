package dev.pvpkits.listeners;

import dev.pvpkits.PvPKits;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/**
 * Controls (only while sneaking, so normal F / Q still work):
 *   Sneak + F              -> Ability 1
 *   Sneak + Q              -> Ability 2  (or Sneak + F while looking down)
 *   Sneak + F looking up   -> Ultimate
 */
public class ControlListener implements Listener {

    private final PvPKits plugin;

    public ControlListener(PvPKits plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking() || plugin.kits().kitOf(p) == null) return;
        e.setCancelled(true);
        double angle = plugin.getConfig().getDouble("settings.look-angle", 60);
        float pitch = p.getLocation().getPitch();
        if (pitch <= -angle) plugin.kits().use(p, 3);
        else if (pitch >= angle) plugin.kits().use(p, 2);
        else plugin.kits().use(p, 1);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking() || plugin.kits().kitOf(p) == null) return;
        e.setCancelled(true);
        plugin.kits().use(p, 2);
    }
}
