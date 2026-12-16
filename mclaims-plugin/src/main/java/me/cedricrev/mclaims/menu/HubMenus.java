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
                .body(this.ctx.locales().get(player, "menus.hub.wilderness-rem-total-blocks",
                        Arg.of("rem", remaining), Arg.of("total", total)))
                .info("status",
                        this.ctx.locales().get(player, "menus.hub.claim-balance"),
                        List.of(
                                this.ctx.locales().get(player, "menus.hub.available-rem-blocks", Arg.of("rem", remaining)),
                                this.ctx.locales().get(player, "menus.hub.owned-claims-count", Arg.of("count", owned.size()))
                        ),
                        "my-claims", Material.BOOK, "chip", 4)
                .button("claim-here",
                        this.ctx.locales().get(player, "menus.hub.claim-here"),
                        List.of(
                                this.ctx.locales().get(player, "menus.hub.protect-land-around-you"),
                                this.ctx.locales().get(player, "menus.hub.hint-c-new")
                        ),
                        "claim-here", Material.GOLDEN_SHOVEL, "primary", 10,
                        this::openQuickClaim)
                .button("my-claims",
                        this.ctx.locales().get(player, "menus.hub.my-claims-count", Arg.of("count", owned.size())),
                        List.of(
                                this.ctx.locales().get(player, "menus.hub.teleport-or-manage-your-land"),
                                this.ctx.locales().get(player, "menus.common.hint-c-list")
                        ),
                        "my-claims", Material.MAP, "tile", 12,
                        this::openMyClaims)
                .button("nearby",
                        this.ctx.locales().get(player, "menus.common.show-nearby-claims"),
                        List.of(
                                this.ctx.locales().get(player, "menus.hub.highlight-claims-within-r-blocks",
                                        Arg.of("r", this.ctx.settings().visuals().nearbyRadius())),
                                this.ctx.locales().get(player, "menus.common.hint-c-nearby")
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
                        this.ctx.locales().get(player, "menus.hub.default-trust"),
                        List.of(
                                this.ctx.locales().get(player, "menus.hub.friends-trusted-in-all-your"),
                                this.ctx.locales().get(player, "menus.common.hint-c-add")
                        ),
                        "trust", Material.PLAYER_HEAD, "tile", 16,
                        this.controller::openDefaultTrust)
                .button("visual-toggle",
                        this.ctx.locales().get(player, visualOn ? "menus.hub.borders-on" : "menus.hub.borders-off"),
                        List.of(
                                this.ctx.locales().get(player, "menus.hub.toggle-claim-border-particles"),
                                this.ctx.locales().get(player, "menus.hub.hint-c-visual")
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
                    this.ctx.locales().get(player, "menus.hub.get-claim-tool"),
                    List.of(this.ctx.locales().get(player, "menus.hub.receive-a-claim-tool-in")),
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
                .body(this.ctx.locales().get(player, "menus.hub.wilderness-rem-total-blocks",
                        Arg.of("rem", remaining), Arg.of("total", total)))
                .button("claim-here",
                        this.ctx.locales().get(player, "menus.hub.claim-here"),
                        List.of(this.ctx.locales().get(player, "menus.hub.protect-land-around-you"), this.ctx.locales().get(player, "menus.hub.hint-c-new")),
                        "claim-here", Material.GOLDEN_SHOVEL, "primary", 10,
                        this::openQuickClaim)
                .button("my-claims",
                        this.ctx.locales().get(player, "menus.hub.my-claims-count", Arg.of("count", owned.size())),
                        List.of(this.ctx.locales().get(player, "menus.hub.teleport-or-manage-your-land"), this.ctx.locales().get(player, "menus.common.hint-c-list")),
                        "my-claims", Material.MAP, "tile", 12,
                        this::openMyClaims)
                .button("nearby",
                        this.ctx.locales().get(player, "menus.common.show-nearby-claims"),
                        List.of(this.ctx.locales().get(player, "menus.common.hint-c-nearby")),
                        "nearby", Material.SPYGLASS, "tile", 14,
                        p -> {
                            p.closeInventory();
                            int count = this.ctx.visualizer().showNearby(p);
                            this.ctx.locales().send(p, count == 0 ? "visual.nearby-none" : "visual.nearby-shown",
                                    Arg.of("count", count));
                        })
                .button("default-trust",
                        this.ctx.locales().get(player, "menus.hub.default-trust"),
                        List.of(this.ctx.locales().get(player, "menus.common.hint-c-add")),
                        "trust", Material.PLAYER_HEAD, "tile", 16,
                        this.controller::openDefaultTrust)
                .button("visual-toggle",
                        this.ctx.locales().get(player, visualOn ? "menus.hub.borders-on" : "menus.hub.borders-off"),
                        List.of(this.ctx.locales().get(player, "menus.hub.hint-c-visual")),
                        "settings", visualOn ? Material.LIME_DYE : Material.GRAY_DYE, "secondary", 22,
                        this::openHub);
        return builder.build();
    }

    public void openQuickClaim(Player player) {
        int remaining = this.ctx.claims().remainingBlocks(player.getUniqueId());
        Screen.Builder builder = Screen.builder("quick-claim", "detail",
                        this.ctx.locales().get(player, "menus.hub.claim-here-title"))
                .rows(3)
                .body(this.ctx.locales().get(player, "menus.hub.available-rem-blocks",
                        Arg.of("rem", remaining)))
                .button("size-9",
                        this.ctx.locales().get(player, "menus.hub.small-9x9"),
                        List.of(this.ctx.locales().get(player, "menus.hub.blocks-radius-4"), this.ctx.locales().get(player, "menus.hub.hint-c-new-4")),
                        "claim-here", Material.LIME_WOOL, "primary", 10,
                        p -> createPreset(p, 4))
                .button("size-15",
                        this.ctx.locales().get(player, "menus.hub.medium-15x15"),
                        List.of(this.ctx.locales().get(player, "menus.hub.blocks-radius-7"), this.ctx.locales().get(player, "menus.hub.hint-c-new-7")),
                        "claim-here", Material.GREEN_WOOL, "primary", 12,
                        p -> createPreset(p, 7))
                .button("size-21",
                        this.ctx.locales().get(player, "menus.hub.large-21x21"),
                        List.of(this.ctx.locales().get(player, "menus.hub.blocks-radius-10"), this.ctx.locales().get(player, "menus.hub.hint-c-new-10")),
                        "claim-here", Material.EMERALD_BLOCK, "primary", 14,
                        p -> createPreset(p, 10))
                .button("size-custom",
                        this.ctx.locales().get(player, "menus.hub.custom-radius"),
                        List.of(this.ctx.locales().get(player, "menus.hub.enter-a-custom-radius"), this.ctx.locales().get(player, "menus.hub.hint-c-new-radius")),
                        "resize", Material.NAME_TAG, "secondary", 16,
                        this::openCustomRadiusForm)
                .button("back",
                        this.ctx.locales().get(player, "menus.common.back"),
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
                .body(this.ctx.locales().get(player, "menus.hub.claims-count-remaining-rem-accrued",
                        Arg.of("count", owned.size()),
                        Arg.of("rem", remaining),
                        Arg.of("acc", data.accruedBlocks()),
                        Arg.of("bon", data.bonusBlocks())));

        if (owned.isEmpty()) {
            builder.info("empty",
                    this.ctx.locales().get(player, "menus.hub.no-claims-yet"),
                    List.of(this.ctx.locales().get(player, "menus.hub.use-claim-here-hint")),
                    "claim-here", Material.BARRIER, "chip", 13);
        } else {
            for (Claim claim : owned) {
                String label = this.ctx.claimLabel(claim);
                String worldName = this.ctx.settings().worldDisplayName(claim.bounds().world());
                List<Claim> subs = this.ctx.claims().index().childrenOf(claim.id());
                builder.button("claim-" + claim.id(),
                        this.ctx.locales().get(player, "menus.common.title-name", Arg.of("name", label)),
                        List.of(
                                this.ctx.locales().get(player, "menus.hub.world-dims-area-blocks",
                                        Arg.of("world", worldName),
                                        Arg.of("dims", claim.bounds().dimensionsLabel()),
                                        Arg.of("area", claim.bounds().area())),
                                this.ctx.locales().get(player, "menus.common.subdivisions-subs", Arg.of("subs", subs.size())),
                                this.ctx.locales().get(player, this.ctx.settings().claims().remoteManagement()
                                        ? "menus.hub.click-manage-or-teleport"
                                        : "menus.hub.click-teleport")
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
                this.ctx.locales().get(player, "menus.common.back"),
                List.of(),
                "back", Material.ARROW, "back", owned.isEmpty() ? 31 : -1,
                this.controller::openContextMenu);

        this.ctx.screens().openChained(player, builder::build);
    }

    private void openCustomRadiusForm(Player player) {
        Menu form = Menu.form(this.ctx.locales().get(player, "menus.hub.custom-claim-size"))
                .body(this.ctx.locales().get(player, "menus.hub.enter-radius-in-blocks-around"))
                .field(Field.number("radius", this.ctx.locales().get(player, "menus.hub.radius")).range(2, 128).initial(7))
                .submit(this.ctx.locales().get(player, "menus.hub.create-claim"), (p, response) -> createPreset(p, response.number("radius")))
                .cancel(this.ctx.locales().get(player, "menus.common.cancel"))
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
