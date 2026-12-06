# Asset provenance

The development JAR uses the installed Minecraft chest models, item sprites, sounds and menus through Forge and Minecraft APIs. The project's own indicators use geometry drawn in code. The project includes no extracted or copied textures, models, sounds, logos or third-party mod archives.

The following original materials carry the project's MechGaming copyright notice and distribution terms in `LICENSE`.

| Repository path | Material |
| --- | --- |
| `src/main/java/com/mechgaming/lootr4rlcraft/client/ClientProxy.java` | Procedural trim, seal and chevron geometry for blocks and chest carts, plus targeted HUD rendering |
| `src/main/java/com/mechgaming/lootr4rlcraft/Settings.java` | Default gold and gray RGB values and user overrides |
| `src/main/resources/assets/lootr4rlcraft/lang/en_us.lang` | English menu labels, state labels and access message |
| `src/main/resources/mcmod.info`, `src/main/resources/pack.mcmeta` | Project identity, attribution and resource-pack metadata |

The JAR also carries the project license, this inventory and third-party notices under `META-INF`. The build generates a plain manifest. Run `tools/audit_product.py` against the installation JAR to check its contents.

The PNGs under `qa/evidence/` are captures of disposable Minecraft sessions and a comparison assembled from those captures. They document third-party game and mod rendering alongside the project's overlay. They are outside all product resource source sets. Their inclusion as test evidence supplies no license to reuse the depicted game art as mod assets.
