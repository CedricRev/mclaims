package me.cedricrev.mclaims.menu;

import java.util.Comparator;
import java.util.List;
import me.cedricrev.mclaims.api.event.ClaimDeleteEvent;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.model.ClaimBounds;
import me.cedricrev.mclaims.model.ClaimSpawn;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mclaims.service.ClaimResult;
import me.cedricrev.mclaims.service.ScrollResizeSession;
import me.cedricrev.mclaims.service.ToolSession;
import me.cedricrev.mseries.core.text.Arg;
import me.cedricrev.mseries.core.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class ClaimMenus {

    private final MenuContext ctx;
    private final MenuController controller;

    public ClaimMenus(MenuContext ctx, MenuController controller) {
        this.ctx = ctx;
        this.controller = controller;
    }

    public void openClaimDetail(Player player, Claim claim) {
        Claim fresh = this.ctx.claims().claimById(claim.id()).orElse(null);
        if (fresh == null) {
            this.controller.openHub(player);
            return;
        }
        String name = this.ctx.claimLabel(fresh);
        String worldName = this.ctx.settings().worldDisplayName(fresh.bounds().world());
        String kindLabel = fresh.isSubdivision()
                ? (fresh.bounds().is3d() ? "3D Subdivision" : "2D Subdivision")
                : (fresh.isAdminClaim() ? "Admin Claim" : "Claim");
        List<Claim> children = this.ctx.claims().index().childrenOf(fresh.id());

        Component title = this.ctx.locales().get(player, "menus.claim-title", Arg.of("name", name));
        Screen.Builder builder = Screen.builder("claim-detail", "detail", title)
                .rows(3)
                .body(Text.parse("<gray><kind> in <world></gray> <dark_gray>-</dark_gray> <white><dims></white> <gray>(<area> blocks)</gray>",
                        Arg.of("kind", kindLabel),
                        Arg.of("world", worldName),
                        Arg.of("dims", fresh.bounds().dimensionsLabel()),
                        Arg.of("area", fresh.bounds().area())))
                .info("claim-info",
                        Text.parse("<gold><name></gold>", Arg.of("name", name)),
                        List.of(
                                Text.parse("<gray>Type:</gray> <white><kind></white>", Arg.of("kind", kindLabel)),
                                Text.parse("<gray>Size:</gray> <white><dims></white> <gray>(<area> blocks)</gray>",
                                        Arg.of("dims", fresh.bounds().dimensionsLabel()),
                                        Arg.of("area", fresh.bounds().area())),
                                Text.parse("<gray>Trusted:</gray> <white><count></white>",
                                        Arg.of("count", fresh.directTrust().size())),
                                Text.parse("<gray>Subdivisions:</gray> <white><subs></white>",
                                        Arg.of("subs", children.size()))
                        ),
                        "my-claims", Material.OAK_SIGN, "chip", 4)
                .button("teleport",
                        Text.parse("<aqua>Teleport</aqua>"),
                        List.of(
                                Text.parse("<gray>Warp to this claim's spawn</gray>"),
                                Text.parse("<dark_gray>/c tp</dark_gray>")
                        ),
                        "teleport", Material.ENDER_PEARL, "primary", 10,
                        p -> {
                            p.closeInventory();
                            this.ctx.teleports().teleportToClaim(p, fresh);
                        })
                .button("trust",
                        Text.parse("<green>Trusted Players</green>"),
                        List.of(
                                Text.parse("<gray>Add or edit friend permissions</gray>"),
                                Text.parse("<dark_gray>/c add</dark_gray>")
                        ),
                        "trust", Material.PLAYER_HEAD, "tile", 11,
                        p -> this.controller.openTrustList(p, fresh))
                .button("resize",
                        Text.parse("<yellow>Resize Claim</yellow>"),
                        List.of(
                                Text.parse("<gray>Expand, shrink, or Scroll Resize</gray>"),
                                Text.parse("<dark_gray>/c grow | /c scroll</dark_gray>")
                        ),
                        "resize", Material.PISTON, "tile", 12,
                        p -> openResize(p, fresh))
                .button("subdivisions",
                        Text.parse("<gold>Subdivisions (<count>)</gold>", Arg.of("count", children.size())),
                        List.of(
                                Text.parse("<gray>Manage 2D and 3D subclaims</gray>"),
                                Text.parse("<dark_gray>/c sub</dark_gray>")
                        ),
                        "subdivisions", Material.OAK_FENCE, "tile", 13,
                        p -> openSubdivisions(p, fresh))
                .button("settings",
                        Text.parse("<light_purple>Settings & Flags</light_purple>"),
                        List.of(
                                Text.parse("<gray>Rename, greeting, and claim flags</gray>"),
                                Text.parse("<dark_gray>/c name</dark_gray>")
                        ),
                        "settings", Material.COMPARATOR, "tile", 14,
                        p -> this.controller.openSettings(p, fresh))
                .button("borders",
                        Text.parse("<yellow>Highlight Borders</yellow>"),
                        List.of(Text.parse("<gray>Show this claim's boundary</gray>")),
                        "nearby", Material.GLOWSTONE_DUST, "secondary", 15,
                        p -> {
                            p.closeInventory();
                            this.ctx.visualizer().showClaim(p, fresh);
                            this.ctx.locales().send(p, "visual.shown");
                        });

        if (!fresh.isSubdivision() && this.ctx.settings().claims().allowMerge()) {
            builder.button("merge",
                    Text.parse("<aqua>Merge Claim</aqua>"),
                    List.of(
                            Text.parse("<gray>Combine with another claim nearby</gray>"),
                            Text.parse("<dark_gray>/c merge</dark_gray>")
                    ),
                    "merge", Material.ANVIL, "secondary", 16,
                    p -> openMerge(p, fresh));
        }

        builder.button("abandon",
                Text.parse("<red>Abandon Claim</red>"),
                List.of(
                        Text.parse("<gray>Remove this claim and refund blocks</gray>"),
                        Text.parse("<dark_gray>/c del</dark_gray>")
                ),
                "abandon", Material.BARRIER, "danger", 22,
                p -> openAbandonConfirm(p, fresh));

        if (fresh.parentId() != null) {
            this.ctx.claims().claimById(fresh.parentId()).ifPresent(parent ->
                    builder.button("parent",
                            Text.parse("<gray>Parent Claim</gray>"),
                            List.of(Text.parse("<gray><name></gray>", Arg.of("name", this.ctx.claimLabel(parent)))),
                            "back", Material.ARROW, "back", 18,
                            p -> openClaimDetail(p, parent)));
        } else {
            builder.button("my-claims",
                    Text.parse("<gray>My Claims</gray>"),
                    List.of(Text.parse("<dark_gray>/c list</dark_gray>")),
                    "back", Material.ARROW, "back", 18,
                    this.controller::openMyClaims);
        }

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openResize(Player player, Claim claim) {
        Claim fresh = this.ctx.claims().claimById(claim.id()).orElse(null);
        if (fresh == null) {
            this.controller.openHub(player);
            return;
        }
        int remaining = this.ctx.claims().remainingBlocks(player.getUniqueId());
        ClaimBounds.Face facing = ScrollResizeSession.facingOf(player.getLocation(), fresh.bounds().is3d());

        Screen.Builder builder = Screen.builder("resize", "detail",
                        this.ctx.locales().get(player, "menus.resize-title", Arg.of("name", this.ctx.claimLabel(fresh))))
                .rows(3)
                .body(Text.parse("<gray>Size:</gray> <white><dims></white> <dark_gray>-</dark_gray> <gray>Facing:</gray> <yellow><face></yellow> <dark_gray>-</dark_gray> <gray>Available:</gray> <green><rem></green>",
                        Arg.of("dims", fresh.bounds().dimensionsLabel()),
                        Arg.of("face", facing.name()),
                        Arg.of("rem", remaining)))
                .button("grow-5",
                        Text.parse("<green>Expand Facing +5</green>"),
                        List.of(
                                Text.parse("<gray>Grow <face> side by 5 blocks</gray>", Arg.of("face", facing.name())),
                                Text.parse("<dark_gray>/c grow 5</dark_gray>")
                        ),
                        "resize", Material.LIME_WOOL, "primary", 10,
                        p -> resizeFacing(p, fresh, 5))
                .button("grow-10",
                        Text.parse("<green>Expand Facing +10</green>"),
                        List.of(
                                Text.parse("<gray>Grow <face> side by 10 blocks</gray>", Arg.of("face", facing.name())),
                                Text.parse("<dark_gray>/c grow 10</dark_gray>")
                        ),
                        "resize", Material.GREEN_WOOL, "primary", 11,
                        p -> resizeFacing(p, fresh, 10))
                .button("shrink-5",
                        Text.parse("<yellow>Shrink Facing -5</yellow>"),
                        List.of(
                                Text.parse("<gray>Shrink <face> side by 5 blocks</gray>", Arg.of("face", facing.name())),
                                Text.parse("<dark_gray>/c grow -5</dark_gray>")
                        ),
                        "resize", Material.ORANGE_WOOL, "secondary", 12,
                        p -> resizeFacing(p, fresh, -5))
                .button("expand-all",
                        Text.parse("<aqua>Expand All Sides +3</aqua>"),
                        List.of(Text.parse("<gray>Grow N, S, E, and W by 3 blocks</gray>")),
                        "resize", Material.EMERALD_BLOCK, "tile", 13,
                        p -> resizeAll(p, fresh, 3));

        if (this.ctx.settings().tools().scrollResizeEnabled()) {
            builder.button("scroll-resize",
                    Text.parse("<gold>Live Scroll Resize</gold>"),
                    List.of(
                            Text.parse("<gray>Scroll hotbar to stretch facing side live</gray>"),
                            Text.parse("<dark_gray>/c scroll</dark_gray>")
                    ),
                    "resize", Material.STICK, "primary", 15,
                    p -> {
                        p.closeInventory();
                        this.ctx.scrollResize().start(p, fresh);
                    });
        }

        if (fresh.bounds().contains(
                player.getLocation().getBlockX(),
                player.getLocation().getBlockY(),
                player.getLocation().getBlockZ())
                && fresh.bounds().world().equals(player.getWorld().getName())) {
            builder.button("set-spawn",
                    Text.parse("<light_purple>Set Claim Spawn Here</light_purple>"),
                    List.of(Text.parse("<gray>Update where /c tp lands</gray>")),
                    "teleport", Material.RED_BED, "secondary", 16,
                    p -> {
                        Location l = p.getLocation();
                        this.ctx.claims().setSpawn(fresh.id(),
                                new ClaimSpawn(l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()));
                        this.ctx.locales().send(p, "teleport.spawn-set");
                        this.ctx.playSound(p, "trust-updated");
                        openResize(p, fresh);
                    });
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", 22,
                p -> openClaimDetail(p, fresh));

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openSubdivisions(Player player, Claim claim) {
        Claim fresh = this.ctx.claims().claimById(claim.id()).orElse(null);
        if (fresh == null) {
            this.controller.openHub(player);
            return;
        }
        List<Claim> children = this.ctx.claims().index().childrenOf(fresh.id()).stream()
                .sorted(Comparator.comparingLong(Claim::id))
                .toList();

        Screen.Builder builder = Screen.builder("subdivisions", "list",
                        Text.parse("<gold>Subdivisions: <name></gold>", Arg.of("name", this.ctx.claimLabel(fresh))))
                .rows(4)
                .body(Text.parse("<gray>Total subdivisions:</gray> <white><count></white>",
                        Arg.of("count", children.size())))
                .button("create-2d",
                        Text.parse("<green>New 2D Subdivision</green>"),
                        List.of(Text.parse("<gray>Select two corners with your claim tool</gray>")),
                        "subdivisions", Material.OAK_FENCE, "primary", -1,
                        p -> {
                            p.closeInventory();
                            this.ctx.toolSession().setMode(p.getUniqueId(), ToolSession.Mode.SUBDIVIDE_2D, fresh.id());
                            this.ctx.locales().send(p, "tool.mode-subdivide-2d");
                        });

        if (this.ctx.settings().claims().allow3dSubdivisions()) {
            builder.button("create-3d",
                    Text.parse("<aqua>New 3D Subdivision</aqua>"),
                    List.of(Text.parse("<gray>Select two 3D corners (includes height)</gray>")),
                    "subdivisions", Material.SCAFFOLDING, "primary", -1,
                    p -> {
                        p.closeInventory();
                        this.ctx.toolSession().setMode(p.getUniqueId(), ToolSession.Mode.SUBDIVIDE_3D, fresh.id());
                        this.ctx.locales().send(p, "tool.mode-subdivide-3d");
                    });
        }

        for (Claim child : children) {
            String kind = child.bounds().is3d() ? "3D" : "2D";
            builder.button("sub-" + child.id(),
                    Text.parse("<gold><name></gold>", Arg.of("name", this.ctx.claimLabel(child))),
                    List.of(
                            Text.parse("<gray><kind> (<dims>)</gray>",
                                    Arg.of("kind", kind),
                                    Arg.of("dims", child.bounds().dimensionsLabel())),
                            Text.parse("<yellow>Click to manage</yellow>")
                    ),
                    "subdivisions", child.bounds().is3d() ? Material.GLASS : Material.OAK_PLANKS, "tile", -1,
                    p -> openClaimDetail(p, child));
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> openClaimDetail(p, fresh));

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openMerge(Player player, Claim claim) {
        Claim fresh = this.ctx.claims().claimById(claim.id()).orElse(null);
        if (fresh == null || fresh.isSubdivision()) {
            this.controller.openHub(player);
            return;
        }
        List<Claim> candidates = this.ctx.claims().claimsOf(player.getUniqueId()).stream()
                .filter(other -> other.id() != fresh.id() && other.bounds().world().equals(fresh.bounds().world()))
                .sorted(Comparator.comparingInt(other -> fresh.bounds().horizontalDistanceTo(other.bounds())))
                .toList();

        Screen.Builder builder = Screen.builder("merge", "list",
                        Text.parse("<gold>Merge: <name></gold>", Arg.of("name", this.ctx.claimLabel(fresh))))
                .rows(4)
                .body(Text.parse("<gray>Pick another claim in this world to merge with <name>.</gray>",
                        Arg.of("name", this.ctx.claimLabel(fresh))));

        if (candidates.isEmpty()) {
            builder.info("no-candidates",
                    Text.parse("<yellow>No Other Claims in This World</yellow>"),
                    List.of(Text.parse("<gray>Create another claim nearby first</gray>")),
                    "merge", Material.BARRIER, "chip", 13);
        } else {
            for (Claim other : candidates) {
                ClaimBounds merged = fresh.bounds().mergeWith(other.bounds());
                long extraCost = Math.max(0L, merged.area() - fresh.bounds().area() - other.bounds().area());
                builder.button("merge-" + other.id(),
                        Text.parse("<aqua><name></aqua>", Arg.of("name", this.ctx.claimLabel(other))),
                        List.of(
                                Text.parse("<gray>Result: <dims> (<area> blocks)</gray>",
                                        Arg.of("dims", merged.dimensionsLabel()),
                                        Arg.of("area", merged.area())),
                                Text.parse("<gray>Extra cost: <yellow>+<cost></yellow> blocks</gray>",
                                        Arg.of("cost", extraCost))
                        ),
                        "merge", Material.ANVIL, "tile", -1,
                        p -> confirmMerge(p, fresh, other, merged, extraCost));
            }
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", candidates.isEmpty() ? 31 : -1,
                p -> openClaimDetail(p, fresh));

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openAbandonConfirm(Player player, Claim claim) {
        Claim fresh = this.ctx.claims().claimById(claim.id()).orElse(null);
        if (fresh == null) {
            this.controller.openHub(player);
            return;
        }
        String label = this.ctx.claimLabel(fresh);
        long refund = fresh.isSubdivision() || fresh.isAdminClaim()
                ? 0L
                : Math.round(fresh.bounds().area() * this.ctx.settings().blocks().abandonReturnRatio());
        Component title = this.ctx.locales().get(player, "menus.abandon-title", Arg.of("name", label));
        Component body = Text.parse("<gray>Are you sure you want to abandon <white><name></white>? Refund: <green>+<refund></green> blocks.</gray>",
                Arg.of("name", label), Arg.of("refund", refund));

        this.ctx.screens().openConfirm(
                player,
                "abandon",
                title,
                body,
                Text.parse("<red>Yes, Abandon</red>"),
                Text.parse("<gray>Cancel</gray>"),
                p -> {
                    p.closeInventory();
                    ClaimResult res = this.ctx.claims().deleteClaim(fresh.id(), p.getUniqueId(), ClaimDeleteEvent.Reason.ABANDON);
                    if (res.isSuccess()) {
                        this.ctx.visualizer().clear(p.getUniqueId());
                        this.ctx.locales().send(p, "claims.abandoned",
                                Arg.of("name", label), Arg.of("refund", refund));
                        this.ctx.playSound(p, "claim-abandoned");
                    } else {
                        this.ctx.sendFailure(p, res);
                    }
                },
                p -> openClaimDetail(p, fresh)
        );
    }

    private void confirmMerge(Player player, Claim primary, Claim secondary, ClaimBounds preview, long extraCost) {
        Component title = Text.parse("<gold>Confirm Merge?</gold>");
        Component body = Text.parse("<gray>Merge <white><a_name></white> and <white><b_name></white> into <white><dims></white> (+<cost> blocks)?</gray>",
                Arg.of("a_name", this.ctx.claimLabel(primary)),
                Arg.of("b_name", this.ctx.claimLabel(secondary)),
                Arg.of("dims", preview.dimensionsLabel()),
                Arg.of("cost", extraCost));
        this.ctx.screens().openConfirm(
                player,
                "merge-confirm",
                title,
                body,
                Text.parse("<green>Merge Claims</green>"),
                Text.parse("<gray>Cancel</gray>"),
                p -> {
                    p.closeInventory();
                    boolean bypass = p.hasPermission(BypassRegistry.ADMIN_PERMISSION);
                    ClaimResult result = this.ctx.claims().mergeClaims(primary.id(), secondary.id(),
                            p.getUniqueId(), bypass);
                    if (result.isSuccess()) {
                        Claim merged = result.claim();
                        this.ctx.visualizer().showClaim(p, merged);
                        this.ctx.locales().send(p, "claims.merged",
                                Arg.of("name", this.ctx.claimLabel(merged)),
                                Arg.of("width", merged.bounds().width()),
                                Arg.of("length", merged.bounds().length()),
                                Arg.of("area", merged.bounds().area()));
                        this.ctx.playSound(p, "claim-created");
                    } else {
                        this.ctx.sendFailure(p, result);
                    }
                },
                p -> openMerge(p, primary)
        );
    }

    private void resizeFacing(Player player, Claim claim, int amount) {
        ClaimBounds.Face face = ScrollResizeSession.facingOf(player.getLocation(), claim.bounds().is3d());
        ClaimBounds next = claim.bounds().expandFace(face, amount);
        applyResize(player, claim, next);
    }

    private void resizeAll(Player player, Claim claim, int amount) {
        ClaimBounds next = claim.bounds().expandAllHorizontal(amount);
        applyResize(player, claim, next);
    }

    private void applyResize(Player player, Claim claim, ClaimBounds next) {
        if (next == null) {
            this.ctx.sendFailure(player, ClaimResult.fail(ClaimResult.Status.TOO_SMALL));
            return;
        }
        boolean bypass = player.hasPermission(BypassRegistry.ADMIN_PERMISSION);
        ClaimResult result = this.ctx.claims().resizeClaim(claim.id(), next, player.getUniqueId(), bypass);
        if (result.isSuccess()) {
            Claim updated = result.claim();
            this.ctx.visualizer().showClaim(player, updated);
            this.ctx.locales().send(player, "claims.resized",
                    Arg.of("name", this.ctx.claimLabel(updated)),
                    Arg.of("width", updated.bounds().width()),
                    Arg.of("length", updated.bounds().length()),
                    Arg.of("area", updated.bounds().area()));
            this.ctx.playSound(player, "claim-created");
            openResize(player, updated);
        } else {
            this.ctx.sendFailure(player, result);
        }
    }
}
