package dev.pvpkits.util;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.List;

/** Helpers for building loadouts. */
public final class Items {

    private Items() {}

    public static ItemStack of(Material m) {
        return new ItemStack(m);
    }

    public static ItemStack of(Material m, int amount) {
        return new ItemStack(m, amount);
    }

    /** ench(Material, Enchantment, level, Enchantment, level, ...). Null enchantments are skipped. */
    public static ItemStack ench(Material m, Object... pairs) {
        ItemStack it = new ItemStack(m);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (pairs[i] instanceof Enchantment e && pairs[i + 1] instanceof Integer level) {
                it.addUnsafeEnchantment(e, level);
            }
        }
        return it;
    }

    public static ItemStack potion(Material type, PotionType potion) {
        ItemStack it = new ItemStack(type);
        if (it.getItemMeta() instanceof PotionMeta meta) {
            meta.setBasePotionType(potion);
            it.setItemMeta(meta);
        }
        return it;
    }

    /** Adds `count` single copies (potions don't stack). */
    public static void fill(Player p, ItemStack single, int count) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < count && inv.firstEmpty() != -1; i++) inv.addItem(single.clone());
    }

    /** Fills every empty slot with copies of the item. */
    public static void fillRest(Player p, ItemStack single) {
        PlayerInventory inv = p.getInventory();
        while (inv.firstEmpty() != -1) inv.addItem(single.clone());
    }

    /**
     * Tags an item so the PvPKits resource pack shows its custom model (e.g. "pvpkits:storm_sword").
     * Players without the pack just see the normal vanilla item.
     */
    public static ItemStack withModel(ItemStack it, String modelId) {
        ItemMeta meta = it.getItemMeta();
        org.bukkit.inventory.meta.components.CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(modelId));
        meta.setCustomModelDataComponent(cmd);
        it.setItemMeta(meta);
        return it;
    }

    private static NamespacedKey abilityKey() {
        return new NamespacedKey(dev.pvpkits.PvPKits.get(), "ability");
    }

    /** The item that grants an ability while it's in your inventory. */
    public static ItemStack abilityItem(dev.pvpkits.kits.Kit kit) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(kit.icon().getKey()); // looks like the ability's icon, but isn't a usable weapon
        meta.setMaxStackSize(1);
        meta.displayName(Component.text(kit.displayName() + " Ability", kit.color(), TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new java.util.ArrayList<>();
        lore.add(Component.text("Keep in your inventory to use this ability", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        lore.add(Component.empty());
        lore.addAll(dev.pvpkits.gui.KitMenu.describe("Passive", kit.passive(), NamedTextColor.GREEN));
        lore.addAll(dev.pvpkits.gui.KitMenu.describe("Sneak+F", kit.ability1(), NamedTextColor.AQUA));
        lore.addAll(dev.pvpkits.gui.KitMenu.describe("Sneak+Q", kit.ability2(), NamedTextColor.AQUA));
        lore.addAll(dev.pvpkits.gui.KitMenu.describe("Ultimate (Sneak+F up)", kit.ultimate(), NamedTextColor.GOLD));
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(abilityKey(), PersistentDataType.STRING, kit.id());
        it.setItemMeta(meta);
        return it;
    }

    /** The ability id stored on an ability item, or null if it isn't one. */
    public static String abilityId(ItemStack it) {
        if (it == null || it.getType() != Material.PAPER || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(abilityKey(), PersistentDataType.STRING);
    }

    private static NamespacedKey shardKey() {
        return new NamespacedKey(dev.pvpkits.PvPKits.get(), "power_shard");
    }

    /** The item dropped when a player is killed. Right-click to boost ability damage. */
    public static ItemStack powerShard() {
        ItemStack it = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text("Power Shard", NamedTextColor.DARK_RED, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        int pct = (int) Math.round(dev.pvpkits.PvPKits.get().getConfig().getDouble("power-shard.boost-per-shard", 0.2) * 100);
        meta.lore(List.of(
                Component.text("Right-click: +" + pct + "% ability damage", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("Dropped by a fallen player", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(shardKey(), PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return withModel(it, "pvpkits:power_shard");
    }

    public static boolean isPowerShard(ItemStack it) {
        if (it == null || it.getType() != Material.NETHER_STAR || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(shardKey(), PersistentDataType.BYTE);
    }

    /** Looks up a material that may not exist on every version (e.g. spears). */
    public static Material material(String name, Material fallback) {
        Material m = Material.matchMaterial(name);
        return m != null ? m : fallback;
    }

    /** Looks up an enchantment by key; returns null if it doesn't exist on this version. */
    public static Enchantment enchant(String key) {
        try {
            return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(NamespacedKey.minecraft(key));
        } catch (Exception ex) {
            return null;
        }
    }

    /** Equips a full armor set of the given tier ("DIAMOND", "NETHERITE", ...). */
    public static void armor(Player p, String tier, Object... enchants) {
        PlayerInventory inv = p.getInventory();
        inv.setHelmet(ench(Material.valueOf(tier + "_HELMET"), enchants));
        inv.setChestplate(ench(Material.valueOf(tier + "_CHESTPLATE"), enchants));
        inv.setLeggings(ench(Material.valueOf(tier + "_LEGGINGS"), enchants));
        inv.setBoots(ench(Material.valueOf(tier + "_BOOTS"), enchants));
    }
}
