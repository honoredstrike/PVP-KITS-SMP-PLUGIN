package dev.pvpkits.kits;

import dev.pvpkits.PlayerData;
import dev.pvpkits.PvPKits;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class UhcKit extends Kit implements Listener {

    private static final double LAVA_BONUS = 1.15;
    private static final double LAVA_DAMAGE = 4.0;          // vanilla lava hit
    private static final double LAVA_REACH = 4.0;           // flowing lava this close to your source counts as yours
    private static final long LAVA_TRACK_MS = 60000;
    private static final double PROTECTION = 0.85;          // 15% less damage
    private static final long PROTECTION_MS = 15000;
    private static final long ANTI_STUN_MS = 10000;
    private static final double ANTI_STUN_CHANCE = 0.5;
    private static final long GOLDEN_HEAD_MS = 20000;
    private static final int HITS_NEEDED = 15;
    private static final int ENCHANTED_ABSORPTION_TICKS = 2400; // 2 minutes, Absorption IV
    private static final int ENCHANTED_ABSORPTION_AMP = 3;

    private record Owned(UUID owner, long expires) {}

    /** Lava sources placed by UHC players. */
    private final Map<Location, Owned> lava = new HashMap<>();
    /** Enemies set on fire by a UHC player -> that player. */
    private final Map<UUID, UUID> burning = new HashMap<>();
    /** Hits taken toward the ultimate. */
    private final Map<UUID, Integer> hitsTaken = new HashMap<>();

    public UhcKit(PvPKits plugin) {
        super(plugin, "uhc", "UHC", NamedTextColor.GOLD, Material.GOLDEN_APPLE,
                new Info("Hellfire", "Your lava and fire burn enemies even through Fire Resistance, and lava you place deals 15% more damage."),
                new Info("Protection", "Take 15% less damage for 15 seconds."),
                new Info("Anti-Stun", "For 10s, axe hits have a 50% chance to not stun your shield."),
                new Info("Golden Head", "Unlocks after being hit 15 times. For 20s every golden apple you eat gives enchanted golden apple absorption (8 hearts)."),
                30, 20);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::burnTick, 10L, 10L);
    }

    @Override
    public void giveLoadout(Player p) {
        prepare(p);
        Items.armor(p, "DIAMOND", Enchantment.PROTECTION, 2, Enchantment.UNBREAKING, 3);
        PlayerInventory inv = p.getInventory();
        inv.setItem(0, Items.ench(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 3));
        inv.setItem(1, Items.ench(Material.DIAMOND_AXE, Enchantment.EFFICIENCY, 3));
        inv.setItem(2, Items.ench(Material.BOW, Enchantment.POWER, 3));
        inv.setItem(3, Items.ench(Material.CROSSBOW, Enchantment.PIERCING, 1));
        inv.setItem(4, Items.of(Material.GOLDEN_APPLE, 6));
        inv.setItem(5, Items.of(Material.WATER_BUCKET));
        inv.setItem(6, Items.of(Material.LAVA_BUCKET));
        inv.setItem(7, Items.of(Material.COBBLESTONE, 64));
        inv.setItem(8, Items.of(Material.OAK_PLANKS, 64));
        inv.setItemInOffHand(Items.of(Material.SHIELD));
        inv.addItem(Items.of(Material.ARROW, 32), Items.of(Material.COBWEB, 8), Items.of(Material.WATER_BUCKET),
                Items.of(Material.LAVA_BUCKET), Items.of(Material.FLINT_AND_STEEL),
                Items.ench(Material.DIAMOND_PICKAXE, Enchantment.EFFICIENCY, 3), Items.of(Material.COOKED_BEEF, 32));
    }

    private boolean hasThisKit(Player p) {
        return p != null && p.isOnline() && plugin.kits().kitOf(p) == this;
    }

    // ---------------------------------------------------------------- passive: Hellfire

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (e.getBucket() != Material.LAVA_BUCKET || !hasThisKit(e.getPlayer())) return;
        lava.put(e.getBlock().getLocation(), new Owned(e.getPlayer().getUniqueId(), System.currentTimeMillis() + LAVA_TRACK_MS));
    }

    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustByEntityEvent e) {
        Player owner = plugin.resolveAttacker(e.getCombuster());
        if (hasThisKit(owner) && Fx.isEnemy(owner, e.getEntity())) burning.put(e.getEntity().getUniqueId(), owner.getUniqueId());
    }

    /** The UHC player whose lava this entity is standing in, or null. */
    private Player lavaOwner(LivingEntity victim) {
        long now = System.currentTimeMillis();
        lava.values().removeIf(o -> o.expires() < now);
        Location at = victim.getLocation();
        for (Map.Entry<Location, Owned> en : lava.entrySet()) {
            Location src = en.getKey();
            if (src.getWorld() != at.getWorld() || src.distanceSquared(at) > LAVA_REACH * LAVA_REACH) continue;
            Player owner = Bukkit.getPlayer(en.getValue().owner());
            if (hasThisKit(owner) && Fx.isEnemy(owner, victim)) return owner;
        }
        return null;
    }

    /** +15% on normal lava damage from your lava. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLavaDamage(EntityDamageEvent e) {
        if (e.getCause() != DamageCause.LAVA || !(e.getEntity() instanceof LivingEntity victim)) return;
        if (lavaOwner(victim) != null) e.setDamage(e.getDamage() * LAVA_BONUS);
    }

    private static boolean inLava(LivingEntity e) {
        return e.getLocation().getBlock().getType() == Material.LAVA
                || e.getEyeLocation().getBlock().getType() == Material.LAVA;
    }

    /** Fire Resistance blocks fire damage before any event fires, so we deal it ourselves. */
    private int tick = 0;

    private void burnTick() {
        tick++;
        Set<UUID> hit = new HashSet<>();
        // Lava (every 0.5s, like vanilla).
        for (Map.Entry<Location, Owned> en : new HashMap<>(lava).entrySet()) {
            Player owner = Bukkit.getPlayer(en.getValue().owner());
            if (!hasThisKit(owner) || en.getKey().getWorld() == null) continue;
            for (LivingEntity t : en.getKey().getWorld().getNearbyLivingEntities(en.getKey(), LAVA_REACH)) {
                if (!t.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE) || !inLava(t) || !Fx.isEnemy(owner, t)) continue;
                if (!hit.add(t.getUniqueId())) continue;
                Fx.damage(t, LAVA_DAMAGE * LAVA_BONUS, owner);
                Fx.particle(t.getLocation().add(0, 1, 0), Particle.LAVA, 3, 0.3, 0);
            }
        }
        // Being on fire (every 1s, like vanilla).
        if (tick % 2 != 0) return;
        Iterator<Map.Entry<UUID, UUID>> it = burning.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, UUID> en = it.next();
            Entity ent = Bukkit.getEntity(en.getKey());
            Player owner = Bukkit.getPlayer(en.getValue());
            if (!(ent instanceof LivingEntity t) || !t.isValid() || t.isDead() || t.getFireTicks() <= 0 || !hasThisKit(owner)) {
                it.remove();
                continue;
            }
            if (t.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE) && !hit.contains(t.getUniqueId())) {
                Fx.damage(t, 1.0, owner);
                Fx.particle(t.getLocation().add(0, 1, 0), Particle.FLAME, 5, 0.3, 0.02);
            }
        }
    }

    // ---------------------------------------------------------------- defence: Protection, Anti-Stun, hit counter

    @Override
    public void onDefend(Player p, PlayerData d, EntityDamageEvent e) {
        if (d.isActive("protection")) e.setDamage(e.getDamage() * PROTECTION);
        if (!(e instanceof EntityDamageByEntityEvent ed)) return;

        // Anti-Stun: undo the axe's shield stun one tick later (after any axe effects apply).
        if (d.isActive("antistun") && ed.getDamager() instanceof LivingEntity att && holdingAxe(att)
                && ThreadLocalRandom.current().nextDouble() < ANTI_STUN_CHANCE) {
            later(1, () -> {
                if (p.isOnline() && p.hasCooldown(Material.SHIELD)) {
                    p.setCooldown(Material.SHIELD, 0);
                    Fx.sound(p.getLocation(), "item.shield.block", 1f, 1.6f);
                    notify(p, Component.text("Anti-Stun saved your shield!", NamedTextColor.GOLD));
                }
            });
        }

        // Count hits from players toward Golden Head.
        if (d.ultReady() || d.isActive("ult") || plugin.resolveAttacker(ed.getDamager()) == null) return;
        int hits = hitsTaken.merge(p.getUniqueId(), 1, Integer::sum);
        d.setUlt(Math.min(100, hits * (100.0 / HITS_NEEDED)));
        if (d.ultReady()) {
            notify(p, Component.text("Golden Head ready!", NamedTextColor.GOLD));
            Fx.sound(p.getLocation(), "block.note_block.pling", 1f, 2f);
        }
    }

    private static boolean holdingAxe(LivingEntity e) {
        EntityEquipment eq = e.getEquipment();
        return eq != null && Tag.ITEMS_AXES.isTagged(eq.getItemInMainHand().getType());
    }

    // ---------------------------------------------------------------- abilities

    @Override
    public boolean useAbility1(Player p, PlayerData d) {
        d.activate("protection", PROTECTION_MS);
        Fx.sound(p.getLocation(), "item.armor.equip_diamond", 1f, 1f);
        Fx.particle(p.getLocation().add(0, 1, 0), Particle.WAX_ON, 20, 0.5, 0.1);
        notify(p, Component.text("Taking 15% less damage for 15s", NamedTextColor.GOLD));
        return true;
    }

    @Override
    public boolean useAbility2(Player p, PlayerData d) {
        d.activate("antistun", ANTI_STUN_MS);
        Fx.sound(p.getLocation(), "item.shield.block", 1f, 0.8f);
        notify(p, Component.text("Anti-Stun active for 10s", NamedTextColor.GOLD));
        return true;
    }

    // ---------------------------------------------------------------- ultimate: Golden Head

    @Override
    public boolean usesChargeMeter() {
        return false;
    }

    @Override
    public Component ultHud(PlayerData d) {
        return Component.text("Hits Taken " + hitsTaken.getOrDefault(d.id(), 0) + "/" + HITS_NEEDED, NamedTextColor.GOLD);
    }

    @Override
    public boolean useUltimate(Player p, PlayerData d) {
        d.activate("ult", GOLDEN_HEAD_MS);
        hitsTaken.remove(p.getUniqueId());
        Fx.sound(p.getLocation(), "entity.player.burp", 1f, 0.6f);
        Fx.sound(p.getLocation(), "block.beacon.activate", 1f, 1.6f);
        loop(p, 0, 10, (int) (GOLDEN_HEAD_MS / 500), i -> {
            Fx.dust(p.getLocation().add(0, 2.1, 0), org.bukkit.Color.fromRGB(0xFFD700), 1.2f, 4, 0.2);
            return d.isActive("ult");
        });
        return true;
    }

    @Override
    public void onConsume(Player p, PlayerData d, PlayerItemConsumeEvent e) {
        if (!d.isActive("ult") || e.getItem().getType() != Material.GOLDEN_APPLE) return;
        later(1, () -> {
            if (!p.isOnline() || p.isDead()) return;
            Fx.effect(p, PotionEffectType.ABSORPTION, ENCHANTED_ABSORPTION_TICKS, ENCHANTED_ABSORPTION_AMP);
            Fx.particle(p.getLocation().add(0, 1.5, 0), Particle.TOTEM_OF_UNDYING, 20, 0.4, 0.2);
        });
    }

    @Override
    public void cleanup(Player p) {
        hitsTaken.remove(p.getUniqueId());
    }

    @Override
    public String runningAbility(PlayerData d) {
        return running(d, "protection", "antistun");
    }
}
