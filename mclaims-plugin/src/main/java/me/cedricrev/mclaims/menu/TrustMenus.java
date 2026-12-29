package me.cedricrev.mclaims.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mseries.core.menu.Field;
import me.cedricrev.mseries.core.menu.Menu;
import me.cedricrev.mseries.core.player.Resolution;
import me.cedricrev.mseries.core.text.Arg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class TrustMenus {

    private final MenuContext ctx;
    private final MenuController controller;

    public TrustMenus(MenuContext ctx, MenuController controller) {
        this.ctx = ctx;
        this.controller = controller;
    }

    public void openClaimTrust(Player player, Claim claim) {
        Claim fresh = this.ctx.claims().claimById(claim.id()).orElse(null);
        if (fresh == null) {
            this.controller.openHub(player);
            return;
        }
        String claimName = this.ctx.claimLabel(fresh);
        Component title = this.ctx.locales().get(player, "menus.trust-title", Arg.of("name", claimName));
        Map<String, TrustLevel> direct = fresh.directTrust();
        Map<String, TrustLevel> inherited = this.ctx.claims().inheritedTrustOf(fresh);

        Screen.Builder builder = Screen.builder("trust-list", "list", title)
                .rows(4)
                .body(this.ctx.locales().get(player, "menus.trust.direct-direct-inherited-inh",
                        Arg.of("direct", direct.size()), Arg.of("inh", inherited.size())))
                .button("add-player",
                        this.ctx.locales().get(player, "menus.trust.add-player"),
                        List.of(
                                this.ctx.locales().get(player, "menus.trust.pick-an-online-player-search"),
                                this.ctx.locales().get(player, "menus.common.hint-c-add")
                        ),
                        "trust", Material.EMERALD, "primary", -1,
                        p -> openAddPlayer(p, fresh));

        if (fresh.isSubdivision()) {
            boolean restricted = fresh.inheritNothing();
            builder.button("restrict-subclaim",
                    this.ctx.locales().get(player, restricted ? "menus.trust.inherit-off" : "menus.trust.inherit-on"),
                    List.of(this.ctx.locales().get(player, "menus.trust.toggle-whether-parent-claim-trust")),
                    "settings", restricted ? Material.REDSTONE_TORCH : Material.TORCH, "secondary", -1,
                    p -> {
                        if (!this.ctx.canManage(p, fresh)) {
                            this.ctx.locales().send(p, "general.not-owner");
                            return;
                        }
                        this.ctx.claims().setInheritNothing(fresh.id(), !restricted);
                        this.ctx.playSound(p, "trust-updated");
                        openClaimTrust(p, fresh);
                    });
        }

        for (Map.Entry<String, TrustLevel> entry : direct.entrySet()) {
            String targetKey = entry.getKey();
            TrustLevel level = entry.getValue();
            String display = formatTarget(player, targetKey);
            if (level.includes(TrustLevel.MANAGE) && !this.ctx.claims().canOwn(player, fresh)) {
                builder.info("direct-" + targetKey,
                        this.ctx.locales().get(player, "menus.trust.direct-entry",
                                Arg.of("name", display), Arg.of("level", this.ctx.trustLabel(player, level))),
                        List.of(this.ctx.locales().get(player, "menus.trust.manager-locked")),
                        "trust", Material.PLAYER_HEAD, "chip", -1);
                continue;
            }
            builder.button("direct-" + targetKey,
                    this.ctx.locales().get(player, "menus.trust.direct-entry",
                            Arg.of("name", display), Arg.of("level", this.ctx.trustLabel(player, level))),
                    List.of(this.ctx.locales().get(player, "menus.trust.click-to-change-or-remove")),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, fresh, targetKey, display, level));
        }

        for (Map.Entry<String, TrustLevel> entry : inherited.entrySet()) {
            String targetKey = entry.getKey();
            if (direct.containsKey(targetKey)) {
                continue;
            }
            TrustLevel level = entry.getValue();
            String display = formatTarget(player, targetKey);
            builder.info("inherited-" + targetKey,
                    this.ctx.locales().get(player, "menus.trust.inherited-entry",
                            Arg.of("name", display), Arg.of("level", this.ctx.trustLabel(player, level))),
                    List.of(this.ctx.locales().get(player, "menus.trust.inherited-from-parent-or-default")),
                    "trust", Material.PAPER, "chip", -1);
        }

        if (!direct.isEmpty() && this.ctx.claims().canOwn(player, fresh)) {
            builder.button("untrust-all",
                    this.ctx.locales().get(player, "menus.trust.remove-all-direct-trust"),
                    List.of(this.ctx.locales().get(player, "menus.trust.clear-everyone-directly-trusted-in")),
                    "abandon", Material.BARRIER, "danger", -1,
                    p -> confirmUntrustAll(p, fresh));
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> this.controller.openClaimDetail(p, fresh));

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openGlobalTrust(Player player) {
        Map<String, TrustLevel> global = this.ctx.claims().playerData(player.getUniqueId()).globalTrust();
        Screen.Builder builder = Screen.builder("default-trust", "list",
                        this.ctx.locales().get(player, "menus.trust.default-trust-all-claims"))
                .rows(4)
                .body(this.ctx.locales().get(player, "menus.trust.players-here-are-automatically-trusted"))
                .button("add-player",
                        this.ctx.locales().get(player, "menus.trust.add-player"),
                        List.of(this.ctx.locales().get(player, "menus.trust.pick-an-online-player-or")),
                        "trust", Material.EMERALD, "primary", -1,
                        p -> openAddPlayer(p, null));

        for (Map.Entry<String, TrustLevel> entry : global.entrySet()) {
            String targetKey = entry.getKey();
            TrustLevel level = entry.getValue();
            String display = formatTarget(player, targetKey);
            builder.button("global-" + targetKey,
                    this.ctx.locales().get(player, "menus.trust.direct-entry",
                            Arg.of("name", display), Arg.of("level", this.ctx.trustLabel(player, level))),
                    List.of(this.ctx.locales().get(player, "menus.trust.click-to-change-or-remove-default")),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, null, targetKey, display, level));
        }

        if (!global.isEmpty()) {
            builder.button("clear-global",
                    this.ctx.locales().get(player, "menus.trust.clear-all-default-trust"),
                    List.of(),
                    "abandon", Material.BARRIER, "danger", -1,
                    p -> {
                        this.ctx.claims().clearGlobalTrust(p.getUniqueId());
                        this.ctx.locales().send(p, "trust.revoked-all", Arg.of("claim", this.ctx.locales().raw(p, "menus.trust.default-scope")));
                        this.ctx.playSound(p, "trust-updated");
                        openGlobalTrust(p);
                    });
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                this.controller::openHub);

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openAddPlayer(Player player, Claim claim) {
        String scope = claim == null ? this.ctx.locales().raw(player, "menus.trust.default-scope") : this.ctx.claimLabel(claim);
        Screen.Builder builder = Screen.builder("add-player", "list",
                        this.ctx.locales().get(player, "menus.trust.add-player-scope", Arg.of("scope", scope)))
                .rows(4)
                .body(this.ctx.locales().get(player, "menus.trust.search-for-any-player-or"))
                .button("search-player",
                        this.ctx.locales().get(player, "menus.trust.search-player"),
                        List.of(this.ctx.locales().get(player, "menus.trust.type-a-player-name-to")),
                        "nearby", Material.COMPASS, "primary", -1,
                        p -> openSearchForm(p, claim))
                .button("trust-public",
                        this.ctx.locales().get(player, "menus.trust.public-everyone"),
                        List.of(this.ctx.locales().get(player, "menus.trust.set-access-for-all-players")),
                        "trust", Material.GLOBE_BANNER_PATTERN, "secondary", -1,
                        p -> openTierPicker(p, claim, "public", publicLabel(p), currentLevel(p, claim, "public")));

        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.removeIf(other -> other.getUniqueId().equals(player.getUniqueId()));
        online.sort(Comparator.comparing(p -> this.ctx.displayName(p.getUniqueId()).toLowerCase(Locale.ROOT)));

        for (Player other : online) {
            String name = this.ctx.displayName(other.getUniqueId());
            String key = other.getUniqueId().toString().toLowerCase(Locale.ROOT);
            TrustLevel current = currentLevel(player, claim, key);
            builder.button("online-" + key,
                    this.ctx.locales().get(player, "menus.trust.player-name-line", Arg.of("name", name)),
                    List.of(current == TrustLevel.NONE
                            ? this.ctx.locales().get(player, "menus.trust.click-to-pick-a-trust")
                            : this.ctx.locales().get(player, "menus.trust.current-level",
                                    Arg.of("level", this.ctx.trustLabel(player, current)))),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, claim, key, name, current));
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> {
                    if (claim == null) {
                        openGlobalTrust(p);
                    } else {
                        openClaimTrust(p, claim);
                    }
                });

        this.ctx.screens().openChained(player, builder::build);
    }

    private void openSearchForm(Player player, Claim claim) {
        Menu form = Menu.form(this.ctx.locales().get(player, "menus.trust.search-form-title"))
                .body(this.ctx.locales().get(player, "menus.trust.enter-a-player-name-or"))
                .field(Field.text("query", this.ctx.locales().get(player, "menus.trust.player-name"))
                        .range(1, 32)
                        .placeholder(this.ctx.locales().get(player, "menus.trust.type-a-name")))
                .submit(this.ctx.locales().get(player, "menus.trust.search"), (p, response) -> handleSearch(p, claim, response.text("query")))
                .cancel(this.ctx.locales().get(player, "menus.common.cancel"))
                .build();
        this.ctx.screens().openForm(player, form);
    }

    private void handleSearch(Player player, Claim claim, String query) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        if (needle.equals("public") || needle.equals("everyone") || needle.equals("*")) {
            openTierPicker(player, claim, "public", publicLabel(player), currentLevel(player, claim, "public"));
            return;
        }
        List<Player> partialOnline = new ArrayList<>();
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(player.getUniqueId())) {
                continue;
            }
            String display = this.ctx.displayName(other.getUniqueId());
            if (display.toLowerCase(Locale.ROOT).contains(needle)
                    || other.getName().toLowerCase(Locale.ROOT).contains(needle)) {
                partialOnline.add(other);
            }
        }
        if (partialOnline.size() == 1) {
            Player found = partialOnline.get(0);
            String key = found.getUniqueId().toString().toLowerCase(Locale.ROOT);
            String name = this.ctx.displayName(found.getUniqueId());
            openTierPicker(player, claim, key, name, currentLevel(player, claim, key));
            return;
        }
        if (partialOnline.size() > 1) {
            openSearchMatches(player, claim, query, partialOnline);
            return;
        }
        this.ctx.nameResolver().resolve(query).thenAccept(resolution -> {
            if (resolution.isFound()) {
                String key = resolution.uuid().toString().toLowerCase(Locale.ROOT);
                String name = this.ctx.displayName(resolution.uuid());
                openTierPicker(player, claim, key, name, currentLevel(player, claim, key));
            } else if (resolution.status() == Resolution.Status.AMBIGUOUS) {
                this.ctx.locales().send(player, "trust.search-ambiguous",
                        Arg.of("matches", String.join(", ", resolution.candidates())));
            } else {
                this.ctx.locales().send(player, "trust.player-not-found", Arg.of("target", query));
            }
        });
    }

    private void openSearchMatches(Player player, Claim claim, String query, List<Player> matches) {
        Screen.Builder builder = Screen.builder("search-results", "list",
                        this.ctx.locales().get(player, "menus.trust.results-q", Arg.of("q", query)))
                .rows(3)
                .body(this.ctx.locales().get(player, "menus.trust.found-count-matching-online-players", Arg.of("count", matches.size())));

        for (Player match : matches) {
            String key = match.getUniqueId().toString().toLowerCase(Locale.ROOT);
            String name = this.ctx.displayName(match.getUniqueId());
            builder.button("match-" + key,
                    this.ctx.locales().get(player, "menus.trust.player-name-line", Arg.of("name", name)),
                    List.of(this.ctx.locales().get(player, "menus.trust.click-to-set-trust-level")),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, claim, key, name, currentLevel(p, claim, key)));
        }

        builder.button("back",
                this.ctx.locales().get(player, "menus.common.back"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> openAddPlayer(p, claim));

        this.ctx.screens().openChained(player, builder::build);
    }

    private void openTierPicker(Player player, Claim claim, String targetKey, String displayName, TrustLevel current) {
        if (claim != null && !this.ctx.claims().canChangeTrust(player, claim, targetKey, TrustLevel.BUILD)) {
            this.ctx.locales().send(player, "trust.manager-limit");
            this.ctx.playSound(player, "action-denied");
            return;
        }
        Screen.Builder builder = Screen.builder("trust-tier", "detail",
                        this.ctx.locales().get(player, "menus.trust.trust-name", Arg.of("name", displayName)))
                .rows(3)
                .body(this.ctx.locales().get(player, "menus.trust.current-level-level",
                        Arg.of("level", this.ctx.trustLabel(player, current))))
                .button("tier-build",
                        this.ctx.locales().get(player, "menus.trust.builder"),
                        List.of(this.ctx.locales().get(player, "menus.trust.build-break-containers-doors-switches")),
                        "trust", Material.IRON_PICKAXE, current == TrustLevel.BUILD ? "tab-selected" : "primary", 10,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.BUILD))
                .button("tier-container",
                        this.ctx.locales().get(player, "menus.trust.container"),
                        List.of(this.ctx.locales().get(player, "menus.trust.chests-furnaces-signs-animals-doors")),
                        "trust", Material.CHEST, current == TrustLevel.CONTAINER ? "tab-selected" : "tile", 11,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.CONTAINER))
                .button("tier-access",
                        this.ctx.locales().get(player, "menus.trust.visitor"),
                        List.of(this.ctx.locales().get(player, "menus.trust.doors-buttons-switches-beds-boats")),
                        "trust", Material.OAK_DOOR, current == TrustLevel.ACCESS ? "tab-selected" : "tile", 12,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.ACCESS))
                .button("tier-neighbor",
                        this.ctx.locales().get(player, "menus.trust.neighbor"),
                        List.of(this.ctx.locales().get(player, "menus.trust.allow-claiming-right-next-to")),
                        "subdivisions", Material.OAK_FENCE_GATE, current == TrustLevel.NEIGHBOR ? "tab-selected" : "secondary", 14,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.NEIGHBOR))
                .button("tier-none",
                        this.ctx.locales().get(player, "menus.trust.remove-trust"),
                        List.of(this.ctx.locales().get(player, "menus.trust.revoke-all-direct-access")),
                        "abandon", Material.BARRIER, "danger", 16,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.NONE))
                .button("back",
                        this.ctx.locales().get(player, "menus.common.back"),
                        List.of(),
                        "back", Material.ARROW, "back", 22,
                        p -> {
                            if (claim == null) {
                                openGlobalTrust(p);
                            } else {
                                openClaimTrust(p, claim);
                            }
                        });

        if (claim == null || this.ctx.claims().canOwn(player, claim)) {
            builder.button("tier-manage",
                    this.ctx.locales().get(player, "menus.trust.manager"),
                    List.of(this.ctx.locales().get(player, "menus.trust.builder-manage-trust-and-subdivisions")),
                    "trust", Material.GOLDEN_HELMET, current == TrustLevel.MANAGE ? "tab-selected" : "tile", 13,
                    p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.MANAGE));
        }

        this.ctx.screens().openChained(player, builder::build);
    }

    private void applyTrust(Player player, Claim claim, String targetKey, String displayName, TrustLevel level) {
        if (claim != null && !this.ctx.claims().canChangeTrust(player, claim, targetKey, level)) {
            this.ctx.locales().send(player, "trust.manager-limit");
            this.ctx.playSound(player, "action-denied");
            return;
        }
        String scope = claim == null ? this.ctx.locales().raw(player, "menus.trust.default-scope") : this.ctx.claimLabel(claim);
        if (claim == null) {
            this.ctx.claims().setGlobalTrust(player.getUniqueId(), targetKey, level);
        } else {
            this.ctx.claims().setTrust(claim.id(), targetKey, level, player.getUniqueId());
        }
        if (level == TrustLevel.NONE) {
            this.ctx.locales().send(player, "trust.revoked",
                    Arg.of("target", displayName), Arg.of("claim", scope));
        } else {
            this.ctx.locales().send(player, "trust.granted",
                    Arg.of("level", this.ctx.trustLabel(player, level)),
                    Arg.of("target", displayName),
                    Arg.of("claim", scope));
        }
        this.ctx.playSound(player, "trust-updated");
        if (claim == null) {
            openGlobalTrust(player);
        } else {
            openClaimTrust(player, claim);
        }
    }

    private void confirmUntrustAll(Player player, Claim claim) {
        String name = this.ctx.claimLabel(claim);
        this.ctx.screens().openConfirm(
                player,
                "untrust-all",
                this.ctx.locales().get(player, "menus.trust.remove-all-trust"),
                this.ctx.locales().get(player, "menus.trust.clear-all-directly-trusted-players", Arg.of("name", name)),
                this.ctx.locales().get(player, "menus.trust.yes-clear-all"),
                this.ctx.locales().get(player, "menus.common.cancel"),
                p -> {
                    if (!this.ctx.claims().canOwn(p, claim)) {
                        this.ctx.locales().send(p, "trust.manager-limit");
                        return;
                    }
                    this.ctx.claims().clearTrust(claim.id());
                    this.ctx.locales().send(p, "trust.revoked-all", Arg.of("claim", name));
                    this.ctx.playSound(p, "trust-updated");
                    openClaimTrust(p, claim);
                },
                p -> openClaimTrust(p, claim)
        );
    }

    private TrustLevel currentLevel(Player owner, Claim claim, String key) {
        if (claim == null) {
            return this.ctx.claims().playerData(owner.getUniqueId()).globalTrust()
                    .getOrDefault(key, TrustLevel.NONE);
        }
        return claim.directTrustFor(key);
    }

    private String publicLabel(Player viewer) {
        return this.ctx.locales().raw(viewer, "menus.trust.public-label");
    }

    private String formatTarget(Player viewer, String targetKey) {
        if ("public".equalsIgnoreCase(targetKey)) {
            return publicLabel(viewer);
        }
        try {
            return this.ctx.displayName(UUID.fromString(targetKey));
        } catch (IllegalArgumentException e) {
            return targetKey;
        }
    }
}
