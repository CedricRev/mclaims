package me.cedricrev.mclaims.menu;

import java.util.List;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.StandingState;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mseries.core.text.Arg;
import me.cedricrev.mseries.core.text.Text;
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

        String flagSummary = "PvP: " + onOff(claim.flags().get(ClaimFlag.PVP))
                + " | Explosions: " + onOff(claim.flags().get(ClaimFlag.EXPLOSIONS))
                + " | Fire: " + onOff(claim.flags().get(ClaimFlag.FIRE_SPREAD));

        Screen.Builder builder = Screen.builder("visiting", "detail", title)
                .rows(3)
                .body(Text.parse("<gray>Owner:</gray> <white><owner></white> <dark_gray>-</dark_gray> <gray>Size:</gray> <white><dims></white>",
                        Arg.of("owner", owner), Arg.of("dims", claim.bounds().dimensionsLabel())))
                .body(trusted
                        ? Text.parse("<green>Your Access:</green> <white><tier></white>", Arg.of("tier", trustLabel))
                        : Text.parse("<red>No access in this claim</red>"))
                .info("claim-info",
                        Text.parse("<gold><name></gold>", Arg.of("name", name)),
                        List.of(
                                Text.parse("<gray>Owner:</gray> <white><owner></white>", Arg.of("owner", owner)),
                                Text.parse("<gray>Size:</gray> <white><dims></white>", Arg.of("dims", claim.bounds().dimensionsLabel())),
                                trusted
                                        ? Text.parse("<green>Trust:</green> <white><tier></white>", Arg.of("tier", trustLabel))
                                        : Text.parse("<red>Trust: None</red>"),
                                Text.parse("<gray><flags></gray>", Arg.of("flags", flagSummary))
                        ),
                        "my-claims", trusted ? Material.EMERALD : Material.SHIELD, "chip", 4);

        if (!trusted) {
            builder.button("trapped",
                    Text.parse("<red>I'm Stuck (Escape)</red>"),
                    List.of(
                            Text.parse("<gray>Teleport safely outside this claim</gray>"),
                            Text.parse("<dark_gray>/c stuck</dark_gray>")
                    ),
                    "trapped", Material.COMPASS, "danger", 10,
                    p -> {
                        p.closeInventory();
                        this.ctx.teleports().escapeTrapped(p);
                    });
        }

        builder.button("borders",
                Text.parse("<yellow>Highlight Borders</yellow>"),
                List.of(Text.parse("<gray>Show this claim's boundary</gray>")),
                "nearby", Material.GLOWSTONE_DUST, "primary", trusted ? 10 : 12,
                p -> {
                    p.closeInventory();
                    this.ctx.visualizer().showClaim(p, claim);
                    this.ctx.locales().send(p, "visual.shown");
                });

        builder.button("nearby",
                Text.parse("<yellow>Show Nearby Claims</yellow>"),
                List.of(Text.parse("<dark_gray>/c nearby</dark_gray>")),
                "nearby", Material.SPYGLASS, "tile", trusted ? 12 : 14,
                p -> {
                    p.closeInventory();
                    int count = this.ctx.visualizer().showNearby(p);
                    this.ctx.locales().send(p, count == 0 ? "visual.nearby-none" : "visual.nearby-shown",
                            Arg.of("count", count));
                });

        builder.button("my-claims",
                Text.parse("<aqua>My Claims</aqua>"),
                List.of(
                        Text.parse("<gray>View or teleport to your claims</gray>"),
                        Text.parse("<dark_gray>/c list</dark_gray>")
                ),
                "my-claims", Material.MAP, "tile", trusted ? 14 : 16,
                this.controller::openMyClaims);

        if (trusted) {
            builder.button("trapped",
                    Text.parse("<gold>I'm Stuck</gold>"),
                    List.of(
                            Text.parse("<gray>Teleport safely outside this claim</gray>"),
                            Text.parse("<dark_gray>/c stuck</dark_gray>")
                    ),
                    "trapped", Material.COMPASS, "secondary", 16,
                    p -> {
                        p.closeInventory();
                        this.ctx.teleports().escapeTrapped(p);
                    });
        }

        if (player.hasPermission(BypassRegistry.ADMIN_PERMISSION)) {
            builder.button("admin-manage",
                    Text.parse("<red>Admin Manage</red>"),
                    List.of(Text.parse("<gray>Open full claim controls</gray>")),
                    "settings", Material.COMMAND_BLOCK, "danger", 22,
                    p -> this.controller.openClaimDetail(p, claim));
        }

        this.ctx.screens().open(player, builder.build());
    }

    private static String onOff(boolean value) {
        return value ? "ON" : "OFF";
    }
}
