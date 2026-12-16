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
import me.cedricrev.mseries.core.text.Text;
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
                .body(Text.parse("<gray>Direct:</gray> <white><direct></white> <dark_gray>-</dark_gray> <gray>Inherited:</gray> <white><inh></white>",
                        Arg.of("direct", direct.size()), Arg.of("inh", inherited.size())))
                .button("add-player",
                        Text.parse("<green>+ Add Player</green>"),
                        List.of(
                                Text.parse("<gray>Pick an online player, search, or trust everyone</gray>"),
                                Text.parse("<dark_gray>/c add</dark_gray>")
                        ),
                        "trust", Material.EMERALD, "primary", -1,
                        p -> openAddPlayer(p, fresh));

        if (fresh.isSubdivision()) {
            boolean restricted = fresh.inheritNothing();
            builder.button("restrict-subclaim",
                    Text.parse(restricted ? "<yellow>Inherit Parent Trust: OFF</yellow>" : "<green>Inherit Parent Trust: ON</green>"),
                    List.of(Text.parse("<gray>Toggle whether parent claim trust applies here</gray>")),
                    "settings", restricted ? Material.REDSTONE_TORCH : Material.TORCH, "secondary", -1,
                    p -> {
                        this.ctx.claims().setInheritNothing(fresh.id(), !restricted);
                        this.ctx.playSound(p, "trust-updated");
                        openClaimTrust(p, fresh);
                    });
        }

        for (Map.Entry<String, TrustLevel> entry : direct.entrySet()) {
            String targetKey = entry.getKey();
            TrustLevel level = entry.getValue();
            String display = formatTarget(targetKey);
            builder.button("direct-" + targetKey,
                    Text.parse("<white><name></white> <gray>(<level>)</gray>",
                            Arg.of("name", display), Arg.of("level", this.ctx.trustLabel(player, level))),
                    List.of(Text.parse("<yellow>Click to change or remove trust</yellow>")),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, fresh, targetKey, display, level));
        }

        for (Map.Entry<String, TrustLevel> entry : inherited.entrySet()) {
            String targetKey = entry.getKey();
            if (direct.containsKey(targetKey)) {
                continue;
            }
            TrustLevel level = entry.getValue();
            String display = formatTarget(targetKey);
            builder.info("inherited-" + targetKey,
                    Text.parse("<gray><name> (<level>)</gray>",
                            Arg.of("name", display), Arg.of("level", this.ctx.trustLabel(player, level))),
                    List.of(Text.parse("<dark_gray>Inherited from parent or Default Trust</dark_gray>")),
                    "trust", Material.PAPER, "chip", -1);
        }

        if (!direct.isEmpty()) {
            builder.button("untrust-all",
                    Text.parse("<red>Remove All Direct Trust</red>"),
                    List.of(Text.parse("<gray>Clear everyone directly trusted in this claim</gray>")),
                    "abandon", Material.BARRIER, "danger", -1,
                    p -> confirmUntrustAll(p, fresh));
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> this.controller.openClaimDetail(p, fresh));

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openGlobalTrust(Player player) {
        Map<String, TrustLevel> global = this.ctx.claims().playerData(player.getUniqueId()).globalTrust();
        Screen.Builder builder = Screen.builder("default-trust", "list",
                        Text.parse("<gold>Default Trust (All Claims)</gold>"))
                .rows(4)
                .body(Text.parse("<gray>Players here are automatically trusted in all of your claims.</gray>"))
                .button("add-player",
                        Text.parse("<green>+ Add Player</green>"),
                        List.of(Text.parse("<gray>Pick an online player or search by name</gray>")),
                        "trust", Material.EMERALD, "primary", -1,
                        p -> openAddPlayer(p, null));

        for (Map.Entry<String, TrustLevel> entry : global.entrySet()) {
            String targetKey = entry.getKey();
            TrustLevel level = entry.getValue();
            String display = formatTarget(targetKey);
            builder.button("global-" + targetKey,
                    Text.parse("<white><name></white> <gray>(<level>)</gray>",
                            Arg.of("name", display), Arg.of("level", this.ctx.trustLabel(player, level))),
                    List.of(Text.parse("<yellow>Click to change or remove</yellow>")),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, null, targetKey, display, level));
        }

        if (!global.isEmpty()) {
            builder.button("clear-global",
                    Text.parse("<red>Clear All Default Trust</red>"),
                    List.of(),
                    "abandon", Material.BARRIER, "danger", -1,
                    p -> {
                        this.ctx.claims().clearGlobalTrust(p.getUniqueId());
                        this.ctx.locales().send(p, "trust.revoked-all", Arg.of("claim", "Default Trust"));
                        this.ctx.playSound(p, "trust-updated");
                        openGlobalTrust(p);
                    });
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                this.controller::openHub);

        this.ctx.screens().openChained(player, builder::build);
    }

    public void openAddPlayer(Player player, Claim claim) {
        String scope = claim == null ? "Default Trust" : this.ctx.claimLabel(claim);
        Screen.Builder builder = Screen.builder("add-player", "list",
                        Text.parse("<gold>Add Player: <scope></gold>", Arg.of("scope", scope)))
                .rows(4)
                .body(Text.parse("<gray>Search for any player or pick someone online below.</gray>"))
                .button("search-player",
                        Text.parse("<aqua>Search Player</aqua>"),
                        List.of(Text.parse("<gray>Type a player name to find online or offline players</gray>")),
                        "nearby", Material.COMPASS, "primary", -1,
                        p -> openSearchForm(p, claim))
                .button("trust-public",
                        Text.parse("<yellow>Public (Everyone)</yellow>"),
                        List.of(Text.parse("<gray>Set access for all players on the server</gray>")),
                        "trust", Material.GLOBE_BANNER_PATTERN, "secondary", -1,
                        p -> openTierPicker(p, claim, "public", "Public", currentLevel(p, claim, "public")));

        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.removeIf(other -> other.getUniqueId().equals(player.getUniqueId()));
        online.sort(Comparator.comparing(p -> this.ctx.displayName(p.getUniqueId()).toLowerCase(Locale.ROOT)));

        for (Player other : online) {
            String name = this.ctx.displayName(other.getUniqueId());
            String key = other.getUniqueId().toString().toLowerCase(Locale.ROOT);
            TrustLevel current = currentLevel(player, claim, key);
            builder.button("online-" + key,
                    Text.parse("<white><name></white>", Arg.of("name", name)),
                    List.of(current == TrustLevel.NONE
                            ? Text.parse("<gray>Click to pick a trust level</gray>")
                            : Text.parse("<green>Current: <level></green>",
                                    Arg.of("level", this.ctx.trustLabel(player, current)))),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, claim, key, name, current));
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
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
        Menu form = Menu.form(Text.parse("<gold>Search Player</gold>"))
                .body(Text.parse("<gray>Enter a player name (or part of a name) to search.</gray>"))
                .field(Field.text("query", Text.parse("<white>Player Name</white>"))
                        .range(1, 32)
                        .placeholder(Text.parse("<gray>Type a name...</gray>")))
                .submit(Text.parse("<green>Search</green>"), (p, response) -> handleSearch(p, claim, response.text("query")))
                .cancel(Text.parse("<gray>Cancel</gray>"))
                .build();
        this.ctx.screens().openForm(player, form);
    }

    private void handleSearch(Player player, Claim claim, String query) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        if (needle.equals("public") || needle.equals("everyone") || needle.equals("*")) {
            openTierPicker(player, claim, "public", "Public", currentLevel(player, claim, "public"));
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
                        Text.parse("<gold>Results: <q></gold>", Arg.of("q", query)))
                .rows(3)
                .body(Text.parse("<gray>Found <count> matching online players.</gray>", Arg.of("count", matches.size())));

        for (Player match : matches) {
            String key = match.getUniqueId().toString().toLowerCase(Locale.ROOT);
            String name = this.ctx.displayName(match.getUniqueId());
            builder.button("match-" + key,
                    Text.parse("<white><name></white>", Arg.of("name", name)),
                    List.of(Text.parse("<yellow>Click to set trust level</yellow>")),
                    "trust", Material.PLAYER_HEAD, "tile", -1,
                    p -> openTierPicker(p, claim, key, name, currentLevel(p, claim, key)));
        }

        builder.button("back",
                Text.parse("<gray>Back</gray>"),
                List.of(),
                "back", Material.ARROW, "back", -1,
                p -> openAddPlayer(p, claim));

        this.ctx.screens().openChained(player, builder::build);
    }

    private void openTierPicker(Player player, Claim claim, String targetKey, String displayName, TrustLevel current) {
        Screen.Builder builder = Screen.builder("trust-tier", "detail",
                        Text.parse("<gold>Trust: <name></gold>", Arg.of("name", displayName)))
                .rows(3)
                .body(Text.parse("<gray>Current level:</gray> <white><level></white>",
                        Arg.of("level", this.ctx.trustLabel(player, current))))
                .button("tier-build",
                        Text.parse("<green>Builder</green>"),
                        List.of(Text.parse("<gray>Build, break, containers, doors, switches</gray>")),
                        "trust", Material.IRON_PICKAXE, current == TrustLevel.BUILD ? "tab-selected" : "primary", 10,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.BUILD))
                .button("tier-container",
                        Text.parse("<aqua>Container</aqua>"),
                        List.of(Text.parse("<gray>Chests, furnaces, signs, animals, doors</gray>")),
                        "trust", Material.CHEST, current == TrustLevel.CONTAINER ? "tab-selected" : "tile", 11,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.CONTAINER))
                .button("tier-access",
                        Text.parse("<yellow>Visitor</yellow>"),
                        List.of(Text.parse("<gray>Doors, buttons, switches, beds, boats</gray>")),
                        "trust", Material.OAK_DOOR, current == TrustLevel.ACCESS ? "tab-selected" : "tile", 12,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.ACCESS))
                .button("tier-manage",
                        Text.parse("<light_purple>Manager</light_purple>"),
                        List.of(Text.parse("<gray>Builder + manage trust and subdivisions</gray>")),
                        "trust", Material.GOLDEN_HELMET, current == TrustLevel.MANAGE ? "tab-selected" : "tile", 13,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.MANAGE))
                .button("tier-neighbor",
                        Text.parse("<blue>Neighbor</blue>"),
                        List.of(Text.parse("<gray>Allow claiming right next to your border</gray>")),
                        "subdivisions", Material.OAK_FENCE_GATE, current == TrustLevel.NEIGHBOR ? "tab-selected" : "secondary", 14,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.NEIGHBOR))
                .button("tier-none",
                        Text.parse("<red>Remove Trust</red>"),
                        List.of(Text.parse("<gray>Revoke all direct access</gray>")),
                        "abandon", Material.BARRIER, "danger", 16,
                        p -> applyTrust(p, claim, targetKey, displayName, TrustLevel.NONE))
                .button("back",
                        Text.parse("<gray>Back</gray>"),
                        List.of(),
                        "back", Material.ARROW, "back", 22,
                        p -> {
                            if (claim == null) {
                                openGlobalTrust(p);
                            } else {
                                openClaimTrust(p, claim);
                            }
                        });

        this.ctx.screens().openChained(player, builder::build);
    }

    private void applyTrust(Player player, Claim claim, String targetKey, String displayName, TrustLevel level) {
        String scope = claim == null ? "Default Trust" : this.ctx.claimLabel(claim);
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
                Text.parse("<red>Remove All Trust?</red>"),
                Text.parse("<gray>Clear all directly trusted players in <white><name></white>?</gray>", Arg.of("name", name)),
                Text.parse("<red>Yes, Clear All</red>"),
                Text.parse("<gray>Cancel</gray>"),
                p -> {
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

    private String formatTarget(String targetKey) {
        if ("public".equalsIgnoreCase(targetKey)) {
            return "Public";
        }
        try {
            return this.ctx.displayName(UUID.fromString(targetKey));
        } catch (IllegalArgumentException e) {
            return targetKey;
        }
    }
}
