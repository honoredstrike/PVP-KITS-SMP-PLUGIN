package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class CartKit extends Kit implements Listener {

    private static final double CART_REDUCTION = 0.5;      // passive: 50% less TNT minecart damage
    private static final long NO_FLINT_MS = 15000;
    private static final float CART_POWER = 4f;             // vanilla TNT minecart
    private static final long AUTO_AIM_MS = 10000;
    private static final double AIM_RADIUS = 3.0;
    private static final int AIM_TICKS = 5;                  // 1/4 of a second to reach the cart
    private static final double ULT_RADIUS = 10.0;
    private static final int CART_HITS_NEEDED = 5;

    /** TNT minecarts placed by players: cart -> placer. */
    private final Map<UUID, UUID> placed = new HashMap<>();
    private final Map<UUID, Integer> cartHits = new HashMap<>();
    /** True while one of our own cart explosions is going off (sourced from the player). */
    private boolean cartBlast;
    /** True while the ultimate's explosion is going off. */
    private boolean ultBlast;

    public CartKit(PvPKits plugin) {
        super(plugin, "cart", "Cart", NamedTextColor.DARK_RED, Material.TNT_MINECART,
                new Info("Blast Rider", "TNT minecarts deal 50% less damage to you."),
                new Info("No Flint n Steel Needed!", "For 15s, TNT minecarts you shoot with a crossbow explode even without Flame."),
                new Info("Auto-Aim", "For 10s, your arrows that pass within 3 blocks of a TNT minecart you placed lock onto it and hit it in 1/4 second."),
                new Info("EXPLOSION", "Unlocks after hitting players with TNT minecarts 5 times. A huge explosion hits everything within 10 blocks, except you."),
                20, 25);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "NETHERITE", Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3);
        PlayerInventory inv = p.getInventory();
        inv.setLeggings(Items.ench(Material.NETHERITE_LEGGINGS, Enchantment.BLAST_PROTECTION, 4, Enchantment.UNBREAKING, 3));
        inv.setItem(0, Items.ench(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
        inv.setItem(1, Items.ench(Material.BOW, Enchantment.POWER, 5, Enchantment.FLAME, 1, Enchantment.INFINITY, 1));
        inv.setItem(2, Items.ench(Material.CROSSBOW, Enchantment.QUICK_CHARGE, 3));
        inv.setItem(3, Items.of(Material.TNT_MINECART, 16));
        inv.setItem(4, Items.of(Material.RAIL, 64));
        inv.setItem(5, Items.of(Material.ACTIVATOR_RAIL, 32));
        inv.setItem(6, Items.of(Material.ENDER_PEARL, 8));
        inv.setItem(7, Items.of(Material.GOLDEN_APPLE, 8));
        inv.setItem(8, Items.of(Material.TOTEM_OF_UNDYING));
        inv.setItemInOffHand(Items.of(Material.TOTEM_OF_UNDYING));
        inv.addItem(Items.of(Material.ARROW, 64), Items.of(Material.TNT_MINECART, 16), Items.of(Material.REDSTONE_TORCH, 8),
                Items.ench(Material.NETHERITE_PICKAXE, Enchantment.EFFICIENCY, 5), Items.of(Material.COBBLESTONE, 64),
                Items.of(Material.COOKED_BEEF, 32));
    }

    private boolean hasThisKit(Player p) {
        return p != null && p.isOnline() && plugin.kits().kitOf(p) == this;
    }

    /** Is this damage from a TNT minecart (vanilla or one we detonated)? */
    private boolean isCartDamage(EntityDamageEvent e) {
        if (e.getCause() != DamageCause.ENTITY_EXPLOSION || !(e instanceof EntityDamageByEntityEvent ed)) return false;
        return ed.getDamager() instanceof ExplosiveMinecart || cartBlast;
    }

    private void detonate(ExplosiveMinecart cart, Player owner) {
        Location at = cart.getLocation();
        placed.remove(cart.getUniqueId());
        cart.remove();
        cartBlast = true;
        try {
            at.getWorld().createExplosion(at, CART_POWER, false, true, owner);
        } finally {
            cartBlast = false;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCartPlace(EntityPlaceEvent e) {
        if (e.getEntity() instanceof ExplosiveMinecart cart && e.getPlayer() != null) {
            placed.keySet().removeIf(id -> Bukkit.getEntity(id) == null); // forget carts that are gone
            placed.put(cart.getUniqueId(), e.getPlayer().getUniqueId());
        }
    }

    // ---------------------------------------------------------------- passive

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        if (ultBlast && e instanceof EntityDamageByEntityEvent ed && ed.getDamager() == p) {
            e.setCancelled(true); // your own ultimate never hurts you
            return;
        }
        if (isCartDamage(e)) e.setDamage(e.getDamage() * CART_REDUCTION);
    }

    // ---------------------------------------------------------------- ability 1: No Flint n Steel Needed!

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("noflint", NO_FLINT_MS);
        Fx.sound(p.getLocation(), "item.crossbow.loading_end", 1f, 0.7f);
        notify(p, Component.text("Crossbow shots detonate TNT minecarts for 15s", NamedTextColor.DARK_RED));
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArrowHitCart(ProjectileHitEvent e) {
        if (!(e.getHitEntity() instanceof ExplosiveMinecart cart) || !(e.getEntity() instanceof AbstractArrow arrow)) return;
        if (!(arrow.getShooter() instanceof Player p) || !hasThisKit(p)) return;
        if (!plugin.kits().data(p).isActive("noflint")) return;
        ItemStack weapon = arrow.getWeapon();
        if (weapon == null || weapon.getType() != Material.CROSSBOW) return;
        e.setCancelled(true);
        arrow.remove();
        detonate(cart, p);
    }

    // ---------------------------------------------------------------- ability 2: Auto-Aim

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("autoaim", AUTO_AIM_MS);
        Fx.sound(p.getLocation(), "block.note_block.bit", 1f, 1.8f);
        notify(p, Component.text("Auto-Aim active for 10s", NamedTextColor.DARK_RED));
        return true;
    }

    @Override
    public void onShootBow(Player p, PlayerData d, EntityShootBowEvent e) {
        if (!d.isActive("autoaim") || !(e.getProjectile() instanceof AbstractArrow arrow)) return;
        UUID me = p.getUniqueId();
        new BukkitRunnable() {
            int t = 0;
            ExplosiveMinecart locked;
            int lockedFor = 0;

            @Override
            public void run() {
                if (!arrow.isValid() || arrow.isInBlock() || t++ > 100) {
                    cancel();
                    return;
                }
                if (locked == null) {
                    for (Entity near : arrow.getNearbyEntities(AIM_RADIUS, AIM_RADIUS, AIM_RADIUS)) {
                        if (near instanceof ExplosiveMinecart cart && me.equals(placed.get(cart.getUniqueId()))) {
                            locked = cart;
                            arrow.setGravity(false);
                            Fx.sound(arrow.getLocation(), "block.note_block.chime", 0.6f, 2f);
                            break;
                        }
                    }
                    if (locked == null) return;
                }
                if (!locked.isValid()) {
                    arrow.setGravity(true);
                    cancel();
                    return;
                }
                // Steer so the arrow arrives within AIM_TICKS ticks of locking on.
                int left = Math.max(1, AIM_TICKS - lockedFor++);
                Location target = locked.getLocation().add(0, 0.4, 0);
                Vector v = target.toVector().subtract(arrow.getLocation().toVector()).multiply(1.0 / left);
                if (v.lengthSquared() < 0.25) v.normalize().multiply(0.5); // keep enough speed to actually hit
                arrow.setVelocity(v);
                Fx.particle(arrow.getLocation(), Particle.ELECTRIC_SPARK, 2, 0.05, 0);
            }
        }.runTaskTimer(plugin, 1, 1);
    }

    // ---------------------------------------------------------------- ultimate: EXPLOSION

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        return Component.text("Cart Hits " + cartHits.getOrDefault(d.id(), 0) + "/" + CART_HITS_NEEDED, NamedTextColor.GOLD);
    }

    /** Counts players hit by your TNT minecarts. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCartHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim) || e.getCause() != DamageCause.ENTITY_EXPLOSION) return;
        Player owner = null;
        if (e.getDamager() instanceof ExplosiveMinecart cart) {
            UUID placer = placed.get(cart.getUniqueId());
            owner = placer != null ? Bukkit.getPlayer(placer) : plugin.resolveAttacker(cart);
        } else if (cartBlast && e.getDamager() instanceof Player pl) {
            owner = pl;
        }
        if (owner == null || owner == victim || !hasThisKit(owner)) return;
        PlayerData d = plugin.kits().data(owner);
        if (d.ultReady()) return;
        int n = cartHits.merge(owner.getUniqueId(), 1, Integer::sum);
        d.setUlt(Math.min(100, n * (100.0 / CART_HITS_NEEDED)));
        if (d.ultReady()) {
            notify(owner, Component.text("EXPLOSION ready!", NamedTextColor.GOLD));
            Fx.sound(owner.getLocation(), "block.note_block.pling", 1f, 2f);
        }
    }

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        cartHits.remove(p.getUniqueId());
        Location at = p.getLocation();
        Vector keep = p.getVelocity();
        Fx.sound(at, "entity.wither.spawn", 0.8f, 1.6f);
        ultBlast = true;
        try {
            // Explosion damage reaches about twice its power in blocks, so power 5 covers 10 blocks.
            at.getWorld().createExplosion(at, (float) (ULT_RADIUS / 2), false, false, p);
        } finally {
            ultBlast = false;
        }
        p.setVelocity(keep); // no knockback for you either
        Fx.particle(at, Particle.EXPLOSION_EMITTER, 3, 2, 0);
        Fx.ring(at.clone().add(0, 0.5, 0), ULT_RADIUS, Particle.FLAME, 60);
        return true;
    }

    @Override
    public void cleanup(Player p) {
        cartHits.remove(p.getUniqueId());
        placed.values().removeIf(u -> u.equals(p.getUniqueId()));
    }

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, "noflint", "autoaim");
    }
}
