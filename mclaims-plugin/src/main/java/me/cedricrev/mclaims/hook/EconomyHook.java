package me.cedricrev.mclaims.hook;

import java.math.BigDecimal;
import java.util.function.Supplier;
import me.cedricrev.mclaims.config.Settings;
import me.cedricrev.mclaims.locale.LocaleManager;
import me.cedricrev.mclaims.service.ClaimService;
import me.cedricrev.mseries.core.hook.Economy;
import me.cedricrev.mseries.core.hook.EconomyResult;
import me.cedricrev.mseries.core.text.Arg;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class EconomyHook {

    private final Plugin plugin;
    private final ClaimService claims;
    private final LocaleManager locales;
    private final Supplier<Settings> settingsSupplier;
    private volatile Economy economy;

    public EconomyHook(Plugin plugin, ClaimService claims, LocaleManager locales,
                       Supplier<Settings> settingsSupplier) {
        this.plugin = plugin;
        this.claims = claims;
        this.locales = locales;
        this.settingsSupplier = settingsSupplier;
    }

    public void refresh() {
        if (!this.settingsSupplier.get().integrations().vaultEnabled()) {
            this.economy = null;
            return;
        }
        this.economy = Economy.vault(this.plugin).orElse(null);
    }

    public boolean isAvailable() {
        return this.economy != null && this.economy.available();
    }

    public void buyBlocks(Player player, int amount) {
        if (amount <= 0) {
            this.locales.send(player, "economy.invalid-amount");
            return;
        }
        double unit = this.settingsSupplier.get().blocks().purchaseCost();
        if (unit <= 0.0 || !isAvailable()) {
            this.locales.send(player, "economy.buy-disabled");
            return;
        }
        BigDecimal total = BigDecimal.valueOf(unit).multiply(BigDecimal.valueOf(amount));
        if (!this.economy.has(player.getUniqueId(), total)) {
            this.locales.send(player, "economy.not-enough-money",
                    Arg.of("cost", this.economy.format(total)));
            return;
        }
        EconomyResult res = this.economy.withdraw(player.getUniqueId(), total);
        if (!res.success()) {
            this.locales.send(player, "economy.failed", Arg.of("reason", res.error()));
            return;
        }
        this.claims.adjustBonusBlocks(player.getUniqueId(), amount);
        this.locales.send(player, "economy.bought",
                Arg.of("amount", amount),
                Arg.of("cost", this.economy.format(total)),
                Arg.of("remaining", this.claims.remainingBlocks(player.getUniqueId())));
    }

    public void sellBlocks(Player player, int amount) {
        if (amount <= 0) {
            this.locales.send(player, "economy.invalid-amount");
            return;
        }
        double unit = this.settingsSupplier.get().blocks().sellValue();
        if (unit <= 0.0 || !isAvailable()) {
            this.locales.send(player, "economy.sell-disabled");
            return;
        }
        int remaining = this.claims.remainingBlocks(player.getUniqueId());
        if (amount > remaining) {
            this.locales.send(player, "economy.not-enough-blocks",
                    Arg.of("available", remaining));
            return;
        }
        BigDecimal total = BigDecimal.valueOf(unit).multiply(BigDecimal.valueOf(amount));
        EconomyResult res = this.economy.deposit(player.getUniqueId(), total);
        if (!res.success()) {
            this.locales.send(player, "economy.failed", Arg.of("reason", res.error()));
            return;
        }
        this.claims.adjustBonusBlocks(player.getUniqueId(), -amount);
        this.locales.send(player, "economy.sold",
                Arg.of("amount", amount),
                Arg.of("earned", this.economy.format(total)),
                Arg.of("remaining", this.claims.remainingBlocks(player.getUniqueId())));
    }
}
