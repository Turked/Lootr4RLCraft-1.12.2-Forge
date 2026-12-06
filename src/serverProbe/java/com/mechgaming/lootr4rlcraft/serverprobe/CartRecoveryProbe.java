package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.cart.CartEvents;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Exercises real cart interactions and the independent entity, world-ledger and player saves. */
final class CartRecoveryProbe {
    private static final Logger LOG = LogManager.getLogger("lootr-cart-probe");
    private static final ResourceLocation TABLE = new ResourceLocation("lootrqa:cart_crash");

    static void run(String command, WorldServer world, EntityPlayerMP[] actors) throws Exception {
        Path directory = world.getSaveHandler().getWorldDirectory().getCanonicalFile().toPath();
        check("CrashTrial".equals(directory.getFileName().toString()), "Cart trial requires an isolated CrashTrial");
        Path idsFile = directory.resolve("data/cart-trial-ids.txt");
        if ("cart-baseline".equals(command)) {
            check(!Files.exists(idsFile) && !world.disableLevelSaving, "Fresh trial required");
            Path table = directory.resolve("data/loot_tables/lootrqa/cart_crash.json");
            Files.createDirectories(table.getParent());
            Files.write(table, ("{\"pools\":[{\"name\":\"fruit\",\"rolls\":1,\"entries\":[{\"type\":\"item\","
                    + "\"name\":\"minecraft:apple\",\"functions\":[{\"function\":\"set_count\",\"count\":5}]}]}]}")
                    .getBytes(StandardCharsets.UTF_8));
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < actors.length; i++) {
                BlockPos pos = position(world, i);
                world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
                world.setBlockState(pos, Blocks.RAIL.getDefaultState());
                EntityMinecartChest cart = new EntityMinecartChest(world, pos.getX() + .5, pos.getY() + .1, pos.getZ() + .5);
                if (i == 1) cart.setLootTable(TABLE, 83475L);
                else cart.setInventorySlotContents(14, new ItemStack(Items.APPLE, 5));
                check(world.spawnEntity(cart), "Could not spawn the ordinary cart");
                if (i == 2) CartEvents.convert(world, cart, true);
                actors[i].inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 2));
                world.getSaveHandler().getPlayerNBTManager().writePlayerData(actors[i]);
                ids.add(cart.getUniqueID().toString());
            }
            world.saveAllChunks(true, null);
            world.flushToDisk();
            Files.write(idsFile, ids, StandardCharsets.UTF_8);
            LOG.info("CART_BASELINE two ordinary carts and one managed cart saved");
            return;
        }
        List<String> ids = Files.readAllLines(idsFile, StandardCharsets.UTF_8);
        check(ids.size() == actors.length, "Incomplete baseline");
        boolean arm = "cart-arm".equals(command);
        check(!arm || world.disableLevelSaving, "Arming requires save-off");
        for (int step = 0; step < ids.size(); step++) {
            // Persist the newer world-ledger control before enrolling either player-first cart.
            int i = arm ? (step + 2) % ids.size() : step;
            world.getChunkFromBlockCoords(position(world, i));
            EntityMinecartChest cart = (EntityMinecartChest) world.getEntityFromUuid(UUID.fromString(ids.get(i)));
            check(cart != null, "Missing saved cart " + i);
            EntityPlayerMP player = actors[i];
            check(world.getSaveHandler().getPlayerNBTManager().readPlayerData(player) != null, "Missing player file");
            player.setPosition(cart.posX, cart.posY, cart.posZ + 1);
            if (arm && i != 2) CartEvents.convert(world, cart, i == 0);
            if (arm) cart.setInventorySlotContents(5, new ItemStack(Items.IRON_INGOT, 3));
            player.interactOn(cart, EnumHand.MAIN_HAND);
            check(player.openContainer instanceof ContainerChest, "Denied cart " + i);
            IInventory menu = ((ContainerChest) player.openContainer).getLowerChestInventory();
            check("lootr".equals(menu.getDisplayName().getUnformattedText()), "Opening native public cart " + i);
            if (arm) {
                check(count(menu, Items.APPLE) == 5 && count(menu, Items.EMERALD) == 0, "Original allocation changed");
                player.openContainer.slotClick(menu.getSizeInventory() + 27, 0, ClickType.QUICK_MOVE, player);
                for (int slot = 0; slot < menu.getSizeInventory(); slot++) {
                    if (menu.getStackInSlot(slot).getItem() == Items.APPLE)
                        player.openContainer.slotClick(slot, 0, ClickType.QUICK_MOVE, player);
                }
                check(count(player.inventory, Items.APPLE) == 5 && count(menu, Items.EMERALD) == 2, "Transfers failed");
                if (i < 2) world.getSaveHandler().getPlayerNBTManager().writePlayerData(player);
                // The first two entities now have a sealed durable origin but their allocations
                // are absent from the baseline world ledger. Keep autosaves off until termination.
                if (i == 2) {
                    world.getMapStorage().saveAllData();
                    world.getChunkProvider().chunkLoader.saveChunk(world, world.getChunkFromBlockCoords(position(world, i)));
                    world.getChunkProvider().chunkLoader.flush();
                }
            } else {
                int held = count(player.inventory, Items.APPLE), deposit = count(menu, Items.EMERALD);
                LOG.info("CART_STATE scenario={} playerApples={} privateApples={} privateEmeralds={} playerEmeralds={} physicalIron={}",
                        i, held, count(menu, Items.APPLE), deposit, count(player.inventory, Items.EMERALD), count(cart, Items.IRON_INGOT));
                check(held == (i < 2 ? 5 : 0) && held + count(menu, Items.APPLE) == 5
                        && deposit == (i < 2 ? 2 : 0) && deposit + count(player.inventory, Items.EMERALD) == 2
                        && count(cart, Items.APPLE) == 0 && count(cart, Items.EMERALD) == 0
                        && count(cart, Items.IRON_INGOT) == 3, "Item conservation failed in cart " + i);
            }
            player.closeScreen();
        }
        LOG.info(arm ? "CART_ARMED" : "CART_RESULT passed=3/3");
    }

    private static BlockPos position(WorldServer world, int i) {
        BlockPos spawn = world.getSpawnPoint();
        return new BlockPos(((spawn.getX() >> 4) + i) * 16 + 8, 218, (spawn.getZ() >> 4) * 16 + 8);
    }

    private static int count(IInventory inventory, Item item) {
        int result = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.getItem() == item) result += stack.getCount();
        }
        return result;
    }

    private static void check(boolean valid, String reason) {
        if (!valid) throw new IllegalStateException(reason);
    }
}
