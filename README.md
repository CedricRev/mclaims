# MClaims

Land claims for Spigot, Paper, Purpur and Folia servers.

- Claims with six trust levels, from Owner down to Neighbor.
- Subdivisions inside a claim, 2D or full 3D.
- Claim blocks that players earn over time, with optional buying and selling.
- Menus: Bedrock players get forms, Java players get chest menus.
- Import from GriefPrevention.
- SQLite by default, or MySQL/MariaDB.

## Trust levels

From top to bottom:

1. Owner
2. Manager: manages trust up to Builder, and also builds
3. Builder
4. Container
5. Access
6. Neighbor

Only the owner or an admin can abandon, resize, merge, transfer or rename a claim.

## Commands

Root commands are `/mclaims` and, when enabled in `config.yml`, `/c`, `/claim` and `/claims`. The old GriefPrevention command names such as `/trust` and `/abandonclaim` also work when enabled.

| Command | What it does |
| --- | --- |
| `/mclaims` | Open the claim menu |
| `/mclaims new [radius]` | Make a claim around you |
| `/mclaims list` | List your claims |
| `/mclaims grow [blocks]` | Extend or shrink the claim you stand in |
| `/mclaims scrollresize` | Resize with the scroll wheel |
| `/mclaims merge` | Merge two of your claims |
| `/mclaims tp [claim]`, `/mclaims setspawn` | Teleport to a claim, set its spawn |
| `/mclaims info`, `nearby` | Inspect the claim here or claims close by |
| `/mclaims visual [on\|off]` | Show claim borders |
| `/mclaims name <name>` | Rename a claim |
| `/mclaims alerts [on\|off]` | Toggle entry alerts |
| `/mclaims stuck` | Escape a claim you are trapped in |
| `/mclaims abandon`, `abandonall`, `abandontoplevel` | Give up claims |
| `/mclaims trust`, `containertrust`, `accesstrust`, `permissiontrust`, `neighbortrust` `[player]` | Grant a trust level |
| `/mclaims untrust <player>`, `untrustall`, `trustlist` | Remove and list trust |
| `/mclaims subdivide`, `subdivide3d`, `basic` | Pick the claim tool mode |
| `/mclaims restrict` | Restrict a subdivision |
| `/mclaims explosions` | Toggle explosions in your claim |
| `/mclaims buyblocks <amount>`, `sellblocks <amount>` | Trade claim blocks |
| `/mclaims adminclaims`, `adminclaims3d`, `makeadmin`, `makebasic` | Admin claims |
| `/mclaims ignore`, `delete`, `deleteall <player>`, `transfer <player>` | Admin tools |
| `/mclaims adjustbonus <player> <amount>`, `setaccrued <player> <amount>` | Edit claim block totals |
| `/mclaims reload`, `migrate` | Reload the config, show the storage backend |
| `/mclaims import griefprevention [flags]` | Import GriefPrevention data |

## Permissions

| Permission | Default | What it allows |
| --- | --- | --- |
| `mclaims.use` | everyone | Create, manage, trust and resize your own claims |
| `mclaims.subdivide` | everyone | Make 2D and 3D subdivisions |
| `mclaims.merge` | everyone | Merge your own claims |
| `mclaims.teleport` | everyone | Teleport to your own claims |
| `mclaims.trapped` | everyone | Escape a claim when stuck |
| `mclaims.scrollresize` | everyone | Live scroll resize |
| `mclaims.admin` | op | Admin claims, ignore claims, delete, transfer, adjust blocks, import and reload |
| `mclaims.*` | op | All of the above |

## GriefPrevention import

Run `/mclaims import griefprevention --dry-run` first to see what would be imported, then run `/mclaims import griefprevention` to do it.

## Storage

SQLite is the default and needs no setup. For MySQL or MariaDB, set `storage.type` and the connection details in `config.yml` and restart.

## Requirements

- Java 21 or newer.
- Optional: Floodgate and Geyser for Bedrock players, PlaceholderAPI, Vault, BlueMap, WorldGuard, Nexo, Oraxen and ItemsAdder.

## License

MIT, see [LICENSE](LICENSE).
