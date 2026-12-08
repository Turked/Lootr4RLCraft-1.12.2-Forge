# Third-party notices

The project compiles against Minecraft Java Edition 1.12.2 and Minecraft Forge 14.23.5.2860. Users supply those installations. The project JAR includes project classes and resources. The build does not embed or shade any dependencies.

| Material | Use | License or terms |
| --- | --- | --- |
| Minecraft Java Edition 1.12.2 | Game runtime and native APIs, loot tables, models, sounds, chest textures and plank textures | [Minecraft EULA](https://www.minecraft.net/en-us/eula) and [Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines) |
| Minecraft Forge 14.23.5.2860 and MCP mappings | Linking to Forge; development mappings supplied through ForgeGradle and used for reobfuscation | Forge specifies LGPL 2.1 with component-specific exceptions. Its MCP data has separate redistribution terms. Mapping files are development inputs. [Forge license and MCP terms](https://github.com/MinecraftForge/MinecraftForge/blob/1.12.x/LICENSE.txt) |
| ForgeGradle 3.0.197 | Development build plugin | LGPL-2.1-only as recorded in the [published POM](https://maven.minecraftforge.net/net/minecraftforge/gradle/ForgeGradle/3.0.197/ForgeGradle-3.0.197.pom) |
| Gradle 5.6.4 | Development build tool with wrapper files in this source tree | [Apache License 2.0](LICENSES/Apache-2.0.txt) · [Distribution notice](LICENSES/Gradle-5.6.4-NOTICE.txt) · [Gradle release checksums](https://gradle.org/release-checksums/) |
| NeoForged AutoRenamingTool 2.0.3 | Optional development client remapping of privately installed mods | LGPL-2.1-only in the [published POM](https://maven.neoforged.net/releases/net/neoforged/AutoRenamingTool/2.0.3/AutoRenamingTool-2.0.3.pom). The tool and its remapped outputs stay in the developer's build environment. |
| Java 8 | Development compiler and runtime for the game | [Eclipse Temurin licensing and notices](https://adoptium.net/about/) for the local build JDK |
| Netty, Guava and Log4j API | Forge and game classpath interfaces for packet buffers, scheduled tasks and logging. The installation supplies the libraries. | Apache License 2.0. [Netty distribution](https://netty.io/downloads.html) · [Guava project license](https://github.com/google/guava) · [Apache Log4j licenses](https://logging.apache.org/log4j/2.12.x/log4j-core/license.html) |
| LWJGL 2 | The installed client supplies the GL11 binding used for the original indicator geometry. | [LWJGL 2 BSD license](https://legacy.lwjgl.org/license.php.html) |
| JSR-305 annotations | The Forge development classpath supplies `javax.annotation.Nullable`. | The POM embedded in the resolved `jsr305-3.0.1.jar` declares Apache License 2.0. [Published artifact](https://central.sonatype.com/artifact/com.google.code.findbugs/jsr305/3.0.1) |
| Lootr | Reference for the product concept and compatibility research | [Original publisher's license page](https://www.curseforge.com/minecraft/mc-mods/lootr/license). Code is MIT and assets are all rights reserved. The upstream checkout is outside the source and resource sets. |
| Lootr: RLCraft Edition | Reference for the project scope and compatibility problems | [Publisher's license page](https://www.curseforge.com/minecraft/mc-mods/lootr-rlcraft/license). All rights reserved. |

The artwork overlays contain MechGaming's painted markings. Native art and models remain in the user's installation. The client composites installed resources and overlays in memory. The release contains the overlays only. The matching optional native resources are from Quark r1.6-179 by Vazkii and wiiv, Rustic 1.1.7 by the-realest-stu and contributors, Charm 1.4.1 by Sven Hjól and contributors, and Varied Commodities 31Mar23 by Noppes. [Quark](https://www.curseforge.com/minecraft/mc-mods/quark/files/2924091) · [Rustic](https://www.curseforge.com/minecraft/mc-mods/rustic/files/3107974) · [Charm](https://www.curseforge.com/minecraft/mc-mods/charm/files/3146596) · [Varied Commodities](https://www.curseforge.com/minecraft/mc-mods/varied-commodities/files/4466956)

Lootr4RLCraft is an independent project by MechGaming. The creators of Lootr, RLCraft and Minecraft are unaffiliated with this project. Product names identify the projects and environments they refer to.

The unchanged Forge 1.12.2-14.23.5.2860 MDK notices are preserved under [docs/third-party/forge-mdk](docs/third-party/forge-mdk). The Gradle wrapper notices remain under [LICENSES](LICENSES).
