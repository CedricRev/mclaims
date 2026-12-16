package me.cedricrev.mclaims.menu;

import java.util.Optional;
import me.cedricrev.mclaims.api.StandingState;
import me.cedricrev.mclaims.model.Claim;
import org.bukkit.entity.Player;

public final class MenuController {

    private final MenuContext ctx;
    private final HubMenus hub;
    private final VisitingMenus visiting;
    private final ClaimMenus claimMenus;
    private final TrustMenus trustMenus;
    private final SettingsMenus settingsMenus;

    public MenuController(MenuContext ctx) {
        this.ctx = ctx;
        this.hub = new HubMenus(ctx, this);
        this.visiting = new VisitingMenus(ctx, this);
        this.claimMenus = new ClaimMenus(ctx, this);
        this.trustMenus = new TrustMenus(ctx, this);
        this.settingsMenus = new SettingsMenus(ctx, this);
    }

    public void openContextMenu(Player player) {
        StandingState state = this.ctx.standing().update(player);
        if (!state.inClaim() || state.claim() == null) {
            this.hub.openHub(player);
            return;
        }
        Optional<Claim> claimOpt = this.ctx.claims().claimById(state.claim().id());
        if (claimOpt.isEmpty()) {
            this.hub.openHub(player);
            return;
        }
        Claim claim = claimOpt.get();
        if (this.ctx.canManage(player, claim)) {
            this.claimMenus.openClaimDetail(player, claim);
        } else {
            this.visiting.openVisiting(player, claim, state);
        }
    }

    public void openHub(Player player) {
        this.hub.openHub(player);
    }

    public void openQuickClaim(Player player) {
        this.hub.openQuickClaim(player);
    }

    public void openMyClaims(Player player) {
        this.hub.openMyClaims(player);
    }

    public void openClaimDetail(Player player, Claim claim) {
        this.claimMenus.openClaimDetail(player, claim);
    }

    public void openVisiting(Player player, Claim claim, StandingState state) {
        this.visiting.openVisiting(player, claim, state);
    }

    public void openTrustList(Player player, Claim claim) {
        this.trustMenus.openClaimTrust(player, claim);
    }

    public void openDefaultTrust(Player player) {
        this.trustMenus.openGlobalTrust(player);
    }

    public void openAddPlayer(Player player, Claim claim) {
        this.trustMenus.openAddPlayer(player, claim);
    }

    public void openResize(Player player, Claim claim) {
        this.claimMenus.openResize(player, claim);
    }

    public void openSubdivisions(Player player, Claim claim) {
        this.claimMenus.openSubdivisions(player, claim);
    }

    public void openMerge(Player player, Claim claim) {
        this.claimMenus.openMerge(player, claim);
    }

    public void openSettings(Player player, Claim claim) {
        this.settingsMenus.openSettings(player, claim);
    }

    public void openAbandonConfirm(Player player, Claim claim) {
        this.claimMenus.openAbandonConfirm(player, claim);
    }
}
