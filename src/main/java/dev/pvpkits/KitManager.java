package dev.pvpkits;

import dev.pvpkits.kits.AxeKit;
import dev.pvpkits.kits.CartKit;
import dev.pvpkits.kits.CrystalKit;
import dev.pvpkits.kits.DiamondSmpKit;
import dev.pvpkits.kits.Kit;
import dev.pvpkits.kits.NethPotKit;
import dev.pvpkits.kits.SmpKit;
import dev.pvpkits.kits.SpearMaceKit;
import dev.pvpkits.kits.SwordKit;
import dev.pvpkits.kits.UhcKit;
import dev.pvpkits.util.Fx;
import dev.pvpkits.util.Items;
import dev.pvpkits.util.Weapon;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class KitManager {

    public static final Component PREFIX = Component.text("[PvPKits] ", NamedTextColor.GOLD);

    private final PvPKits plugin;
    private final Map<String, Kit> kits = new LinkedHashMap<>();
    private final Map<UUID, PlayerData> data = new HashMap<>();

    public KitManager(PvPKits plugin) {
        this.plugin = plugin;
        register(new SwordKit(plugin));
        register(new SpearMaceKit(plugin));
        register(new UhcKit(plugin));
        register(new AxeKit(plugin));
        register(new NethPotKit(plugin));
        register(new SmpKit(plugin));
        register(new DiamondSmpKit(plugin));
        register(new CrystalKit(plugin));
        register(new CartKit(plugin));
    }

    private void register(Kit kit) {
        kits.put(kit.id(), kit);
    }

    /** Writes every setting (with its default) into config.yml so it can be tuned. */
    public void writeDefaults() {
        FileConfiguration c = plugin.getConfig();
        c.addDefault("settings.give-loadout-with-item", false);
        c.addDefault("settings.menu-for-everyone", false);
        c.addDefault("settings.random-ability-on-first-join", true);
        c.addDefault("settings.off-weapon-damage-multiplier", 0.75);
        c.addDefault("settings.keep-ability-on-death", true);
        c.addDefault("settings.ult-charge-per-damage", 3.0);
        c.addDefault("settings.ult-charge-per-kill", 25.0);
        c.addDefault("settings.ult-charge-per-second", 0.5);
        c.addDefault("settings.charge-from-mobs", false);
        c.addDefault("settings.look-angle", 60.0);
        c.addDefault("power-shard.enabled", true);
        c.addDefault("power-shard.boost-per-shard", 0.2);
        c.addDefault("power-shard.max-shards", 5);
        c.addDefault("power-shard.lose-on-death", true);
        c.addDefault("power-shard.craftable", true);
        for (Kit k : kits.values()) {
            c.addDefault("kits." + k.id() + ".ability1-cooldown", k.defaultCooldown(1));
            c.addDefault("kits." + k.id() + ".ability2-cooldown", k.defaultCooldown(2));
            c.addDefault("kits." + k.id() + ".weapons", Weapon.DEFAULTS.getOrDefault(k.id(), List.of()));
        }
        c.options().copyDefaults(true);
        plugin.saveConfig();
    }

    public Collection<Kit> all() {
        return kits.values();
    }

    public Kit kit(String id) {
        return id == null ? null : kits.get(id.toLowerCase());
    }

    public PlayerData data(Player p) {
        return data.computeIfAbsent(p.getUniqueId(), PlayerData::new);
    }

    public Kit kitOf(Player p) {
        PlayerData d = data.get(p.getUniqueId());
        return d == null ? null : d.kit();
    }

    public void remove(Player p) {
        PlayerData d = data.remove(p.getUniqueId());
        if (d != null && d.kit() != null) d.kit().cleanup(p);
    }

    /** Gives the player an ability item (replacing any other ability items they hold). */
    public void select(Player p, Kit kit) {
        removeAbilityItems(p);
        if (plugin.getConfig().getBoolean("settings.give-loadout-with-item", false)) kit.giveLoadout(p);
        ItemStack item = Items.abilityItem(kit);
        if (!p.getInventory().addItem(item).isEmpty()) p.getWorld().dropItem(p.getLocation(), item);
        refresh(p);
        p.sendMessage(PREFIX.append(Component.text("You got the ", NamedTextColor.GRAY))
                .append(Component.text(kit.displayName() + " Ability", kit.color(), TextDecoration.BOLD))
                .append(Component.text(". Keep it in your inventory. Sneak + F = ability 1, Sneak + Q = ability 2, "
                        + "Sneak + F while looking up = ultimate.", NamedTextColor.GRAY)));
        Fx.sound(p.getLocation(), "entity.player.levelup", 0.7f, 1.4f);
    }

    /** Gives a random ability, once per player (remembered on the player, so it survives restarts). */
    public void giveFirstJoinAbility(Player p) {
        org.bukkit.NamespacedKey key = new org.bukkit.NamespacedKey(plugin, "got_first_ability");
        org.bukkit.persistence.PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.has(key, org.bukkit.persistence.PersistentDataType.BYTE)) return;
        pdc.set(key, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        if (findAbility(p) != null) return; // already has one (e.g. given by an admin)

        List<Kit> list = new java.util.ArrayList<>(kits.values());
        Kit kit = list.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(list.size()));
        ItemStack item = Items.abilityItem(kit);
        if (!p.getInventory().addItem(item).isEmpty()) p.getWorld().dropItem(p.getLocation(), item);
        refresh(p);
        p.sendMessage(PREFIX.append(Component.text("You rolled the ", NamedTextColor.GRAY))
                .append(Component.text(kit.displayName() + " Ability", kit.color(), TextDecoration.BOLD))
                .append(Component.text("! Keep it in your inventory. Sneak + F = ability 1, Sneak + Q = ability 2, "
                        + "Sneak + F while looking up = ultimate.", NamedTextColor.GRAY)));
        p.showTitle(Title.title(Component.text(kit.displayName(), kit.color(), TextDecoration.BOLD),
                Component.text("Your ability", NamedTextColor.GRAY)));
        Fx.sound(p.getLocation(), "ui.toast.challenge_complete", 0.8f, 1.2f);
    }

    public void clear(Player p) {
        removeAbilityItems(p);
        refresh(p);
        p.sendMessage(PREFIX.append(Component.text("Ability removed.", NamedTextColor.GRAY)));
    }

    private void removeAbilityItems(Player p) {
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (Items.abilityId(contents[i]) != null) p.getInventory().setItem(i, null);
        }
    }

    /** The ability granted by the first ability item in the player's inventory (or null). */
    public Kit findAbility(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            String id = Items.abilityId(it);
            if (id != null && kits.containsKey(id)) return kits.get(id);
        }
        return null;
    }

    /** Re-checks the inventory and switches the active ability if it changed. */
    public void refresh(Player p) {
        PlayerData d = data(p);
        Kit now = findAbility(p);
        if (now == d.kit()) return;
        if (d.kit() != null) d.kit().cleanup(p);
        d.clearStates();
        d.setUlt(0);   // ultimate charge doesn't carry over between abilities (cooldowns do, so swapping can't reset them)
        d.setKit(now);
        if (now != null) {
            notify(p, Component.text(now.displayName() + " ability active", now.color()));
        }
    }

    /** True if this weapon category gets the off-ability damage debuff for this kit. */
    public boolean isOffWeapon(Kit kit, Weapon weapon) {
        if (weapon == null) return false;
        List<String> allowed = plugin.getConfig().getStringList("kits." + kit.id() + ".weapons");
        return !allowed.contains(weapon.name());
    }

    /** Ability damage multiplier from power shards (1.0 = no boost). */
    public double abilityBoost(Player p) {
        PlayerData d = data.get(p.getUniqueId());
        if (d == null || d.shards() == 0) return 1.0;
        return 1.0 + d.shards() * plugin.getConfig().getDouble("power-shard.boost-per-shard", 0.2);
    }

    /** Right-click use of a power shard. Returns true if it was consumed. */
    public boolean useShard(Player p) {
        PlayerData d = data(p);
        if (d.kit() == null) {
            notify(p, Component.text("You need an ability item to use a Power Shard", NamedTextColor.RED));
            return false;
        }
        int max = plugin.getConfig().getInt("power-shard.max-shards", 5);
        if (d.shards() >= max) {
            notify(p, Component.text("You already have the max of " + max + " Power Shards", NamedTextColor.RED));
            return false;
        }
        d.setShards(d.shards() + 1);
        int pct = (int) Math.round((abilityBoost(p) - 1) * 100);
        notify(p, Component.text("Power Shard absorbed! Ability damage +" + pct + "%", NamedTextColor.DARK_RED));
        Fx.sound(p.getLocation(), "block.respawn_anchor.charge", 1f, 1.2f);
        Fx.sound(p.getLocation(), "entity.player.levelup", 0.6f, 0.8f);
        Fx.dust(p.getLocation().add(0, 1, 0), org.bukkit.Color.fromRGB(0xB00020), 1.4f, 30, 0.5);
        return true;
    }

    /** slot: 1 = ability 1, 2 = ability 2, 3 = ultimate. */
    public void use(Player p, int slot) {
        PlayerData d = data(p);
        Kit k = d.kit();
        if (k == null) {
            p.sendMessage(PREFIX.append(Component.text("You need an ability item in your inventory", NamedTextColor.RED)));
            return;
        }
        if (p.isDead()) return;

        if (k.exclusiveUltimate()) {
            if (slot != 3 && d.isActive("ult")) {
                notify(p, Component.text("You can't use abilities during " + k.ultimate().name(), NamedTextColor.RED));
                return;
            }
            String running = k.runningAbility(d);
            if (slot == 3 && running != null) {
                notify(p, Component.text("Wait for " + running + " to end before using your ultimate", NamedTextColor.RED));
                return;
            }
        }

        if (slot == 3) {
            if (!d.ultReady()) {
                notify(p, Component.text(k.ultimate().name() + " is not ready (" + (int) d.ult() + "%)", NamedTextColor.RED));
                Fx.sound(p.getLocation(), "block.note_block.bass", 0.6f, 0.6f);
                return;
            }
            if (k.useUltimate(p, d)) {
                d.setUlt(0);
                p.showTitle(Title.title(
                        Component.text(k.ultimate().name(), k.color(), TextDecoration.BOLD),
                        Component.text("ULTIMATE", NamedTextColor.GOLD),
                        Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(900), Duration.ofMillis(300))));
                Fx.sound(p.getLocation(), "item.totem.use", 0.6f, 1.6f);
            }
            return;
        }

        if (d.onCooldown(slot)) {
            String name = slot == 1 ? k.ability1().name() : k.ability2().name();
            notify(p, Component.text(name + " on cooldown: " + String.format("%.1fs", d.remainingMs(slot) / 1000.0), NamedTextColor.RED));
            return;
        }
        boolean ok = slot == 1 ? k.useAbility1(p, d) : k.useAbility2(p, d);
        if (ok) d.setCooldown(slot, k.cooldown(slot));
    }

    /** Shows a short action-bar message and pauses the HUD so it stays readable. */
    public void notify(Player p, Component message) {
        data(p).pauseHud(1500);
        p.sendActionBar(message);
    }

    public void startHud() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            double perSecond = plugin.getConfig().getDouble("settings.ult-charge-per-second", 0.5);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.isDead()) refresh(p);
                PlayerData d = data.get(p.getUniqueId());
                if (d == null || d.kit() == null) continue;
                if (!p.isDead() && !d.isActive("ult") && d.kit().usesChargeMeter()) d.addUlt(perSecond / 4.0);
                if (!p.isDead()) d.kit().onTick(p, d);
                if (!d.hudPaused()) p.sendActionBar(hud(d));
            }
        }, 5L, 5L);
    }

    private Component hud(PlayerData d) {
        Kit k = d.kit();
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        TextComponent.Builder b = Component.text();
        b.append(Component.text(k.displayName(), k.color(), TextDecoration.BOLD));
        if (d.shards() > 0) {
            int pct = (int) Math.round(d.shards() * plugin.getConfig().getDouble("power-shard.boost-per-shard", 0.2) * 100);
            b.append(Component.text(" +" + pct + "%", NamedTextColor.DARK_RED));
        }
        b.append(sep);
        b.append(slot(k.ability1().name(), d, 1)).append(sep);
        b.append(slot(k.ability2().name(), d, 2)).append(sep);
        if (d.isActive("ult")) {
            b.append(Component.text("ULT ACTIVE", NamedTextColor.GOLD, TextDecoration.BOLD));
        } else if (d.ultReady()) {
            b.append(Component.text("ULT READY", NamedTextColor.YELLOW, TextDecoration.BOLD));
        } else if (!k.usesChargeMeter()) {
            b.append(k.ultHud(d));
        } else {
            int filled = (int) (d.ult() / 10);
            b.append(Component.text("ULT ", NamedTextColor.GOLD))
                    .append(Component.text("|".repeat(filled), NamedTextColor.YELLOW))
                    .append(Component.text("|".repeat(10 - filled), NamedTextColor.DARK_GRAY))
                    .append(Component.text(" " + (int) d.ult() + "%", NamedTextColor.GRAY));
        }
        return b.build();
    }

    private Component slot(String name, PlayerData d, int slot) {
        if (d.onCooldown(slot)) {
            return Component.text(name + " ", NamedTextColor.GRAY)
                    .append(Component.text(String.format("%.1fs", d.remainingMs(slot) / 1000.0), NamedTextColor.RED));
        }
        return Component.text(name + " ✔", NamedTextColor.GREEN);
    }
}
