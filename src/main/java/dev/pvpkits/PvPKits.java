package dev.pvpkits;

import dev.pvpkits.commands.AbilityCommand;
import dev.pvpkits.commands.KitCommand;
import dev.pvpkits.listeners.CombatListener;
import dev.pvpkits.listeners.ControlListener;
import dev.pvpkits.listeners.MiscListener;
import dev.pvpkits.util.Items;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class PvPKits extends JavaPlugin {

    private static PvPKits instance;

    private KitManager kitManager;

    /** Explosive entities spawned by abilities: their explosions never break blocks. */
    private final Set<UUID> noBlockDamage = new HashSet<>();
    /** Potions thrown by abilities (the thrower is immune to them). */
    private final Set<UUID> abilityPotions = new HashSet<>();
    /** Mobs summoned by abilities, removed on shutdown. */
    private final Set<Entity> summons = new HashSet<>();
    /** Who last triggered an explosive (end crystal, TNT minecart) so kills/charge are credited. */
    private final Map<UUID, Owner> explosiveOwners = new HashMap<>();

    private record Owner(UUID player, long expires) {}

    public static PvPKits get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        kitManager = new KitManager(this);
        kitManager.writeDefaults();

        getServer().getPluginManager().registerEvents(new ControlListener(this), this);
        getServer().getPluginManager().registerEvents(new CombatListener(this), this);
        getServer().getPluginManager().registerEvents(new MiscListener(this), this);

        KitCommand kitCommand = new KitCommand(this);
        PluginCommand kit = getCommand("kit");
        if (kit != null) {
            kit.setExecutor(kitCommand);
            kit.setTabCompleter(kitCommand);
        }
        AbilityCommand abilityCommand = new AbilityCommand(this);
        PluginCommand ability = getCommand("ability");
        if (ability != null) {
            ability.setExecutor(abilityCommand);
            ability.setTabCompleter(abilityCommand);
        }

        registerShardRecipe();
        kitManager.startHud();
        getLogger().info("Loaded " + kitManager.all().size() + " kits.");
    }

    public static final String SHARD_RECIPE = "power_shard";

    /**
     * Power Shard recipe:
     *   P G P        P = ender pearl
     *   G D G        G = gold block
     *   P G P        D = diamond block
     */
    private void registerShardRecipe() {
        if (!getConfig().getBoolean("power-shard.craftable", true)) return;
        NamespacedKey key = new NamespacedKey(this, SHARD_RECIPE);
        ShapedRecipe recipe = new ShapedRecipe(key, Items.powerShard());
        recipe.shape("PGP", "GDG", "PGP");
        recipe.setIngredient('P', Material.ENDER_PEARL);
        recipe.setIngredient('G', Material.GOLD_BLOCK);
        recipe.setIngredient('D', Material.DIAMOND_BLOCK);
        getServer().removeRecipe(key);
        getServer().addRecipe(recipe);
    }

    @Override
    public void onDisable() {
        for (Entity e : summons) {
            if (e.isValid()) e.remove();
        }
        summons.clear();
    }

    public KitManager kits() {
        return kitManager;
    }

    public Set<UUID> noBlockDamage() {
        return noBlockDamage;
    }

    public Set<UUID> abilityPotions() {
        return abilityPotions;
    }

    public Set<Entity> summons() {
        return summons;
    }

    public void markOwner(Entity explosive, Player owner) {
        long now = System.currentTimeMillis();
        explosiveOwners.values().removeIf(o -> o.expires() < now);
        explosiveOwners.put(explosive.getUniqueId(), new Owner(owner.getUniqueId(), now + 10_000));
    }

    /** Works out which player is responsible for a damaging entity. */
    public Player resolveAttacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) return p;
        Owner o = explosiveOwners.get(damager.getUniqueId());
        if (o != null && o.expires() > System.currentTimeMillis()) {
            return getServer().getPlayer(o.player());
        }
        return null;
    }
}
