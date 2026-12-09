# RLoot

RLoot is an independent Minecraft mod by **MechGaming** that provides instanced, per-player loot inventories for RLCraft. Players opening the same supported chest, barrel, crate, cabinet, or other storage container in a generated structure each get their own loot. RLoot is unaffiliated with the creators of RLCraft, Mojang, and Microsoft.

## Features

- Each player sees their own loot and opened state. Managed containers keep their native models and animations. Gold marks indicate unopened loot, gray marks indicate opened loot, and the HUD shows the state of the targeted container.
- Ordinary player storage is unaffected. Managed containers resist accidental breaking. Sneak to break one intentionally, subject to native lock protections.
- The mod ships original overlays and combines them with installed textures on the client. Compatible resource packs can supply the native textures or override the overlays.

## Supported containers

| Source | Containers |
| --- | --- |
| Minecraft | Single and double chests, trapped chests, and chest minecarts |
| Quark | Wood chest variants, including trapped and double variants |
| Rustic | Item barrels and single and double cabinets |
| Charm | Accessible crates, barrels, and bookshelf chests at every fullness level |
| Varied Commodities | Item barrels |

## Compatibility and installation

RLoot 1.0 targets **RLCraft 2.9.3** on **Minecraft Java Edition 1.12.2**, with **Forge 14.23.5.2860** and **Java 8**. Optional container integrations apply when their respective mods are installed.

1. Stop the game and any dedicated server. Back up the world and its player data before upgrading an existing installation.
2. Remove the previous release from the instance's `mods` folder, then add an authorized copy of `RLoot-1.0.jar`.
3. On multiplayer servers, install the same version on the server and each connecting client.

Server operators can use `/rloot inspect`, `/rloot convert`, and `/rloot convert-fixed` on supported containers. Use `convert` when the native loot table is retained and `convert-fixed` to use the existing contents as the template.

See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md).
