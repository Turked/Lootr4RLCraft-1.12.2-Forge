# Desktop client regressions, December 2–3, 2026

The runs used Minecraft 1.12.2, Forge 14.23.5.2860 and RLCraft 2.9.3. Paths below are relative to the project root. The private QA profiles retain the original PNGs and logs.

## Immediate spruce HUD

The November 27 Families run retained 209 of 210 expected frames. RenderTwo failed its immediate opened-HUD assertion on Quark spruce. That probe read the previous rendered HUD together with the current client tick's ray. Minecraft 1.12.2 calculates a separate ray for each tick and again for the interpolated render. The historic failure log captured the tick's hit at x=100.06366515922024 and had no corresponding render ray or framebuffer. Its exact cause remains undetermined.

The corrected probe checks the HUD and ray together in the render callback, saves the first on-target frame after closing, checks the settled HUD, and crosses the target edge on foot. Neither run required chunk reloading. Both real players started from three books in 27 private slots and withdrew two, leaving one. Both first post-close frames showed gray trim and an opened HUD while the native lid was still raised. Off-target frames had empty HUDs. The first on-target frames after crossing the edge had opened HUDs.

| Run | Product / probe SHA-256 | Profile and first post-close PNG SHA-256 |
| --- | --- | --- |
| Centered SpruceWitness in the existing stock test world | `F67C7B9B2ACDDAEF5420FB74FA92FFBB4DBA54BD02EBC2CC6F4C9D845CCB1B0A` / `E9F037198BCE600B82CFA8D2364B44DDBCFFB1C2EA2DCDB01C44CD5B083DC25C` | `build/qa-client/run-20261202-192742-139-SpruceWitness`, `DED3C868603FE6105BF73B20F62F58A73CB4F6392ED3FAFD84C8F2788B1DE52E` |
| RenderTwo from original camera x=100.06940708926952, y=160, z=69.2, yaw=0, pitch=18, in a fresh copy of the pre-row baseline | `CE62AD9220FF4EF9D0B3F9874C0B44698975C7FA72723CD4D142B1D5501276D2` / `08E177595FE05EE0609779F538D945C658F9368DDB06D7E58B81E158393E25D0` | `build/qa-client/run-20261202-193137-777-RenderTwo`, `9F9EDDA28F7B6CF3B9F504A78B78DE7951B840315405B80F536B36890320D817` |

The stock run's initial setup attempt stopped before reaching the fixture because its earlier operator entry had a different case-sensitive offline UUID. Its failed marker is retained in `build/qa-client/rendezvous/SpruceWitness-20261202-first`. The second run used the same probe and product with the correct operator UUID.

## Single-player world creation and reload

Product `CE62AD…76D2` and client probe `3763041319475B4E48DA0AFBD7D29A170EC4666397B4A8E5049AA11F5CB443A8` created a fresh integrated world, quit cleanly, then relaunched it in a second JVM. The original profile is `build/qa-client/run-20261203-083939-915-RenderProbe`. Its initial server/client log is `integrated-initial.log`. The second session uses `logs/latest.log`. Both completion markers are present.

| Family | Private slots | Original books | After withdrawal and reload |
| --- | ---: | ---: | ---: |
| Quark birch | 27 | 3 | 2 |
| Rustic item barrel | 27 | 3 | 2 |
| Charm crate | 9 | 3 | 2 |
| Charm bookshelf chest | 9 | 3 | 2 |
| Double Rustic cabinet | 54 | 3 | 2 |

The five withdrawn books remained in the player's inventory. The 54-slot cabinet moved its stack between slot 27 and slot 0 across the two halves. Both halves matched on reopening. A separate ordinary chest retained its native menu and its seven paper items through both sessions. Visual inspection of the fifteen unopened, opened and reload frames found gold, gray and gray indicators on the five native models respectively. The additional seven cabinet frames record the two halves and menus. The profile contains `screenshots` and `integrated-families-review.jpg`.

## First arrival at a generated starter chest

Vanilla generated the chest at (607,4,-970) in the integrated lifecycle world. Before the first visit, its saved tile retained its native `minecraft:chests/spawn_bonus_chest` and seed, a Lootr pending-registration marker, and Locks generation phase 1. A fresh client loaded a separate copy of that saved world, verified the target chunk was absent, then teleported directly into view. The player never clicked.

On `CE62AD…76D2`, the first frame with a native ray hit at tick 19 showed the original chest without a gold indicator or HUD. At tick 37 the stationary viewer saw both the gold indicator and the unopened HUD. The original evidence is in `build/qa-client/run-20261203-134054-259-RenderProbe`.

| Original screenshot | SHA-256 |
| --- | --- |
| `screenshots/arrival-starter-first-target.png` | `F5F7CECBA1446CD0A8E8AC7F83CEE7359A6E272B159A6899B809B68448024351` |
| `screenshots/arrival-starter-first-gold.png` | `20A8599C1500ED8A6F69154F5F986AC0840AB2F8128AFA9A2C9178AF972086D9` |

## Moving chest minecart

Product `CE62AD…76D2`, client probe `FD4D13F26358A6D12AEF10BA9B947BE674BCEF45550383FF531C4844A374AB17`. The integrated client tracked the same cart UUID `0c983685-436f-4c10-9c90-0dbfdbfaae27` moving in both directions. The first targeted frame showed the native cart and gold indicator. The rolling gold frame preceded the first open of its 27-slot menu containing three books. The rolling gray frame followed that open and shows the seal attached to the displaced cart. The log records the previous and current positions for each moving frame. Originals are under `build/qa-client/run-20261203-203238-519-RenderProbe/screenshots`.

The same run placed and enrolled a new Mimic test chest in an already watched chunk and immediately aimed at it. Its first targeted frame showed the vanilla body with an empty HUD. Its native click did not run on that attempt. The capture is `arrival-mimic-before.png`.

## Newly placed blocks in watched chunks

Two independent copies of the single-player world reproduced the first-target failure on product `2841F32143C501211B17721CADB0308966B0CDF13814A9CD2AD0072D4AA5486E`. The test created a native chest at (142,160,72), enrolled it with a dungeon table, and targeted it immediately. The read-only observer in `run-20261204-183348-757-RenderProbe` recorded the unopened indicator delta **before** the native chest block packet. In the first targeted frame the indicator's stored tile was null, while the native chest tile already existed. The client's replacement guard therefore suppressed the HUD and overlay and requested a new snapshot. The first-frame PNG SHA-256 is `C4324875342F014B81F8F74581BA68CC73D3FFA6DD21997E9617F01C07AC6B16`.

At enrollment, the server now flushes vanilla's pending block changes from the watched chunk before sending the private status. It collects the viewers of both halves and sends each viewer one update per half. The client continues to reject stale tile identities. The focused test uses `-ArrivalCases mimic` with a copy of the lifecycle world. In this disposable JVM it temporarily sets RLArtifacts' unlooted-chest Mimic probability to one for the native survival click.

On December 5, corrected product `D10CC8F6D885D24C611CF133EDF47FDDBB1CBB35151F544D1FFF5084542DD39C` passed with the same instrumented probe `ABDB14563BBC7553477980A8E524F342E89D4845E82A11913A55547618B3875E`. The native block arrived before the delta. The stored and live tile were the same object. The first on-target frame visibly shows the original chest with gold trim and the unopened HUD. Its original file is `build/qa-client/run-20261205-022207-173-RenderProbe/screenshots/arrival-mimic-before.png`, SHA-256 `D74EF90329A804641B57F55C376CFE155148D87918A4EC9B0E142B53F8F0B527`. The later tick-based image in this profile was captured from the preceding framebuffer.

## Dedicated disconnect with a carried stack

Product `CE62AD…76D2`. With RenderTwo's original private spruce menu open, the client received the server's chat acknowledgement sent after picking up the last book. Local counts at the break were one on the cursor, zero in private storage and two in the player inventory. The same-process reconnect crashed in the Minecraft client while queued vanilla packets were still arriving after world unload. A fresh client independently reopened the actual private menu. It found zero private books, two player books and an empty cursor. Inspection of the region data found one age-zero book entity at (100.5,161.31999999284744,69.2), the logout position. This was a real drop into the world.

The first client's evidence is under `build/qa-client/run-20261203-133645-857-RenderTwo`, the fresh client's under `build/qa-client/run-20261203-203237-278-RenderTwo`, and the original cursor and failure markers in `build/qa-client/rendezvous/OpenMenuDisconnect-20261203`. The two-process regression now closes the connection with the menu still open, ends the first JVM and reconnects the same account in a fresh JVM.

The corrected product SHA-256 was `2841F32143C501211B17721CADB0308966B0CDF13814A9CD2AD0072D4AA5486E`. The server acknowledged one book on the open menu cursor at 06:45 on December 4, with 28 in the player's inventory and zero private. A fresh RenderTwo JVM at 11:58 reopened the same 27-slot private spruce menu with all 29 held, zero private and an empty cursor. The handshake receipts are in `build/qa-client/rendezvous/MenuDisconnectFix-20261204`; use `run-20261204-064039-465-RenderTwo` and `run-20261204-115602-844-RenderTwo` for both client logs. The reconnect's client probe SHA-256 was `6CD8CEDF9ED80869EA4E920C15D59330076D5848EC1AE3731A56C07337A747D8`.

The saved spruce UUID was `cd350f84-ddef-4c36-baba-2c7504a59675` in both worlds. Per-player checkpoints and the chunk mirror agreed. The three players' held/private balances before and after were 14/2 → 14/2, 28/1 → 29/0, and 42/0 → 42/0. Other viewers' allocations matched, all three persisted cursors were clear, and neither world contained a dropped book in the 3×3 chunks around the fixture. Reproduce the check from the project directory.

```powershell
python tools/check_disconnect_trial.py build/qualification/desktop-resume-2026-11-27/CandidateWorld2 build/qualification/menu-disconnect-fixed-2026-12-04/CandidateWorld2
```
