package me.cedricrev.mclaims.hook;

import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import me.cedricrev.mclaims.api.ClaimFlag;
import me.cedricrev.mclaims.api.ClaimSnapshot;
import me.cedricrev.mclaims.api.StandingState;
import me.cedricrev.mclaims.api.TrustLevel;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mclaims.service.StandingTracker;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class PlaceholderHook {

    private final Plugin plugin;
    private final ClaimService claims;
    private final StandingTracker standing;
    private final Supplier<Settings> settingsSupplier;
    private final Function<UUID, String> ownerNameResolver;
    private PlaceholderExpansion mclaimsExpansion;
    private PlaceholderExpansion gpCompatExpansion;

    public PlaceholderHook(Plugin plugin, ClaimService claims, StandingTracker standing,
                           Supplier<Settings> settingsSupplier, Function<UUID, String> ownerNameResolver) {
        this.plugin = plugin;
        this.claims = claims;
        this.standing = standing;
        this.settingsSupplier = settingsSupplier;
        this.ownerNameResolver = ownerNameResolver == null
                ? uuid -> uuid.toString().substring(0, 8)
                : ownerNameResolver;
    }

    public void register() {
        unregister();
        Settings.PlaceholderRules rules = this.settingsSupplier.get().integrations().placeholderApi();
        if (!rules.enabled() || Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return;
        }
        this.mclaimsExpansion = new MClaimsExpansion();
        this.mclaimsExpansion.register();

        if (rules.griefPreventionCompat()
                && Bukkit.getPluginManager().getPlugin("GriefPrevention") == null) {
            this.gpCompatExpansion = new GriefPreventionCompatExpansion();
            this.gpCompatExpansion.register();
        }
    }

    public void unregister() {
        if (this.mclaimsExpansion != null) {
            this.mclaimsExpansion.unregister();
            this.mclaimsExpansion = null;
        }
        if (this.gpCompatExpansion != null) {
            this.gpCompatExpansion.unregister();
            this.gpCompatExpansion = null;
        }
    }

    public String resolveMClaims(OfflinePlayer offline, String params) {
        if (offline == null || params == null) {
            return "";
        }
        String key = params.trim().toLowerCase(Locale.ROOT);
        UUID id = offline.getUniqueId();
        Player online = offline.isOnline() ? offline.getPlayer() : null;
        Settings settings = this.settingsSupplier.get();

        switch (key) {
            case "claims" -> {
                return Integer.toString(this.claims.claimsOf(id).size());
            }
            case "remaining_blocks" -> {
                return Integer.toString(this.claims.remainingBlocks(id));
            }
            case "accrued_blocks" -> {
                return Integer.toString(this.claims.accruedBlocks(id));
            }
            case "bonus_blocks" -> {
                return Integer.toString(this.claims.bonusBlocks(id));
            }
            case "used_blocks" -> {
                return Integer.toString(this.claims.usedBlocks(id));
            }
            case "total_blocks" -> {
                return Integer.toString(this.claims.totalBlocks(id));
            }
            case "max_blocks" -> {
                int max = settings.blocks().maxAccruedFor(online);
                return max == Integer.MAX_VALUE ? "Unlimited" : Integer.toString(max);
            }
            default -> {
            }
        }

        if (!settings.integrations().placeholderApi().standingPlaceholders()) {
            return "";
        }
        StandingState state = online != null ? this.standing.get(online) : StandingState.WILDERNESS;
        ClaimSnapshot claim = state.claim();

        return switch (key) {
            case "in_claim" -> Boolean.toString(state.inClaim());
            case "standing_state" -> state.kind().key();
            case "hud_label" -> settings.integrations().placeholderApi().hudLabels()
                    .getOrDefault(state.kind().key(), state.kind().key());
            case "claim_kind" -> state.claimKind().key();
            case "is_subdivision" -> Boolean.toString(state.isSubdivision());
            case "is_3d" -> Boolean.toString(state.is3d());
            case "is_admin" -> Boolean.toString(state.isAdminClaim());
            case "subdivision_depth" -> Integer.toString(state.subdivisionDepth());
            case "claim_id" -> claim == null ? "-1" : Long.toString(claim.id());
            case "parent_claim_id" -> claim == null || claim.parentId() == null ? "-1" : Long.toString(claim.parentId());
            case "claim_name" -> formatClaimName(claim);
            case "claim_owner" -> formatClaimOwner(claim);
            case "claim_dimensions" -> formatDimensions(claim);
            case "claim_area" -> claim == null ? "0" : Long.toString(claim.bounds().area());
            case "trust_level" -> formatTrust(state);
            case "can_build" -> Boolean.toString(canPerform(state, TrustLevel.BUILD));
            case "can_container" -> Boolean.toString(canPerform(state, TrustLevel.CONTAINER));
            case "can_access" -> Boolean.toString(canPerform(state, TrustLevel.ACCESS));
            case "flag_pvp" -> Boolean.toString(claim != null && claim.flag(ClaimFlag.PVP));
            case "flag_explosions" -> Boolean.toString(claim != null && claim.flag(ClaimFlag.EXPLOSIONS));
            case "flag_fire" -> Boolean.toString(claim != null && claim.flag(ClaimFlag.FIRE_SPREAD));
            default -> null;
        };
    }

    public String resolveGriefPrevention(OfflinePlayer offline, String params) {
        if (offline == null || params == null) {
            return "";
        }
        String key = params.trim().toLowerCase(Locale.ROOT);
        UUID id = offline.getUniqueId();
        Player online = offline.isOnline() ? offline.getPlayer() : null;

        return switch (key) {
            case "claims" -> Integer.toString(this.claims.claimsOf(id).size());
            case "remainingclaims" -> Integer.toString(this.claims.remainingBlocks(id));
            case "accruedclaims" -> Integer.toString(this.claims.accruedBlocks(id));
            case "bonusclaims" -> Integer.toString(this.claims.bonusBlocks(id));
            case "totalclaims" -> Integer.toString(this.claims.totalBlocks(id));
            case "claimedblocks_total" -> Integer.toString(this.claims.usedBlocks(id));
            case "claimedblocks_current" -> {
                if (online == null) {
                    yield "0";
                }
                ClaimSnapshot claim = this.standing.get(online).claim();
                yield claim == null ? "0" : Long.toString(claim.bounds().area());
            }
            case "currentclaim_ownername" -> {
                if (online == null) {
                    yield "";
                }
                yield formatClaimOwner(this.standing.get(online).claim());
            }
            default -> null;
        };
    }

    private String formatClaimOwner(ClaimSnapshot claim) {
        if (claim == null) {
            return "";
        }
        if (claim.isAdminClaim()) {
            return "Admin";
        }
        return this.ownerNameResolver.apply(claim.ownerId());
    }

    private String formatClaimName(ClaimSnapshot claim) {
        if (claim == null) {
            return "";
        }
        if (claim.customName().isPresent()) {
            return claim.customName().get();
        }
        if (claim.isAdminClaim()) {
            return "Admin Claim";
        }
        return formatClaimOwner(claim) + "'s Claim";
    }

    private static String formatDimensions(ClaimSnapshot claim) {
        if (claim == null) {
            return "";
        }
        var b = claim.bounds();
        return b.is3d() ? b.width() + "x" + b.length() + "x" + b.height() : b.width() + "x" + b.length();
    }

    private static String formatTrust(StandingState state) {
        if (!state.inClaim()) {
            return "none";
        }
        if (state.owner()) {
            return "owner";
        }
        TrustLevel level = state.trustLevel();
        return switch (level) {
            case MANAGE -> "manager";
            case BUILD -> "builder";
            case CONTAINER -> "container";
            case ACCESS -> "visitor";
            case NEIGHBOR -> "neighbor";
            case NONE -> "none";
        };
    }

    private static boolean canPerform(StandingState state, TrustLevel required) {
        if (!state.inClaim() || state.owner()) {
            return true;
        }
        return state.trustLevel().includes(required);
    }

    private final class MClaimsExpansion extends PlaceholderExpansion {

        @Override
        public String getIdentifier() {
            return "mclaims";
        }

        @Override
        public String getAuthor() {
            return "CedricRev";
        }

        @Override
        public String getVersion() {
            return PlaceholderHook.this.plugin.getDescription().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer player, String params) {
            return resolveMClaims(player, params);
        }
    }

    private final class GriefPreventionCompatExpansion extends PlaceholderExpansion {

        @Override
        public String getIdentifier() {
            return "griefprevention";
        }

        @Override
        public String getAuthor() {
            return "CedricRev";
        }

        @Override
        public String getVersion() {
            return PlaceholderHook.this.plugin.getDescription().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer player, String params) {
            return resolveGriefPrevention(player, params);
        }
    }
}
