package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class SwordKit extends Kit {

    private static final long BLEED_WINDOW_MS = 8000;   // time to land the bleeding hit
    private static final double BLEED_DAMAGE = 1.0;     // half a heart
    private static final int BLEED_TICKS = 5;           // every 2s for 10s
    private static final long PARRY_MS = 2000;
    private static final long STORM_MS = 20000;
    private static final double STORM_RADIUS = 5.0;
    private static final double STORM_DAMAGE = 2.0;    // one heart
    private static final int COMBO_NEEDED = 5;
    private static final long COMBO_GAP_MS = 2000;      // max time between combo hits

    private static final Set<DamageCause> PARRIED = Set.of(
            DamageCause.ENTITY_ATTACK, DamageCause.ENTITY_SWEEP_ATTACK, DamageCause.PROJECTILE,
            DamageCause.MAGIC, DamageCause.POISON, DamageCause.WITHER, DamageCause.THORNS,
            DamageCause.BLOCK_EXPLOSION, DamageCause.ENTITY_EXPLOSION, DamageCause.SONIC_BOOM);

    private static final Set<EntityPotionEffectEvent.Cause> PARRIED_EFFECTS = Set.of(
            EntityPotionEffectEvent.Cause.POTION_SPLASH, EntityPotionEffectEvent.Cause.AREA_EFFECT_CLOUD,
            EntityPotionEffectEvent.Cause.ARROW, EntityPotionEffectEvent.Cause.ATTACK);

    /** Combo progress per player: [hits, time of last hit]. */
    private final Map<UUID, long[]> combos = new HashMap<>();

    public SwordKit(PvPKits plugin) {
        super(plugin, "sword", "Sword", NamedTextColor.AQUA, Material.DIAMOND_SWORD,
                new Info("Blademaster", "You permanently have Strength I."),
                new Info("Bleed", "Your next melee hit (within 8s) makes the target bleed: half a heart every 2 seconds for 10 seconds."),
                new Info("Parry", "For 2s, block everything: hits, arrows, explosions, abilities and potions."),
                new Info("Sword Storm", "Unlocks after a 5 hit combo. For 20s swords rain down around you; enemies within 5 blocks take a heart of damage every second."),
                20, 10);
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "DIAMOND", Enchantment.PROTECTION, 3, Enchantment.UNBREAKING, 3);
        PlayerInventory inv = p.getInventory();
        inv.setItem(0, Items.ench(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 2, Enchantment.UNBREAKING, 3));
        inv.setItem(8, Items.of(Material.COOKED_BEEF, 32));
        applyStrength(p);
    }

    // ---------------------------------------------------------------- passive: permanent Strength

    private void applyStrength(Player p) {
        PotionEffect cur = p.getPotionEffect(PotionEffectType.STRENGTH);
        if (cur == null) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, PotionEffect.INFINITE_DURATION, 0, true, false, true));
        }
    }

    @Override
    public void onTick(Player p, PlayerData d) {
        applyStrength(p); // brings it back after milk, death, or another effect running out

        long[] c = combos.get(p.getUniqueId());
        if (c != null && c[0] > 0 && !d.ultReady() && System.currentTimeMillis() - c[1] > COMBO_GAP_MS) {
            c[0] = 0;
            d.setUlt(0);
        }
    }

    @Override
    public String runningAbility(PlayerData d) {
        if (d.isActive("bleeding")) return ability1().name();
        return running(d, "bleed", "parry");
    }

    @Override
    public void cleanup(Player p) {
        combos.remove(p.getUniqueId());
        PotionEffect cur = p.getPotionEffect(PotionEffectType.STRENGTH);
        if (cur != null && cur.isInfinite()) p.removePotionEffect(PotionEffectType.STRENGTH);
    }

    // ---------------------------------------------------------------- combo (unlocks the ultimate)

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        long[] c = combos.get(d.id());
        long hits = c == null ? 0 : c[0];
        return Component.text("Combo " + hits + "/" + COMBO_NEEDED, NamedTextColor.GOLD);
    }

    private void breakCombo(Player p, PlayerData d) {
        long[] c = combos.get(p.getUniqueId());
        if (c != null && c[0] > 0 && !d.ultReady()) {
            c[0] = 0;
            d.setUlt(0);
        }
    }

    @Override
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {
        if (!melee) return;

        if (d.consume("bleed")) {
            d.activate("bleeding", BLEED_TICKS * 2000L); // Bleed still counts as running while the target bleeds
            startBleed(p, victim);
        }

        if (d.ultReady() || d.isActive("ult")) return;
        long now = System.currentTimeMillis();
        long[] c = combos.computeIfAbsent(p.getUniqueId(), k -> new long[2]);
        if (now - c[1] > COMBO_GAP_MS) c[0] = 0;
        c[0]++;
        c[1] = now;
        d.setUlt(Math.min(100, c[0] * (100.0 / COMBO_NEEDED)));
        if (d.ultReady()) {
            notify(p, Component.text("Sword Storm ready!", NamedTextColor.GOLD));
            Fx.sound(p.getLocation(), "block.note_block.pling", 1f, 2f);
        }
    }

    // ---------------------------------------------------------------- defence: Parry + combo breaking

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        if (d.isActive("parry") && (e instanceof EntityDamageByEntityEvent || PARRIED.contains(e.getCause()))) {
            e.setCancelled(true);
            if (e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof LivingEntity att && att != p
                    && e.getCause() == DamageCause.ENTITY_ATTACK) {
                att.setVelocity(Fx.away(p.getLocation(), att.getLocation()).multiply(0.8).setY(0.3));
            }
            Location l = p.getLocation().add(0, 1, 0);
            Fx.sound(l, "item.shield.block", 1f, 1.3f);
            Fx.sound(l, "block.anvil.land", 0.3f, 2f);
            Fx.particle(l, Particle.CRIT, 15, 0.5, 0.3);
            return;
        }
        // Getting hit by someone breaks your combo.
        if (e instanceof EntityDamageByEntityEvent && !e.isCancelled()) breakCombo(p, d);
    }

    @Override
    public void onPotionEffect(Player p, PlayerData d, EntityPotionEffectEvent e) {
        if (d.isActive("parry") && e.getAction() == EntityPotionEffectEvent.Action.ADDED
                && PARRIED_EFFECTS.contains(e.getCause())) {
            e.setCancelled(true);
        }
    }

    // ---------------------------------------------------------------- ability 1: Bleed

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("bleed", BLEED_WINDOW_MS);
        Fx.sound(p.getLocation(), "item.trident.return", 1f, 0.6f);
        notify(p, Component.text("Your next hit will cause bleeding", NamedTextColor.DARK_RED));
        return true;
    }

    private void startBleed(Player p, LivingEntity target) {
        Fx.sound(target.getLocation(), "entity.player.attack.strong", 1f, 0.6f);
        new BukkitRunnable() {
            int n = 0;

            @Override
            public void run() {
                if (n++ >= BLEED_TICKS || !target.isValid() || target.isDead()) {
                    cancel();
                    return;
                }
                Fx.trueDamage(target, BLEED_DAMAGE, p);
                Fx.dust(target.getLocation().add(0, 1, 0), Color.fromRGB(0x8B0000), 1.2f, 15, 0.3);
            }
        }.runTaskTimer(plugin, 40, 40);
    }

    // ---------------------------------------------------------------- ability 2: Parry

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("parry", PARRY_MS);
        Fx.sound(p.getLocation(), "item.armor.equip_diamond", 1f, 1.5f);
        loop(p, 0, 4, 10, i -> {
            Fx.ring(p.getLocation().add(0, 1, 0), 0.9, Particle.ENCHANTED_HIT, 14);
            return d.isActive("parry");
        });
        return true;
    }

    // ---------------------------------------------------------------- ultimate: Sword Storm

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", STORM_MS);
        combos.remove(p.getUniqueId());
        Fx.sound(p.getLocation(), "entity.wither.spawn", 0.5f, 1.8f);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int total = (int) (STORM_MS / 50);
        loop(p, 0, 1, total, t -> {
            Location c = p.getLocation();
            if (t % 3 == 0) { // decorative swords
                double a = rnd.nextDouble(Math.PI * 2), r = rnd.nextDouble(1.5, STORM_RADIUS);
                dropSword(c.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r), null, p);
            }
            if (t % 20 == 0) { // one sword per enemy per second
                for (LivingEntity target : Fx.enemies(p, c, STORM_RADIUS)) dropSword(target.getLocation(), target, p);
                Fx.dustRing(c.clone().add(0, 0.1, 0), STORM_RADIUS, Color.fromRGB(0xB0E0FF), 40);
            }
            if (t == total - 1) d.deactivate("ult");
            return true;
        });
        return true;
    }

    /** A sword falls from 8 blocks up. If it has a target it follows them and hits on landing. */
    private void dropSword(Location at, LivingEntity target, Player owner) {
        Location start = at.clone().add(0, 8, 0);
        start.setYaw(ThreadLocalRandom.current().nextFloat() * 360);
        start.setPitch(0);
        ItemDisplay sword = at.getWorld().spawn(start, ItemDisplay.class);
        sword.setItemStack(new ItemStack(Material.DIAMOND_SWORD));
        sword.setPersistent(false);
        sword.setTeleportDuration(1);
        sword.setTransformation(new Transformation(new Vector3f(),
                new AxisAngle4f((float) Math.toRadians(-135), 0, 0, 1), // tip pointing down
                new Vector3f(1.5f, 1.5f, 1.5f), new AxisAngle4f()));
        plugin.summons().add(sword);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                Location pos = sword.getLocation();
                if (target != null && target.isValid()) { // home in on the target sideways
                    pos.setX(target.getLocation().getX());
                    pos.setZ(target.getLocation().getZ());
                }
                pos.subtract(0, 1, 0);
                sword.teleport(pos);
                if (t >= 8 || !sword.isValid()) {
                    Fx.particle(pos, Particle.CRIT, 6, 0.2, 0.1);
                    if (target != null && target.isValid() && owner.isOnline()
                            && target.getLocation().distanceSquared(owner.getLocation()) <= STORM_RADIUS * STORM_RADIUS + 1) {
                        Fx.trueDamage(target, STORM_DAMAGE, owner);
                        Fx.sound(pos, "entity.player.attack.strong", 0.8f, 1.3f);
                    } else {
                        Fx.sound(pos, "block.chain.place", 0.4f, 1.5f);
                    }
                    sword.remove();
                    plugin.summons().remove(sword);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1, 1);
    }
}
