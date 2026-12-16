package me.cedricrev.mclaims.menu;

import java.lang.reflect.Method;
import java.util.Locale;
import me.cedricrev.mclaims.compat.VersionSafe;
import me.cedricrev.mclaims.config.MenuTheme;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class CustomItemResolver {

    private CustomItemResolver() {
    }

    public static ItemStack resolve(MenuTheme.JavaItemSpec spec, boolean packEnabled, Material fallback) {
        if (spec == null) {
            return new ItemStack(fallback == null ? Material.PAPER : fallback);
        }
        if (packEnabled && spec.customItem() != null && !spec.customItem().isBlank()) {
            ItemStack custom = tryExternalItem(spec.customItem().trim());
            if (custom != null) {
                return custom;
            }
        }
        Material mat = VersionSafe.material(spec.material(), fallback == null ? Material.PAPER : fallback);
        ItemStack stack = new ItemStack(mat);
        if (!packEnabled) {
            return stack;
        }
        if (spec.itemModel() != null && !spec.itemModel().isBlank()) {
            VersionSafe.applyItemModel(stack, spec.itemModel());
        }
        if (spec.customModelData() > 0) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                applyLegacyCustomModelData(meta, spec.customModelData());
                stack.setItemMeta(meta);
            }
        }
        return stack;
    }

    @SuppressWarnings("deprecation")
    private static void applyLegacyCustomModelData(ItemMeta meta, int data) {
        meta.setCustomModelData(data);
    }

    private static ItemStack tryExternalItem(String spec) {
        int colon = spec.indexOf(':');
        if (colon <= 0 || colon >= spec.length() - 1) {
            return null;
        }
        String provider = spec.substring(0, colon).toLowerCase(Locale.ROOT);
        String id = spec.substring(colon + 1);
        return switch (provider) {
            case "nexo" -> resolveNexo(id);
            case "oraxen" -> resolveOraxen(id);
            case "itemsadder" -> resolveItemsAdder(id);
            default -> null;
        };
    }

    private static ItemStack resolveNexo(String id) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Nexo")) {
            return null;
        }
        try {
            Class<?> cls = Class.forName("com.nexomc.nexo.api.NexoItems");
            Method itemFromId = cls.getMethod("itemFromId", String.class);
            Object builder = itemFromId.invoke(null, id);
            if (builder == null) {
                return null;
            }
            Method build = builder.getClass().getMethod("build");
            Object result = build.invoke(builder);
            return result instanceof ItemStack stack ? stack : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static ItemStack resolveOraxen(String id) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Oraxen")) {
            return null;
        }
        try {
            Class<?> cls = Class.forName("io.th0rgal.oraxen.api.OraxenItems");
            Method itemById = cls.getMethod("getItemById", String.class);
            Object builder = itemById.invoke(null, id);
            if (builder == null) {
                return null;
            }
            Method build = builder.getClass().getMethod("build");
            Object result = build.invoke(builder);
            return result instanceof ItemStack stack ? stack : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static ItemStack resolveItemsAdder(String id) {
        if (!Bukkit.getPluginManager().isPluginEnabled("ItemsAdder")) {
            return null;
        }
        try {
            Class<?> cls = Class.forName("dev.lone.itemsadder.api.CustomStack");
            Method getInstance = cls.getMethod("getInstance", String.class);
            Object custom = getInstance.invoke(null, id);
            if (custom == null) {
                return null;
            }
            Method getItemStack = custom.getClass().getMethod("getItemStack");
            Object result = getItemStack.invoke(custom);
            return result instanceof ItemStack stack ? stack : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
