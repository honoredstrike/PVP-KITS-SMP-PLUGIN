package dev.pvpkits.listeners;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.gui.KitMenu;
import dev.pvpkits.kits.Kit;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import dev.pvpkits.util.Items;
import org.bukkit.event.entity.PlayerDeathEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;

/** Smaller events that individual kits care about, plus the kit menu. */
public class MiscListener implements Listener {

    private final PvPKits plugin;

    public MiscListener(PvPKits plugin) {
        this.plugin = plugin;
    }

    private PlayerData kitData(Entity e) {
        if (!(e instanceof Player p)) return null;
        PlayerData d = plugin.kits().data(p);
        return d.kit() == null ? null : d;
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        PlayerData d = kitData(e.getPlayer());
        if (d != null) d.kit().onConsume(e.getPlayer(), d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent e) {
        PlayerData d = kitData(e.getPlayer());
        if (d != null) d.kit().onItemDamage(e.getPlayer(), d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent e) {
        PlayerData d = kitData(e.getEntity());
        if (d != null) d.kit().onRegainHealth((Player) e.getEntity(), d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        PlayerData d = kitData(e.getEntity());
        if (d != null) d.kit().onShootBow((Player) e.getEntity(), d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player p)) return;
        PlayerData d = kitData(p);
        if (d != null) d.kit().onLaunch(p, d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExhaustion(EntityExhaustionEvent e) {
        PlayerData d = kitData(e.getEntity());
        if (d != null) d.kit().onExhaustion((Player) e.getEntity(), d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent e) {
        PlayerData d = kitData(e.getPlayer());
        if (d != null) d.kit().onVelocity(e.getPlayer(), d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent e) {
        PlayerData d = kitData(e.getEntity());
        if (d != null) d.kit().onPotionEffect((Player) e.getEntity(), d, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        if (!plugin.abilityPotions().remove(e.getPotion().getUniqueId())) return;
        if (e.getPotion().getShooter() instanceof LivingEntity thrower) e.setIntensity(thrower, 0);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onExplode(EntityExplodeEvent e) {
        if (plugin.noBlockDamage().remove(e.getEntity().getUniqueId())) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent e) {
        if (!(e.getVehicle() instanceof ExplosiveMinecart cart) || e.getAttacker() == null) return;
        Player owner = plugin.resolveAttacker(e.getAttacker());
        if (owner != null) plugin.markOwner(cart, owner);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onShardUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        if (!Items.isPowerShard(item) || e.getHand() == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (plugin.kits().useShard(p)) {
            item.setAmount(item.getAmount() - 1);
            p.getInventory().setItem(e.getHand(), item.getAmount() > 0 ? item : null);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        // Show the Power Shard recipe in everyone's recipe book.
        if (plugin.getConfig().getBoolean("power-shard.craftable", true)) {
            e.getPlayer().discoverRecipe(new org.bukkit.NamespacedKey(plugin, PvPKits.SHARD_RECIPE));
        }
        if (!plugin.getConfig().getBoolean("settings.random-ability-on-first-join", true)) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) plugin.kits().giveFirstJoinAbility(p);
        }, 40L); // short delay so the title isn't hidden by the loading screen
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.kits().remove(e.getPlayer());
    }

    /** Ability items aren't dropped on death; they come back when you respawn. */
    private final Map<UUID, List<ItemStack>> keptAbilities = new HashMap<>();

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent e) {
        if (!plugin.getConfig().getBoolean("settings.keep-ability-on-death", true) || e.getKeepInventory()) return;
        List<ItemStack> kept = new ArrayList<>();
        Iterator<ItemStack> it = e.getDrops().iterator();
        while (it.hasNext()) {
            ItemStack drop = it.next();
            if (Items.abilityId(drop) != null) {
                kept.add(drop);
                it.remove();
            }
        }
        if (!kept.isEmpty()) keptAbilities.put(e.getEntity().getUniqueId(), kept);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        List<ItemStack> kept = keptAbilities.remove(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (kept != null) {
                for (ItemStack item : kept) {
                    if (!p.getInventory().addItem(item).isEmpty()) p.getWorld().dropItem(p.getLocation(), item);
                }
            }
            Kit kit = plugin.kits().findAbility(p);
            if (kit != null && plugin.getConfig().getBoolean("settings.give-loadout-with-item", false)) {
                kit.giveLoadout(p);
                p.getInventory().addItem(Items.abilityItem(kit));
            }
            plugin.kits().refresh(p);
        }, 1L);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof KitMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getInventory()) return;
        Kit kit = menu.kitAt(e.getRawSlot());
        if (kit == null) return;
        p.closeInventory();
        plugin.kits().select(p, kit);
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof KitMenu) e.setCancelled(true);
    }
}
