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
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AxeKit extends Kit {

    /** Shield stun length from the passive (vanilla is 100 ticks = 5s). */
    private static final int PASSIVE_STUN_TICKS = 160;
    private static final int DISMANTLE_STUN_TICKS = 100;
    private static final double CLEAVE_MULTIPLIER = 1.35;
    private static final double STORM_RADIUS = 3.0;
    private static final double STORM_DAMAGE = 4.0;
    private static final int STORM_MILLIS = 15000;
    private static final int CRITS_NEEDED = 10;

    public AxeKit(PvPKits plugin) {
        super(plugin, "axe", "Axe", NamedTextColor.RED, Material.DIAMOND_AXE,
                new Info("Shieldbreaker", "Your axe hits stun shields for 8 seconds instead of 5."),
                new Info("Dismantle", "Throw an axe. It deals a normal axe hit to the first enemy it strikes and stuns their shield for 5s."),
                new Info("Cleave", "For 15s, enemy axe hits are blocked and you deal 35% more damage."),
                new Info("Axe Storm", "Unlocks after 10 axe critical hits. For 15s, two axes spin around you in a 3 block radius, hitting enemies and auto-stunning any shield that blocks them."),
                15, 20);
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "DIAMOND", Enchantment.PROTECTION, 2, Enchantment.UNBREAKING, 3);
        PlayerInventory inv = p.getInventory();
        inv.setItem(0, Items.ench(Material.DIAMOND_AXE, Enchantment.SHARPNESS, 1, Enchantment.UNBREAKING, 3));
        inv.setItem(1, Items.ench(Material.DIAMOND_SWORD, Enchantment.UNBREAKING, 3));
        inv.setItem(2, Items.of(Material.CROSSBOW));
        inv.setItem(3, Items.of(Material.BOW));
        inv.setItem(8, Items.of(Material.COOKED_BEEF, 32));
        inv.setItemInOffHand(Items.of(Material.SHIELD));
        inv.addItem(Items.of(Material.ARROW, 8));
    }

    // ---------------------------------------------------------------- helpers

    private static boolean holdingAxe(LivingEntity e) {
        EntityEquipment eq = e.getEquipment();
        return eq != null && Tag.ITEMS_AXES.isTagged(eq.getItemInMainHand().getType());
    }

    /** Puts the target's shield on cooldown and lowers it. */
    private void stunShield(Player target, int ticks) {
        target.setCooldown(Material.SHIELD, ticks);
        target.clearActiveItem();
        Fx.sound(target.getLocation(), "item.shield.break", 1f, 0.8f);
    }

    private ItemDisplay spawnAxe(Location at) {
        ItemDisplay axe = at.getWorld().spawn(at, ItemDisplay.class);
        axe.setItemStack(new ItemStack(Material.DIAMOND_AXE));
        axe.setPersistent(false);
        axe.setTeleportDuration(1);
        axe.setInterpolationDuration(1);
        plugin.summons().add(axe);
        return axe;
    }

    /** Spins the displayed axe end over end. */
    private void spin(ItemDisplay axe, float angle) {
        axe.setInterpolationDelay(0);
        axe.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(angle, 1, 0, 0),
                new Vector3f(1.3f, 1.3f, 1.3f), new AxisAngle4f()));
    }

    private void removeAxe(ItemDisplay axe) {
        axe.remove();
        plugin.summons().remove(axe);
    }

    private static boolean touches(LivingEntity e, Location point, double extra) {
        return e.getBoundingBox().expand(extra).contains(point.toVector());
    }

    // ---------------------------------------------------------------- passive

    // Axe Storm is unlocked by axe crits instead of the normal charge bar.
    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        int crits = (int) Math.round(d.ult() / (100.0 / CRITS_NEEDED));
        return Component.text("Axe Crits " + crits + "/" + CRITS_NEEDED, NamedTextColor.GOLD);
    }

    @Override
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {
        if (d.isActive("cleave")) e.setDamage(e.getDamage() * CLEAVE_MULTIPLIER);

        if (melee && holdingAxe(p) && e.isCritical() && !d.ultReady() && !d.isActive("ult")) {
            d.addUlt(100.0 / CRITS_NEEDED);
            if (d.ultReady()) {
                notify(p, Component.text("Axe Storm ready!", NamedTextColor.GOLD));
                Fx.sound(p.getLocation(), "block.note_block.pling", 1f, 2f);
            }
        }

        // Shieldbreaker: re-apply a longer stun one tick after vanilla's 5s one.
        if (melee && holdingAxe(p) && victim instanceof Player vp && vp.isBlocking()) {
            later(1, () -> {
                if (vp.isOnline() && !vp.isDead()) stunShield(vp, PASSIVE_STUN_TICKS);
            });
        }
    }

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        // Cleave: block every axe hit.
        if (!d.isActive("cleave")) return;
        if (!(e instanceof EntityDamageByEntityEvent ed) || !(ed.getDamager() instanceof LivingEntity att)) return;
        if (e.getCause() != DamageCause.ENTITY_ATTACK && e.getCause() != DamageCause.ENTITY_SWEEP_ATTACK) return;
        if (!holdingAxe(att)) return;
        e.setCancelled(true);
        later(1, () -> p.setCooldown(Material.SHIELD, 0)); // their axe can't stun your shield either
        Fx.sound(p.getLocation(), "item.shield.block", 1f, 0.7f);
        Fx.particle(p.getLocation().add(0, 1, 0), Particle.ENCHANTED_HIT, 12, 0.4, 0.1);
    }

    // ---------------------------------------------------------------- ability 1: Dismantle

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        AttributeInstance atk = p.getAttribute(Attribute.ATTACK_DAMAGE);
        double damage = Math.max(1, atk != null ? atk.getValue() : 9); // same as a normal hit with what you hold

        Location pos = eye.clone();
        pos.setPitch(0);
        ItemDisplay axe = spawnAxe(pos);
        Fx.sound(eye, "item.trident.throw", 1f, 0.7f);

        new BukkitRunnable() {
            int t = 0;

            void finish() {
                removeAxe(axe);
                cancel();
            }

            @Override
            public void run() {
                if (!axe.isValid() || t++ >= 30) {
                    finish();
                    return;
                }
                for (int step = 0; step < 3; step++) { // 1.5 blocks per tick, checked in small steps
                    pos.add(dir.clone().multiply(0.5));
                    if (!pos.getBlock().isPassable()) {
                        Fx.sound(pos, "block.wood.hit", 1f, 0.8f);
                        Fx.particle(pos, Particle.CRIT, 8, 0.2, 0.1);
                        finish();
                        return;
                    }
                    for (LivingEntity target : Fx.enemies(p, pos, 2.5)) {
                        if (!touches(target, pos, 0.3)) continue;
                        if (target instanceof Player tp) stunShield(tp, DISMANTLE_STUN_TICKS);
                        if (p.isOnline()) Fx.damage(target, damage, p);
                        Fx.particle(target.getLocation().add(0, 1, 0), Particle.CRIT, 15, 0.3, 0.2);
                        Fx.sound(target.getLocation(), "entity.player.attack.strong", 1f, 0.9f);
                        finish();
                        return;
                    }
                }
                axe.teleport(pos);
                spin(axe, t * 0.9f);
            }
        }.runTaskTimer(plugin, 1, 1);
        return true;
    }

    // ---------------------------------------------------------------- ability 2: Cleave

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("cleave", 15000);
        Fx.sound(p.getLocation(), "item.armor.equip_netherite", 1f, 0.8f);
        Fx.sound(p.getLocation(), "entity.iron_golem.attack", 1f, 0.7f);
        notify(p, Component.text("Cleave active: axe hits blocked, +35% damage", NamedTextColor.RED));
        loop(p, 0, 5, 60, i -> {
            Fx.ring(p.getLocation().add(0, 0.2, 0), 0.9, Particle.CRIT, 10);
            return d.isActive("cleave");
        });
        return true;
    }

    // ---------------------------------------------------------------- ultimate: Axe Storm

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", STORM_MILLIS);
        ItemDisplay[] axes = {spawnAxe(p.getLocation()), spawnAxe(p.getLocation())};
        Map<UUID, Integer> lastHit = new HashMap<>();
        Fx.sound(p.getLocation(), "entity.ravager.roar", 1f, 1.2f);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || !d.isActive("ult")) {
                    for (ItemDisplay axe : axes) removeAxe(axe);
                    d.deactivate("ult");
                    cancel();
                    return;
                }
                t++;
                Location center = p.getLocation().add(0, 1, 0);
                for (int k = 0; k < axes.length; k++) {
                    double a = t * 0.25 + k * Math.PI;
                    Location at = center.clone().add(Math.cos(a) * STORM_RADIUS, 0, Math.sin(a) * STORM_RADIUS);
                    at.setYaw((float) Math.toDegrees(a)); // blade faces the way it's flying
                    at.setPitch(0);
                    axes[k].teleport(at);
                    spin(axes[k], t * 0.6f);
                    Fx.particle(at, Particle.SWEEP_ATTACK, 1, 0, 0);

                    for (LivingEntity target : Fx.enemies(p, at, 2.5)) {
                        if (!touches(target, at, 0.6)) continue;
                        Integer last = lastHit.get(target.getUniqueId());
                        if (last != null && t - last < 10) continue; // each target can be hit twice a second
                        lastHit.put(target.getUniqueId(), t);
                        if (target instanceof Player tp && tp.isBlocking()) stunShield(tp, PASSIVE_STUN_TICKS);
                        Fx.damage(target, STORM_DAMAGE, p);
                        Fx.sound(at, "entity.player.attack.sweep", 0.8f, 1.2f);
                    }
                }
                if (t % 10 == 0) Fx.sound(center, "entity.breeze.idle_air", 0.6f, 1.5f);
            }
        }.runTaskTimer(plugin, 1, 1);
        return true;
    }

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, null, "cleave");
    }
}
