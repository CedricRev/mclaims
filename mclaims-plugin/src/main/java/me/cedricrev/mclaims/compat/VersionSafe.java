package me.cedricrev.mclaims.compat;

import java.lang.reflect.Method;
import java.util.Locale;
import me.cedricrev.mclaims.config.SoundSpec;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class VersionSafe {

    private static final Method SET_ITEM_MODEL = findSetItemModel();

    private VersionSafe() {
    }

    public static NamespacedKey parseKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.indexOf(':') < 0) {
            return NamespacedKey.minecraft(trimmed);
        }
        return NamespacedKey.fromString(trimmed);
    }

    public static Material material(String raw, Material fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        NamespacedKey key = parseKey(raw);
        if (key != null) {
            Material byRegistry = Registry.MATERIAL.get(key);
            if (byRegistry != null) {
                return byRegistry;
            }
        }
        Material matched = Material.matchMaterial(raw.trim());
        return matched != null ? matched : fallback;
    }

    public static Particle particle(String raw, Particle fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        NamespacedKey key = parseKey(raw);
        if (key != null) {
            Particle byRegistry = Registry.PARTICLE_TYPE.get(key);
            if (byRegistry != null) {
                return byRegistry;
            }
        }
        return fallback;
    }

    public static EntityType entityType(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        NamespacedKey key = parseKey(raw);
        if (key != null) {
            EntityType byRegistry = Registry.ENTITY_TYPE.get(key);
            if (byRegistry != null) {
                return byRegistry;
            }
        }
        return null;
    }

    public static void playSound(Player player, SoundSpec spec) {
        if (player == null || spec == null || spec.key() == null || spec.key().isBlank()) {
            return;
        }
        NamespacedKey key = parseKey(spec.key());
        if (key != null) {
            Sound sound = Registry.SOUNDS.get(key);
            if (sound != null) {
                player.playSound(player.getLocation(), sound, spec.volume(), spec.pitch());
                return;
            }
        }
        player.playSound(player.getLocation(), spec.key(), spec.volume(), spec.pitch());
    }

    public static boolean applyItemModel(ItemStack stack, String modelKey) {
        if (stack == null || modelKey == null || modelKey.isBlank() || SET_ITEM_MODEL == null) {
            return false;
        }
        NamespacedKey key = parseKey(modelKey);
        if (key == null) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            SET_ITEM_MODEL.invoke(meta, key);
            stack.setItemMeta(meta);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static Method findSetItemModel() {
        try {
            return ItemMeta.class.getMethod("setItemModel", NamespacedKey.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }
}
