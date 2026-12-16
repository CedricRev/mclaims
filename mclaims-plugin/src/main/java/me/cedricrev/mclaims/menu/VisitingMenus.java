package me.cedricrev.mclaims.menu;

import java.util.List;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.StandingState;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mseries.core.text.Arg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class VisitingMenus {

    private final MenuContext ctx;
    private final MenuController controller;

    public VisitingMenus(MenuContext ctx, MenuController controller) {
        this.ctx = ctx;
        this.controller = controller;
    }

    public void openVisiting(Player player, Claim claim, StandingState state) {
        String owner = this.ctx.ownerName(claim);
        String name = this.ctx.claimLabel(claim);
        TrustLevel trust = state == null
                ? this.ctx.claims().effectiveTrust(player.getUniqueId(), claim)
                : state.trustLevel();
        boolean trusted = trust != TrustLevel.NONE;
        String trustLabel = this.ctx.trustLabel(player, trust);

        Component title = this.ctx.locales().get(player, "menus.visiting-title",
                Arg.of("owner", owner), Arg.of("name", name));

        String flagSummary = this.ctx.locales().raw(player, "menus.visiting.flag-summary")
                .replace("<pvp>", onOff(player, claim.flags().get(ClaimFlag.PVP)))
                .replace("<explosions>", onOff(player, claim.flags().get(ClaimFlag.EXPLOSIONS)))
                .replace("<fire>", onOff(player, claim.flags().get(ClaimFlag.FIRE_SPREAD)));

        Screen.Builder builder = Screen.builder("visiting", "detail", title)
                .rows(3)
                .body(this.ctx.locales().get(player, "menus.visiting.owner-owner-size-dims",
                        Arg.of("owner", owner), Arg.of("dims", claim.bounds().dimensionsLabel())))
                .body(trusted
                        ? this.ctx.locales().get(player, "menus.visiting.your-access-tier", Arg.of("tier", trustLabel))
                        : this.ctx.locales().get(player, "menus.visiting.no-access-in-this-claim"))
                .info("claim-info",
                        this.ctx.locales().get(player, "menus.common.title-name", Arg.of("name", name)),
                        List.of(
                                this.ctx.locales().get(player, "menus.visiting.owner-owner", Arg.of("owner", owner)),
                                this.ctx.locales().get(player, "menus.visiting.size-dims", Arg.of("dims", claim.bounds().dimensionsLabel())),
                                trusted
                                        ? this.ctx.locales().get(player, "menus.visiting.trust-tier", Arg.of("tier", trustLabel))
                                        : this.ctx.locales().get(player, "menus.visiting.trust-none"),
                                this.ctx.locales().get(player, "menus.visiting.flags", Arg.of("flags", flagSummary))
                        ),
                        "my-claims", trusted ? Material.EMERALD : Material.SHIELD, "chip", 4);

        if (!trusted) {
            builder.button("trapped",
                    this.ctx.locales().get(player, "menus.visiting.stuck-escape"),
                    List.of(
                            this.ctx.locales().get(player, "menus.visiting.teleport-safely-outside-this-claim"),
                            this.ctx.locales().get(player, "menus.visiting.hint-c-stuck")
                    ),
                    "trapped", Material.COMPASS, "danger", 10,
                    p -> {
                        p.closeInventory();
                        this.ctx.teleports().escapeTrapped(p);
                    });
        }

        builder.button("borders",
                this.ctx.locales().get(player, "menus.common.highlight-borders"),
                List.of(this.ctx.locales().get(player, "menus.common.show-claim-boundary")),
                "nearby", Material.GLOWSTONE_DUST, "primary", trusted ? 10 : 12,
                p -> {
                    p.closeInventory();
                    this.ctx.visualizer().showClaim(p, claim);
                    this.ctx.locales().send(p, "visual.shown");
                });

        builder.button("nearby",
                this.ctx.locales().get(player, "menus.common.show-nearby-claims"),
                List.of(this.ctx.locales().get(player, "menus.common.hint-c-nearby")),
                "nearby", Material.SPYGLASS, "tile", trusted ? 12 : 14,
                p -> {
                    p.closeInventory();
                    int count = this.ctx.visualizer().showNearby(p);
                    this.ctx.locales().send(p, count == 0 ? "visual.nearby-none" : "visual.nearby-shown",
                            Arg.of("count", count));
                });

        builder.button("my-claims",
                this.ctx.locales().get(player, "menus.visiting.my-claims"),
                List.of(
                        this.ctx.locales().get(player, "menus.visiting.view-or-teleport-to-your"),
                        this.ctx.locales().get(player, "menus.common.hint-c-list")
                ),
                "my-claims", Material.MAP, "tile", trusted ? 14 : 16,
                this.controller::openMyClaims);

        if (trusted) {
            builder.button("trapped",
                    this.ctx.locales().get(player, "menus.visiting.stuck"),
                    List.of(
                            this.ctx.locales().get(player, "menus.visiting.teleport-safely-outside-this-claim"),
                            this.ctx.locales().get(player, "menus.visiting.hint-c-stuck")
                    ),
                    "trapped", Material.COMPASS, "secondary", 16,
                    p -> {
                        p.closeInventory();
                        this.ctx.teleports().escapeTrapped(p);
                    });
        }

        if (player.hasPermission(BypassRegistry.ADMIN_PERMISSION)) {
            builder.button("admin-manage",
                    this.ctx.locales().get(player, "menus.visiting.admin-manage"),
                    List.of(this.ctx.locales().get(player, "menus.visiting.open-full-claim-controls")),
                    "settings", Material.COMMAND_BLOCK, "danger", 22,
                    p -> this.controller.openClaimDetail(p, claim));
        }

        this.ctx.screens().open(player, builder.build());
    }

    private String onOff(Player player, boolean value) {
        return this.ctx.locales().raw(player, value ? "menus.visiting.state-on" : "menus.visiting.state-off");
    }
}
