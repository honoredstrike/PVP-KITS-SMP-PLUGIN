package dev.pvpkits.listeners;

import dev.pvpkits.KitManager;
import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import dev.pvpkits.util.Weapon;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;

/** Routes damage and kills to the right kit hooks and handles ultimate charge. */
public class CombatListener implements Listener {

    private final PvPKits plugin;

    public CombatListener(PvPKits plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Entity ent = e.getEntity();

        // Remember who popped an end crystal so its explosion is credited to them.
        if (ent instanceof EnderCrystal && e instanceof EntityDamageByEntityEvent ed) {
            Player owner = plugin.resolveAttacker(ed.getDamager());
            if (owner != null) plugin.markOwner(ent, owner);
            return;
        }
        if (!(ent instanceof LivingEntity victim)) return;
        KitManager km = plugin.kits();

        // Fall-damage immunity granted by movement abilities.
        if (victim instanceof Player vp && e.getCause() == DamageCause.FALL) {
            PlayerData vd = km.data(vp);
            if (vd.kit() != null && vd.isActive("nofall")) {
                e.setCancelled(true);
                return;
            }
        }

        // Attacker passives.
        if (e instanceof EntityDamageByEntityEvent ed && !Fx.isAbilityDamage()) {
            Player att = plugin.resolveAttacker(ed.getDamager());
            if (att != null && att != victim) {
                PlayerData ad = km.data(att);
                if (ad.kit() != null) {
                    // Power shards also boost explosions created by abilities.
                    boolean explosion = e.getCause() == DamageCause.ENTITY_EXPLOSION || e.getCause() == DamageCause.BLOCK_EXPLOSION;
                    if (explosion && (ed.getDamager() == att || plugin.noBlockDamage().contains(ed.getDamager().getUniqueId()))) {
                        e.setDamage(e.getDamage() * Fx.boost(att));
                    }
                    boolean melee = ed.getDamager() == att
                            && (e.getCause() == DamageCause.ENTITY_ATTACK || e.getCause() == DamageCause.ENTITY_SWEEP_ATTACK);
                    ad.kit().onAttack(att, ad, victim, ed, melee);

                    // Weapons that don't belong to your ability deal less damage.
                    Weapon used = null;
                    if (melee) used = Weapon.of(att.getInventory().getItemInMainHand());
                    else if (ed.getDamager() instanceof AbstractArrow arrow) used = Weapon.of(arrow.getWeapon());
                    if (km.isOffWeapon(ad.kit(), used)) {
                        e.setDamage(e.getDamage() * plugin.getConfig().getDouble("settings.off-weapon-damage-multiplier", 0.75));
                    }
                }
            }
        }
        if (e.isCancelled()) return;

        // Defender passives.
        if (victim instanceof Player vp) {
            PlayerData vd = km.data(vp);
            if (vd.kit() != null) vd.kit().onDefend(vp, vd, e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageMonitor(EntityDamageByEntityEvent e) {
        if (Fx.isAbilityDamage() || !(e.getEntity() instanceof LivingEntity victim)) return;
        Player att = plugin.resolveAttacker(e.getDamager());
        if (att == null || att == victim) return;
        if (!(victim instanceof Player) && !plugin.getConfig().getBoolean("settings.charge-from-mobs", false)) return;
        PlayerData d = plugin.kits().data(att);
        if (d.kit() == null || d.isActive("ult") || !d.kit().usesChargeMeter()) return;
        d.addUlt(e.getFinalDamage() * plugin.getConfig().getDouble("settings.ult-charge-per-damage", 3.0));
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        KitManager km = plugin.kits();
        if (dead instanceof Player dp) {
            PlayerData dd = km.data(dp);
            dd.clearStates();
            if (plugin.getConfig().getBoolean("power-shard.lose-on-death", true)) dd.setShards(0);
        }

        Player killer = dead.getKiller();
        if (killer == null || killer == dead) return;

        if (dead instanceof Player && plugin.getConfig().getBoolean("power-shard.enabled", true)) {
            e.getDrops().add(Items.powerShard());
        }
        PlayerData kd = km.data(killer);
        if (kd.kit() == null) return;
        kd.kit().onKill(killer, kd, dead);
        if (dead instanceof Player && !kd.isActive("ult") && kd.kit().usesChargeMeter()) {
            kd.addUlt(plugin.getConfig().getDouble("settings.ult-charge-per-kill", 25.0));
        }
    }
}
