package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.adapter.ContainerAdapters;
import com.mechgaming.lootr4rlcraft.chest.LockAccess;
import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import static com.mechgaming.lootr4rlcraft.serverprobe.CompatibilityProbe.*;

/** Actual Locks item use, permission transitions, paired interaction and native obstruction on stock blocks. */
final class LockBreadthProbe {
    private static final Logger LOG = LogManager.getLogger("lootr-lock-breadth");
    private static final String[] TYPES = {"minecraft:chest", "minecraft:chest", "minecraft:trapped_chest",
            "quark:custom_chest", "quark:custom_chest", "rustic:cabinet", "rustic:barrel", "charm:barrel",
            "variedcommodities:barrel", "charm:crate", "charm:bookshelf_chest", "rustic:cabinet"};

    static void run(WorldServer world, EntityPlayerMP[] actors, boolean doubleOnly) throws Exception {
        int passed = 0;
        int expected = doubleOnly ? 1 : TYPES.length;
        for (int i = doubleOnly ? 1 : 0; i < (doubleOnly ? 2 : TYPES.length); ++i) {
            try {
                BlockPos pos = new BlockPos(-254 + 3 * (i % 4), 224, 210 + 3 * (i / 4));
                while (pos.getY() < 248 && (!world.isAirBlock(pos) || !world.isAirBlock(pos.up())
                        || !world.isAirBlock(pos.east()) || !world.isAirBlock(pos.east().up())
                        || !world.isAirBlock(pos.up(2)))) pos = pos.up(3);
                require(pos.getY() < 248 && LockAccess.worldgenReady(world.getChunkFromBlockCoords(pos)), "Locks phase/space");
                checkFamily(world, actors, i, pos);
                passed++;
            } catch (Exception error) {
                LOG.error("LOCK_BREADTH_FAIL case={} family={}", i, TYPES[i], error);
            } finally {
                for (EntityPlayerMP actor : actors) {
                    actor.setSneaking(false);
                    if (actor.openContainer != actor.inventoryContainer) actor.closeScreen();
                    actor.inventory.setItemStack(ItemStack.EMPTY);
                    actor.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
                }
            }
        }
        LOG.info("LOCK_BREADTH_RESULT passed={}/{}", passed, expected);
        require(passed == expected, "See each LOCK_BREADTH_FAIL for its original assertion");
    }

    private static void checkFamily(WorldServer world, EntityPlayerMP[] actors, int i, BlockPos pos) throws Exception {
        String family = TYPES[i];
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(family));
        require(block != null && block != Blocks.AIR, "Missing block " + family);
        IBlockState state = block.getDefaultState();
        world.setBlockState(pos, state);
        BlockPos partner = i == 1 ? pos.east() : i == 11 ? pos.up() : pos;
        if (!partner.equals(pos)) {
            require(world.isAirBlock(partner), "Occupied partner");
            world.setBlockState(partner, i == 11 ? withTop(state, block.getBlockState().getProperty("top")) : state);
        }
        TileEntity tile = world.getTileEntity(pos);
        if (i == 3 || i == 4) {
            NBTTagCompound source = tile.writeToNBT(new NBTTagCompound());
            source.setString("type", i == 3 ? "spruce" : "birch");
            tile.readFromNBT(source);
            tile.markDirty();
        }
        EnumFacing face = EnumFacing.SOUTH;
        if ("rustic:cabinet".equals(family)) {
            for (IProperty<?> p : state.getPropertyKeys()) {
                if (p.getName().equals("facing")) face = (EnumFacing) state.getValue(p);
            }
        }
        ContainerAdapters.forEnrollment(tile).physical(tile).setInventorySlotContents(0, new ItemStack(Items.BOOK, 3));
        tile.markDirty();
        BlockPos lid = partner.up();
        require(world.isAirBlock(lid), "Occupied lid fixture");
        world.setBlockState(lid, Blocks.STONE.getDefaultState());
        interact(world, actors[1], pos, face, ItemStack.EMPTY);
        boolean ordinaryUnderCover = actors[1].openContainer != actors[1].inventoryContainer;
        actors[1].closeScreen();
        world.setBlockToAir(lid);

        ItemStack padlock = item("WOOD_LOCK");
        ItemStack key = item("KEY");
        Class.forName("melonslise.locks.common.item.LockingItem").getMethod("copyId", ItemStack.class, ItemStack.class)
                .invoke(null, padlock, key);
        position(actors[0], partner, face);
        actors[0].setHeldItem(EnumHand.MAIN_HAND, padlock);
        padlock.getItem().onItemUse(actors[0], world, partner, EnumHand.MAIN_HAND, face, .5F, .5F, .5F);
        boolean stockPlacement = !LockAccess.canOpen(world, partner);
        if (!stockPlacement) {
            require("charm:bookshelf_chest".equals(family), "Stock Locks refused the original block");
            addLock(world, partner, key);
        }
        Object attachment = attachment(world, partner);
        ContainerLoot.convert(world, pos, true);
        require(attachment == attachment(world, partner), "Enrollment replaced the native attachment");
        if (!pos.equals(partner)) require(ContainerLoot.isManaged(world.getTileEntity(partner)), "Missing managed partner");
        ItemStack wrongRing = ring(item("KEY"));
        interact(world, actors[1], partner, face, wrongRing);
        require(!LockAccess.canOpen(world, partner), "Unmatched ring unlocked");
        for (EntityPlayerMP actor : actors) {
            interact(world, actor, pos, face, ItemStack.EMPTY);
            require(actor.openContainer == actor.inventoryContainer && !opened(world, actor, pos), "Denied open changed private state");
            interact(world, actor, partner, face, ItemStack.EMPTY);
            require(actor.openContainer == actor.inventoryContainer, "Locked partner opened");
        }
        ItemStack matching = ring(key);
        interact(world, actors[0], partner, face, matching);
        require(LockAccess.canOpen(world, partner), "Placer's matching ring did not unlock");
        world.setBlockState(lid, Blocks.STONE.getDefaultState());
        interact(world, actors[1], pos, face, ItemStack.EMPTY);
        require(ordinaryUnderCover == (actors[1].openContainer != actors[1].inventoryContainer), "Managed lid obstruction differs from ordinary block");
        actors[1].closeScreen();
        world.setBlockToAir(lid);
        interact(world, actors[1], pos, face, ItemStack.EMPTY);
        IInventory first = requirePrivate(actors[1]);
        int slot = books(first);
        require(slot >= 0 && first.getStackInSlot(slot).getCount() == 3, "Private books missing");
        require(opened(world, actors[1], pos) && !opened(world, actors[2], pos), "Unlocked viewer leaked opened state");
        actors[0].setSneaking(true);
        interact(world, actors[0], partner, face, matching);
        actors[0].setSneaking(false);
        require(!LockAccess.canOpen(world, partner), "Ring did not relock with peer's menu open");
        actors[1].openContainer.slotClick(slot, 0, ClickType.PICKUP, actors[1]);
        require(actors[1].inventory.getItemStack().isEmpty() && first.getStackInSlot(slot).getCount() == 3,
                "Already open window moved an item after relock");
        actors[1].closeScreen();
        interact(world, actors[2], pos, face, ItemStack.EMPTY);
        require(actors[2].openContainer == actors[2].inventoryContainer && !opened(world, actors[2], pos), "Relock failed for third viewer");
        interact(world, actors[2], partner, face, matching);
        require(LockAccess.canOpen(world, partner), "Borrowed matching ring did not unlock for new holder");
        interact(world, actors[2], partner, face, ItemStack.EMPTY);
        IInventory second = requirePrivate(actors[2]);
        int secondSlot = books(second);
        require(secondSlot >= 0 && second.getStackInSlot(secondSlot).getCount() == 3, "Borrower private books missing");
        actors[2].openContainer.slotClick(secondSlot, 1, ClickType.PICKUP, actors[2]);
        require(second.getStackInSlot(secondSlot).getCount() == 1 && actors[2].inventory.getItemStack().getCount() == 2, "Borrower private split failed");
        interact(world, actors[1], pos, face, ItemStack.EMPTY);
        first = requirePrivate(actors[1]);
        require(first.getStackInSlot(books(first)).getCount() == 3, "Borrower transfer modified peer allocation");
        require(attachment == attachment(world, partner), "Key operations replaced native attachment");
        LOG.info("LOCK_BREADTH_PASS case={} family={} pair={} stockPlacement={} nativeUnderCover={} slots={} wrongRingDenied=true borrowedRingUnlocked=true relockDeniedOpenWindow=true independentViews=true",
                i, family, !pos.equals(partner), stockPlacement, ordinaryUnderCover, first.getSizeInventory());
    }

    private static ItemStack ring(ItemStack key) throws Exception {
        ItemStack ring = item("KEY_RING");
        IItemHandler contents = ring.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        require(contents != null && contents.insertItem(1, key.copy(), false).isEmpty() && !contents.getStackInSlot(1).isEmpty(),
                "Actual ring did not accept its key");
        return ring;
    }

    private static Object attachment(WorldServer world, BlockPos pos) throws Exception {
        try (Stream<?> locks = (Stream<?>) Class.forName("melonslise.locks.common.util.LocksUtil")
                .getMethod("intersecting", World.class, BlockPos.class).invoke(null, world, pos)) {
            Object[] all = locks.toArray();
            require(all.length == 1, "Expected exactly one native attachment");
            return all[0];
        }
    }

    private static <T extends Comparable<T>> IBlockState withTop(IBlockState state, IProperty<T> top) {
        return state.withProperty(top, top.parseValue("true").get());
    }

    private static int books(IInventory inventory) {
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            if (inventory.getStackInSlot(slot).getItem() == Items.BOOK) return slot;
        }
        return -1;
    }

    private static boolean opened(WorldServer world, EntityPlayerMP actor, BlockPos pos) {
        Map<BlockPos, Boolean> views = new HashMap<>();
        ContainerLoot.collectViews(actor, world.getChunkFromBlockCoords(pos), views, new HashMap<>());
        require(views.containsKey(pos), "Missing private view for managed block");
        return views.get(pos);
    }

    private static void position(EntityPlayerMP actor, BlockPos pos, EnumFacing face) {
        actor.setPosition(pos.getX() + .5 + face.getDirectionVec().getX(), pos.getY(), pos.getZ() + .5 + face.getDirectionVec().getZ());
    }

    private static void interact(WorldServer world, EntityPlayerMP actor, BlockPos pos, EnumFacing face, ItemStack stack) {
        position(actor, pos, face);
        actor.setHeldItem(EnumHand.MAIN_HAND, stack);
        actor.interactionManager.processRightClickBlock(actor, world, stack, EnumHand.MAIN_HAND, pos, face, .5F, .5F, .5F);
    }
}
