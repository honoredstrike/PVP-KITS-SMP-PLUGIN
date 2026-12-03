package dev.pvpkits.util;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/** Small helpers for effects, targeting and ability damage. */
public final class Fx {

    private static boolean abilityDamage;

    private Fx() {}

    /** True while damage dealt by an ability is being processed (passives and charge skip it). */
    public static boolean isAbilityDamage() {
        return abilityDamage;
    }

    public static void damage(LivingEntity target, double amount, Player source) {
        if (target.isDead() || !target.isValid()) return;
        abilityDamage = true;
        try {
            target.setNoDamageTicks(0);
            target.damage(amount * boost(source), source);
        } finally {
            abilityDamage = false;
        }
    }

    /**
     * Damage that ignores armor and absorption (used for "half a heart" style effects).
     * Still credits the kill to the source. Players with an active Parry are immune.
     */
    public static void trueDamage(LivingEntity target, double amount, Player source) {
        if (target.isDead() || !target.isValid()) return;
        if (target instanceof Player tp && dev.pvpkits.PvPKits.get().kits().data(tp).isActive("parry")) return;
        amount *= boost(source);
        if (target.getHealth() - amount > 0.5) {
            target.setHealth(target.getHealth() - amount);
            target.playHurtAnimation(0);
            sound(target.getLocation(), "entity.player.hurt", 0.7f, 1f);
        } else {
            damage(target, 1000, source); // finishing blow goes through normal damage so the kill counts
        }
    }

    /** Power shard multiplier for ability damage. */
    public static double boost(Player source) {
        return source == null ? 1.0 : dev.pvpkits.PvPKits.get().kits().abilityBoost(source);
    }

    public static void heal(LivingEntity e, double amount) {
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        double cap = max != null ? max.getValue() : 20;
        e.setHealth(Math.min(cap, e.getHealth() + amount));
    }

    public static double healthFraction(LivingEntity e) {
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        double cap = max != null ? max.getValue() : 20;
        return e.getHealth() / cap;
    }

    public static void effect(LivingEntity e, PotionEffectType type, int ticks, int amplifier) {
        e.addPotionEffect(new PotionEffect(type, ticks, amplifier, false, true, true));
    }

    // ---- sounds & particles ----

    public static void sound(Location loc, String key, float volume, float pitch) {
        loc.getWorld().playSound(loc, key, volume, pitch);
    }

    public static void particle(Location loc, Particle particle, int count, double spread, double speed) {
        loc.getWorld().spawnParticle(particle, loc, count, spread, spread, spread, speed);
    }

    public static void dust(Location loc, Color color, float size, int count, double spread) {
        loc.getWorld().spawnParticle(Particle.DUST, loc, count, spread, spread, spread, 0,
                new Particle.DustOptions(color, size));
    }

    public static void ring(Location center, double radius, Particle particle, int points) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            Location l = center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            center.getWorld().spawnParticle(particle, l, 1, 0, 0, 0, 0);
        }
    }

    public static void dustRing(Location center, double radius, Color color, int points) {
        Particle.DustOptions opt = new Particle.DustOptions(color, 1.4f);
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            Location l = center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            center.getWorld().spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, opt);
        }
    }

    // ---- targeting ----

    public static boolean isEnemy(Player self, Entity e) {
        if (!(e instanceof LivingEntity le) || le == self || le.isDead() || e instanceof ArmorStand) return false;
        if (e instanceof Player other) {
            GameMode gm = other.getGameMode();
            if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) return false;
        }
        if (e instanceof Tameable t && t.getOwner() != null && t.getOwner().getUniqueId().equals(self.getUniqueId())) {
            return false;
        }
        return true;
    }

    public static List<LivingEntity> enemies(Player self, Location center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : center.getWorld().getNearbyLivingEntities(center, radius)) {
            if (isEnemy(self, e) && e.getLocation().distanceSquared(center) <= radius * radius + 2) out.add(e);
        }
        return out;
    }

    /** First enemy in the player's crosshair (blocks stop the ray). */
    public static LivingEntity targetEntity(Player p, double range) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER,
                true, 0.5, e -> isEnemy(p, e));
        if (r != null && r.getHitEntity() instanceof LivingEntity le) return le;
        return null;
    }

    /** The point the player is looking at, up to range blocks away. */
    public static Location targetLocation(Player p, double range) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        World w = p.getWorld();
        RayTraceResult r = w.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (r != null) {
            Location hit = r.getHitPosition().toLocation(w);
            if (r.getHitBlockFace() != null) hit.add(r.getHitBlockFace().getDirection().multiply(0.5));
            return hit;
        }
        return eye.clone().add(dir.multiply(range));
    }

    /** Drops a location down onto the first solid block below it. */
    public static Location ground(Location loc) {
        Location l = loc.clone();
        int min = l.getWorld().getMinHeight();
        for (int i = 0; i < 60 && l.getY() > min && l.getBlock().isPassable(); i++) l.subtract(0, 1, 0);
        return l.getBlock().getLocation().add(0.5, 1, 0.5);
    }

    public static Vector away(Location from, Location to) {
        Vector v = to.toVector().subtract(from.toVector()).setY(0);
        if (v.lengthSquared() < 0.0001) return new Vector(0, 0, 0);
        return v.normalize();
    }
}
