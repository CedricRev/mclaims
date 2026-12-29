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
        if (!this.ctx.canManage(player, fresh)) {
            this.ctx.locales().send(player, "general.not-owner");
            this.ctx.playSound(player, "action-denied");
            return;
        }
        String name = this.ctx.claimLabel(fresh);
        String worldName = this.ctx.settings().worldDisplayName(fresh.bounds().world());
        String kindLabel = this.ctx.locales().raw(player, fresh.isSubdivision()
                ? (fresh.bounds().is3d() ? "menus.claim.kind-3d-subdivision" : "menus.claim.kind-2d-subdivision")
                : (fresh.isAdminClaim() ? "menus.claim.kind-admin" : "menus.claim.kind-basic"));
        List<Claim> children = this.ctx.claims().index().childrenOf(fresh.id());

        Component title = this.ctx.locales().get(player, "menus.claim-title", Arg.of("name", name));
        Screen.Builder builder = Screen.builder("claim-detail", "detail", title)
                .rows(3)
                .body(this.ctx.locales().get(player, "menus.claim.kind-in-world-dims-area",
                        Arg.of("kind", kindLabel),
                        Arg.of("world", worldName),
                        Arg.of("dims", fresh.bounds().dimensionsLabel()),
                        Arg.of("area", fresh.bounds().area())))
                .info("claim-info",
                        this.ctx.locales().get(player, "menus.common.title-name", Arg.of("name", name)),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.type-kind", Arg.of("kind", kindLabel)),
                                this.ctx.locales().get(player, "menus.claim.size-dims-area-blocks",
                                        Arg.of("dims", fresh.bounds().dimensionsLabel()),
                                        Arg.of("area", fresh.bounds().area())),
                                this.ctx.locales().get(player, "menus.claim.trusted-count",
                                        Arg.of("count", fresh.directTrust().size())),
                                this.ctx.locales().get(player, "menus.common.subdivisions-subs",
                                        Arg.of("subs", children.size()))
                        ),
                        "my-claims", Material.OAK_SIGN, "chip", 4)
                .button("teleport",
                        this.ctx.locales().get(player, "menus.claim.teleport"),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.warp-to-claim-spawn"),
                                this.ctx.locales().get(player, "menus.claim.hint-c-tp")
                        ),
                        "teleport", Material.ENDER_PEARL, "primary", 10,
                        p -> {
                            p.closeInventory();
                            this.ctx.teleports().teleportToClaim(p, fresh);
                        })
                .button("trust",
                        this.ctx.locales().get(player, "menus.claim.trusted-players"),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.add-or-edit-friend-permissions"),
                                this.ctx.locales().get(player, "menus.common.hint-c-add")
                        ),
                        "trust", Material.PLAYER_HEAD, "tile", 11,
                        p -> this.controller.openTrustList(p, fresh))
                .button("subdivisions",
                        this.ctx.locales().get(player, "menus.claim.subdivisions-count", Arg.of("count", children.size())),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.manage-2d-and-3d-subclaims"),
                                this.ctx.locales().get(player, "menus.claim.hint-c-sub")
                        ),
                        "subdivisions", Material.OAK_FENCE, "tile", 13,
                        p -> openSubdivisions(p, fresh))
                .button("settings",
                        this.ctx.locales().get(player, "menus.claim.settings-flags"),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.rename-greeting-and-claim-flags"),
                                this.ctx.locales().get(player, "menus.claim.hint-c-name")
                        ),
                        "settings", Material.COMPARATOR, "tile", 14,
                        p -> this.controller.openSettings(p, fresh))
                .button("borders",
                        this.ctx.locales().get(player, "menus.common.highlight-borders"),
                        List.of(this.ctx.locales().get(player, "menus.common.show-claim-boundary")),
                        "nearby", Material.GLOWSTONE_DUST, "secondary", 15,
                        p -> {
                            p.closeInventory();
                            this.ctx.visualizer().showClaim(p, fresh);
                            this.ctx.locales().send(p, "visual.shown");
                        });

        boolean owner = this.ctx.claims().canOwn(player, fresh);
        if (owner) {
            builder.button("resize",
                    this.ctx.locales().get(player, "menus.claim.resize-claim"),
                    List.of(
                            this.ctx.locales().get(player, "menus.claim.expand-shrink-or-scroll-resize"),
                            this.ctx.locales().get(player, "menus.claim.hint-c-grow-c-scroll")
                    ),
                    "resize", Material.PISTON, "tile", 12,
                    p -> openResize(p, fresh));
        }

        if (owner && !fresh.isSubdivision() && this.ctx.settings().claims().allowMerge()) {
            builder.button("merge",
                    this.ctx.locales().get(player, "menus.claim.merge-claim"),
                    List.of(
                            this.ctx.locales().get(player, "menus.claim.combine-with-another-claim-nearby"),
                            this.ctx.locales().get(player, "menus.claim.hint-c-merge")
                    ),
                    "merge", Material.ANVIL, "secondary", 16,
                    p -> openMerge(p, fresh));
        }

        if (owner) {
            builder.button("abandon",
                this.ctx.locales().get(player, "menus.claim.abandon-claim"),
                List.of(
                        this.ctx.locales().get(player, "menus.claim.remove-this-claim-and-refund"),
                        this.ctx.locales().get(player, "menus.claim.hint-c-del")
                ),
                "abandon", Material.BARRIER, "danger", 22,
                p -> openAbandonConfirm(p, fresh));
        }

        if (fresh.parentId() != null) {
            this.ctx.claims().claimById(fresh.parentId()).ifPresent(parent ->
                    builder.button("parent",
                            this.ctx.locales().get(player, "menus.claim.parent-claim"),
                            List.of(this.ctx.locales().get(player, "menus.claim.parent-name", Arg.of("name", this.ctx.claimLabel(parent)))),
                            "back", Material.ARROW, "back", 18,
                            p -> openClaimDetail(p, parent)));
        } else {
            builder.button("my-claims",
                    this.ctx.locales().get(player, "menus.claim.my-claims"),
                    List.of(this.ctx.locales().get(player, "menus.common.hint-c-list")),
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
        if (!this.ctx.claims().canOwn(player, fresh)) {
            denyOwnerOnly(player);
            return;
        }
        int remaining = this.ctx.claims().remainingBlocks(player.getUniqueId());
        ClaimBounds.Face facing = ScrollResizeSession.facingOf(player.getLocation(), fresh.bounds().is3d());

        Screen.Builder builder = Screen.builder("resize", "detail",
                        this.ctx.locales().get(player, "menus.resize-title", Arg.of("name", this.ctx.claimLabel(fresh))))
                .rows(3)
                .body(this.ctx.locales().get(player, "menus.claim.size-dims-facing-face-available",
                        Arg.of("dims", fresh.bounds().dimensionsLabel()),
                        Arg.of("face", facing.name()),
                        Arg.of("rem", remaining)))
                .button("grow-5",
                        this.ctx.locales().get(player, "menus.claim.expand-facing-5"),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.grow-face-side-by-5", Arg.of("face", facing.name())),
                                this.ctx.locales().get(player, "menus.claim.hint-c-grow-5")
                        ),
                        "resize", Material.LIME_WOOL, "primary", 10,
                        p -> resizeFacing(p, fresh, 5))
                .button("grow-10",
                        this.ctx.locales().get(player, "menus.claim.expand-facing-10"),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.grow-face-side-by-10", Arg.of("face", facing.name())),
                                this.ctx.locales().get(player, "menus.claim.hint-c-grow-10")
                        ),
                        "resize", Material.GREEN_WOOL, "primary", 11,
                        p -> resizeFacing(p, fresh, 10))
                .button("shrink-5",
                        this.ctx.locales().get(player, "menus.claim.shrink-facing-5"),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.shrink-face-side-by-5", Arg.of("face", facing.name())),
                                this.ctx.locales().get(player, "menus.claim.hint-c-grow-minus-5")
                        ),
                        "resize", Material.ORANGE_WOOL, "secondary", 12,
                        p -> resizeFacing(p, fresh, -5))
                .button("expand-all",
                        this.ctx.locales().get(player, "menus.claim.expand-all-sides-3"),
                        List.of(this.ctx.locales().get(player, "menus.claim.grow-n-s-e-and")),
                        "resize", Material.EMERALD_BLOCK, "tile", 13,
                        p -> resizeAll(p, fresh, 3));

        if (this.ctx.settings().tools().scrollResizeEnabled()) {
            builder.button("scroll-resize",
                    this.ctx.locales().get(player, "menus.claim.live-scroll-resize"),
                    List.of(
                            this.ctx.locales().get(player, "menus.claim.scroll-hotbar-to-stretch-facing"),
                            this.ctx.locales().get(player, "menus.claim.hint-c-scroll")
                    ),
                    "resize", Material.STICK, "primary", 15,
                    p -> {
                        p.closeInventory();
                        if (!this.ctx.claims().canOwn(p, fresh)) {
                            denyOwnerOnly(p);
                            return;
                        }
                        this.ctx.scrollResize().start(p, fresh);
                    });
        }

        if (fresh.bounds().contains(
                player.getLocation().getBlockX(),
                player.getLocation().getBlockY(),
                player.getLocation().getBlockZ())
                && fresh.bounds().world().equals(player.getWorld().getName())) {
            builder.button("set-spawn",
                    this.ctx.locales().get(player, "menus.claim.set-claim-spawn-here"),
                    List.of(this.ctx.locales().get(player, "menus.claim.update-tp-landing")),
                    "teleport", Material.RED_BED, "secondary", 16,
                    p -> {
                        if (!this.ctx.claims().canOwn(p, fresh)) {
                            denyOwnerOnly(p);
                            return;
                        }
                        Location l = p.getLocation();
                        this.ctx.claims().setSpawn(fresh.id(),
                                new ClaimSpawn(l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()));
                        this.ctx.locales().send(p, "teleport.spawn-set");
                        this.ctx.playSound(p, "trust-updated");
                        openResize(p, fresh);
                    });
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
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
                        this.ctx.locales().get(player, "menus.claim.subdivisions-name", Arg.of("name", this.ctx.claimLabel(fresh))))
                .rows(4)
                .body(this.ctx.locales().get(player, "menus.claim.total-subdivisions-count",
                        Arg.of("count", children.size())))
                .button("create-2d",
                        this.ctx.locales().get(player, "menus.claim.new-2d-subdivision"),
                        List.of(this.ctx.locales().get(player, "menus.claim.select-two-corners-with-your")),
                        "subdivisions", Material.OAK_FENCE, "primary", -1,
                        p -> {
                            p.closeInventory();
                            this.ctx.toolSession().setMode(p.getUniqueId(), ToolSession.Mode.SUBDIVIDE_2D, fresh.id());
                            this.ctx.locales().send(p, "tool.mode-subdivide-2d");
                        });

        if (this.ctx.settings().claims().allow3dSubdivisions()) {
            builder.button("create-3d",
                    this.ctx.locales().get(player, "menus.claim.new-3d-subdivision"),
                    List.of(this.ctx.locales().get(player, "menus.claim.select-two-3d-corners-includes")),
                    "subdivisions", Material.SCAFFOLDING, "primary", -1,
                    p -> {
                        p.closeInventory();
                        this.ctx.toolSession().setMode(p.getUniqueId(), ToolSession.Mode.SUBDIVIDE_3D, fresh.id());
                        this.ctx.locales().send(p, "tool.mode-subdivide-3d");
                    });
        }

        for (Claim child : children) {
            String kind = this.ctx.locales().raw(player, child.bounds().is3d() ? "menus.claim.sub-kind-3d" : "menus.claim.sub-kind-2d");
            builder.button("sub-" + child.id(),
                    this.ctx.locales().get(player, "menus.common.title-name", Arg.of("name", this.ctx.claimLabel(child))),
                    List.of(
                            this.ctx.locales().get(player, "menus.claim.kind-dims",
                                    Arg.of("kind", kind),
                                    Arg.of("dims", child.bounds().dimensionsLabel())),
                            this.ctx.locales().get(player, "menus.claim.click-to-manage")
                    ),
                    "subdivisions", child.bounds().is3d() ? Material.GLASS : Material.OAK_PLANKS, "tile", -1,
                    p -> openClaimDetail(p, child));
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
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
        if (!this.ctx.claims().canOwn(player, fresh)) {
            denyOwnerOnly(player);
            return;
        }
        List<Claim> candidates = this.ctx.claims().claimsOf(player.getUniqueId()).stream()
                .filter(other -> other.id() != fresh.id() && other.bounds().world().equals(fresh.bounds().world()))
                .sorted(Comparator.comparingInt(other -> fresh.bounds().horizontalDistanceTo(other.bounds())))
                .toList();

        Screen.Builder builder = Screen.builder("merge", "list",
                        this.ctx.locales().get(player, "menus.claim.merge-name", Arg.of("name", this.ctx.claimLabel(fresh))))
                .rows(4)
                .body(this.ctx.locales().get(player, "menus.claim.pick-another-claim-in-this",
                        Arg.of("name", this.ctx.claimLabel(fresh))));

        if (candidates.isEmpty()) {
            builder.info("no-candidates",
                    this.ctx.locales().get(player, "menus.claim.no-other-claims-in-this"),
                    List.of(this.ctx.locales().get(player, "menus.claim.create-another-claim-nearby-first")),
                    "merge", Material.BARRIER, "chip", 13);
        } else {
            for (Claim other : candidates) {
                ClaimBounds merged = fresh.bounds().mergeWith(other.bounds());
                long extraCost = Math.max(0L, merged.area() - fresh.bounds().area() - other.bounds().area());
                builder.button("merge-" + other.id(),
                        this.ctx.locales().get(player, "menus.claim.merge-candidate-name", Arg.of("name", this.ctx.claimLabel(other))),
                        List.of(
                                this.ctx.locales().get(player, "menus.claim.result-dims-area-blocks",
                                        Arg.of("dims", merged.dimensionsLabel()),
                                        Arg.of("area", merged.area())),
                                this.ctx.locales().get(player, "menus.claim.extra-cost-cost-blocks",
                                        Arg.of("cost", extraCost))
                        ),
                        "merge", Material.ANVIL, "tile", -1,
                        p -> confirmMerge(p, fresh, other, merged, extraCost));
            }
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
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
        if (!this.ctx.claims().canOwn(player, fresh)) {
            denyOwnerOnly(player);
            return;
        }
        String label = this.ctx.claimLabel(fresh);
        long refund = fresh.isSubdivision() || fresh.isAdminClaim()
                ? 0L
                : Math.round(fresh.bounds().area() * this.ctx.settings().blocks().abandonReturnRatio());
        Component title = this.ctx.locales().get(player, "menus.abandon-title", Arg.of("name", label));
        Component body = this.ctx.locales().get(player, "menus.claim.are-you-sure-you-want",
                Arg.of("name", label), Arg.of("refund", refund));

        this.ctx.screens().openConfirm(
                player,
                "abandon",
                title,
                body,
                this.ctx.locales().get(player, "menus.claim.yes-abandon"),
                this.ctx.locales().get(player, "menus.common.cancel"),
                p -> {
                    p.closeInventory();
                    if (!this.ctx.claims().canOwn(p, fresh)) {
                        denyOwnerOnly(p);
                        return;
                    }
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

    private void denyOwnerOnly(Player player) {
        this.ctx.locales().send(player, "general.owner-only");
        this.ctx.playSound(player, "action-denied");
    }

    private void confirmMerge(Player player, Claim primary, Claim secondary, ClaimBounds preview, long extraCost) {
        Component title = this.ctx.locales().get(player, "menus.claim.confirm-merge");
        Component body = this.ctx.locales().get(player, "menus.claim.merge-a-name-and-b",
                Arg.of("a_name", this.ctx.claimLabel(primary)),
                Arg.of("b_name", this.ctx.claimLabel(secondary)),
                Arg.of("dims", preview.dimensionsLabel()),
                Arg.of("cost", extraCost));
        this.ctx.screens().openConfirm(
                player,
                "merge-confirm",
                title,
                body,
                this.ctx.locales().get(player, "menus.claim.merge-claims"),
                this.ctx.locales().get(player, "menus.common.cancel"),
                p -> {
                    p.closeInventory();
                    if (!this.ctx.claims().canOwn(p, primary)) {
                        denyOwnerOnly(p);
                        return;
                    }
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
        if (!this.ctx.claims().canOwn(player, claim)) {
            denyOwnerOnly(player);
            return;
        }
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
