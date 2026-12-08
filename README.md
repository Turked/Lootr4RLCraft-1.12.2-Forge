# Lootr4RLCraft

Lootr4RLCraft gives each player a private loot inventory when they open a supported container in a generated structure. It is an independent, unofficial implementation by **MechGaming**, inspired by the original [Lootr mod](https://www.curseforge.com/minecraft/mc-mods/lootr). This project is unaffiliated with the creators of Lootr and RLCraft. It is an unofficial Minecraft mod and is unaffiliated with and unapproved by Mojang or Microsoft.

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

Lootr4RLCraft 1.0 targets **RLCraft 2.9.3** on **Minecraft Java Edition 1.12.2**, with **Forge 14.23.5.2860** and **Java 8**. The original Lootr mod is not required. Optional container integrations apply when their respective mods are installed.

1. Stop the game and any dedicated server. Back up the world and its player data before upgrading an existing installation.
2. Place an authorized copy of `Lootr4RLCraft-1.0.jar` in the instance's `mods` folder. Remove any older Lootr4RLCraft JAR from that folder.
3. On multiplayer servers, install the same version on the server and each connecting client.

Server operators can use `/lootr4rlcraft inspect`, `/lootr4rlcraft convert`, and `/lootr4rlcraft convert-fixed` on supported containers. Use `convert` when the native loot table is retained and `convert-fixed` to use the existing contents as the template.

See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md).
