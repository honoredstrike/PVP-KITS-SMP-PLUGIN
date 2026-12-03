package dev.pvpkits.gui;

import dev.pvpkits.PvPKits;
import dev.pvpkits.kits.Kit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class KitMenu implements InventoryHolder {

    private final Inventory inventory;
    private final Map<Integer, Kit> slots = new HashMap<>();

    public KitMenu(PvPKits plugin, Player viewer) {
        inventory = Bukkit.createInventory(this, 27, Component.text("Choose your ability", NamedTextColor.DARK_GRAY));

        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fm = filler.getItemMeta();
        fm.displayName(Component.text(" "));
        filler.setItemMeta(fm);
        for (int i = 0; i < 27; i++) inventory.setItem(i, filler);

        Kit current = plugin.kits().kitOf(viewer);
        int slot = 9;
        for (Kit k : plugin.kits().all()) {
            inventory.setItem(slot, icon(k, k == current));
            slots.put(slot, k);
            slot++;
        }
    }

    public static void open(PvPKits plugin, Player p) {
        p.openInventory(new KitMenu(plugin, p).getInventory());
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public Kit kitAt(int slot) {
        return slots.get(slot);
    }

    private ItemStack icon(Kit k, boolean selected) {
        ItemStack it = new ItemStack(k.icon());
        ItemMeta m = it.getItemMeta();
        m.displayName(plain(k.displayName(), k.color()).decoration(TextDecoration.BOLD, true));
        List<Component> lore = new ArrayList<>();
        lore.addAll(describe("Passive", k.passive(), NamedTextColor.GREEN));
        lore.addAll(describe("Ability 1 (Sneak+F)", k.ability1(), NamedTextColor.AQUA));
        lore.addAll(describe("Ability 2 (Sneak+Q)", k.ability2(), NamedTextColor.AQUA));
        lore.addAll(describe("Ultimate (Sneak+F look up)", k.ultimate(), NamedTextColor.GOLD));
        lore.add(Component.empty());
        lore.add(selected ? plain("Active (click to get another copy)", NamedTextColor.GREEN) : plain("Click to get this ability", NamedTextColor.YELLOW));
        m.lore(lore);
        m.addItemFlags(ItemFlag.values());
        if (selected) m.setEnchantmentGlintOverride(true);
        it.setItemMeta(m);
        return it;
    }

    /** Lore lines for one ability; also used by /kit info. */
    public static List<Component> describe(String label, Kit.Info info, TextColor color) {
        List<Component> out = new ArrayList<>();
        out.add(plain(label + ": ", NamedTextColor.GRAY).append(plain(info.name(), color)));
        for (String line : wrap(info.description(), 40)) out.add(plain("  " + line, NamedTextColor.DARK_GRAY));
        return out;
    }

    private static Component plain(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() + word.length() + 1 > width && !line.isEmpty()) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }
}
