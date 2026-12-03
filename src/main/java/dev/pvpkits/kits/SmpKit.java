package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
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
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.potion.PotionType;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SmpKit extends Kit {

    private static final double POTION_DURATION_BONUS = 1.20;
    private static final long KNOCKBACK_MS = 10000;
    private static final double EXTRA_KNOCKBACK = 1.0;      // same as one level of the Knockback enchantment
    private static final long BLOCK_MASTER_MS = 10000;
    private static final long RESISTANCE_MS = 25000;
    private static final int RESISTANCE_AMP = 2;             // Resistance III
    private static final double RESISTANCE_EXTRA = 0.70;     // and 30% less damage on top
    private static final int CRITS_NEEDED = 10;

    private static final Set<EntityPotionEffectEvent.Cause> POTION_CAUSES = Set.of(
            EntityPotionEffectEvent.Cause.POTION_DRINK, EntityPotionEffectEvent.Cause.POTION_SPLASH,
            EntityPotionEffectEvent.Cause.AREA_EFFECT_CLOUD);

    private final NamespacedKey knockbackKey;
    private final Map<UUID, Integer> crits = new HashMap<>();

    public SmpKit(PvPKits plugin) {
        super(plugin, "smp", "SMP", NamedTextColor.GREEN, Material.TOTEM_OF_UNDYING,
                new Info("Brewmaster", "Potion effects you get from potions last 20% longer (good effects only)."),
                new Info("Knockback", "For 10s your hits deal one extra level of knockback, making it easier to combo."),
                new Info("Block Master", "For 10s nobody can disable your shield."),
                new Info("Resistance", "Unlocks after 10 critical hits on opponents. For 25s gain Resistance III and take 30% less damage on top."),
                20, 25);
        knockbackKey = new NamespacedKey(plugin, "smp_knockback");
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "NETHERITE", Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1);
        PlayerInventory inv = p.getInventory();
        inv.setItem(0, Items.ench(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
        inv.setItem(1, Items.ench(Material.NETHERITE_AXE, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
        inv.setItem(2, Items.of(Material.ENDER_PEARL, 16));
        inv.setItem(3, Items.of(Material.GOLDEN_APPLE, 16));
        inv.setItem(4, Items.of(Material.TOTEM_OF_UNDYING));
        inv.setItem(5, Items.of(Material.EXPERIENCE_BOTTLE, 32));
        inv.setItem(8, Items.of(Material.COOKED_BEEF, 32));
        inv.setItemInOffHand(Items.of(Material.SHIELD));
        inv.addItem(Items.of(Material.TOTEM_OF_UNDYING), Items.of(Material.OBSIDIAN, 32), Items.of(Material.COBWEB, 8));
        Items.fill(p, Items.potion(Material.SPLASH_POTION, PotionType.STRONG_HEALING), 6);
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_STRENGTH), 2);
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_SWIFTNESS), 2);
    }

    // ---------------------------------------------------------------- passive: Brewmaster

    @Override
    public void onPotionEffect(Player p, PlayerData d, EntityPotionEffectEvent e) {
        PotionEffect added = e.getNewEffect();
        if (added == null || !POTION_CAUSES.contains(e.getCause())) return;
        PotionEffectType type = added.getType();
        if (type.isInstant() || added.isInfinite() || type.getCategory() != PotionEffectTypeCategory.BENEFICIAL) return;
        int longer = (int) (added.getDuration() * POTION_DURATION_BONUS);
        // Re-apply one tick later with the longer duration (the event itself can't change the effect).
        later(1, () -> {
            PotionEffect cur = p.getPotionEffect(type);
            if (!p.isOnline() || cur == null || cur.getAmplifier() != added.getAmplifier() || cur.getDuration() >= longer) return;
            p.addPotionEffect(cur.withDuration(longer));
        });
    }

    // ---------------------------------------------------------------- ability 1: Knockback

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("knockback", KNOCKBACK_MS);
        AttributeInstance kb = p.getAttribute(Attribute.ATTACK_KNOCKBACK);
        if (kb != null) {
            kb.removeModifier(knockbackKey);
            kb.addModifier(new AttributeModifier(knockbackKey, EXTRA_KNOCKBACK, AttributeModifier.Operation.ADD_NUMBER));
        }
        later(KNOCKBACK_MS / 50, () -> removeKnockback(p));
        Fx.sound(p.getLocation(), "entity.player.attack.knockback", 1f, 1f);
        Fx.particle(p.getLocation().add(0, 1, 0), Particle.CLOUD, 12, 0.4, 0.05);
        notify(p, Component.text("+1 Knockback for 10s", NamedTextColor.GREEN));
        return true;
    }

    private void removeKnockback(Player p) {
        AttributeInstance kb = p.getAttribute(Attribute.ATTACK_KNOCKBACK);
        if (kb != null) kb.removeModifier(knockbackKey);
    }

    // ---------------------------------------------------------------- ability 2: Block Master

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("blockmaster", BLOCK_MASTER_MS);
        p.setCooldown(Material.SHIELD, 0);
        Fx.sound(p.getLocation(), "item.shield.block", 1f, 0.6f);
        notify(p, Component.text("Your shield can't be disabled for 10s", NamedTextColor.GREEN));
        loop(p, 0, 5, (int) (BLOCK_MASTER_MS / 250), i -> {
            Fx.ring(p.getLocation().add(0, 1, 0), 0.8, Particle.WAX_OFF, 8);
            return d.isActive("blockmaster");
        });
        return true;
    }

    private void unstun(Player p) {
        if (p.isOnline() && p.hasCooldown(Material.SHIELD)) p.setCooldown(Material.SHIELD, 0);
    }

    @Override
    public void onTick(Player p, PlayerData d) {
        if (d.isActive("blockmaster")) unstun(p);
    }

    // ---------------------------------------------------------------- defence: Block Master + Resistance

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        if (d.isActive("blockmaster")) later(1, () -> unstun(p)); // undo axe stuns right after they land
        if (d.isActive("ult")) e.setDamage(e.getDamage() * RESISTANCE_EXTRA);
    }

    // ---------------------------------------------------------------- ultimate: Resistance

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        return Component.text("Crits " + crits.getOrDefault(d.id(), 0) + "/" + CRITS_NEEDED, NamedTextColor.GOLD);
    }

    @Override
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {
        if (!melee || !e.isCritical() || !(victim instanceof Player) || d.ultReady() || d.isActive("ult")) return;
        int n = crits.merge(p.getUniqueId(), 1, Integer::sum);
        d.setUlt(Math.min(100, n * (100.0 / CRITS_NEEDED)));
        if (d.ultReady()) {
            notify(p, Component.text("Resistance ready!", NamedTextColor.GOLD));
            Fx.sound(p.getLocation(), "block.note_block.pling", 1f, 2f);
        }
    }

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", RESISTANCE_MS);
        crits.remove(p.getUniqueId());
        Fx.effect(p, PotionEffectType.RESISTANCE, (int) (RESISTANCE_MS / 50), RESISTANCE_AMP);
        Fx.sound(p.getLocation(), "block.anvil.use", 1f, 0.5f);
        Fx.sound(p.getLocation(), "item.armor.equip_netherite", 1f, 0.7f);
        loop(p, 0, 10, (int) (RESISTANCE_MS / 500), i -> {
            Fx.particle(p.getLocation().add(0, 1, 0), Particle.TOTEM_OF_UNDYING, 4, 0.4, 0.05);
            return d.isActive("ult");
        });
        return true;
    }

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, "knockback", "blockmaster");
    }

    @Override
    public void cleanup(Player p) {
        crits.remove(p.getUniqueId());
        removeKnockback(p);
    }
}
