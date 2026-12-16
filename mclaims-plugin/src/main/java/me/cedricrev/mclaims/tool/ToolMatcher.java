package me.cedricrev.mclaims.tool;

import java.util.function.Supplier;
import me.cedricrev.mclaims.config.ToolSettings;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class ToolMatcher {

    private final Supplier<ToolSettings> settingsSupplier;

    public ToolMatcher(Supplier<ToolSettings> settingsSupplier) {
        this.settingsSupplier = settingsSupplier;
    }

    public boolean isClaimTool(ItemStack item) {
        return matches(item, this.settingsSupplier.get().claimTool());
    }

    public boolean isInspectTool(ItemStack item) {
        ToolSettings settings = this.settingsSupplier.get();
        if (settings.combinedInspect() && matches(item, settings.claimTool())) {
            return true;
        }
        return matches(item, settings.inspectTool());
    }

    public ItemStack createDefaultClaimTool() {
        ToolSettings.ToolSpec spec = this.settingsSupplier.get().claimTool();
        Material material = resolveMaterial(spec.materialName(), Material.GOLDEN_SHOVEL);
        ItemStack stack = new ItemStack(material);
        return tagAsClaimTool(stack);
    }

    public ItemStack tagAsClaimTool(ItemStack item) {
        return setTag(item, this.settingsSupplier.get().claimTool().pdcKey(), true);
    }

    public ItemStack untagClaimTool(ItemStack item) {
        return setTag(item, this.settingsSupplier.get().claimTool().pdcKey(), false);
    }

    public ItemStack tagAsInspectTool(ItemStack item) {
        return setTag(item, this.settingsSupplier.get().inspectTool().pdcKey(), true);
    }

    public ItemStack untagInspectTool(ItemStack item) {
        return setTag(item, this.settingsSupplier.get().inspectTool().pdcKey(), false);
    }

    public static boolean matches(ItemStack item, ToolSettings.ToolSpec spec) {
        if (item == null || isAir(item.getType()) || spec == null || !spec.enabled()) {
            return false;
        }
        boolean materialMatches = item.getType().name().equalsIgnoreCase(spec.materialName());
        if (!spec.requirePdc()) {
            return materialMatches;
        }
        boolean hasPdc = hasTag(item, spec.pdcKey());
        if (!hasPdc) {
            return false;
        }
        return !spec.matchMaterialWithPdc() || materialMatches;
    }

    private static boolean hasTag(ItemStack item, NamespacedKey key) {
        if (key == null || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        return pdc.has(key, PersistentDataType.BYTE);
    }

    private static ItemStack setTag(ItemStack item, NamespacedKey key, boolean present) {
        if (item == null || isAir(item.getType()) || key == null) {
            return item;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (present) {
            pdc.set(key, PersistentDataType.BYTE, (byte) 1);
        } else {
            pdc.remove(key);
        }
        item.setItemMeta(meta);
        return item;
    }

    private static boolean isAir(Material material) {
        return material == null || material == Material.AIR || material == Material.CAVE_AIR || material == Material.VOID_AIR;
    }

    private static Material resolveMaterial(String name, Material fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material mat = Material.matchMaterial(name);
        return mat == null ? fallback : mat;
    }
}
