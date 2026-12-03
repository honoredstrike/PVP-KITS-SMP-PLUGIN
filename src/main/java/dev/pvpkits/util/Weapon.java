package dev.pvpkits.util;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/** Weapon categories, used for the "off-ability weapon" damage debuff. */
public enum Weapon {
    SWORD, AXE, MACE, SPEAR, TRIDENT, BOW, CROSSBOW;

    /** Default weapons each ability is "allowed" to use without the debuff (editable in config.yml). */
    public static final Map<String, List<String>> DEFAULTS = Map.of(
            "sword", List.of("SWORD"),
            "spear_mace", List.of("MACE", "SPEAR"),
            "uhc", List.of("SWORD", "BOW", "CROSSBOW"),
            "axe", List.of("AXE"),
            "neth_pot", List.of("SWORD"),
            "smp", List.of("SWORD", "AXE", "BOW", "CROSSBOW"),
            "diamond_smp", List.of("SWORD", "AXE"),
            "crystal", List.of("SWORD"),
            "cart", List.of("SWORD", "BOW", "CROSSBOW"));

    /** Returns the weapon category of an item, or null if it isn't a weapon (fists, blocks, food...). */
    public static Weapon of(ItemStack it) {
        if (it == null) return null;
        Material m = it.getType();
        if (Tag.ITEMS_SWORDS.isTagged(m)) return SWORD;
        if (Tag.ITEMS_AXES.isTagged(m)) return AXE;
        if (m == Material.MACE) return MACE;
        if (m == Material.TRIDENT) return TRIDENT;
        if (m == Material.BOW) return BOW;
        if (m == Material.CROSSBOW) return CROSSBOW;
        if (m.name().endsWith("_SPEAR")) return SPEAR;
        return null;
    }
}
