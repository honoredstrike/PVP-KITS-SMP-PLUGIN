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
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class NethPotKit extends Kit implements Listener {

    private static final double HEAL_BONUS = 1.15;            // Instant Health II heals 15% more
    private static final long COMBO_MS = 15000;
    private static final double COMBO_REACH = 0.15;
    private static final long PROTECT_MS = 15000;
    private static final double PROTECT_ARMOR = 0.20;
    private static final long ULT_MS = 15000;
    private static final double ULT_REACH = 0.15;
    private static final double ULT_CRIT_DAMAGE = 1.20;
    private static final double ULT_ARMOR = 0.15;
    private static final int COMBO_NEEDED = 5;
    private static final long COMBO_GAP_MS = 2000;

    private final NamespacedKey comboReach, protectArmor, ultReach, ultArmor;
    /** Combo progress per player: [hits, time of last hit]. */
    private final Map<UUID, long[]> combos = new HashMap<>();

    public NethPotKit(PvPKits plugin) {
        super(plugin, "neth_pot", "Netherite Pot", NamedTextColor.DARK_PURPLE, Material.NETHERITE_CHESTPLATE,
                new Info("Potion Master", "Instant Health II potions heal you 15% more."),
                new Info("Combo", "+15% attack range for 15 seconds."),
                new Info("Protection", "+20% armor for 15 seconds."),
                new Info("Master-Of-the-Blade", "Unlocks after a 5 hit combo. For 15s: +15% attack range, +20% critical hit damage and +15% armor. Can't be combined with your abilities."),
                25, 30);
        comboReach = new NamespacedKey(plugin, "npot_combo_reach");
        protectArmor = new NamespacedKey(plugin, "npot_protect_armor");
        ultReach = new NamespacedKey(plugin, "npot_ult_reach");
        ultArmor = new NamespacedKey(plugin, "npot_ult_armor");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "NETHERITE", Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3);
        PlayerInventory inv = p.getInventory();
        inv.setItem(0, Items.ench(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
        inv.setItem(1, Items.potion(Material.POTION, PotionType.STRONG_SWIFTNESS));
        inv.setItem(2, Items.potion(Material.POTION, PotionType.STRONG_STRENGTH));
        inv.setItem(3, Items.potion(Material.POTION, PotionType.LONG_FIRE_RESISTANCE));
        inv.setItem(8, Items.of(Material.GOLDEN_CARROT, 64));
        inv.addItem(Items.of(Material.EXPERIENCE_BOTTLE, 16));
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_SWIFTNESS), 2);
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_STRENGTH), 2);
        Items.fillRest(p, Items.potion(Material.SPLASH_POTION, PotionType.STRONG_HEALING));
    }

    private boolean hasThisKit(Player p) {
        return p != null && p.isOnline() && plugin.kits().kitOf(p) == this;
    }

    // ---------------------------------------------------------------- attribute helpers

    /** Adds a +X% modifier that removes itself after `ms`. */
    private void boost(Player p, Attribute attr, NamespacedKey key, double percent, long ms) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(key);
        inst.addModifier(new AttributeModifier(key, percent, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        later(ms / 50, () -> unboost(p, attr, key));
    }

    private void unboost(Player p, Attribute attr, NamespacedKey key) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(key);
    }

    // ---------------------------------------------------------------- passive: Instant Health II +15%

    private static boolean isHealingTwo(ItemStack it) {
        return it != null && it.getItemMeta() instanceof PotionMeta meta && meta.getBasePotionType() == PotionType.STRONG_HEALING;
    }

    /** Marks players about to be healed by a Healing II splash (the heal itself fires right after). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        if (!isHealingTwo(e.getPotion().getItem())) return;
        for (LivingEntity le : e.getAffectedEntities()) {
            if (le instanceof Player p && hasThisKit(p)) plugin.kits().data(p).activate("heal2", 100);
        }
    }

    @Override
    public void onConsume(Player p, PlayerData d, PlayerItemConsumeEvent e) {
        if (isHealingTwo(e.getItem())) d.activate("heal2", 100);
    }

    @Override
    public void onRegainHealth(Player p, PlayerData d, EntityRegainHealthEvent e) {
        if (e.getRegainReason() == EntityRegainHealthEvent.RegainReason.MAGIC && d.consume("heal2")) {
            e.setAmount(e.getAmount() * HEAL_BONUS);
        }
    }

    // ---------------------------------------------------------------- abilities

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, "combo", "protect");
    }

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("combo", COMBO_MS);
        boost(p, Attribute.ENTITY_INTERACTION_RANGE, comboReach, COMBO_REACH, COMBO_MS);
        Fx.sound(p.getLocation(), "entity.player.attack.sweep", 1f, 1.4f);
        Fx.particle(p.getLocation().add(0, 1, 0), Particle.SWEEP_ATTACK, 3, 0.5, 0);
        notify(p, Component.text("+15% range for 15s", NamedTextColor.DARK_PURPLE));
        return true;
    }

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("protect", PROTECT_MS);
        boost(p, Attribute.ARMOR, protectArmor, PROTECT_ARMOR, PROTECT_MS);
        Fx.sound(p.getLocation(), "item.armor.equip_netherite", 1f, 1f);
        Fx.particle(p.getLocation().add(0, 1, 0), Particle.WAX_ON, 20, 0.5, 0.1);
        notify(p, Component.text("+20% armor for 15s", NamedTextColor.DARK_PURPLE));
        return true;
    }

    // ---------------------------------------------------------------- combo -> ultimate

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        long[] c = combos.get(d.id());
        return Component.text("Combo " + (c == null ? 0 : c[0]) + "/" + COMBO_NEEDED, NamedTextColor.GOLD);
    }

    private void resetCombo(Player p, PlayerData d) {
        long[] c = combos.get(p.getUniqueId());
        if (c != null && c[0] > 0 && !d.ultReady()) {
            c[0] = 0;
            d.setUlt(0);
        }
    }

    @Override
    public void onTick(Player p, PlayerData d) {
        long[] c = combos.get(p.getUniqueId());
        if (c != null && System.currentTimeMillis() - c[1] > COMBO_GAP_MS) resetCombo(p, d);
    }

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        if (e instanceof EntityDamageByEntityEvent) resetCombo(p, d); // getting hit breaks your combo
    }

    @Override
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {
        if (!melee) return;
        if (d.isActive("ult")) {
            if (e.isCritical()) e.setDamage(e.getDamage() * ULT_CRIT_DAMAGE);
            return;
        }
        if (d.ultReady()) return;
        long now = System.currentTimeMillis();
        long[] c = combos.computeIfAbsent(p.getUniqueId(), k -> new long[2]);
        if (now - c[1] > COMBO_GAP_MS) c[0] = 0;
        c[0]++;
        c[1] = now;
        d.setUlt(Math.min(100, c[0] * (100.0 / COMBO_NEEDED)));
        if (d.ultReady()) {
            notify(p, Component.text("Master-Of-the-Blade ready!", NamedTextColor.GOLD));
            Fx.sound(p.getLocation(), "block.note_block.pling", 1f, 2f);
        }
    }

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", ULT_MS);
        combos.remove(p.getUniqueId());
        boost(p, Attribute.ENTITY_INTERACTION_RANGE, ultReach, ULT_REACH, ULT_MS);
        boost(p, Attribute.ARMOR, ultArmor, ULT_ARMOR, ULT_MS);
        Fx.sound(p.getLocation(), "item.trident.thunder", 0.6f, 1.6f);
        Fx.sound(p.getLocation(), "block.beacon.power_select", 1f, 1.2f);
        loop(p, 0, 5, (int) (ULT_MS / 250), i -> {
            Fx.ring(p.getLocation().add(0, 0.1, 0), 1.1, Particle.WITCH, 10);
            return d.isActive("ult");
        });
        return true;
    }

    @Override
    public void cleanup(Player p) {
        combos.remove(p.getUniqueId());
        unboost(p, Attribute.ENTITY_INTERACTION_RANGE, comboReach);
        unboost(p, Attribute.ENTITY_INTERACTION_RANGE, ultReach);
        unboost(p, Attribute.ARMOR, protectArmor);
        unboost(p, Attribute.ARMOR, ultArmor);
    }
}
