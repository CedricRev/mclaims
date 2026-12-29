# Changelog

## 1.0.1

### Fixed
- A player who lost Manager trust can no longer change trust or settings from a menu that was still open.
- A canceled ender pearl is refunded once when GriefPrevention also runs.
- Imported subdivisions without an owner now follow the owner of the main claim.
- The GriefPrevention import skips claims in worlds that are not loaded and lists them in the report.
- A small claim no longer expires as a chest claim when its owner has other claims.
- The automatic chest claim grows to the minimum claim size instead of being refused.
- Players without Container trust can no longer push chest minecarts and other storage vehicles in a claim.

## 1.0.0

- Land claims with six trust levels: Owner, Manager, Builder, Container, Access and Neighbor.
- 2D and 3D subdivisions inside claims.
- Claim blocks earned over time, with buying and selling.
- Resize, merge, grow, rename, transfer and abandon, plus live scroll resize.
- Bedrock forms and Java chest menus.
- Admin claims and admin tools.
- GriefPrevention import with a dry run.
- SQLite by default, or MySQL/MariaDB.
- Public API for other plugins.
