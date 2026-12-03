package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import dev.pvpkits.util.Weapon;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DiamondSmpKit extends Kit implements Listener {

    private static final Color DIAMOND = Color.fromRGB(0x5DECF5);
    private static final double COBWEB_SPEED = 0.50;          // 50% faster in cobwebs
    private static final long AUTO_STUN_MS = 10000;
    private static final int STUN_TICKS = 115;                // vanilla 5s stun + 15%
    private static final long GLADIATOR_MS = 20000;
    private static final double GLADIATOR_DAMAGE = 1.20;
    private static final double GLADIATOR_SPEED = 0.20;       // 20% faster attack cooldown
    private static final long WARRIOR_MS = 20000;
    private static final double WARRIOR_DAMAGE = 1.25;
    private static final double WARRIOR_SPEED = 1.0;          // +100% attack speed = half the cooldown
    private static final int WARRIOR_HASTE_AMP = 1;           // Haste II
    private static final double WARRIOR_MENDING = 1.15;
    private static final int COMBO_NEEDED = 5;
    private static final long COMBO_GAP_MS = 2000;

    private final NamespacedKey webKey, gladiatorKey, warriorKey;
    private final Map<UUID, long[]> combos = new HashMap<>();

    public DiamondSmpKit(PvPKits plugin) {
        super(plugin, "diamond_smp", "Diamond SMP", NamedTextColor.AQUA, Material.DIAMOND_CHESTPLATE,
                new Info("Web Walker", "You move 50% faster in cobwebs."),
                new Info("Auto-Stun", "For 10s your sword hits stun shields too, and every shield stun you cause lasts 15% longer."),
                new Info("Gladiator", "For 20s deal 20% more damage and your attack cooldown is 20% shorter."),
                new Info("Warrior", "Unlocks after a 5 hit combo on an opponent. For 20s: +25% damage, half the attack cooldown, Haste II, and Mending repairs your armor 15% more."),
                25, 20);
        webKey = new NamespacedKey(plugin, "dsmp_web_speed");
        gladiatorKey = new NamespacedKey(plugin, "dsmp_gladiator_speed");
        warriorKey = new NamespacedKey(plugin, "dsmp_warrior_speed");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::webTick, 2L, 2L);
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "DIAMOND", Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1);
        PlayerInventory inv = p.getInventory();
        inv.setItem(0, Items.ench(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
        inv.setItem(1, Items.ench(Material.DIAMOND_AXE, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
        inv.setItem(2, Items.of(Material.ENDER_PEARL, 16));
        inv.setItem(3, Items.of(Material.GOLDEN_APPLE, 16));
        inv.setItem(4, Items.of(Material.EXPERIENCE_BOTTLE, 64));
        inv.setItem(5, Items.of(Material.COBWEB, 16));
        inv.setItem(8, Items.of(Material.COOKED_BEEF, 32));
        inv.setItemInOffHand(Items.of(Material.SHIELD));
        inv.addItem(Items.of(Material.TOTEM_OF_UNDYING));
        Items.fill(p, Items.potion(Material.SPLASH_POTION, PotionType.STRONG_HEALING), 8);
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_STRENGTH), 2);
        Items.fill(p, Items.potion(Material.POTION, PotionType.STRONG_SWIFTNESS), 2);
    }

    private boolean hasThisKit(Player p) {
        return p != null && p.isOnline() && plugin.kits().kitOf(p) == this;
    }

    // ---------------------------------------------------------------- attribute helpers

    private static boolean hasMod(AttributeInstance inst, NamespacedKey key) {
        for (AttributeModifier m : inst.getModifiers()) if (m.getKey().equals(key)) return true;
        return false;
    }

    private void addSpeed(Player p, Attribute attr, NamespacedKey key, double percent) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null || hasMod(inst, key)) return;
        inst.addModifier(new AttributeModifier(key, percent, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private void removeMod(Player p, Attribute attr, NamespacedKey key) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(key);
    }

    // ---------------------------------------------------------------- passive: Web Walker

    private static boolean inCobweb(Player p) {
        return p.getLocation().getBlock().getType() == Material.COBWEB
                || p.getEyeLocation().getBlock().getType() == Material.COBWEB;
    }

    /** Cobwebs multiply your speed, so raising walk speed while inside one makes you faster in it. */
    private void webTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed == null) continue;
            boolean want = hasThisKit(p) && !p.isDead() && inCobweb(p);
            boolean has = hasMod(speed, webKey);
            if (want && !has) speed.addModifier(new AttributeModifier(webKey, COBWEB_SPEED, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            else if (!want && has) speed.removeModifier(webKey);
        }
    }

    // ---------------------------------------------------------------- ability 1: Auto-Stun

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("autostun", AUTO_STUN_MS);
        Fx.sound(p.getLocation(), "item.shield.break", 1f, 1.4f);
        notify(p, Component.text("Your sword stuns shields for 10s", NamedTextColor.AQUA));
        return true;
    }

    private void stun(Player target) {
        target.setCooldown(Material.SHIELD, STUN_TICKS);
        target.clearActiveItem();
        Fx.sound(target.getLocation(), "item.shield.break", 1f, 0.9f);
    }

    // ---------------------------------------------------------------- ability 2: Gladiator

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("gladiator", GLADIATOR_MS);
        addSpeed(p, Attribute.ATTACK_SPEED, gladiatorKey, GLADIATOR_SPEED);
        later(GLADIATOR_MS / 50, () -> removeMod(p, Attribute.ATTACK_SPEED, gladiatorKey));
        Fx.sound(p.getLocation(), "entity.player.attack.strong", 1f, 0.7f);
        Fx.dust(p.getLocation().add(0, 1, 0), DIAMOND, 1.5f, 30, 0.5);
        notify(p, Component.text("Gladiator active for 20s", NamedTextColor.AQUA));
        return true;
    }

    // ---------------------------------------------------------------- attacking: stuns, damage, combo

    @Override
    public void onAttack(Player p, PlayerData d, LivingEntity victim, EntityDamageByEntityEvent e, boolean melee) {
        if (d.isActive("gladiator")) e.setDamage(e.getDamage() * GLADIATOR_DAMAGE);
        if (d.isActive("ult")) e.setDamage(e.getDamage() * WARRIOR_DAMAGE);
        if (!melee) return;

        // Auto-Stun: swords stun shields, and axe stuns last 15% longer.
        Weapon w = Weapon.of(p.getInventory().getItemInMainHand());
        if (d.isActive("autostun") && victim instanceof Player vp && vp.isBlocking() && (w == Weapon.SWORD || w == Weapon.AXE)) {
            later(1, () -> {
                if (vp.isOnline() && !vp.isDead() && vp.getCooldown(Material.SHIELD) < STUN_TICKS) stun(vp);
            });
        }

        // Combo toward Warrior (players only).
        if (!(victim instanceof Player) || d.ultReady() || d.isActive("ult")) return;
        long now = System.currentTimeMillis();
        long[] c = combos.computeIfAbsent(p.getUniqueId(), k -> new long[2]);
        if (now - c[1] > COMBO_GAP_MS) c[0] = 0;
        c[0]++;
        c[1] = now;
        d.setUlt(Math.min(100, c[0] * (100.0 / COMBO_NEEDED)));
        if (d.ultReady()) {
            notify(p, Component.text("Warrior ready!", NamedTextColor.GOLD));
            Fx.sound(p.getLocation(), "block.note_block.pling", 1f, 2f);
        }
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

    // ---------------------------------------------------------------- ultimate: Warrior

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        long[] c = combos.get(d.id());
        return Component.text("Combo " + (c == null ? 0 : c[0]) + "/" + COMBO_NEEDED, NamedTextColor.GOLD);
    }

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", WARRIOR_MS);
        combos.remove(p.getUniqueId());
        addSpeed(p, Attribute.ATTACK_SPEED, warriorKey, WARRIOR_SPEED);
        later(WARRIOR_MS / 50, () -> removeMod(p, Attribute.ATTACK_SPEED, warriorKey));
        Fx.effect(p, PotionEffectType.HASTE, (int) (WARRIOR_MS / 50), WARRIOR_HASTE_AMP);
        Fx.sound(p.getLocation(), "entity.ravager.roar", 1f, 1.3f);
        Fx.sound(p.getLocation(), "block.beacon.activate", 1f, 1.4f);
        loop(p, 0, 5, (int) (WARRIOR_MS / 250), i -> {
            Fx.dustRing(p.getLocation().add(0, 1, 0), 1.0, DIAMOND, 14);
            return d.isActive("ult");
        });
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMend(PlayerItemMendEvent e) {
        Player p = e.getPlayer();
        if (!hasThisKit(p) || !plugin.kits().data(p).isActive("ult")) return;
        String type = e.getItem().getType().name();
        boolean armor = type.endsWith("_HELMET") || type.endsWith("_CHESTPLATE")
                || type.endsWith("_LEGGINGS") || type.endsWith("_BOOTS");
        if (armor) e.setRepairAmount((int) Math.ceil(e.getRepairAmount() * WARRIOR_MENDING));
    }

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, "autostun", "gladiator");
    }

    @Override
    public void cleanup(Player p) {
        combos.remove(p.getUniqueId());
        removeMod(p, Attribute.ATTACK_SPEED, gladiatorKey);
        removeMod(p, Attribute.ATTACK_SPEED, warriorKey);
        removeMod(p, Attribute.MOVEMENT_SPEED, webKey);
    }
}
