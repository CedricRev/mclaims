package me.cedricrev.mclaims.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class Screen {

    public record Entry(
            String id,
            Component label,
            List<Component> lore,
            String iconId,
            Material fallbackMaterial,
            Supplier<ItemStack> customStack,
            String styleKey,
            int defaultSlot,
            boolean infoOnly,
            Consumer<Player> action
    ) {
    }

    private final String id;
    private final String layoutKey;
    private final Component title;
    private final List<Component> body;
    private final List<Entry> entries;
    private final int defaultRows;
    private final Consumer<Player> onClose;

    private Screen(Builder builder) {
        this.id = builder.id;
        this.layoutKey = builder.layoutKey;
        this.title = builder.title;
        this.body = List.copyOf(builder.body);
        this.entries = List.copyOf(builder.entries);
        this.defaultRows = builder.defaultRows;
        this.onClose = builder.onClose;
    }

    public static Builder builder(String id, String layoutKey, Component title) {
        return new Builder(id, layoutKey, title);
    }

    public String id() {
        return this.id;
    }

    public String layoutKey() {
        return this.layoutKey;
    }

    public Component title() {
        return this.title;
    }

    public List<Component> body() {
        return this.body;
    }

    public List<Entry> entries() {
        return this.entries;
    }

    public int defaultRows() {
        return this.defaultRows;
    }

    public Consumer<Player> onClose() {
        return this.onClose;
    }

    public static final class Builder {

        private final String id;
        private final String layoutKey;
        private final Component title;
        private final List<Component> body = new ArrayList<>();
        private final List<Entry> entries = new ArrayList<>();
        private int defaultRows = 3;
        private Consumer<Player> onClose;

        private Builder(String id, String layoutKey, Component title) {
            this.id = id;
            this.layoutKey = layoutKey;
            this.title = title;
        }

        public Builder rows(int rows) {
            this.defaultRows = Math.max(1, Math.min(6, rows));
            return this;
        }

        public Builder body(Component line) {
            if (line != null) {
                this.body.add(line);
            }
            return this;
        }

        public Builder button(String id, Component label, List<Component> lore, String iconId,
                              Material fallbackMaterial, String styleKey, int defaultSlot,
                              Consumer<Player> action) {
            this.entries.add(new Entry(id, label, lore == null ? List.of() : List.copyOf(lore),
                    iconId, fallbackMaterial, null, styleKey, defaultSlot, false, action));
            return this;
        }

        public Builder itemButton(String id, Component label, List<Component> lore, String iconId,
                                  Supplier<ItemStack> customStack, String styleKey, int defaultSlot,
                                  Consumer<Player> action) {
            this.entries.add(new Entry(id, label, lore == null ? List.of() : List.copyOf(lore),
                    iconId, Material.PAPER, customStack, styleKey, defaultSlot, false, action));
            return this;
        }

        public Builder info(String id, Component label, List<Component> lore, String iconId,
                            Material fallbackMaterial, String styleKey, int defaultSlot) {
            this.entries.add(new Entry(id, label, lore == null ? List.of() : List.copyOf(lore),
                    iconId, fallbackMaterial, null, styleKey, defaultSlot, true, null));
            return this;
        }

        public Builder onClose(Consumer<Player> onClose) {
            this.onClose = onClose;
            return this;
        }

        public Screen build() {
            return new Screen(this);
        }
    }
}
