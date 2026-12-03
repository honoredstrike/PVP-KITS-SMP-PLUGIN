package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class CrystalKit extends Kit implements Listener {

    private static final double BLAST_REDUCTION = 0.75;     // passive: 25% less crystal/anchor damage
    private static final long QUICK_MS = 15000;
    private static final int QUICK_FUSE_TICKS = 2;           // crystals pop 0.1s after being placed
    private static final double QUICK_BONUS = 1.10;
    private static final long GENIUS_MS = 10000;
    private static final int ANCHOR_FUSE_TICKS = 2;
    private static final long MONSTER_MS = 20000;
    private static final int POPS_NEEDED = 3;

    /** True while one of our own crystal/anchor explosions is going off (they're sourced from the player). */
    private boolean ownBlast;
    private final Map<UUID, Integer> pops = new HashMap<>();

    public CrystalKit(PvPKits plugin) {
        super(plugin, "crystal", "Vanilla/Crystal", NamedTextColor.LIGHT_PURPLE, Material.END_CRYSTAL,
                new Info("Blast Proof", "Take 25% less damage from end crystals and respawn anchors."),
                new Info("Quick-Crystal", "For 15s crystals you place explode on their own almost instantly, and your crystals deal 10% more damage."),
                new Info("Mechanical-Genius", "For 10s respawn anchors explode automatically when you place them."),
                new Info("Mechanical-Monster", "Unlocks after popping 3 enemy totems. For 20s you're immune to Slow Falling and take no crystal or anchor damage."),
                20, 30);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "NETHERITE", Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1);
        PlayerInventory inv = p.getInventory();
        inv.setLeggings(Items.ench(Material.NETHERITE_LEGGINGS, Enchantment.BLAST_PROTECTION, 4,
                Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1));
        inv.setItem(0, Items.ench(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
        inv.setItem(1, Items.of(Material.END_CRYSTAL, 64));
        inv.setItem(2, Items.of(Material.OBSIDIAN, 64));
        inv.setItem(3, Items.of(Material.RESPAWN_ANCHOR, 16));
        inv.setItem(4, Items.of(Material.GLOWSTONE, 64));
        inv.setItem(5, Items.of(Material.ENDER_PEARL, 16));
        inv.setItem(6, Items.of(Material.GOLDEN_APPLE, 16));
        inv.setItem(7, Items.of(Material.EXPERIENCE_BOTTLE, 64));
        inv.setItem(8, Items.of(Material.TOTEM_OF_UNDYING));
        inv.setItemInOffHand(Items.of(Material.TOTEM_OF_UNDYING));
        inv.addItem(Items.ench(Material.NETHERITE_PICKAXE, Enchantment.EFFICIENCY, 5),
                Items.of(Material.TOTEM_OF_UNDYING), Items.of(Material.TOTEM_OF_UNDYING),
                Items.of(Material.END_CRYSTAL, 64), Items.of(Material.OBSIDIAN, 64), Items.of(Material.COOKED_BEEF, 32));
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_STRENGTH), 2);
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_SWIFTNESS), 2);
    }

    private boolean hasThisKit(Player p) {
        return p != null && p.isOnline() && plugin.kits().kitOf(p) == this;
    }

    /** Explosion credited to the player, flagged so it counts as a crystal/anchor blast. */
    private void blast(Location at, float power, boolean fire, Player owner) {
        ownBlast = true;
        try {
            at.getWorld().createExplosion(at, power, fire, true, owner);
        } finally {
            ownBlast = false;
        }
    }

    /** Is this damage from an end crystal or a respawn anchor? */
    private boolean isCrystalOrAnchor(EntityDamageEvent e) {
        if (ownBlast && (e.getCause() == DamageCause.ENTITY_EXPLOSION || e.getCause() == DamageCause.BLOCK_EXPLOSION)) return true;
        if (e.getCause() == DamageCause.BLOCK_EXPLOSION) return true; // anchors (and beds) explode as blocks
        return e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof EnderCrystal;
    }

    // ---------------------------------------------------------------- passive + ultimate immunity

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        if (!isCrystalOrAnchor(e)) return;
        if (d.isActive("ult")) {
            e.setCancelled(true);
            return;
        }
        e.setDamage(e.getDamage() * BLAST_REDUCTION);
    }

    // ---------------------------------------------------------------- ability 1: Quick-Crystal

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("quick", QUICK_MS);
        Fx.sound(p.getLocation(), "block.end_portal_frame.fill", 1f, 1.5f);
        notify(p, Component.text("Quick-Crystal active for 15s", NamedTextColor.LIGHT_PURPLE));
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrystalPlace(EntityPlaceEvent e) {
        Player p = e.getPlayer();
        if (!(e.getEntity() instanceof EnderCrystal crystal) || !hasThisKit(p)) return;
        if (!plugin.kits().data(p).isActive("quick")) return;
        plugin.markOwner(crystal, p);
        later(QUICK_FUSE_TICKS, () -> {
            if (!crystal.isValid()) return;
            Location at = crystal.getLocation();
            crystal.remove();
            blast(at, 6f, false, p); // same power as a vanilla crystal
        });
    }

    @Override
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {
        if (!d.isActive("quick") || melee) return;
        if (e.getDamager() instanceof EnderCrystal || (ownBlast && e.getDamager() == p)) e.setDamage(e.getDamage() * QUICK_BONUS);
    }

    // ---------------------------------------------------------------- ability 2: Mechanical-Genius

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("genius", GENIUS_MS);
        Fx.sound(p.getLocation(), "block.respawn_anchor.charge", 1f, 1.2f);
        notify(p, Component.text("Anchors auto-explode for 10s", NamedTextColor.LIGHT_PURPLE));
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onAnchorPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (e.getBlockPlaced().getType() != Material.RESPAWN_ANCHOR || !hasThisKit(p)) return;
        if (!plugin.kits().data(p).isActive("genius")) return;
        Block block = e.getBlockPlaced();
        Fx.sound(block.getLocation(), "block.respawn_anchor.charge", 1f, 1.5f);
        later(ANCHOR_FUSE_TICKS, () -> {
            if (block.getType() != Material.RESPAWN_ANCHOR) return;
            block.setType(Material.AIR);
            blast(block.getLocation().add(0.5, 0.5, 0.5), 5f, true, p); // same as a vanilla anchor
        });
    }

    // ---------------------------------------------------------------- ultimate: Mechanical-Monster

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        return Component.text("Totems Popped " + pops.getOrDefault(d.id(), 0) + "/" + POPS_NEEDED, NamedTextColor.GOLD);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemPop(EntityResurrectEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        if (!(victim.getLastDamageCause() instanceof EntityDamageByEntityEvent last)) return;
        Player popper = plugin.resolveAttacker(last.getDamager());
        if (popper == null || popper == victim || !hasThisKit(popper)) return;
        PlayerData d = plugin.kits().data(popper);
        if (d.ultReady() || d.isActive("ult")) return;
        int n = pops.merge(popper.getUniqueId(), 1, Integer::sum);
        d.setUlt(Math.min(100, n * (100.0 / POPS_NEEDED)));
        notify(popper, Component.text("Totem popped! (" + n + "/" + POPS_NEEDED + ")", NamedTextColor.LIGHT_PURPLE));
        if (d.ultReady()) Fx.sound(popper.getLocation(), "block.note_block.pling", 1f, 2f);
    }

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", MONSTER_MS);
        pops.remove(p.getUniqueId());
        p.removePotionEffect(PotionEffectType.SLOW_FALLING);
        Fx.sound(p.getLocation(), "block.anvil.use", 1f, 0.6f);
        Fx.sound(p.getLocation(), "block.respawn_anchor.set_spawn", 1f, 0.8f);
        loop(p, 0, 5, (int) (MONSTER_MS / 250), i -> {
            Fx.ring(p.getLocation().add(0, 1, 0), 0.8, Particle.REVERSE_PORTAL, 10);
            return d.isActive("ult");
        });
        return true;
    }

    @Override
    public void onPotionEffect(Player p, PlayerData d, EntityPotionEffectEvent e) {
        if (!d.isActive("ult") || e.getNewEffect() == null) return;
        if (e.getNewEffect().getType().equals(PotionEffectType.SLOW_FALLING)) e.setCancelled(true);
    }

    @Override
    public void cleanup(Player p) {
        pops.remove(p.getUniqueId());
    }

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, "quick", "genius");
    }
}
