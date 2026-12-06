package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import org.apache.logging.log4j.LogManager;
import static com.mechgaming.lootr4rlcraft.serverprobe.CompatibilityProbe.require;
import static com.mechgaming.lootr4rlcraft.serverprobe.CompatibilityProbe.requirePrivate;

/** Uses the installed dedicated server's disconnect handler, player files and Forge login listeners. */
final class LogoutOpenProbe {
    static void run(WorldServer world, Supplier<EntityPlayerMP[]> factory) {
        BlockPos pos = new BlockPos(-243, 226, 222);
        while (pos.getY() < 250 && !world.isAirBlock(pos)) pos = pos.up(2);
        require(pos.getY() < 250, "No empty logout fixture position");
        String label = "Disconnect " + UUID.randomUUID();
        world.setBlockState(pos, Blocks.CHEST.getDefaultState());
        TileEntityChest tile = (TileEntityChest) world.getTileEntity(pos);
        tile.setInventorySlotContents(0, new ItemStack(Items.BOOK, 5).setStackDisplayName(label));
        ContainerLoot.convert(world, pos, true);
        EntityPlayerMP[] initial = factory.get();
        EntityPlayerMP leaving = initial[0];
        world.getSaveHandler().getPlayerNBTManager().readPlayerData(leaving);
        IInventory menu = open(world, leaving, pos);
        require(count(menu, label) == 5 && leaving.inventory.getItemStack().isEmpty(), "Invalid starting allocation");
        leaving.openContainer.slotClick(0, 1, ClickType.PICKUP, leaving);
        require(count(menu, label) == 2 && leaving.inventory.getItemStack().getCount() == 3, "Split before disconnect failed");
        leaving.connection.onDisconnect(new TextComponentString("Controlled disposable disconnect with open private window"));
        require(droppedBooks(world, pos, label) == 0, "Disconnect dropped a named book into the world");
        EntityPlayerMP returning = factory.get()[0];
        require(world.getSaveHandler().getPlayerNBTManager().readPlayerData(returning) != null, "Missing native player file on reconnect");
        FMLCommonHandler.instance().firePlayerLoggedIn(returning);
        require(count(returning.inventory, label) == 3 && returning.inventory.getItemStack().isEmpty(), "Lost or duplicated saved cursor");
        require(count(open(world, returning, pos), label) == 2, "Private balance changed across disconnect");
        returning.closeScreen();
        require(count(returning.inventory, label) == 3, "Reopening changed the recovered inventory");
        require(count(open(world, initial[1], pos), label) == 5, "Another player inherited a withdrawn balance");
        initial[1].closeScreen();
        require(droppedBooks(world, pos, label) == 0, "Reconnection left a named book in the world");
        LogManager.getLogger("lootr-logout").info("LOGOUT_OPEN_PASS native NetHandlerPlayServer disconnect with private window open and three named books on cursor; new player instance read disk and received three books, two private remained, independent peer retained five and no named books appeared in the world");
    }

    private static int droppedBooks(WorldServer world, BlockPos pos, String name) {
        return world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(pos).grow(8)).stream()
                .map(EntityItem::getItem)
                .filter(stack -> stack.getItem() == Items.BOOK && name.equals(stack.getDisplayName()))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static IInventory open(WorldServer world, EntityPlayerMP actor, BlockPos pos) {
        actor.setPosition(pos.getX() + .5, pos.getY(), pos.getZ() + 1);
        actor.interactionManager.processRightClickBlock(actor, world, actor.getHeldItemMainhand(), EnumHand.MAIN_HAND,
                pos, EnumFacing.SOUTH, .5F, .5F, .5F);
        return requirePrivate(actor);
    }

    private static int count(IInventory inventory, String name) {
        int result = 0;
        for (int i = 0; i < inventory.getSizeInventory(); ++i) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack.getItem() == Items.BOOK && name.equals(stack.getDisplayName())) result += stack.getCount();
        }
        return result;
    }
}
