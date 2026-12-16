package me.cedricrev.mclaims.menu;

import java.util.List;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mseries.core.menu.Field;
import me.cedricrev.mseries.core.menu.Menu;
import me.cedricrev.mseries.core.text.Arg;
import me.cedricrev.mseries.core.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class SettingsMenus {

    private final MenuContext ctx;
    private final MenuController controller;

    public SettingsMenus(MenuContext ctx, MenuController controller) {
        this.ctx = ctx;
        this.controller = controller;
    }

    public void openSettings(Player player, Claim claim) {
        Claim fresh = this.ctx.claims().claimById(claim.id()).orElse(null);
        if (fresh == null) {
            this.controller.openHub(player);
            return;
        }
        Settings.FlagRules flagRules = this.ctx.settings().flags();
        boolean isAdmin = player.hasPermission(BypassRegistry.ADMIN_PERMISSION);
        String name = this.ctx.claimLabel(fresh);

        Component title = this.ctx.locales().get(player, "menus.settings-title", Arg.of("name", name));
        Screen.Builder builder = Screen.builder("settings", "list", title)
                .rows(4)
                .body(Text.parse("<gray>Configure name, messages, and protection flags for <white><name></white>.</gray>",
                        Arg.of("name", name)))
                .button("rename",
                        Text.parse("<gold>Rename Claim</gold>"),
                        List.of(
                                Text.parse("<gray>Current: <white><name></white></gray>", Arg.of("name", name)),
                                Text.parse("<dark_gray>/c name <name></dark_gray>")
                        ),
                        "settings", Material.NAME_TAG, "primary", -1,
                        p -> openRenameForm(p, fresh));

        if (isAdmin || flagRules.greetingEditable()) {
            String greeting = fresh.flags().greeting();
            builder.button("greeting",
                    Text.parse("<aqua>Greeting Message</aqua>"),
                    List.of(Text.parse(greeting == null || greeting.isBlank()
                            ? "<gray>Not set (shown on enter)</gray>"
                            : "<white><msg></white>", Arg.of("msg", greeting == null ? "" : greeting))),
                    "settings", Material.OAK_SIGN, "secondary", -1,
                    p -> openMessageForm(p, fresh, true));
        }

        if (isAdmin || flagRules.farewellEditable()) {
            String farewell = fresh.flags().farewell();
            builder.button("farewell",
                    Text.parse("<aqua>Farewell Message</aqua>"),
                    List.of(Text.parse(farewell == null || farewell.isBlank()
                            ? "<gray>Not set (shown on leave)</gray>"
                            : "<white><msg></white>", Arg.of("msg", farewell == null ? "" : farewell))),
                    "settings", Material.DARK_OAK_SIGN, "secondary", -1,
                    p -> openMessageForm(p, fresh, false));
        }

        for (ClaimFlag flag : ClaimFlag.values()) {
            if (!isAdmin && !flagRules.isEditable(flag)) {
                continue;
            }
            boolean current = fresh.flags().get(flag);
            builder.button("flag-" + flag.key(),
                    Text.parse(current ? "<green><label>: ON</green>" : "<red><label>: OFF</red>",
                            Arg.of("label", flagLabel(flag))),
                    List.of(Text.parse("<gray><desc></gray>", Arg.of("desc", flagDescription(flag)))),
                    "settings", current ? Material.LIME_DYE : Material.GRAY_DYE,
                    current ? "tab-selected" : "tile", -1,
                    p -> {
                        this.ctx.claims().setFlag(fresh.id(), flag, !current);
                        this.ctx.playSound(p, "trust-updated");
                        openSettings(p, fresh);
                    });
        }

        if (isAdmin && !fresh.isSubdivision()) {
            boolean adminClaim = fresh.isAdminClaim();
            builder.button("admin-convert",
                    Text.parse(adminClaim ? "<yellow>Convert to Basic Claim</yellow>" : "<red>Convert to Admin Claim</red>"),
                    List.of(Text.parse("<gray>Preserves claim ID, bounds, and trust</gray>")),
                    "settings", Material.COMMAND_BLOCK, "danger", -1,
                    p -> {
                        this.ctx.claims().transferClaim(fresh.id(), adminClaim ? p.getUniqueId() : null, p.getUniqueId());
                        this.ctx.playSound(p, "trust-updated");
                        openSettings(p, fresh);
                    });
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> this.controller.openClaimDetail(p, fresh));

        this.ctx.screens().openChained(player, builder::build);
    }

    private void openRenameForm(Player player, Claim claim) {
        int maxLen = this.ctx.settings().claims().maxNameLength();
        Menu form = Menu.form(Text.parse("<gold>Rename Claim</gold>"))
                .body(Text.parse("<gray>Enter a new name (leave empty to clear).</gray>"))
                .field(Field.text("name", Text.parse("<white>Claim Name</white>"))
                        .range(0, maxLen)
                        .initial(claim.customName().orElse("")))
                .submit(Text.parse("<green>Save</green>"), (p, response) -> {
                    String next = response.text("name").trim();
                    this.ctx.claims().setName(claim.id(), next.isEmpty() ? null : next);
                    this.ctx.locales().send(p, "claims.renamed",
                            Arg.of("name", next.isEmpty() ? "Claim #" + claim.id() : next));
                    this.ctx.playSound(p, "trust-updated");
                    openSettings(p, claim);
                })
                .cancel(Text.parse("<gray>Cancel</gray>"))
                .build();
        this.ctx.screens().openForm(player, form);
    }

    private void openMessageForm(Player player, Claim claim, boolean isGreeting) {
        int maxLen = this.ctx.settings().flags().maxGreetingLength();
        String existing = isGreeting ? claim.flags().greeting() : claim.flags().farewell();
        Menu form = Menu.form(Text.parse(isGreeting ? "<gold>Greeting Message</gold>" : "<gold>Farewell Message</gold>"))
                .body(Text.parse("<gray>Shown in ActionBar when players <dir> this claim. Leave empty to clear.</gray>",
                        Arg.of("dir", isGreeting ? "enter" : "leave")))
                .field(Field.text("message", Text.parse("<white>Message</white>"))
                        .range(0, maxLen)
                        .initial(existing == null ? "" : existing))
                .submit(Text.parse("<green>Save</green>"), (p, response) -> {
                    String text = response.text("message").trim();
                    if (isGreeting) {
                        this.ctx.claims().setGreeting(claim.id(), text.isEmpty() ? null : text);
                    } else {
                        this.ctx.claims().setFarewell(claim.id(), text.isEmpty() ? null : text);
                    }
                    this.ctx.locales().send(p, "settings.updated");
                    this.ctx.playSound(p, "trust-updated");
                    openSettings(p, claim);
                })
                .cancel(Text.parse("<gray>Cancel</gray>"))
                .build();
        this.ctx.screens().openForm(player, form);
    }

    private static String flagLabel(ClaimFlag flag) {
        return switch (flag) {
            case EXPLOSIONS -> "Explosions";
            case WITHER_EXPLOSIONS -> "Wither Explosions";
            case FIRE_SPREAD -> "Fire Spread";
            case MOB_GRIEFING -> "Mob Griefing";
            case PVP -> "PvP";
            case ALLOW_NEIGHBORS -> "Allow Neighbors";
            case BOUNDARY_ALERTS -> "Boundary Alerts";
        };
    }

    private static String flagDescription(ClaimFlag flag) {
        return switch (flag) {
            case EXPLOSIONS -> "Allow TNT and creeper block damage";
            case WITHER_EXPLOSIONS -> "Allow Wither block destruction";
            case FIRE_SPREAD -> "Allow fire to spread and burn blocks";
            case MOB_GRIEFING -> "Allow mobs to change or break blocks";
            case PVP -> "Allow player vs player combat";
            case ALLOW_NEIGHBORS -> "Allow other players to claim nearby";
            case BOUNDARY_ALERTS -> "Notify players blocked at claim borders";
        };
    }
}
