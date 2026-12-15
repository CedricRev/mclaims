package me.cedricrev.mclaims.compat;

import java.util.Locale;
import java.util.Set;
import me.cedricrev.mclaims.config.Settings;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.block.Container;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.block.Sign;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.Powerable;
import org.bukkit.block.data.type.Bell;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.block.data.type.Candle;
import org.bukkit.block.data.type.Comparator;
import org.bukkit.block.data.type.DaylightDetector;
import org.bukkit.block.data.type.NoteBlock;
import org.bukkit.block.data.type.Repeater;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Ambient;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Golem;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Llama;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.WaterMob;
import org.bukkit.inventory.InventoryHolder;

public final class BlockClassifier {

    private BlockClassifier() {
    }

    public static boolean isIgnored(Material material, Settings.ProtectionRules rules) {
        return material != null && matchesKeySet(material.getKey(), rules.ignoredBlocks());
    }

    public static boolean isContainer(Block block, Settings.ProtectionRules rules) {
        if (block == null) {
            return false;
        }
        Material type = block.getType();
        if (matchesKeySet(type.getKey(), rules.extraContainers())) {
            return true;
        }
        if (type == Material.ANVIL || type == Material.CHIPPED_ANVIL || type == Material.DAMAGED_ANVIL
                || type == Material.BEACON || type == Material.COMPOSTER || type == Material.CAULDRON
                || type == Material.WATER_CAULDRON || type == Material.LAVA_CAULDRON
                || type == Material.POWDER_SNOW_CAULDRON || type == Material.FLOWER_POT
                || type == Material.SWEET_BERRY_BUSH || type == Material.CAVE_VINES
                || type == Material.CAVE_VINES_PLANT || type == Material.CAKE) {
            return true;
        }
        BlockState state = block.getState();
        return state instanceof Container
                || state instanceof InventoryHolder
                || state instanceof Jukebox
                || state instanceof ChiseledBookshelf
                || state instanceof DecoratedPot;
    }

    public static boolean isHopper(Material material) {
        return material == Material.HOPPER;
    }

    public static boolean isLectern(Block block) {
        return block != null && (block.getType() == Material.LECTERN || block.getState() instanceof Lectern);
    }

    public static boolean isSign(Block block) {
        if (block == null) {
            return false;
        }
        return Tag.ALL_SIGNS.isTagged(block.getType()) || block.getState() instanceof Sign;
    }

    public static boolean isWoodenDoor(Material material) {
        return material != null && Tag.WOODEN_DOORS.isTagged(material);
    }

    public static boolean isWoodenTrapdoor(Material material) {
        return material != null && Tag.WOODEN_TRAPDOORS.isTagged(material);
    }

    public static boolean isFenceGate(Material material) {
        return material != null && Tag.FENCE_GATES.isTagged(material);
    }

    public static boolean isDoorOrOpenable(Block block) {
        return block != null && block.getBlockData() instanceof Openable;
    }

    public static boolean isBedOrAnchor(Block block) {
        if (block == null) {
            return false;
        }
        return Tag.BEDS.isTagged(block.getType()) || block.getBlockData() instanceof RespawnAnchor;
    }

    public static boolean isRedstoneOrSwitch(Block block) {
        if (block == null) {
            return false;
        }
        Material type = block.getType();
        if (Tag.BUTTONS.isTagged(type) || Tag.PRESSURE_PLATES.isTagged(type)
                || Tag.CANDLES.isTagged(type) || Tag.CANDLE_CAKES.isTagged(type)) {
            return true;
        }
        BlockData data = block.getBlockData();
        return data instanceof Switch
                || data instanceof Repeater
                || data instanceof Comparator
                || data instanceof DaylightDetector
                || data instanceof NoteBlock
                || data instanceof Bell
                || data instanceof Campfire
                || data instanceof Candle
                || data instanceof Powerable
                || data instanceof AnaloguePowerable;
    }

    public static boolean requiresAccessOnInteract(Block block, Settings.ProtectionRules rules) {
        if (block == null) {
            return false;
        }
        Material type = block.getType();
        if (matchesKeySet(type.getKey(), rules.extraAccessBlocks())) {
            return true;
        }
        if (isWoodenDoor(type)) {
            return rules.lockWoodenDoors();
        }
        if (isWoodenTrapdoor(type)) {
            return rules.lockTrapdoors();
        }
        if (isFenceGate(type)) {
            return rules.lockFenceGates();
        }
        if (isBedOrAnchor(block)) {
            return true;
        }
        if (isLectern(block)) {
            return rules.lecternReadingRequiresAccess();
        }
        if (isDoorOrOpenable(block)) {
            return rules.preventButtonsSwitches();
        }
        return rules.preventButtonsSwitches() && isRedstoneOrSwitch(block);
    }

    public static boolean isBuildPlacementItem(Material material) {
        if (material == null) {
            return false;
        }
        String name = material.name();
        return material == Material.ARMOR_STAND
                || material == Material.END_CRYSTAL
                || material == Material.FLINT_AND_STEEL
                || material == Material.FIRE_CHARGE
                || material == Material.BONE_MEAL
                || material == Material.PAINTING
                || material == Material.ITEM_FRAME
                || material == Material.GLOW_ITEM_FRAME
                || name.endsWith("_BOAT")
                || name.endsWith("_RAFT")
                || name.endsWith("_MINECART")
                || name.endsWith("_SPAWN_EGG");
    }

    public static boolean isProtectedEntity(Entity entity, Settings.ProtectionRules rules) {
        if (entity == null) {
            return false;
        }
        if (matchesKeySet(entity.getType().getKey(), rules.extraProtectedEntities())) {
            return true;
        }
        if (entity instanceof ArmorStand || entity instanceof Hanging) {
            return true;
        }
        if (entity instanceof Vehicle && !(entity instanceof org.bukkit.entity.LivingEntity)) {
            return true;
        }
        if (entity instanceof AbstractVillager) {
            return rules.protectCreatures();
        }
        if (entity instanceof Horse) {
            return rules.protectHorses();
        }
        if (entity instanceof Donkey) {
            return rules.protectDonkeys();
        }
        if (entity instanceof Llama) {
            return rules.protectLlamas();
        }
        if (entity instanceof AbstractHorse) {
            return rules.protectHorses() || rules.protectCreatures();
        }
        if (entity instanceof Tameable tameable && tameable.isTamed()) {
            return rules.protectCreatures();
        }
        if (entity instanceof Enemy) {
            return false;
        }
        if (entity instanceof Animals || entity instanceof Golem || entity instanceof Allay
                || entity instanceof WaterMob || entity instanceof Ambient) {
            return rules.protectCreatures();
        }
        return false;
    }

    public static boolean matchesKeySet(NamespacedKey key, Set<String> configured) {
        if (key == null || configured == null || configured.isEmpty()) {
            return false;
        }
        String full = key.toString().toLowerCase(Locale.ROOT);
        String shortKey = key.getKey().toLowerCase(Locale.ROOT);
        return configured.contains(full) || configured.contains(shortKey);
    }
}
