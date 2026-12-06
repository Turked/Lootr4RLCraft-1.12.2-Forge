package com.mechgaming.lootr4rlcraft.qa;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Real camera, HUD and server-backed menus for the row made by the dedicated-server fixture. */
final class FamilySweep {
    private static final String[] TYPES = {"single", "double", "trapped", "quark-spruce", "quark-birch",
            "rustic-cabinet", "rustic-barrel", "charm-barrel", "variedcommodities-barrel", "minecart",
            "charm-crate", "charm-bookshelf", "locked-single", "double-cabinet"};
    private static final Logger LOG = LogManager.getLogger("LootrFamilyProbe");
    private final File markers;
    private final String name;
    private final int take;
    private final boolean focusSpruce;
    private final int[] selection;
    private String pass, step;
    private int index, age;
    private int playerBooksBefore;
    private int cabinetSource, cabinetOtherSlot;
    private ItemStack[] cabinetContents;
    private boolean textDelivered, framePointing, shown, firstPostClose;
    private String frameHud, frameRay;
    private RuntimeException frameFailure;

    FamilySweep(File markers, String name, int take, boolean focusSpruce) {
        this(markers, name, take, focusSpruce, focusSpruce ? new int[]{3} : new int[0]);
    }

    FamilySweep(File markers, String name, int take, boolean focusSpruce, int... selection) {
        this.markers = markers;
        this.name = name;
        this.take = take;
        this.focusSpruce = focusSpruce;
        this.selection = selection;
    }

    void begin(String passName) {
        pass = passName;
        index = selection.length == 0 ? 0 : selection[0];
        enter("move");
    }

    boolean allUnloaded(Minecraft mc) {
        for (int n = 0; n < TYPES.length; n++) {
            if (mc.world.getChunkProvider().getLoadedChunk((88 + n * 4) >> 4, 72 >> 4) != null) return false;
        }
        return true;
    }

    boolean tick(Minecraft mc, String hud) throws IOException {
        if (finished()) return true;
        if (frameFailure != null) throw frameFailure;
        String family = TYPES[index];
        boolean initial = "initial".equals(pass);
        boolean verifyInventory = "reconnect".equals(pass) || "server-restart".equals(pass);
        boolean cabinet = "double-cabinet".equals(family);
        int x = 88 + index * 4;
        BlockPos pos = new BlockPos(x, step.startsWith("upper-") ? 161 : 160, 72);
        RayTraceResult hit = mc.objectMouseOver;
        boolean pointing = pointingAtFixture(hit);
        if (++age > 2400) throw new IllegalStateException("Timed out at " + pass + "/" + family + "/" + step
                + ", pointing=" + pointing + ", HUD=" + hud);
        switch (step) {
            case "move":
                aim(mc, x, false);
                enter("look");
                break;
            case "look":
                if (!shown || !pointing) break;
                if (initial || verifyInventory) {
                    if (hit.entityHit != null) mc.playerController.interactWithEntity(mc.player, hit.entityHit, EnumHand.MAIN_HAND);
                    else mc.playerController.processRightClickBlock(mc.player, mc.world, pos, hit.sideHit, hit.hitVec, EnumHand.MAIN_HAND);
                    enter("menu");
                } else {
                    advanceFixture();
                    enter("move");
                }
                break;
            case "menu":
                if (age < 20 || !(mc.player.openContainer instanceof ContainerChest)) break;
                ContainerChest menu = (ContainerChest) mc.player.openContainer;
                IInventory lower = menu.getLowerChestInventory();
                String title = lower.getDisplayName().getUnformattedText();
                int expectedSlots = expectedSlots(family);
                int expected = initial ? 3 : 3 - take;
                int actual = books(lower);
                require("lootr".equals(title) && lower.getSizeInventory() == expectedSlots,
                        "Expected menu 'lootr' with " + expectedSlots + " slots, got '" + title + "' with "
                                + lower.getSizeInventory() + " slots, " + actual + " books");
                require(actual == expected, "Expected " + expected + " private books, got " + actual);
                LOG.info("{} {} {} has {} private slots, {} books, menu '{}'", name, family, pass, expectedSlots, actual, title);
                if (initial) {
                    int source = 0;
                    while (source < lower.getSizeInventory() && lower.getStackInSlot(source).getItem() != Items.BOOK) source++;
                    require(source < lower.getSizeInventory() && lower.getStackInSlot(source).getCount() == 3,
                            "Fixture lacks a single stack of 3 books in " + family);
                    if (cabinet) {
                        cabinetSource = source;
                        cabinetOtherSlot = source < 27 ? 53 : 0;
                        require(lower.getStackInSlot(cabinetOtherSlot).isEmpty() && mc.player.inventory.getItemStack().isEmpty(),
                                "Double cabinet move requires an empty opposite slot and cursor");
                        cabinetContents = snapshot(lower);
                        cabinetContents[cabinetOtherSlot] = cabinetContents[cabinetSource];
                        cabinetContents[cabinetSource] = ItemStack.EMPTY;
                        capture(mc, family, "lower-original-menu", hud);
                        mc.playerController.windowClick(menu.windowId, cabinetSource, 0, ClickType.PICKUP, mc.player);
                        mc.playerController.windowClick(menu.windowId, cabinetOtherSlot, 0, ClickType.PICKUP, mc.player);
                        enter("cabinet-moved");
                    } else {
                        takeBooks(mc, menu, source, source);
                    }
                } else if (cabinet) {
                    cabinetContents = snapshot(lower);
                    mc.player.closeScreen();
                    enter("upper-move");
                } else {
                    mc.player.closeScreen();
                    enter("leave");
                }
                break;
            case "cabinet-moved":
                if (age < 20) break;
                assertCabinet(mc, "lower after move");
                mc.player.closeScreen();
                enter("upper-move");
                break;
            case "upper-move":
            case "lower-return":
                boolean upper = "upper-move".equals(step);
                aim(mc, x, upper);
                enter(upper ? "upper-look" : "lower-look");
                break;
            case "upper-look":
            case "lower-look":
                if (!shown || !pointing) break;
                mc.playerController.processRightClickBlock(mc.player, mc.world, pos, hit.sideHit, hit.hitVec, EnumHand.MAIN_HAND);
                enter("upper-look".equals(step) ? "upper-menu" : "lower-menu");
                break;
            case "upper-menu":
            case "lower-menu":
                if (age < 20 || !(mc.player.openContainer instanceof ContainerChest)) break;
                ContainerChest cabinetMenu = assertCabinet(mc, step);
                capture(mc, family, pass + "-" + step, hud);
                if (initial && "upper-menu".equals(step)) {
                    // Return the remainder to its original slot while performing the normal 1/2/3 withdrawals.
                    ItemStack remainder = cabinetContents[cabinetOtherSlot].copy();
                    remainder.setCount(3 - take);
                    cabinetContents[cabinetSource] = remainder.isEmpty() ? ItemStack.EMPTY : remainder;
                    cabinetContents[cabinetOtherSlot] = ItemStack.EMPTY;
                    takeBooks(mc, cabinetMenu, cabinetOtherSlot, cabinetSource);
                } else {
                    mc.player.closeScreen();
                    enter(initial ? "opened" : "leave");
                }
                break;
            case "transfer":
                if (age < 25) break;
                require(mc.player.openContainer instanceof ContainerChest, "Private menu closed during transfer");
                int remaining = books(((ContainerChest) mc.player.openContainer).getLowerChestInventory());
                int playerBooks = books(mc.player.inventory);
                ItemStack cursor = mc.player.inventory.getItemStack();
                require(remaining == 3 - take && playerBooks == playerBooksBefore + take && cursor.isEmpty(),
                        "After taking " + take + " expected " + (3 - take) + " private books, "
                                + (playerBooksBefore + take) + " player books and an empty cursor; got "
                                + remaining + ", " + playerBooks + " and " + cursor);
                mc.player.closeScreen();
                enter(cabinet ? "lower-return" : "opened");
                break;
            case "opened":
                if (!shown) break;
                Files.write(new File(markers, family + "-" + name + "-opened.txt").toPath(),
                        ("remaining=" + (3 - take)).getBytes(StandardCharsets.UTF_8));
                if (focusSpruce) {
                    mc.player.sendChatMessage("/tp " + name + " 99.9 160 69.2 0 18");
                    enter("edge-outside");
                } else enter("leave");
                break;
            case "edge-outside":
                if (!shown) break;
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), true);
                enter("edge-crossing");
                break;
            case "edge-crossing":
                if (pointing && !framePointing)
                    LOG.info("{} old cross-time check: tick ray {}, preceding frame ray {}, preceding HUD [{}]",
                            name, hit, frameRay, frameHud);
                if (!shown) break;
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), false);
                enter("leave");
                break;
            case "leave":
                if (age < 4) break;
                advanceFixture();
                enter("move");
                break;
            default: throw new IllegalStateException(step);
        }
        if (!focusSpruce && ("look".equals(step) || "opened".equals(step)
                || "upper-look".equals(step) || "lower-look".equals(step))) {
            // Nearby clients can displace a player while the menu is open. Track the fixture
            // from the actual camera position, leaving the intentional edge-crossing test alone.
            double dx = x + 0.5 - mc.player.posX;
            double dz = 72.5 - mc.player.posZ;
            double dy = ("upper-look".equals(step) ? 161.5 : 160.5)
                    - mc.player.posY - mc.player.getEyeHeight();
            mc.player.rotationYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            mc.player.rotationPitch = (float) Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz)));
            mc.player.prevRotationYaw = mc.player.rotationYaw;
            mc.player.prevRotationPitch = mc.player.rotationPitch;
        }
        return finished();
    }

    private boolean finished() { return index >= TYPES.length; }

    private void advanceFixture() {
        index++;
        if (selection.length == 0) return;
        for (int next : selection) {
            if (next >= index) {
                index = next;
                return;
            }
        }
        index = TYPES.length;
    }

    private boolean pointingAtFixture(RayTraceResult hit) {
        if (hit == null) return false;
        int x = 88 + index * 4;
        if ("minecart".equals(TYPES[index])) return hit.entityHit instanceof EntityMinecartChest
                && Math.abs(hit.entityHit.posX - (x + 0.5)) < 1 && Math.abs(hit.entityHit.posZ - 72.5) < 1;
        BlockPos pos = new BlockPos(x, step.startsWith("upper-") ? 161 : 160, 72);
        return hit.typeOfHit == RayTraceResult.Type.BLOCK && pos.equals(hit.getBlockPos());
    }

    void sampleText(Minecraft mc, String hud) {
        if (step == null || finished()) return;
        textDelivered = true;
        frameHud = hud;
        frameRay = String.valueOf(mc.objectMouseOver);
        framePointing = pointingAtFixture(mc.objectMouseOver);
    }

    // Forge renders the HUD with its interpolated mouse ray. A client tick has a different ray.
    // Check the pair before the rendered framebuffer is replaced, then let the tick perform input.
    void completedFrame(Minecraft mc) {
        if (step == null || finished()) return;
        if (!textDelivered) {
            frameHud = "";
            frameRay = String.valueOf(mc.objectMouseOver);
            framePointing = pointingAtFixture(mc.objectMouseOver);
        }
        textDelivered = false;
        if (mc.player == null || mc.currentScreen != null || frameFailure != null || shown) return;
        String family = TYPES[index];
        String stage;
        String expected = "Opened";
        switch (step) {
            case "look":
                if (age < 25 || !framePointing) return;
                if ("initial".equals(pass) && !focusSpruce && take > 1
                        && !new File(markers, family + "-RenderOne-opened.txt").isFile()
                        && !new File(markers, family + "-RenderOne-initial-failed.txt").isFile()) return;
                if ("initial".equals(pass)) expected = "Unopened";
                stage = "initial".equals(pass) ? "unopened" : pass;
                break;
            case "upper-look":
            case "lower-look":
                if (age < 25 || !framePointing) return;
                stage = pass + "-" + step;
                break;
            case "opened":
                if (!framePointing) {
                    if (focusSpruce && !firstPostClose) LOG.info("{} post-close off target: {} HUD [{}]", name, frameRay, frameHud);
                    return;
                }
                stage = firstPostClose ? "opened" : "opened-first-frame";
                if (firstPostClose && age < 18) return;
                break;
            case "edge-outside":
                if (Math.abs(mc.player.posX - 99.9) > .001) return;
                if (framePointing) return; // Teleport may arrive before the view interpolates.
                stage = "edge-outside";
                expected = null;
                break;
            case "edge-crossing":
                if (!framePointing) return;
                stage = "edge-first-hit";
                break;
            default: return;
        }
        LOG.info("{} {} {} tickAge={} render ray {} HUD [{}]", name, family, stage, age, frameRay, frameHud);
        boolean matches = expected == null ? !frameHud.contains("Lootr") : frameHud.contains(expected);
        if (!matches) {
            capture(mc, family, stage + "-failed", frameHud);
            frameFailure = new IllegalStateException("Unexpected HUD in " + stage + ": " + frameHud + ", render ray=" + frameRay);
            return;
        }
        if ("opened-first-frame".equals(stage)) {
            if (focusSpruce) capture(mc, family, stage, frameHud);
            firstPostClose = true;
        } else {
            capture(mc, family, stage, frameHud);
            shown = true;
        }
    }

    private void aim(Minecraft mc, int x, boolean upper) {
        if (focusSpruce && "RenderTwo".equals(name)) {
            // The original failure recorded this camera position, looking along the chest's west edge.
            mc.player.sendChatMessage("/tp " + name + " 100.06940708926952 160 69.2 0 18");
            return;
        }
        double offset = (take - 2) * 1.3;
        mc.player.sendChatMessage("/tp " + name + " " + (x + 0.5 + offset) + " 160 69.2 "
                + Math.toDegrees(Math.atan2(offset, 3.3)) + (upper ? " 2" : " 18"));
    }

    private void takeBooks(Minecraft mc, ContainerChest menu, int source, int remainderSlot) {
        int dest = menu.getLowerChestInventory().getSizeInventory();
        while (dest < menu.inventorySlots.size() && menu.getSlot(dest).getHasStack()) dest++;
        require(dest < menu.inventorySlots.size(), "No empty player slot");
        playerBooksBefore = books(mc.player.inventory);
        mc.playerController.windowClick(menu.windowId, source, 0, ClickType.PICKUP, mc.player);
        for (int i = 0; i < 3 - take; i++)
            mc.playerController.windowClick(menu.windowId, remainderSlot, 1, ClickType.PICKUP, mc.player);
        mc.playerController.windowClick(menu.windowId, dest, 0, ClickType.PICKUP, mc.player);
        enter("transfer");
    }

    private static ItemStack[] snapshot(IInventory slots) {
        ItemStack[] result = new ItemStack[slots.getSizeInventory()];
        for (int i = 0; i < result.length; i++) result[i] = slots.getStackInSlot(i).copy();
        return result;
    }

    private ContainerChest assertCabinet(Minecraft mc, String half) {
        require(mc.player.openContainer instanceof ContainerChest, "Missing cabinet menu " + half);
        ContainerChest menu = (ContainerChest) mc.player.openContainer;
        IInventory slots = menu.getLowerChestInventory();
        require("lootr".equals(slots.getDisplayName().getUnformattedText()) && slots.getSizeInventory() == 54,
                "Expected private 54-slot cabinet at " + half);
        require(mc.player.inventory.getItemStack().isEmpty(), "Nonempty cursor after cabinet operation " + half);
        for (int i = 0; i < 54; i++) {
            require(ItemStack.areItemStacksEqual(cabinetContents[i], slots.getStackInSlot(i)),
                    "Cabinet " + half + " slot " + i + " expected " + cabinetContents[i] + ", got " + slots.getStackInSlot(i));
        }
        LOG.info("{} double-cabinet {} {} all 54 slots match; {} private books, source slot {}, opposite slot {}",
                name, pass, half, books(slots), cabinetSource, cabinetOtherSlot);
        return menu;
    }

    private void capture(Minecraft mc, String family, String stage, String hud) {
        LOG.info("{} {} {} HUD [{}] capture {}", name, family, stage, hud,
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, name + "-" + family + "-" + stage + ".png",
                        mc.displayWidth, mc.displayHeight, mc.getFramebuffer()).getUnformattedText());
    }

    void failed(Minecraft mc, RuntimeException failure) throws IOException {
        if ("edge-crossing".equals(step)) KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), false);
        String label = TYPES[index] + "-" + name + "-" + pass + "-failed";
        BlockPos target = new BlockPos(88 + index * 4, 160, 72);
        String details = failure + " at step=" + step + ", target=" + target + ", dimension=" + mc.player.dimension
                + ", camera=" + mc.player.getPositionVector() + ", yaw=" + mc.player.rotationYaw
                + ", pitch=" + mc.player.rotationPitch + ", hit=" + mc.objectMouseOver + ", screen=" + mc.currentScreen;
        LOG.error("Family check failed {}: {}", label, details, failure);
        Files.write(new File(markers, label + ".txt").toPath(), details.getBytes(StandardCharsets.UTF_8));
        if (mc.player.openContainer != mc.player.inventoryContainer) mc.player.closeScreen();
        advanceFixture();
        enter("move");
    }

    private static int books(IInventory inventory) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.getItem() == Items.BOOK) count += stack.getCount();
        }
        return count;
    }

    private static int expectedSlots(String family) {
        switch (family) {
            case "double":
            case "double-cabinet":
            case "variedcommodities-barrel":
                return 54;
            case "charm-crate":
            case "charm-bookshelf":
                return 9;
            default:
                return 27;
        }
    }

    private void enter(String next) {
        step = next;
        age = 0;
        shown = false;
        firstPostClose = false;
        frameFailure = null;
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
