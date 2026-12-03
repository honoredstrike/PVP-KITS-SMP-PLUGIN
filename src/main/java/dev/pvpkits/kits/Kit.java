package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.function.IntPredicate;

/**
 * A PvP kit: a loadout plus a passive, two abilities and an ultimate.
 * Subclasses override the hooks they need; every hook defaults to doing nothing.
 */
public abstract class Kit {

    public record Info(String name, String description) {}

    protected final PvPKits plugin;
    private final String id;
    private final String displayName;
    private final TextColor color;
    private final Material icon;
    private final Info passive, ability1, ability2, ultimate;
    private final int defaultCd1, defaultCd2;

    protected Kit(PvPKits plugin, String id, String displayName, TextColor color, Material icon,
                  Info passive, Info ability1, Info ability2, Info ultimate, int cd1, int cd2) {
        this.plugin = plugin;
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.icon = icon;
        this.passive = passive;
        this.ability1 = ability1;
        this.ability2 = ability2;
        this.ultimate = ultimate;
        this.defaultCd1 = cd1;
        this.defaultCd2 = cd2;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public TextColor color() { return color; }
    public Material icon() { return icon; }
    public Info passive() { return passive; }
    public Info ability1() { return ability1; }
    public Info ability2() { return ability2; }
    public Info ultimate() { return ultimate; }

    public int defaultCooldown(int slot) {
        return slot == 1 ? defaultCd1 : defaultCd2;
    }

    public double cooldown(int slot) {
        return plugin.getConfig().getDouble("kits." + id + ".ability" + slot + "-cooldown", defaultCooldown(slot));
    }

    // ---- what every kit must implement ----

    public abstract void giveLoadout(Player p);

    /** Return true if the ability fired (puts it on cooldown). */
    public abstract boolean useAbility1(Player p, PlayerData d);

    public abstract boolean useAbility2(Player p, PlayerData d);

    /** Return true if the ultimate fired (spends the charge). */
    public abstract boolean useUltimate(Player p, PlayerData d);

    // ---- optional hooks ----

    /** This kit's player damaged something (not called for ability damage). */
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {}

    /** This kit's player is taking damage of any kind. */
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {}

    public void onKill(Player p, PlayerData d, LivingEntity victim) {}

    public void onConsume(Player p, PlayerData d, PlayerItemConsumeEvent e) {}

    public void onItemDamage(Player p, PlayerData d, PlayerItemDamageEvent e) {}

    public void onRegainHealth(Player p, PlayerData d, EntityRegainHealthEvent e) {}

    public void onShootBow(Player p, PlayerData d, EntityShootBowEvent e) {}

    public void onLaunch(Player p, PlayerData d, ProjectileLaunchEvent e) {}

    /** A potion effect is about to be added to this kit's player. */
    public void onPotionEffect(Player p, PlayerData d, EntityPotionEffectEvent e) {}

    /** The player is about to lose hunger (exhaustion). */
    public void onExhaustion(Player p, PlayerData d, EntityExhaustionEvent e) {}

    /** The server is about to change the player's velocity (knockback, lunges, ...). */
    public void onVelocity(Player p, PlayerData d, PlayerVelocityEvent e) {}

    /** Called every 5 ticks while the player has this kit. */
    public void onTick(Player p, PlayerData d) {}

    /**
     * True if the ultimate charges from damage / kills / time. Kits that return false
     * fill PlayerData's ult value themselves (0-100) and can show their own HUD text.
     */
    public boolean usesChargeMeter() {
        return true;
    }

    /**
     * If this returns non-null, abilities and the ultimate can't overlap: abilities are blocked while the
     * ultimate runs, and the ultimate is blocked while this ability is running. Return the running ability's name.
     */
    public String runningAbility(PlayerData d) {
        return null;
    }

    /** True if abilities and the ultimate can't be used at the same time (see runningAbility). */
    public boolean exclusiveUltimate() {
        return true;
    }

    /** Helper for runningAbility: names whichever ability's state is still active. */
    protected String running(PlayerData d, String ability1State, String ability2State) {
        if (ability1State != null && d.isActive(ability1State)) return ability1().name();
        if (ability2State != null && d.isActive(ability2State)) return ability2().name();
        return null;
    }

    /** HUD text shown instead of the charge bar when usesChargeMeter() is false. */
    public Component ultHud(PlayerData d) {
        return Component.empty();
    }

    /** Player switched kit or left. */
    public void cleanup(Player p) {}

    // ---- helpers for subclasses ----

    /** Clears inventory/effects and fully heals before a loadout is given. */
    protected void prepare(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setArmorContents(new ItemStack[4]);
        inv.setItemInOffHand(null);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setFireTicks(0);
        p.setFallDistance(0);
    }

    /**
     * Repeats a step every `period` ticks, up to `max` times. The step gets the iteration index and
     * returns false to stop early. Stops automatically if the player dies or logs out.
     */
    protected void loop(Player p, long delay, long period, int max, IntPredicate step) {
        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || i >= max) {
                    cancel();
                    return;
                }
                if (!step.test(i++)) cancel();
            }
        }.runTaskTimer(plugin, delay, period);
    }

    protected void later(long ticks, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    /** Horizontal look direction. */
    protected Vector flatDir(Player p) {
        Location l = p.getLocation().clone();
        l.setPitch(0);
        return l.getDirection().normalize();
    }

    protected void notify(Player p, Component msg) {
        plugin.kits().notify(p, msg);
    }
}
