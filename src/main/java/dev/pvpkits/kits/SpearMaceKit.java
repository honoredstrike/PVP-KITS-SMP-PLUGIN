package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import dev.pvpkits.util.Weapon;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SpearMaceKit extends Kit {

    private static final double FALL_REDUCTION = 0.30;
    private static final double LUNGE_HUNGER_MULTIPLIER = 0.5;   // lunges cost half the hunger
    private static final long FEATHER_MS = 10000;
    private static final long LUNGE_BOOST_MS = 10000;
    private static final double LUNGE_BOOST = 1.10;               // 10% farther
    private static final long SLAM_MS = 10000;
    private static final double SLAM_DAMAGE = 1.25;
    private static final double SLAM_LAUNCH_VELOCITY = 1.45;      // about 10 blocks straight up
    private static final double SLAM_REACH = 0.15;                // +15% attack range
    private static final int MACE_HITS_NEEDED = 3;
    private static final long MACE_HIT_GAP_MS = 10000;            // max time between combo hits

    /** Mace combo per player: [hits, time of last hit]. */
    private final Map<UUID, long[]> combos = new HashMap<>();
    private final NamespacedKey reachKey;

    public SpearMaceKit(PvPKits plugin) {
        super(plugin, "spear_mace", "Spear Mace", NamedTextColor.DARK_AQUA, Material.MACE,
                new Info("Wind Rider", "Spear lunges cost half as much hunger, and you take 30% less fall damage."),
                new Info("Feather Falling", "Take no fall damage for 10 seconds."),
                new Info("Lunge", "For 10s your spear lunges go 10% farther."),
                new Info("Slam", "Unlocks after 3 mace hits in a row. For 10s: +25% damage, +15% attack range, and players you hit on the ground get launched 10 blocks up."),
                30, 15);
        reachKey = new NamespacedKey(plugin, "slam_reach");
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "DIAMOND", Enchantment.PROTECTION, 3, Enchantment.UNBREAKING, 3);
        PlayerInventory inv = p.getInventory();
        inv.setBoots(Items.ench(Material.DIAMOND_BOOTS, Enchantment.PROTECTION, 3,
                Enchantment.FEATHER_FALLING, 4, Enchantment.UNBREAKING, 3));
        inv.setItem(0, Items.ench(Material.MACE, Enchantment.DENSITY, 3, Enchantment.WIND_BURST, 1, Enchantment.UNBREAKING, 3));
        // Spears were added in 1.21.11; the fallback only matters on older versions.
        Material spear = Items.material("DIAMOND_SPEAR", Material.IRON_SWORD);
        inv.setItem(1, Items.ench(spear, Items.enchant("lunge"), 2, Enchantment.SHARPNESS, 3, Enchantment.UNBREAKING, 3));
        inv.setItem(2, Items.of(Material.WIND_CHARGE, 32));
        inv.setItem(3, Items.of(Material.GOLDEN_APPLE, 8));
        inv.setItem(8, Items.of(Material.COOKED_BEEF, 32));
        inv.setItemInOffHand(Items.of(Material.SHIELD));
    }

    private static boolean holdingSpear(Player p) {
        return Weapon.of(p.getInventory().getItemInMainHand()) == Weapon.SPEAR;
    }

    // ---------------------------------------------------------------- passive

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        if (e.getCause() == DamageCause.FALL) e.setDamage(e.getDamage() * (1 - FALL_REDUCTION));

        // Getting hit by someone breaks the mace combo.
        if (e instanceof EntityDamageByEntityEvent && !d.ultReady()) resetCombo(p, d);
    }

    @Override
    public void onExhaustion(Player p, PlayerData d, EntityExhaustionEvent e) {
        // The Lunge enchantment drains hunger through an "unknown" exhaustion source.
        if (e.getExhaustionReason() == EntityExhaustionEvent.ExhaustionReason.UNKNOWN && holdingSpear(p)) {
            e.setExhaustion((float) (e.getExhaustion() * LUNGE_HUNGER_MULTIPLIER));
        }
    }

    // ---------------------------------------------------------------- ability 1: Feather Falling

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("nofall", FEATHER_MS);
        d.activate("feather", FEATHER_MS);
        p.setFallDistance(0);
        Fx.sound(p.getLocation(), "entity.phantom.flap", 1f, 1.2f);
        Fx.particle(p.getLocation().add(0, 0.5, 0), Particle.CLOUD, 20, 0.4, 0.02);
        notify(p, Component.text("No fall damage for 10s", NamedTextColor.AQUA));
        loop(p, 0, 5, (int) (FEATHER_MS / 250), i -> {
            Fx.particle(p.getLocation().add(0, 0.1, 0), Particle.WHITE_ASH, 6, 0.3, 0);
            return d.isActive("nofall");
        });
        return true;
    }

    // ---------------------------------------------------------------- ability 2: Lunge

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("lungeboost", LUNGE_BOOST_MS);
        Fx.sound(p.getLocation(), "item.trident.return", 1f, 1.4f);
        notify(p, Component.text("Spear lunges 10% farther for 10s", NamedTextColor.AQUA));
        return true;
    }

    @Override
    public void onVelocity(Player p, PlayerData d, PlayerVelocityEvent e) {
        if (!d.isActive("lungeboost") || !holdingSpear(p)) return;
        // Knockback from being hit also changes velocity; skip it (you're briefly invulnerable after a hit).
        if (p.getNoDamageTicks() > p.getMaximumNoDamageTicks() / 2) return;
        Vector v = e.getVelocity();
        if (Math.hypot(v.getX(), v.getZ()) < 0.3) return; // not a lunge
        e.setVelocity(new Vector(v.getX() * LUNGE_BOOST, v.getY(), v.getZ() * LUNGE_BOOST));
        Fx.particle(p.getLocation().add(0, 1, 0), Particle.CRIT, 8, 0.3, 0.05);
    }

    // ---------------------------------------------------------------- ultimate: Slam

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        long[] c = combos.get(d.id());
        return Component.text("Mace Hits " + (c == null ? 0 : c[0]) + "/" + MACE_HITS_NEEDED, NamedTextColor.GOLD);
    }

    private void resetCombo(Player p, PlayerData d) {
        long[] c = combos.get(p.getUniqueId());
        if (c != null && c[0] > 0) {
            c[0] = 0;
            d.setUlt(0);
        }
    }

    @Override
    public void onTick(Player p, PlayerData d) {
        long[] c = combos.get(p.getUniqueId());
        if (c != null && c[0] > 0 && !d.ultReady() && System.currentTimeMillis() - c[1] > MACE_HIT_GAP_MS) resetCombo(p, d);
    }

    @Override
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {
        if (d.isActive("ult")) {
            e.setDamage(e.getDamage() * SLAM_DAMAGE);
            if (melee && victim instanceof Player vp && vp.isOnGround()) {
                later(1, () -> {
                    if (!vp.isValid() || vp.isDead()) return;
                    vp.setVelocity(new Vector(0, SLAM_LAUNCH_VELOCITY, 0));
                    Fx.particle(vp.getLocation(), Particle.GUST, 2, 0.3, 0);
                    Fx.sound(vp.getLocation(), "entity.wind_charge.wind_burst", 1f, 0.7f);
                });
            }
            return;
        }
        if (!melee || d.ultReady()) return;

        // Count mace hits in a row; a hit with anything else breaks the streak.
        if (p.getInventory().getItemInMainHand().getType() != Material.MACE) {
            resetCombo(p, d);
            return;
        }
        long now = System.currentTimeMillis();
        long[] c = combos.computeIfAbsent(p.getUniqueId(), k -> new long[2]);
        if (now - c[1] > MACE_HIT_GAP_MS) c[0] = 0;
        c[0]++;
        c[1] = now;
        d.setUlt(Math.min(100, c[0] * (100.0 / MACE_HITS_NEEDED)));
        if (d.ultReady()) {
            notify(p, Component.text("Slam ready!", NamedTextColor.GOLD));
            Fx.sound(p.getLocation(), "block.note_block.pling", 1f, 2f);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", SLAM_MS);
        combos.remove(p.getUniqueId());
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (reach != null) {
            reach.removeModifier(reachKey);
            reach.addModifier(new AttributeModifier(reachKey, SLAM_REACH, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        Fx.sound(p.getLocation(), "item.mace.smash_ground_heavy", 1.2f, 0.8f);
        Fx.particle(p.getLocation(), Particle.GUST_EMITTER_LARGE, 1, 0, 0);
        loop(p, 0, 5, (int) (SLAM_MS / 250), i -> {
            Fx.ring(p.getLocation().add(0, 0.1, 0), 1.1, Particle.GUST, 3);
            return d.isActive("ult");
        });
        later(SLAM_MS / 50, () -> removeReach(p));
        return true;
    }

    private void removeReach(Player p) {
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (reach != null) reach.removeModifier(reachKey);
    }

    @Override
    public void cleanup(Player p) {
        combos.remove(p.getUniqueId());
        removeReach(p);
    }

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, "feather", "lungeboost");
    }
}
