package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.chest.LockAccess;
import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.ClickType;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkWatchEvent;
import org.apache.logging.log4j.LogManager;
import static com.mechgaming.lootr4rlcraft.serverprobe.CompatibilityProbe.item;
import static com.mechgaming.lootr4rlcraft.serverprobe.CompatibilityProbe.require;
import static com.mechgaming.lootr4rlcraft.serverprobe.CompatibilityProbe.requirePrivate;

/** Resume the actual saved eligible starter from the original first-sight red run. */
final class StarterPendingProbe {
    private static final BlockPos STARTER = new BlockPos(607, 4, -970);
    private static final ResourceLocation TABLE = new ResourceLocation("minecraft:chests/spawn_bonus_chest");
    private static final long SEED = 6155829991934503600L;

    private static final String WITHDRAWN = "QA withdrawn starter";
    private static final BlockPos ORDINARY = STARTER.up(5);
    private static ItemStack withdrawalKey;

    static void withdraw(WorldServer world, EntityPlayerMP[] actors) throws Exception {
        arm(world, actors);
        TileEntityChest tile = (TileEntityChest) world.getTileEntity(STARTER);
        withdrawalKey = item("KEY");
        CompatibilityProbe.addLock(world, STARTER, withdrawalKey);
        require(!LockAccess.canOpen(world, STARTER), "Actual native padlock did not attach");
        tile.setLootTable(null, 0L);
        tile.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 2).setStackDisplayName(WITHDRAWN));
        tile.markDirty();
        require(world.isAirBlock(ORDINARY), "Occupied ordinary control");
        world.setBlockState(ORDINARY, Blocks.CHEST.getDefaultState());
        TileEntityChest ordinary = (TileEntityChest) world.getTileEntity(ORDINARY);
        ordinary.setInventorySlotContents(0, new ItemStack(Items.BOOK, 4));
        for (EntityPlayerMP actor : actors) {
            click(world, actor, STARTER, ItemStack.EMPTY);
            require(actor.openContainer == actor.inventoryContainer && !ContainerLoot.open(actor, STARTER),
                    "Changed source bypassed its native lock or manufactured a private grant");
        }
        require(!tile.getTileData().hasKey("lootr4rlcraft:pending_registration") && !ContainerLoot.isManaged(tile)
                && tile.getStackInSlot(0).getCount() == 2 && WITHDRAWN.equals(tile.getStackInSlot(0).getDisplayName()),
                "Withdrawal changed the native inventory or retained pending provenance");
        LogManager.getLogger("lootr-starter").info("STARTER_WITHDRAW_PASS same physical tile left private tracking; two named emeralds unchanged, zero private grants, retained actual padlock denied all three actors");
    }

    static void status(WorldServer world) {
        LogManager.getLogger("lootr-starter").info("STARTER_PHASE ready={}", LockAccess.worldgenReady(world.getChunkFromBlockCoords(STARTER)));
    }

    static void verifyWithdrawal(WorldServer world, EntityPlayerMP[] actors) {
        require(withdrawalKey != null && LockAccess.worldgenReady(world.getChunkFromBlockCoords(STARTER)),
                "Native Locks has not finished the withdrawal trial");
        TileEntityChest tile = (TileEntityChest) world.getTileEntity(STARTER);
        click(world, actors[0], STARTER, withdrawalKey);
        require(LockAccess.canOpen(world, STARTER), "Matching real key did not unlock the withdrawn tile");
        click(world, actors[0], STARTER, ItemStack.EMPTY);
        require(actors[0].openContainer instanceof ContainerChest
                && ((ContainerChest) actors[0].openContainer).getLowerChestInventory() == tile, "Withdrawal returned a replacement or private window");
        actors[0].openContainer.slotClick(0, 1, ClickType.PICKUP, actors[0]);
        require(actors[0].inventory.getItemStack().getCount() == 1 && tile.getStackInSlot(0).getCount() == 1, "Native withdrawal was not conserved");
        actors[0].closeScreen();
        click(world, actors[1], STARTER, ItemStack.EMPTY);
        require(((ContainerChest) actors[1].openContainer).getLowerChestInventory() == tile && tile.getStackInSlot(0).getCount() == 1,
                "Second actor did not see the legitimate remaining shared emerald");
        actors[1].closeScreen();
        TileEntityChest ordinary = (TileEntityChest) world.getTileEntity(ORDINARY);
        click(world, actors[2], ORDINARY, ItemStack.EMPTY);
        require(actors[2].openContainer instanceof ContainerChest
                && ((ContainerChest) actors[2].openContainer).getLowerChestInventory() == ordinary
                && ordinary.getStackInSlot(0).getCount() == 4 && !ContainerLoot.isManaged(ordinary)
                && !ordinary.getTileData().hasKey("lootr4rlcraft:pending_registration"), "Ordinary control became private");
        actors[2].closeScreen();
        LogManager.getLogger("lootr-starter").info("STARTER_WITHDRAW_READY_PASS actual Locks completed, matching key opened ordinary physical starter, one emerald transferred and the next player saw the shared remaining one; neighboring unproven block retained ordinary four-book menu");
    }

    static void arm(WorldServer world, EntityPlayerMP[] actors) {
        int cx = STARTER.getX() >> 4, cz = STARTER.getZ() >> 4;
        for (int x = cx - 1; x <= cx + 2; x++) for (int z = cz - 1; z <= cz + 2; z++) {
            world.getChunkFromChunkCoords(x, z);
        }
        Chunk chunk = world.getChunkFromBlockCoords(STARTER);
        TileEntityChest tile = (TileEntityChest) world.getTileEntity(STARTER);
        require(tile != null && !ContainerLoot.isManaged(tile) && !LockAccess.worldgenReady(chunk)
                && tile.getTileData().hasKey("lootr4rlcraft:pending_registration", 10), "Expected original pending, unsealed starter before the actual Locks pass");
        require(TABLE.equals(tile.getLootTable()) && seed(tile) == SEED, "Wrong original bonus table or seed");
        for (EntityPlayerMP actor : actors) {
            MinecraftForge.EVENT_BUS.post(new ChunkWatchEvent.Watch(chunk, actor));
            click(world, actor, STARTER, ItemStack.EMPTY);
            require(actor.openContainer == actor.inventoryContainer && !ContainerLoot.open(actor, STARTER), "Early actor got native or private access");
            require(!ContainerLoot.isManaged(tile) && TABLE.equals(tile.getLootTable()) && seed(tile) == SEED, "An early event consumed the native source");
        }
        LogManager.getLogger("lootr-starter").info("STARTER_PENDING_PASS three actual native watch events then immediate block activations; three denied menus and private direct opens; physical spawn_bonus_chest table and seed {} remained unchanged", SEED);
    }

    static void verify(WorldServer world, EntityPlayerMP[] actors) throws Exception {
        Chunk chunk = world.getChunkFromBlockCoords(STARTER);
        TileEntityChest tile = (TileEntityChest) world.getTileEntity(STARTER);
        require(LockAccess.worldgenReady(chunk) && ContainerLoot.isManaged(tile), "Native Locks or enrollment has not completed");
        boolean locked = !LockAccess.canOpen(world, STARTER);
        if (locked) {
            for (EntityPlayerMP actor : actors) {
                click(world, actor, STARTER, ItemStack.EMPTY);
                require(actor.openContainer == actor.inventoryContainer, "Native lock leaked a menu");
            }
            ItemStack key = item("KEY");
            try (Stream<?> locks = (Stream<?>) Class.forName("melonslise.locks.common.util.LocksUtil")
                    .getMethod("intersecting", World.class, BlockPos.class).invoke(null, world, STARTER)) {
                Object lockable = locks.findFirst().get();
                ItemStack original = (ItemStack) lockable.getClass().getField("stack").get(lockable);
                Class.forName("melonslise.locks.common.item.LockingItem").getMethod("copyId", ItemStack.class, ItemStack.class)
                        .invoke(null, original, key);
            }
            click(world, actors[0], STARTER, key);
            require(LockAccess.canOpen(world, STARTER), "Matching native key did not unlock");
        }
        // Qualify the regular chest outcome; actual winning and losing Mimic paths have independent fixtures.
        Object config = Class.forName("artifacts.common.ModConfig").getField("general").get(null);
        Field odds = config.getClass().getField("unlootedChestMimicRatio");
        double previous = odds.getDouble(config);
        try {
            odds.setDouble(config, Double.MIN_VALUE);
            for (EntityPlayerMP actor : actors) {
                Map<BlockPos, Boolean> before = new HashMap<>();
                ContainerLoot.collectViews(actor, chunk, before, new HashMap<>());
                require(Boolean.FALSE.equals(before.get(STARTER)), "First denied click altered a player's opened state");
                click(world, actor, STARTER, ItemStack.EMPTY);
                IInventory inventory = requirePrivate(actor);
                require(inventory.getSizeInventory() == 27 && !inventory.isEmpty(), "Private native starter roll missing");
                actor.closeScreen();
                Map<BlockPos, Boolean> after = new HashMap<>();
                ContainerLoot.collectViews(actor, chunk, after, new HashMap<>());
                require(Boolean.TRUE.equals(after.get(STARTER)), "Successful private open did not synchronize");
            }
        } finally {
            odds.setDouble(config, previous);
        }
        LogManager.getLogger("lootr-starter").info("STARTER_READY_PASS actual Locks completed; attachedLocked={} three previously unopened actors received their own nonempty 27-slot native bonus inventories and opened flags", locked);
    }

    private static long seed(TileEntityChest tile) { return tile.writeToNBT(new NBTTagCompound()).getLong("LootTableSeed"); }

    private static void click(WorldServer world, EntityPlayerMP actor, BlockPos pos, ItemStack hand) {
        actor.setPosition(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5);
        actor.setHeldItem(EnumHand.MAIN_HAND, hand);
        actor.interactionManager.processRightClickBlock(actor, world, hand, EnumHand.MAIN_HAND, pos, EnumFacing.NORTH, .5F, .5F, 0);
    }
}
