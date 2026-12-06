# Dedicated multiplayer qualification

## Private 0.2.0 on December 5

The three independent game clients ran Java 8 and Forge 14.23.5.2860 in fresh RLCraft 2.9.3 profiles. Every client and server in the following trials used SHA-256 `6C88AAA2099CB31B831C58B2C5146627BE3C72F2088C8ADA2A2B0A2409E61799`. The product did not change during the investigation. [Selected console lines and log hashes](families-020.log) · [Original PNG index](release-020-frames.csv)

The three players passed all 14 initial openings and post-close HUD checks, a full chunk unload and return, Nether travel and reconnect. Each of the 42 reconnected menus preserved its private book balance (2, 1 or 0). All 210 original HUD images matched. 209 model views were clear. RenderThree's single Rustic cabinet on dimension return was obscured by another avatar. The preceding trial on the identical product, player, fixture and stage supplies the clear gray cabinet frame (SHA-256 4D42E152D977F6EB28794C74A44B4B7119433E2D8771DDC25EEEBA765A529C45). The HUD matched on the first targeted frame after close at tick age zero in 39 cases and one in three. This assertion uses the actual rendered ray and HUD. The `opened` screenshots are separate, settled frames. On first approach, RenderTwo and RenderThree checked gold after RenderOne had opened that fixture. The padlock on the render row is attached and unlocked. Authorization when locked is independently tested in the [dedicated pack](../dedicated/release-020-2026-12-05.log).

After flushing, stopping and restarting the same dedicated world and launching three fresh client JVMs, all 42 menus preserved their private balances. Both cabinet halves still matched and each of the 42 original restart PNGs showed the gray indicator and Opened HUD. The server saved and stopped normally. Restart rendezvous `VerifyFamilyRestart-20261205-193204-fb73885a`.

In the completed Families trial, the client logs also reported task errors during the scripted disconnect and reconnect. RenderOne and RenderTwo had 38 and 46 errors in queued Minecraft and LLibrary handlers during teardown. RenderThree logged one Callable Horses error during login. None of those traces contained this mod's classes. All three sessions reconnected and passed their checks. Preserve the native connector failure from the earlier attempt separately. We have not established its root cause.

To reproduce, use the archived pre-row world, the stock loopback server and the deployment hashes in the [checkpoint](../../../DEVELOPMENT_CHECKPOINT.md). After `lootrqa row`, run `qa/Run-MultiplayerProbe.ps1 -Phase Families` with the local launch paths, pinned JARs and digests. Flush and stop the server. Start a fresh JVM with the same save and run `-Phase VerifyFamilyRestart`. Do not reprovision the row. [Server setup](../../SERVER_SETUP.md) · [Windows launch parameters](../../../DEVELOPMENT_SETUP.md)

The original captures are in the private QA `release-020/qualification-evidence.zip` under the paths recorded in the CSV. Extract them into a separate QA directory and review them using [the frame viewer](../../../tools/review_family_frames.py). The CSV records SHA-256 for each unmodified PNG, the player, fixture and stage. Counts show exact default RGB pixels inside the rectangle x=315–644, y=95–454. HUD comparison uses the text foreground (#E0E0E0) inside x=0–194, y=0–19 against the two visually reviewed RenderTwo trapped-chest reference frames. The capture column requires a matching HUD and screenshot log entry. Color counts supplement the visual inspection of the installed models and lock. The index keeps the obstructed frame and its clear supplementary view separate.

## Earlier desktop and laptop sessions

The dedicated server and three separate RLCraft 2.9.3 clients use a disposable world on loopback port 25583. RenderOne, RenderTwo and RenderThree are synthetic local test accounts. Each has its own game directory, network connection, inventory, camera and framebuffer. The candidate SHA-256 is `F67C7B9B2ACDDAEF5420FB74FA92FFBB4DBA54BD02EBC2CC6F4C9D845CCB1B0A`.

## Completed first session

The clients held menus on the same chest simultaneously. All three initially had three diamonds in slot zero. RenderOne took one, RenderTwo took two and RenderThree took three. The recorded remaining counts were two, one and zero, respectively. RenderTwo and RenderThree still saw gold and the unopened label after RenderOne opened the chest. Each client saw gray after opening it. The players disconnected after traveling away. The original travel assertion used a vanilla client API that treats empty placeholder chunks as loaded. The expanded probe now checks the client chunk provider's actual loaded-chunk map.

[RenderOne log](three-players/RenderOne/) · [RenderTwo log](three-players/RenderTwo/) · [RenderThree log](three-players/RenderThree/)

RenderTwo's first frame after teleport shows the gold overlay before the native chest body and nearby terrain are visible. A later frame from that same client shows the underlying chest with its lid raised, its gold indicator and the unopened HUD while RenderOne holds the menu. The first frame leaves scene rendering immediately after teleport unresolved. Both frames are preserved at their original `qa/evidence/network/three-players/RenderTwo/` paths in the private QA archive.

## Historical handoff state

At the first handoff, the expanded client probe was compiled and staged. The fourteen-family connected-client sweep and restart were pending at that point. The completed December 5 trials are recorded above. The retained first-session captures document the original diamond fixture.

## Starting on another Windows desktop

Install RLCraft 2.9.3 in CurseForge and launch it once to populate the Forge 14.23.5.2860 runtime. Use the Java 8 toolchain specified in the project README. Run the commands below in PowerShell from the checkout. The runner makes a new set of three client directories and a fresh shared rendezvous for each phase. It validates the artifacts copied into each profile, records their SHA-256 hashes in `artifacts.txt`, and uses three separate synthetic sessions. The dedicated server must already be listening on `127.0.0.1:25583`.

The qualified production hash is `F67C7B9B2ACDDAEF5420FB74FA92FFBB4DBA54BD02EBC2CC6F4C9D845CCB1B0A`. The first three-client probe had hash `00981D40364F0B2C14D50DDCB4BB8BDF8C54E9DB52F8409EC32DEFD0077279B0`. The expanded probe containing the corrected client chunk check has hash `5F36BFF6A7A0B114823FC30EF7DB74BBA5AAD890C3CCAD5AAE79F73EBC9C79BC`. Use the expanded probe for remaining work.

```powershell
.\gradlew.bat build reobfClientProbeJar reobfServerProbeJar
$instance = Read-Host 'Full path of the RLCraft 2.9.3 CurseForge profile'
$runtime = Read-Host 'Full path of the CurseForge Minecraft Install folder containing versions and libraries'
$common = @{ Profile = $instance; Install = $runtime }
```

Extract the private transfer ZIP at the project root before resuming the exact candidate. It restores the pinned product and client probe at the paths below. Its dedicated server probe belongs under `build/handoff-pinned/server/LootrServerProbe-0.2.0-dev.jar`. The saved world and old rendezvous files return to their previous `build/` locations. Newly staged client profiles can use the pinned artifacts without rebuilding them. For a fresh rebuild, record the newly built hashes and identify them as a different build.

For the current desktop continuation, use the original pre-row world and the pinned product with freshly built client and server probes. Point `ProbeJar` at `build/qa-client/probe/LootrRenderProbe-0.2.0-dev.jar`, set `ExpectedProbe` to its actual SHA-256, and stage the matching newly built server probe. Confirm both halves of the Rustic cabinet share one managed identity and open a 54-slot private menu before proceeding. [Current checkpoint](../../../DEVELOPMENT_CHECKPOINT.md)

```powershell
$common.CandidateJar = 'build/handoff-pinned/product/Lootr4RLCraft-0.2.0-dev.jar'
$common.ProbeJar = 'build/handoff-pinned/client/LootrRenderProbe-0.2.0-dev.jar'
$common.ExpectedCandidate = 'F67C7B9B2ACDDAEF5420FB74FA92FFBB4DBA54BD02EBC2CC6F4C9D845CCB1B0A'
$common.ExpectedProbe = '5F36BFF6A7A0B114823FC30EF7DB74BBA5AAD890C3CCAD5AAE79F73EBC9C79BC'
```

If a desktop uses a different Java 8 executable or another native DLL directory, supply `$common.JavaPath` and `$common.NativeDirectory` with their absolute paths. The launcher expects the installed Minecraft 1.12.2 and Forge version JSONs, CurseForge instance metadata and the pack manifest. The JVM and natives alone do not contain the required game, mod and library files.

### First diamond allocation on a fresh disposable world

Use the server probe’s designated disposable world `CandidateWorld2`. While the server is running, execute `lootrqa remote` in its console to prepare the fixed chest at **72, 160, 72**. Wait for the fixture-ready log and grant operator permission to RenderOne, RenderTwo and RenderThree inside that test world. The client scripts use those accounts to position the cameras. Avoid recreating the chest when verifying prior allocations.

```powershell
.\qa\Run-MultiplayerProbe.ps1 @common -Phase Baseline
```

A fresh run should leave two diamonds in RenderOne's private chest, one in RenderTwo's and zero in RenderThree's. Their player inventories should hold one, two and three respectively. The transferred checkpoint already contains the prior allocation session. Skip fresh diamond allocation when resuming that world.

### Fourteen-family transitions

The server probe console command `lootrqa row` creates the row in a fresh test area. For a transferred world, check its log and saved state before provisioning. Use the existing row if it has been prepared. Wait for `RENDER ROW READY 14 native fixtures`. Each new row inventory starts with three books. The camera approaches the north side at z 69.2. All fixtures are at y 160, z 72.

| x | Fixture | x | Fixture |
| --- | --- | --- | --- |
| 88 | Vanilla single | 116 | Charm barrel |
| 92 | Vanilla double | 120 | Varied Commodities barrel |
| 96 | Vanilla trapped | 124 | Chest minecart |
| 100 | Quark spruce | 128 | Charm crate |
| 104 | Quark birch | 132 | Charm bookshelf chest |
| 108 | Rustic cabinet | 136 | Vanilla chest with visible unlocked padlock |
| 112 | Rustic barrel | 140 | Double Rustic cabinet |

```powershell
.\qa\Run-MultiplayerProbe.ps1 @common -Phase Families
```

Set `-LaunchIntervalSeconds` when staggering client startups. Its default is zero. The November 26 laptop retry used approximately 95 seconds between launches and connected all three clients.

This phase first reopens the original diamond chest to check its persisted allocation, then covers the row. RenderTwo and RenderThree wait for RenderOne’s personal open on each container. Each checks its own unopened HUD, takes its assigned share of books, and observes its opened HUD. The probe revisits the row after a client chunk unload, a Nether round trip and reconnect. The reconnect pass checks private book counts through the actual menus.

After recording the results, stop the dedicated test server cleanly using its console. Restart that same server with the same world and mod JAR. Keep its playerdata and private loot records together. Once it is ready, run the final verification.

```powershell
.\qa\Run-MultiplayerProbe.ps1 @common -Phase VerifyFamilyRestart
```

The restart pass checks the previously opened state and private remainder in every row inventory. Every phase prints its private rendezvous directory under `build/qa-client/rendezvous`. Review each client's screenshots, logs and `*-failed.txt` evidence as well as its final `*-verified.txt`. The launcher's completion check covers all three client processes, completion files and failure markers. Full-frame inspection remains necessary to evaluate geometry and colors. Each of the three clients has a 2.7 GiB heap limit. Reserve memory for all three processes and the dedicated server.

With Pillow 10.1 or newer, `tools/review_family_frames.py --families <RenderOne-profile> <RenderTwo-profile> <RenderThree-profile> --output <review-directory>` creates a contact sheet for each fixture and a CSV index. Pass `--restart` with the three restart profiles to include that phase. Partial runs still produce the sheets and index, with missing or unreadable frames marked and a nonzero exit status.

### Focused Quark spruce test

Use a newly staged client and an isolated row whose spruce chest at (100, 160, 72) has never been opened by the selected account. Grant operator to the exact case-sensitive offline player name after its first login, or verify that the server's operator entry already matches that player's saved UUID. The account needs the server's teleport and creative-mode commands.

With the individual launcher, pass the usual profile, install, Java, candidate and probe paths and hashes, a new rendezvous directory, and `-Player SpruceWitness` for the centered view. For RenderTwo's original near-edge camera, use `-Player RenderTwo -FocusSpruce` against a separately provisioned copy of the pre-row world. Each run checks the unopened HUD, opens the real 27-slot private menu, withdraws two books, verifies an empty cursor and one remaining book, and checks the first on-target rendered frame after close. It also checks the settled HUD and crosses the native targeting edge on foot without opening again. Compare the screenshots and corresponding render rays in `logs/latest.log`. This case records supplemental frames separately from the original three-player Families run.

## Transfer contents

The integrated lifecycle test runs two RLCraft JVMs in succession using one newly staged profile. Pass `-IntegratedServerProbe <reobfuscated server-probe JAR>` to the individual launcher with its normal paths and artifact pins. It creates a new single-player world, verifies five private fixtures, quits, then opens the same save and rechecks the private slots and the ordinary control chest. Use the saved starter's recorded coordinates for the arrival test. On the individual launcher, `-ArrivalWorld <stopped lifecycle world> -ArrivalPosition 607,4,-970 -ArrivalCases starter` clones the exact December 3 world and checks the first focused frame and normal click. Select `moving` or `mimic` for their dedicated cases. With another generated world, supply its own observed coordinates.

On a copy of the stopped dedicated world where RenderTwo still has one spruce book, use `-Player RenderTwo -Rendezvous <new directory> -VerifyOpenDisconnect` to test the open-window disconnect. An acknowledgement sent after the last-item pickup establishes server processing before the break. The second JVM uses the same account, then checks both inventories and the cursor. The first failed run's acknowledgement can also be passed to a fresh client through `-ResumeOpenDisconnect` with its original rendezvous. [Desktop observations and evidence](desktop-client-regressions.md)

Carry the project source, this evidence directory, the original QA screenshots, and the documented test-only JARs with their hashes. To resume the exact saved state, privately transfer the stopped disposable server world and its synthetic playerdata according to the server handoff. The Windows client profiles, launcher account files, private CurseForge metadata, loaded libraries, runtime DLLs, full logs, resource-pack caches and third-party mod JARs can be recreated from the receiving desktop's own installation. None are needed in source control.
