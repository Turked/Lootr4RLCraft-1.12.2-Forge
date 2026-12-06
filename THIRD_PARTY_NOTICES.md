# Third-party notices

The project compiles against Minecraft Java Edition 1.12.2 and Minecraft Forge 14.23.5.2860. Users supply those installations. The project JAR includes project classes and resources. The build does not embed or shade any dependencies.

| Material | Use | License or terms |
| --- | --- | --- |
| Minecraft Java Edition 1.12.2 | Game runtime and native APIs, loot tables, models and sounds | [Minecraft EULA](https://www.minecraft.net/en-us/eula) and [Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines) |
| Minecraft Forge 14.23.5.2860 and MCP mappings | Linking to Forge; development mappings supplied through ForgeGradle and used for reobfuscation | Forge specifies LGPL 2.1 with component-specific exceptions. Its MCP data has separate redistribution terms. Mapping files are development inputs. [Forge license and MCP terms](https://github.com/MinecraftForge/MinecraftForge/blob/1.12.x/LICENSE.txt) |
| ForgeGradle 3.0.197 | Development build plugin | LGPL-2.1-only as recorded in the [published POM](https://maven.minecraftforge.net/net/minecraftforge/gradle/ForgeGradle/3.0.197/ForgeGradle-3.0.197.pom) |
| Gradle 5.6.4 | Development build tool with wrapper files in this source tree | [Apache License 2.0](LICENSES/Apache-2.0.txt) · [Distribution notice](LICENSES/Gradle-5.6.4-NOTICE.txt) · [Gradle release checksums](https://gradle.org/release-checksums/) |
| NeoForged AutoRenamingTool 2.0.3 | Downloaded by the optional installed-adapter test to remap private development inputs | LGPL-2.1-only in the [published POM](https://maven.neoforged.net/releases/net/neoforged/AutoRenamingTool/2.0.3/AutoRenamingTool-2.0.3.pom). The test tool and its remapped outputs stay in the developer's build environment. |
| Java 8 | Development compiler and runtime for the game | [Eclipse Temurin licensing and notices](https://adoptium.net/about/) for the local build JDK |
| Python and Pillow | Local qualification scripts and optional screenshot review | [Python license and notices](https://docs.python.org/3/license.html) · [Pillow MIT-CMU license](https://pillow.readthedocs.io/en/stable/about.html) |
| Netty, Guava and Log4j API | Forge and game classpath interfaces for packet buffers, scheduled tasks and logging. The installation supplies the libraries. | Apache License 2.0. [Netty distribution](https://netty.io/downloads.html) · [Guava project license](https://github.com/google/guava) · [Apache Log4j licenses](https://logging.apache.org/log4j/2.12.x/log4j-core/license.html) |
| LWJGL 2 | The installed client supplies the GL11 binding used for the original indicator geometry. | [LWJGL 2 BSD license](https://legacy.lwjgl.org/license.php.html) |
| JSR-305 annotations | The Forge development classpath supplies `javax.annotation.Nullable`. | The POM embedded in the resolved `jsr305-3.0.1.jar` declares Apache License 2.0. [Published artifact](https://central.sonatype.com/artifact/com.google.code.findbugs/jsr305/3.0.1) |
| Lootr | Reference for the product concept and compatibility research | [Original publisher's license page](https://www.curseforge.com/minecraft/mc-mods/lootr/license). Code is MIT and assets are all rights reserved. The upstream checkout is outside the source and resource sets. |
| Lootr: RLCraft Edition | Reference for the project scope and compatibility problems | [Publisher's license page](https://www.curseforge.com/minecraft/mc-mods/lootr-rlcraft/license). All rights reserved. |

Lootr4RLCraft is an independent project by MechGaming. The creators of Lootr, RLCraft and Minecraft are unaffiliated with this project. Product names identify the projects and environments they refer to.
