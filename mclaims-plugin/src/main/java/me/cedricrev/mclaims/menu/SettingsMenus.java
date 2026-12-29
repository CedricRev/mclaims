package me.cedricrev.mclaims.menu;

import java.util.List;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.BypassRegistry;
import me.cedricrev.mseries.core.menu.Field;
import me.cedricrev.mseries.core.menu.Menu;
import me.cedricrev.mseries.core.text.Arg;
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
                .body(this.ctx.locales().get(player, "menus.settings.configure-name-messages-and-protection",
                        Arg.of("name", name)));

        if (this.ctx.claims().canOwn(player, fresh)) {
            builder.button("rename",
                            this.ctx.locales().get(player, "menus.settings.rename-claim"),
                            List.of(
                                    this.ctx.locales().get(player, "menus.settings.current-name", Arg.of("name", name)),
                                    this.ctx.locales().get(player, "menus.settings.hint-c-name-name")
                            ),
                            "settings", Material.NAME_TAG, "primary", -1,
                            p -> openRenameForm(p, fresh));
        }

        if (isAdmin || flagRules.greetingEditable()) {
            String greeting = fresh.flags().greeting();
            builder.button("greeting",
                    this.ctx.locales().get(player, "menus.settings.greeting-message"),
                    List.of(this.ctx.locales().get(player, greeting == null || greeting.isBlank()
                            ? "menus.settings.greeting-unset"
                            : "menus.settings.message-value", Arg.of("msg", greeting == null ? "" : greeting))),
                    "settings", Material.OAK_SIGN, "secondary", -1,
                    p -> openMessageForm(p, fresh, true));
        }

        if (isAdmin || flagRules.farewellEditable()) {
            String farewell = fresh.flags().farewell();
            builder.button("farewell",
                    this.ctx.locales().get(player, "menus.settings.farewell-message"),
                    List.of(this.ctx.locales().get(player, farewell == null || farewell.isBlank()
                            ? "menus.settings.farewell-unset"
                            : "menus.settings.message-value", Arg.of("msg", farewell == null ? "" : farewell))),
                    "settings", Material.DARK_OAK_SIGN, "secondary", -1,
                    p -> openMessageForm(p, fresh, false));
        }

        for (ClaimFlag flag : ClaimFlag.values()) {
            if (!isAdmin && !flagRules.isEditable(flag)) {
                continue;
            }
            boolean current = fresh.flags().get(flag);
            builder.button("flag-" + flag.key(),
                    this.ctx.locales().get(player, current ? "menus.settings.flag-on" : "menus.settings.flag-off",
                            Arg.of("label", flagLabel(player, flag))),
                    List.of(this.ctx.locales().get(player, "menus.settings.desc", Arg.of("desc", flagDescription(player, flag)))),
                    "settings", current ? Material.LIME_DYE : Material.GRAY_DYE,
                    current ? "tab-selected" : "tile", -1,
                    p -> {
                        if (!this.ctx.canManage(p, fresh)) {
                            this.ctx.locales().send(p, "general.not-owner");
                            return;
                        }
                        this.ctx.claims().setFlag(fresh.id(), flag, !current);
                        this.ctx.playSound(p, "trust-updated");
                        openSettings(p, fresh);
                    });
        }

        if (isAdmin && !fresh.isSubdivision()) {
            boolean adminClaim = fresh.isAdminClaim();
            builder.button("admin-convert",
                    this.ctx.locales().get(player, adminClaim ? "menus.settings.convert-to-basic" : "menus.settings.convert-to-admin"),
                    List.of(this.ctx.locales().get(player, "menus.settings.preserves-claim-id-bounds-and")),
                    "settings", Material.COMMAND_BLOCK, "danger", -1,
                    p -> {
                        if (!p.hasPermission(BypassRegistry.ADMIN_PERMISSION)) {
                            this.ctx.locales().send(p, "general.owner-only");
                            return;
                        }
                        this.ctx.claims().transferClaim(fresh.id(), adminClaim ? p.getUniqueId() : null, p.getUniqueId());
                        this.ctx.playSound(p, "trust-updated");
                        openSettings(p, fresh);
                    });
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> this.controller.openClaimDetail(p, fresh));

        this.ctx.screens().openChained(player, builder::build);
    }

    private void openRenameForm(Player player, Claim claim) {
        int maxLen = this.ctx.settings().claims().maxNameLength();
        Menu form = Menu.form(this.ctx.locales().get(player, "menus.settings.rename-claim"))
                .body(this.ctx.locales().get(player, "menus.settings.enter-a-new-name-leave"))
                .field(Field.text("name", this.ctx.locales().get(player, "menus.settings.claim-name"))
                        .range(0, maxLen)
                        .initial(claim.customName().orElse("")))
                .submit(this.ctx.locales().get(player, "menus.settings.save"), (p, response) -> {
                    if (!this.ctx.claims().canOwn(p, claim)) {
                        this.ctx.locales().send(p, "general.owner-only");
                        return;
                    }
                    String next = response.text("name").trim();
                    this.ctx.claims().setName(claim.id(), next.isEmpty() ? null : next);
                    this.ctx.locales().send(p, "claims.renamed",
                            Arg.of("name", next.isEmpty() ? "Claim #" + claim.id() : next));
                    this.ctx.playSound(p, "trust-updated");
                    openSettings(p, claim);
                })
                .cancel(this.ctx.locales().get(player, "menus.common.cancel"))
                .build();
        this.ctx.screens().openForm(player, form);
    }

    private void openMessageForm(Player player, Claim claim, boolean isGreeting) {
        int maxLen = this.ctx.settings().flags().maxGreetingLength();
        String existing = isGreeting ? claim.flags().greeting() : claim.flags().farewell();
        Menu form = Menu.form(this.ctx.locales().get(player, isGreeting ? "menus.settings.greeting-form-title" : "menus.settings.farewell-form-title"))
                .body(this.ctx.locales().get(player, "menus.settings.shown-in-actionbar-when-players",
                        Arg.of("dir", isGreeting ? "enter" : "leave")))
                .field(Field.text("message", this.ctx.locales().get(player, "menus.settings.message"))
                        .range(0, maxLen)
                        .initial(existing == null ? "" : existing))
                .submit(this.ctx.locales().get(player, "menus.settings.save"), (p, response) -> {
                    if (!this.ctx.canManage(p, claim)) {
                        this.ctx.locales().send(p, "general.not-owner");
                        return;
                    }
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
                .cancel(this.ctx.locales().get(player, "menus.common.cancel"))
                .build();
        this.ctx.screens().openForm(player, form);
    }

    private String flagLabel(Player player, ClaimFlag flag) {
        return this.ctx.locales().raw(player, "menus.settings.flag-" + flag.key());
    }

    private String flagDescription(Player player, ClaimFlag flag) {
        return this.ctx.locales().raw(player, "menus.settings.flag-" + flag.key() + "-desc");
    }
}
