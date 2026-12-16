package me.cedricrev.mclaims.menu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import me.cedricrev.mclaims.config.MenuTheme;
import me.cedricrev.mseries.core.bedrock.BedrockBridge;
import me.cedricrev.mseries.core.menu.Button;
import me.cedricrev.mseries.core.menu.Menu;
import me.cedricrev.mseries.core.menu.MenuStyle;
import me.cedricrev.mseries.core.menu.Menus;
import me.cedricrev.mseries.core.menu.PackForm;
import me.cedricrev.mseries.core.scheduler.Scheduler;
import me.cedricrev.mseries.core.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class Screens implements Listener {

    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int NEXT_SLOT = 53;

    public enum RenderMode {
        BEDROCK_PACK,
        BEDROCK_PLAIN,
        JAVA_PACK_CHEST,
        JAVA_DIALOG,
        JAVA_CHEST
    }

    private final Scheduler scheduler;
    private final Menus coreMenus;
    private final BedrockBridge bedrock;
    private final Supplier<MenuTheme> themeSupplier;

    public Screens(Scheduler scheduler, Menus coreMenus, BedrockBridge bedrock,
                   Supplier<MenuTheme> themeSupplier) {
        this.scheduler = scheduler;
        this.coreMenus = coreMenus;
        this.bedrock = bedrock;
        this.themeSupplier = themeSupplier;
    }

    public RenderMode resolveMode(Player player) {
        MenuTheme theme = this.themeSupplier.get();
        boolean isBedrock = player != null && this.bedrock != null && this.bedrock.isBedrock(player.getUniqueId());
        boolean dialogSupported = player != null && this.coreMenus != null
                && this.coreMenus.styleFor(player) == MenuStyle.JAVA_DIALOG;
        return resolveMode(theme, isBedrock, dialogSupported);
    }

    public static RenderMode resolveMode(MenuTheme theme, boolean isBedrock, boolean dialogSupported) {
        if (isBedrock && theme.bedrock().enabled()) {
            return theme.bedrock().packEnabled() ? RenderMode.BEDROCK_PACK : RenderMode.BEDROCK_PLAIN;
        }
        if (theme.java().packEnabled()) {
            return RenderMode.JAVA_PACK_CHEST;
        }
        MenuTheme.JavaMode mode = theme.java().mode();
        if (mode == MenuTheme.JavaMode.CHEST) {
            return RenderMode.JAVA_CHEST;
        }
        if (dialogSupported && (mode == MenuTheme.JavaMode.DIALOG || mode == MenuTheme.JavaMode.AUTO)) {
            return RenderMode.JAVA_DIALOG;
        }
        return RenderMode.JAVA_CHEST;
    }

    public void open(Player player, Screen screen) {
        open(player, screen, false);
    }

    public void openChained(Player player, Supplier<Screen> supplier) {
        MenuTheme theme = this.themeSupplier.get();
        if (this.bedrock != null && this.bedrock.isBedrock(player.getUniqueId()) && theme.bedrock().chainDelayTicks() > 0) {
            this.scheduler.runForLater(player, () -> open(player, supplier.get(), false),
                    theme.bedrock().chainDelayTicks());
            return;
        }
        this.scheduler.runFor(player, () -> open(player, supplier.get(), false));
    }

    public void openForm(Player player, Menu formMenu) {
        MenuTheme theme = this.themeSupplier.get();
        if (this.bedrock != null && this.bedrock.isBedrock(player.getUniqueId()) && theme.bedrock().chainDelayTicks() > 0) {
            this.scheduler.runForLater(player, () -> this.coreMenus.open(player, formMenu),
                    theme.bedrock().chainDelayTicks());
            return;
        }
        this.coreMenus.open(player, formMenu);
    }

    public void openConfirm(Player player, String id, Component title, Component body,
                            Component yesLabel, Component noLabel,
                            Consumer<Player> onYes, Consumer<Player> onNo) {
        Screen screen = Screen.builder(id, "confirm", title)
                .rows(3)
                .body(body)
                .info("confirm-body", title, List.of(body), "settings", Material.PAPER, "chip", 4)
                .button("confirm-yes", yesLabel, List.of(), "abandon", Material.LIME_CONCRETE, "danger", 11, onYes)
                .button("confirm-no", noLabel, List.of(), "back", Material.RED_CONCRETE, "back", 15, onNo)
                .build();
        openChained(player, () -> screen);
    }

    private void open(Player player, Screen screen, boolean skipSchedule) {
        Runnable task = () -> {
            RenderMode mode = resolveMode(player);
            MenuTheme theme = this.themeSupplier.get();
            switch (mode) {
                case BEDROCK_PACK -> openBedrock(player, screen, theme, true);
                case BEDROCK_PLAIN -> openBedrock(player, screen, theme, false);
                case JAVA_DIALOG -> openJavaDialog(player, screen, theme);
                case JAVA_PACK_CHEST, JAVA_CHEST -> openJavaChest(player, screen, theme);
            }
        };
        if (skipSchedule) {
            task.run();
        } else {
            this.scheduler.runFor(player, task);
        }
    }

    private void openBedrock(Player player, Screen screen, MenuTheme theme, boolean styled) {
        MenuTheme.BedrockUi bed = theme.bedrock();
        PackForm form = PackForm.create(this.scheduler)
                .title(bed.layoutMarker(screen.layoutKey()), screen.title());
        for (Component line : screen.body()) {
            form.content(line);
        }
        for (Screen.Entry entry : screen.entries()) {
            String style = bed.styleMarker(entry.styleKey());
            String image = entry.iconId() == null || entry.iconId().isBlank()
                    ? ""
                    : theme.icon(entry.iconId()).bedrockImage(styled);
            Component buttonText = buildBedrockButtonLabel(entry);
            if (entry.infoOnly()) {
                form.info(style, buttonText, image);
            } else {
                form.button(style, buttonText, image, entry.action());
            }
        }
        if (screen.onClose() != null) {
            form.onClose(screen.onClose());
        }
        form.send(player, styled);
    }

    private void openJavaDialog(Player player, Screen screen, MenuTheme theme) {
        Menu.Builder builder = Menu.buttons(screen.title());
        if (!screen.body().isEmpty()) {
            Component joined = Component.empty();
            for (int i = 0; i < screen.body().size(); i++) {
                if (i > 0) {
                    joined = joined.append(Component.newline());
                }
                joined = joined.append(screen.body().get(i));
            }
            builder.body(joined);
        }
        for (Screen.Entry entry : screen.entries()) {
            if (entry.infoOnly()) {
                continue;
            }
            Button.Builder btn = Button.of(entry.label()).lore(entry.lore());
            if (entry.action() != null) {
                btn.action(entry.action());
            }
            builder.button(btn);
        }
        if (screen.onClose() != null) {
            builder.onClose(screen.onClose());
        }
        this.coreMenus.open(player, builder.build());
    }

    private void openJavaChest(Player player, Screen screen, MenuTheme theme) {
        MenuTheme.JavaUi javaUi = theme.java();
        MenuTheme.ScreenOverride override = javaUi.screen(screen.id());
        boolean pack = javaUi.packEnabled();

        int rows = pack && override.rows() > 0 ? override.rows() : screen.defaultRows();
        boolean paged = needsPagination(screen, override, rows);
        int size = paged ? 54 : Math.max(1, Math.min(6, rows)) * 9;

        String rawTitle = (pack && override.title() != null && !override.title().isBlank())
                ? Text.legacy(Text.parse(override.title()))
                : Text.legacy(screen.title());

        ThemedHolder holder = new ThemedHolder(screen, theme, override, pack, paged);
        Inventory inv = Bukkit.createInventory(holder, size, rawTitle);
        holder.inventory(inv);
        fillChest(holder);
        player.openInventory(inv);
    }

    private void fillChest(ThemedHolder holder) {
        Inventory inv = holder.getInventory();
        inv.clear();
        holder.clickable().clear();

        Screen screen = holder.screen();
        MenuTheme theme = holder.theme();
        MenuTheme.ScreenOverride override = holder.override();
        boolean pack = holder.pack();

        List<Screen.Entry> loose = new ArrayList<>();
        for (Screen.Entry entry : screen.entries()) {
            int slot = resolveSlot(entry, override, pack);
            if (slot >= 0 && slot < inv.getSize() && !holder.paged()) {
                placeEntry(holder, slot, entry);
            } else {
                loose.add(entry);
            }
        }

        if (holder.paged()) {
            int from = holder.page() * PAGE_SIZE;
            for (int i = from; i < Math.min(loose.size(), from + PAGE_SIZE); i++) {
                placeEntry(holder, i - from, loose.get(i));
            }
            if (holder.page() > 0) {
                inv.setItem(PREVIOUS_SLOT, decorate(new ItemStack(Material.ARROW), Component.text("Previous"), List.of()));
            }
            if ((holder.page() + 1) * PAGE_SIZE < loose.size()) {
                inv.setItem(NEXT_SLOT, decorate(new ItemStack(Material.ARROW), Component.text("Next"), List.of()));
            }
        } else {
            int cursor = 0;
            for (Screen.Entry entry : loose) {
                while (cursor < inv.getSize() && inv.getItem(cursor) != null) {
                    cursor++;
                }
                if (cursor >= inv.getSize()) {
                    break;
                }
                placeEntry(holder, cursor, entry);
            }
        }

        ItemStack filler = decorate(
                CustomItemResolver.resolve(theme.java().filler(), pack, Material.GRAY_STAINED_GLASS_PANE),
                Component.text(" "),
                List.of()
        );
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) {
                inv.setItem(i, filler);
            }
        }
    }

    private void placeEntry(ThemedHolder holder, int slot, Screen.Entry entry) {
        ItemStack stack;
        if (entry.customStack() != null) {
            stack = entry.customStack().get();
        } else if (entry.iconId() != null && !entry.iconId().isBlank()) {
            MenuTheme.IconSpec icon = holder.theme().icon(entry.iconId());
            stack = CustomItemResolver.resolve(icon.java(), holder.pack(), entry.fallbackMaterial());
        } else {
            stack = new ItemStack(entry.fallbackMaterial() == null ? Material.PAPER : entry.fallbackMaterial());
        }
        holder.getInventory().setItem(slot, decorate(stack, entry.label(), entry.lore()));
        if (!entry.infoOnly() && entry.action() != null) {
            holder.clickable().put(slot, entry);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ThemedHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= holder.getInventory().getSize()) {
            return;
        }
        Screen.Entry entry = holder.clickable().get(rawSlot);
        if (entry != null && entry.action() != null) {
            this.scheduler.runFor(player, () -> entry.action().accept(player));
            return;
        }
        if (holder.paged()) {
            if (rawSlot == PREVIOUS_SLOT && holder.page() > 0) {
                holder.page(holder.page() - 1);
                fillChest(holder);
            } else if (rawSlot == NEXT_SLOT) {
                int total = holder.screen().entries().size();
                if ((holder.page() + 1) * PAGE_SIZE < total) {
                    holder.page(holder.page() + 1);
                    fillChest(holder);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ThemedHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof ThemedHolder holder
                && event.getPlayer() instanceof Player player
                && holder.screen().onClose() != null) {
            holder.screen().onClose().accept(player);
        }
    }

    private static int resolveSlot(Screen.Entry entry, MenuTheme.ScreenOverride override, boolean pack) {
        if (pack && override != null && override.slots().containsKey(entry.id())) {
            return override.slots().get(entry.id());
        }
        return entry.defaultSlot();
    }

    private static boolean needsPagination(Screen screen, MenuTheme.ScreenOverride override, int rows) {
        int capacity = Math.max(1, Math.min(6, rows)) * 9;
        int unplaced = 0;
        for (Screen.Entry entry : screen.entries()) {
            if (entry.defaultSlot() < 0 && (override == null || !override.slots().containsKey(entry.id()))) {
                unplaced++;
            }
        }
        return unplaced > capacity;
    }

    private static Component buildBedrockButtonLabel(Screen.Entry entry) {
        if (entry.lore().isEmpty()) {
            return entry.label();
        }
        return entry.label().append(Component.newline()).append(entry.lore().get(0));
    }

    private static ItemStack decorate(ItemStack stack, Component name, List<Component> lore) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }
        meta.setDisplayName("§r" + Text.legacy(name));
        List<String> lines = new ArrayList<>();
        for (Component line : lore) {
            for (String part : Text.legacy(line).split("\n", -1)) {
                lines.add("§r" + part);
            }
        }
        meta.setLore(lines);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    private static final class ThemedHolder implements InventoryHolder {

        private final Screen screen;
        private final MenuTheme theme;
        private final MenuTheme.ScreenOverride override;
        private final boolean pack;
        private final boolean paged;
        private final Map<Integer, Screen.Entry> clickable = new HashMap<>();
        private Inventory inventory;
        private int page;

        private ThemedHolder(Screen screen, MenuTheme theme, MenuTheme.ScreenOverride override,
                             boolean pack, boolean paged) {
            this.screen = screen;
            this.theme = theme;
            this.override = override;
            this.pack = pack;
            this.paged = paged;
        }

        @Override
        public Inventory getInventory() {
            return this.inventory;
        }

        void inventory(Inventory inventory) {
            this.inventory = inventory;
        }

        Screen screen() {
            return this.screen;
        }

        MenuTheme theme() {
            return this.theme;
        }

        MenuTheme.ScreenOverride override() {
            return this.override;
        }

        boolean pack() {
            return this.pack;
        }

        boolean paged() {
            return this.paged;
        }

        Map<Integer, Screen.Entry> clickable() {
            return this.clickable;
        }

        int page() {
            return this.page;
        }

        void page(int page) {
            this.page = page;
        }
    }
}
