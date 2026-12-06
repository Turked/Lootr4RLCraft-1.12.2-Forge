# Stock generation and migration trials

These dedicated-server probes run against RLCraft 2.9.3 and Forge 14.23.5.2860. They use a synthetic server player for the native Locks watch and inventory-policy checks. Rendering and networked clients have separate evidence. [Server setup](SERVER_SETUP.md)

## Existing-world fixture

1. Stage an independent stock server with `tools/stage_server.py --mode stock --port 25623` and the other inputs documented in the server setup. Use the provided seed 81327831, set `level-name=PackMigration`, and keep it bound to loopback. Park the product and server probe JARs outside the staged `mods` directory before the first boot. This test requires its own disposable world.
2. In the product-free server console, create four chests in loaded chunk -14,15. The two fixed inventories and the two retained tables provide a matched pair for each migration mode.

   ```text
   setblock -222 241 252 minecraft:chest 2 replace {Items:[{Slot:3b,id:"minecraft:diamond",Count:5b,Damage:0s,tag:{display:{Name:"PackMigration fixed"}}}]}
   setblock -218 241 252 minecraft:chest 2 replace {Items:[{Slot:3b,id:"minecraft:diamond",Count:5b,Damage:0s,tag:{display:{Name:"PackMigration fixed"}}}]}
   setblock -214 241 252 minecraft:chest 2 replace {LootTable:"minecraft:chests/simple_dungeon",LootTableSeed:424242L}
   setblock -210 241 252 minecraft:chest 2 replace {LootTable:"minecraft:chests/simple_dungeon",LootTableSeed:424242L}
   save-all flush
   stop
   ```

3. At each checkpoint below, save and stop the server and copy its `region/r.-1.0.mca` into the same relative location below the named snapshot directory in the trial. Preserve a full pre-install backup as `BeforeLootrInstall`.
4. Restore the product and probe JARs to `mods`. Set `B:allowOperatorConversion=false` in the `migration` category of `config/lootr4rlcraft.cfg`. Boot, run `lootrqa luck-prime` to post the real Locks watch at spawn, then inspect the four positions. Once Locks finishes, inspect reports the retained table or fixed slots. Attempt `lootr4rlcraft convert-fixed -218 241 252` and `lootr4rlcraft convert -210 241 252`. Both commands must report the operation disabled. Save the `PolicyOff` snapshot.
5. Set the conversion flag back to true and restart. Run `convert` on the fixed target and `convert-fixed` on the retained table. Both must refuse. Run the matching conversion on each target. Repeat those two successful commands and require an already-managed refusal. Save the `AfterManualConversion` snapshot. Keep the untouched controls at -222 and -214.
6. Restart, inspect all four chests, flush and save the `AfterRestart` snapshot. Before opening the two private inventories, run `python tools/check_migration_trial.py <trial>`. The checker compares slots, NBT, table and seed, record count, persisted identities and absence of early player allocation in all four snapshots. [Recorded migration evidence](evidence/dedicated/stock-migration-2026-12-03.log)
7. For the policy regression, copy the normal product configuration to `stock-product-defaults.cfg` in the trial root. With the server stopped, run `python tools/run_stock_policy.py <java.exe> <trial>`. This requires the current server probe, the recorded migrated fixture, and empty space at -220 241 248 for a positive trapped-chest control. The driver saves console logs and runs three dedicated JVMs in succession. It restores the original config at the end. Use `--from-phase` only when the earlier stage completed against that same world.

## Structure generators

`lootrqapack` is a console-only diagnostic restricted to `PackMigration`. It records actual chest construction during the chosen operation, excludes chunks reloaded from Anvil, and checks the surviving original loot source before posting a Locks watch. It compares the initial positions against markers after the server's settlement window. Zero eligible sources produces `NO SAMPLE`. It never manually converts a candidate.

| Command | Observed stock path |
| --- | --- |
| `lootrqapack doomlike -224 252` | Installed Doomlike command on already generated spawn terrain. Its layout uses the mod's random generator. |
| `lootrqapack terrain 1008 768` | Fresh terrain near a Doomlike generation site for the recorded seed. |
| `lootrqapack recurrent -70 80 PirateChest` | Installed Recurrent Complex generator and the pack's own PirateChest structure. |
| `lootrqapack terrain 816 816` | Forge population invoked the stock Roguelike ice dungeon at chunk 51,51. |
| `lootrqapack terrain 4800 4800` | Fresh exploration caused Lycanites to plan an Aberrant Station. Its origin was 4055,67,4791 in the recorded world. |
| `lootrqapack terrain 4055 4791` | Fresh terrain at that station invoked the native Lycanites sector builder. |

World generation history affects which sites remain unexplored and which structures exist. Use a fresh disposable copy to repeat a natural trial. For Lycanites, read the new dungeon origin from `data/LycanitesMobs.dat` after `save-all flush`. The independent block reader accepts the observed log and the saved world as `python tools/audit_generator_positions.py <world> <log>`. It reads the world registry and Anvil block and tile data for every `PACK MISSING` coordinate, including positions changed by later world generation. [Recorded stock generator evidence](evidence/dedicated/pack-generation-2026-12-03.log)

## Seeded and fixed loot comparison

Stage another fresh stock server on loopback port 25643 with the current product and dedicated probe. After the local EULA step and before the first boot, point `tools/run_table_parity.py` at the stopped `PackMigration` world. The script makes a separate `TableParity` copy, derives a position list from the managed records in Anvil and reads the installed table IDs from the stock LootTweaker script.

```powershell
python tools/run_table_parity.py "$env:JAVA_HOME/bin/java.exe" <source-runtime>/PackMigration <staged-server>
```

The original source NBT supplies a native chest control at each tested position. The probe compares that control with the guarded private menu for openers at luck 0, 2 and 4. Direct guarded opens isolate loot generation from first-contact Mimic events. The dedicated Locks and RLArtifacts probes exercise those events separately. The recorded D10CC8F6 run compared 132 accessible world-generated chests plus 11 controlled scripted table fixtures. It found identical stacks in every slot of 429 inventories. Native locks prevented 16 comparisons and obstructions prevented 14. The script saves native player data, flushes the world, and stops. [Comparison evidence](evidence/dedicated/table-parity-2026-12-05.log)

## Matched performance baseline

Build `reobfStockBenchmarkJar` and use the stopped `LocksBreadth` QA runtime described in [server setup](SERVER_SETUP.md). This benchmark-only test mod shares the three actors and the four 1,200-tick phases with the existing exploration probe. It runs in either environment without requiring the product. Run the following from the repository using a short new destination path for Windows.

```powershell
python tools/run_matched_benchmark.py "$env:JAVA_HOME/bin/java.exe" <LocksBreadth-runtime> <product.jar> <LootrStockBenchmark.jar> build/bm
```

The script verifies the initial world, configuration and common mod JARs by SHA-256, writes an input manifest and starts each arm separately on loopback port 25641. It accepts the missing registry mappings in the disposable copies. The original QA world remains the reference. Compare observed timings and private storage delta across equal workload counts. The recorded trial uses one serial run per arm with product debug logging enabled. [Matched results](evidence/dedicated/matched-performance-2026-12-04.log)
