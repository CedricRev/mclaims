package me.cedricrev.mclaims.menu;

import java.util.Comparator;
import java.util.List;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.PlayerClaimData;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimResult;
import me.cedricrev.mseries.core.menu.Field;
import me.cedricrev.mseries.core.menu.Menu;
import me.cedricrev.mseries.core.text.Arg;
import me.cedricrev.mseries.core.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class HubMenus {

    private final MenuContext ctx;
    private final MenuController controller;

    public HubMenus(MenuContext ctx, MenuController controller) {
        this.ctx = ctx;
        this.controller = controller;
    }

    public void openHub(Player player) {
        int remaining = this.ctx.claims().remainingBlocks(player.getUniqueId());
        int total = this.ctx.claims().totalBlocks(player.getUniqueId());
        List<Claim> owned = this.ctx.claims().claimsOf(player.getUniqueId());
        boolean visualOn = this.ctx.claims().playerData(player.getUniqueId()).visualEnabled();

        Component title = this.ctx.locales().get(player, "menus.hub-title");
        Screen.Builder builder = Screen.builder("hub", "hub", title)
                .rows(3)
                .body(Text.parse("<gray>Wilderness</gray> <dark_gray>-</dark_gray> <green><rem></green><gray>/<total> blocks</gray>",
                        Arg.of("rem", remaining), Arg.of("total", total)))
                .info("status",
                        Text.parse("<gold>Claim Balance</gold>"),
                        List.of(
                                Text.parse("<gray>Available:</gray> <green><rem></green> <gray>blocks</gray>", Arg.of("rem", remaining)),
                                Text.parse("<gray>Owned Claims:</gray> <white><count></white>", Arg.of("count", owned.size()))
                        ),
                        "my-claims", Material.BOOK, "chip", 4)
                .button("claim-here",
                        Text.parse("<green>Claim Here</green>"),
                        List.of(
                                Text.parse("<gray>Protect land around you</gray>"),
                                Text.parse("<dark_gray>/c new</dark_gray>")
                        ),
                        "claim-here", Material.GOLDEN_SHOVEL, "primary", 10,
                        this::openQuickClaim)
                .button("my-claims",
                        Text.parse("<aqua>My Claims (<count>)</aqua>", Arg.of("count", owned.size())),
                        List.of(
                                Text.parse("<gray>Teleport or manage your land</gray>"),
                                Text.parse("<dark_gray>/c list</dark_gray>")
                        ),
                        "my-claims", Material.MAP, "tile", 12,
                        this::openMyClaims)
                .button("nearby",
                        Text.parse("<yellow>Show Nearby Claims</yellow>"),
                        List.of(
                                Text.parse("<gray>Highlight claims within <r> blocks</gray>",
                                        Arg.of("r", this.ctx.settings().visuals().nearbyRadius())),
                                Text.parse("<dark_gray>/c nearby</dark_gray>")
                        ),
                        "nearby", Material.SPYGLASS, "tile", 14,
                        p -> {
                            p.closeInventory();
                            int count = this.ctx.visualizer().showNearby(p);
                            if (count == 0) {
                                this.ctx.locales().send(p, "visual.nearby-none");
                            } else {
                                this.ctx.locales().send(p, "visual.nearby-shown", Arg.of("count", count));
                            }
                        })
                .button("default-trust",
                        Text.parse("<light_purple>Default Trust</light_purple>"),
                        List.of(
                                Text.parse("<gray>Friends trusted in all your claims</gray>"),
                                Text.parse("<dark_gray>/c add</dark_gray>")
                        ),
                        "trust", Material.PLAYER_HEAD, "tile", 16,
                        this.controller::openDefaultTrust)
                .button("visual-toggle",
                        Text.parse(visualOn ? "<green>Borders: ON</green>" : "<red>Borders: OFF</red>"),
                        List.of(
                                Text.parse("<gray>Toggle claim border particles</gray>"),
                                Text.parse("<dark_gray>/c visual</dark_gray>")
                        ),
                        "settings", visualOn ? Material.LIME_DYE : Material.GRAY_DYE, "secondary", 22,
                        p -> {
                            boolean next = !this.ctx.claims().playerData(p.getUniqueId()).visualEnabled();
                            this.ctx.claims().setVisualEnabled(p.getUniqueId(), next);
                            if (!next) {
                                this.ctx.visualizer().clear(p.getUniqueId());
                            }
                            this.ctx.locales().send(p, next ? "visual.enabled" : "visual.disabled");
                            this.ctx.screens().openChained(p, () -> buildHubAfterToggle(p));
                        });

        if (this.ctx.settings().tools().giveButtonEnabled()) {
            builder.button("give-tool",
                    Text.parse("<gold>Get Claim Tool</gold>"),
                    List.of(Text.parse("<gray>Receive a claim tool in your inventory</gray>")),
                    "claim-here", Material.GOLDEN_SHOVEL, "secondary", 20,
                    p -> {
                        p.closeInventory();
                        ItemStack tool = this.ctx.toolMatcher().createDefaultClaimTool();
                        p.getInventory().addItem(tool);
                        this.ctx.locales().send(p, "tool.given");
                    });
        }

        this.ctx.screens().open(player, builder.build());
    }

    private Screen buildHubAfterToggle(Player player) {
        int remaining = this.ctx.claims().remainingBlocks(player.getUniqueId());
        int total = this.ctx.claims().totalBlocks(player.getUniqueId());
        List<Claim> owned = this.ctx.claims().claimsOf(player.getUniqueId());
        boolean visualOn = this.ctx.claims().playerData(player.getUniqueId()).visualEnabled();

        Screen.Builder builder = Screen.builder("hub", "hub", this.ctx.locales().get(player, "menus.hub-title"))
                .rows(3)
                .body(Text.parse("<gray>Wilderness</gray> <dark_gray>-</dark_gray> <green><rem></green><gray>/<total> blocks</gray>",
                        Arg.of("rem", remaining), Arg.of("total", total)))
                .button("claim-here",
                        Text.parse("<green>Claim Here</green>"),
                        List.of(Text.parse("<gray>Protect land around you</gray>"), Text.parse("<dark_gray>/c new</dark_gray>")),
                        "claim-here", Material.GOLDEN_SHOVEL, "primary", 10,
                        this::openQuickClaim)
                .button("my-claims",
                        Text.parse("<aqua>My Claims (<count>)</aqua>", Arg.of("count", owned.size())),
                        List.of(Text.parse("<gray>Teleport or manage your land</gray>"), Text.parse("<dark_gray>/c list</dark_gray>")),
                        "my-claims", Material.MAP, "tile", 12,
                        this::openMyClaims)
                .button("nearby",
                        Text.parse("<yellow>Show Nearby Claims</yellow>"),
                        List.of(Text.parse("<dark_gray>/c nearby</dark_gray>")),
                        "nearby", Material.SPYGLASS, "tile", 14,
                        p -> {
                            p.closeInventory();
                            int count = this.ctx.visualizer().showNearby(p);
                            this.ctx.locales().send(p, count == 0 ? "visual.nearby-none" : "visual.nearby-shown",
                                    Arg.of("count", count));
                        })
                .button("default-trust",
                        Text.parse("<light_purple>Default Trust</light_purple>"),
                        List.of(Text.parse("<dark_gray>/c add</dark_gray>")),
                        "trust", Material.PLAYER_HEAD, "tile", 16,
                        this.controller::openDefaultTrust)
                .button("visual-toggle",
                        Text.parse(visualOn ? "<green>Borders: ON</green>" : "<red>Borders: OFF</red>"),
                        List.of(Text.parse("<dark_gray>/c visual</dark_gray>")),
                        "settings", visualOn ? Material.LIME_DYE : Material.GRAY_DYE, "secondary", 22,
                        this::openHub);
        return builder.build();
    }

    public void openQuickClaim(Player player) {
        int remaining = this.ctx.claims().remainingBlocks(player.getUniqueId());
        Screen.Builder builder = Screen.builder("quick-claim", "detail",
                        Text.parse("<gold>Claim Here</gold>"))
                .rows(3)
                .body(Text.parse("<gray>Available:</gray> <green><rem></green> <gray>blocks</gray>",
                        Arg.of("rem", remaining)))
                .button("size-9",
                        Text.parse("<green>Small (9x9)</green>"),
                        List.of(Text.parse("<gray>81 blocks (radius 4)</gray>"), Text.parse("<dark_gray>/c new 4</dark_gray>")),
                        "claim-here", Material.LIME_WOOL, "primary", 10,
                        p -> createPreset(p, 4))
                .button("size-15",
                        Text.parse("<green>Medium (15x15)</green>"),
                        List.of(Text.parse("<gray>225 blocks (radius 7)</gray>"), Text.parse("<dark_gray>/c new 7</dark_gray>")),
                        "claim-here", Material.GREEN_WOOL, "primary", 12,
                        p -> createPreset(p, 7))
                .button("size-21",
                        Text.parse("<green>Large (21x21)</green>"),
                        List.of(Text.parse("<gray>441 blocks (radius 10)</gray>"), Text.parse("<dark_gray>/c new 10</dark_gray>")),
                        "claim-here", Material.EMERALD_BLOCK, "primary", 14,
                        p -> createPreset(p, 10))
                .button("size-custom",
                        Text.parse("<aqua>Custom Radius</aqua>"),
                        List.of(Text.parse("<gray>Enter a custom radius</gray>"), Text.parse("<dark_gray>/c new <radius></dark_gray>")),
                        "resize", Material.NAME_TAG, "secondary", 16,
                        this::openCustomRadiusForm)
                .button("back",
                        Text.parse("<gray>Back</gray>"),
                        List.of(),
                        "back", Material.ARROW, "back", 22,
                        this::openHub);
        this.ctx.screens().openChained(player, builder::build);
    }

    public void openMyClaims(Player player) {
        List<Claim> owned = this.ctx.claims().claimsOf(player.getUniqueId()).stream()
                .sorted(Comparator.comparingLong(Claim::id))
                .toList();
        PlayerClaimData data = this.ctx.claims().playerData(player.getUniqueId());
        int remaining = this.ctx.claims().remainingBlocks(player.getUniqueId());

        Screen.Builder builder = Screen.builder("my-claims", "list",
                        this.ctx.locales().get(player, "menus.my-claims-title"))
                .rows(4)
                .body(Text.parse("<gray>Claims:</gray> <white><count></white> <dark_gray>-</dark_gray> <gray>Remaining:</gray> <green><rem></green> <gray>(Accrued <acc> + Bonus <bon>)</gray>",
                        Arg.of("count", owned.size()),
                        Arg.of("rem", remaining),
                        Arg.of("acc", data.accruedBlocks()),
                        Arg.of("bon", data.bonusBlocks())));

        if (owned.isEmpty()) {
            builder.info("empty",
                    Text.parse("<yellow>No Claims Yet</yellow>"),
                    List.of(Text.parse("<gray>Use Claim Here (/c new) to protect your first area</gray>")),
                    "claim-here", Material.BARRIER, "chip", 13);
        } else {
            for (Claim claim : owned) {
                String label = this.ctx.claimLabel(claim);
                String worldName = this.ctx.settings().worldDisplayName(claim.bounds().world());
                List<Claim> subs = this.ctx.claims().index().childrenOf(claim.id());
                builder.button("claim-" + claim.id(),
                        Text.parse("<gold><name></gold>", Arg.of("name", label)),
                        List.of(
                                Text.parse("<gray><world> (<dims>, <area> blocks)</gray>",
                                        Arg.of("world", worldName),
                                        Arg.of("dims", claim.bounds().dimensionsLabel()),
                                        Arg.of("area", claim.bounds().area())),
                                Text.parse("<gray>Subdivisions:</gray> <white><subs></white>", Arg.of("subs", subs.size())),
                                Text.parse(this.ctx.settings().claims().remoteManagement()
                                        ? "<yellow>Click to manage or teleport</yellow>"
                                        : "<yellow>Click to teleport (/c tp)</yellow>")
                        ),
                        "my-claims", Material.GRASS_BLOCK, "tile", -1,
                        p -> {
                            if (this.ctx.settings().claims().remoteManagement()) {
                                this.controller.openClaimDetail(p, claim);
                            } else {
                                p.closeInventory();
                                this.ctx.teleports().teleportToClaim(p, claim);
                            }
                        });
            }
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", owned.isEmpty() ? 31 : -1,
                this.controller::openContextMenu);

        this.ctx.screens().openChained(player, builder::build);
    }

    private void openCustomRadiusForm(Player player) {
        Menu form = Menu.form(Text.parse("<gold>Custom Claim Size</gold>"))
                .body(Text.parse("<gray>Enter radius in blocks around your position (for example, 10 creates a 21x21 claim).</gray>"))
                .field(Field.number("radius", Text.parse("<white>Radius</white>")).range(2, 128).initial(7))
                .submit(Text.parse("<green>Create Claim</green>"), (p, response) -> createPreset(p, response.number("radius")))
                .cancel(Text.parse("<gray>Cancel</gray>"))
                .build();
        this.ctx.screens().openForm(player, form);
    }

    public void createPreset(Player player, int radius) {
        player.closeInventory();
        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        int minY = Math.max(this.ctx.settings().claims().maxDepth(),
                loc.getBlockY() - this.ctx.settings().claims().extendIntoGround());
        int maxY = world.getMaxHeight() - 1;
        ClaimBounds bounds = ClaimBounds.around(world.getName(), loc.getBlockX(), loc.getBlockZ(), radius, minY, maxY);
        boolean adminBypass = player.hasPermission(BypassRegistry.ADMIN_PERMISSION);
        ClaimResult result = this.ctx.claims().createTopLevelClaim(
                player.getUniqueId(), bounds, false, !adminBypass, player.getUniqueId());
        if (result.isSuccess()) {
            Claim created = result.claim();
            this.ctx.visualizer().showClaim(player, created);
            this.ctx.locales().send(player, "claims.created",
                    Arg.of("name", this.ctx.claimLabel(created)),
                    Arg.of("width", created.bounds().width()),
                    Arg.of("length", created.bounds().length()),
                    Arg.of("area", created.bounds().area()));
            this.ctx.playSound(player, "claim-created");
        } else {
            this.ctx.sendFailure(player, result);
        }
    }
}
