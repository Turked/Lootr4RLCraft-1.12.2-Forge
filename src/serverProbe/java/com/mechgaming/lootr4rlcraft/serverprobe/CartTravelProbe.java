package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.cart.CartEvents;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Native entity travel and hopper behavior on the installed server pack. */
final class CartTravelProbe {
    private static final Logger LOG = LogManager.getLogger("lootr-cart-probe");

    static void run(WorldServer world, EntityPlayerMP[] players) throws Exception {
        check(world.getSaveHandler().getWorldDirectory().getName().matches("CartTravelTrial(-[0-9]+)?"),
                "Dedicated cart travel world required");
        BlockPos p = new BlockPos((world.getSpawnPoint().getX() >> 4) * 16 + 14, 218, world.getSpawnPoint().getZ());
        check(world.isAirBlock(p) && world.isAirBlock(p.down()), "Fixture already occupied");
        world.setBlockState(p.down(), Blocks.HOPPER.getDefaultState());
        EntityMinecartChest cart = new EntityMinecartChest(world, p.getX() + .5, p.getY(), p.getZ() + .5);
        cart.setInventorySlotContents(0, new ItemStack(Items.BOOK, 3));
        check(world.spawnEntity(cart), "Could not create travel cart");
        UUID cartId = cart.getUniqueID();
        CartEvents.convert(world, cart, true);
        cart.setInventorySlotContents(7, new ItemStack(Items.IRON_INGOT, 1));
        TileEntityHopper hopper = (TileEntityHopper) world.getTileEntity(p.down());
        check(TileEntityHopper.pullItems(hopper), "Hopper could not extract the physical ingot from the cart");
        check(!TileEntityHopper.pullItems(hopper) && hopper.getStackInSlot(0).getItem() == Items.IRON_INGOT
                && cart.isEmpty(), "Cart physical extraction reached private stock");
        cart.setInventorySlotContents(7, new ItemStack(Items.STICK, 4));
        for (int i = 0; i < players.length; i++) {
            EntityPlayerMP player = players[i];
            IInventory menu = open(cart, player);
            check(matches(menu, 0, 3), "Wrong initial allocation");
            player.openContainer.slotClick(0, 0, ClickType.PICKUP, player);
            for (int n = 0; n < i; n++) player.openContainer.slotClick(17, 1, ClickType.PICKUP, player);
            player.openContainer.slotClick(0, 0, ClickType.PICKUP, player);
            check(matches(menu, 0, 3 - i) && matches(menu, 17, i), "Private slot moves failed");
            player.closeScreen();
        }
        IInventory oldWindow = open(cart, players[0]);
        BlockPos destination = p.east(18);
        world.setBlockState(destination.down(), Blocks.STONE.getDefaultState());
        cart.move(MoverType.SELF, 18, 0, 0);
        world.updateEntityWithOptionalForce(cart, false);
        check(cart.chunkCoordX == destination.getX() >> 4 && !oldWindow.isUsableByPlayer(players[0]),
                "Old cart window remained in reach after moving across chunks");
        players[0].closeScreen();
        verifyBalances(cart, players);
        LOG.info("CART_TRAVEL PASS native hopper isolated the physical buffer; cross-chunk move invalidated the old window");

        WorldServer nether = world.getMinecraftServer().getWorld(-1);
        BlockPos landing = new BlockPos(p.getX(), 88, p.getZ());
        nether.getChunkFromBlockCoords(landing);
        EntityMinecartChest there = travel(cart, nether, landing);
        check(there.getUniqueID().equals(cartId) && there != cart && there.world == nether && cart.isDead, "Lost cart identity in Nether");
        for (EntityPlayerMP player : players) {
            // These three loopback server-side actors keep their real player checkpoints.
            player.setWorld(nether);
            player.dimension = -1;
            player.interactionManager.setWorld(nether);
        }
        verifyBalances(there, players);
        there.setInventorySlotContents(7, new ItemStack(Items.STICK, 2));
        LOG.info("CART_TRAVEL PASS native Nether arrival kept the UUID, buffer and three private inventories");
        MinecraftForge.EVENT_BUS.register(new ReturnTrip(world, there, players, p, destination));
    }

    // WorldServer retires the original entity from its UUID map during its entity tick.
    // A second transfer issued inside the first console command cannot spawn the returning
    // entity in vanilla. Issue the return once, after observing that native lifecycle event.
    public static final class ReturnTrip {
        private final WorldServer home;
        private final EntityMinecartChest there;
        private final EntityPlayerMP[] players;
        private final BlockPos start, destination;
        private int ticks;

        ReturnTrip(WorldServer home, EntityMinecartChest there, EntityPlayerMP[] players, BlockPos start, BlockPos destination) {
            this.home = home;
            this.there = there;
            this.players = players;
            this.start = start;
            this.destination = destination;
        }

        @SubscribeEvent
        public void homeTick(TickEvent.WorldTickEvent event) {
            if (event.world != home || event.phase != TickEvent.Phase.END) return;
            if (home.getEntityFromUuid(there.getUniqueID()) != null && ++ticks < 40) return;
            MinecraftForge.EVENT_BUS.unregister(this);
            try {
                check(home.getEntityFromUuid(there.getUniqueID()) == null, "Overworld did not retire the outbound UUID");
                returnToOverworld(home, there, players, start, destination);
            } catch (RuntimeException failure) {
                LOG.error("CART_TRAVEL FAIL return leg", failure);
            }
        }
    }

    private static void returnToOverworld(WorldServer world, EntityMinecartChest there, EntityPlayerMP[] players,
            BlockPos p, BlockPos destination) {
        UUID cartId = there.getUniqueID();
        EntityMinecartChest returned = travel(there, world, destination);
        for (EntityPlayerMP player : players) {
            player.setWorld(world);
            player.dimension = 0;
            player.interactionManager.setWorld(world);
        }
        check(returned.getUniqueID().equals(cartId) && returned.getStackInSlot(7).getCount() == 2,
                "Cart identity or public buffer changed returning from Nether");
        verifyBalances(returned, players);
        EntityMinecartChest replacement = new EntityMinecartChest(world, p.getX() + .5, p.getY(), p.getZ() + .5);
        check(world.spawnEntity(replacement) && !replacement.getUniqueID().equals(cartId), "Missing ordinary replacement");
        check(CartEvents.inspect(world, replacement).endsWith("physical inventory"), "Ordinary replacement inherited managed identity");
        players[0].setPosition(replacement.posX, replacement.posY, replacement.posZ + 1);
        players[0].interactOn(replacement, EnumHand.MAIN_HAND);
        check(players[0].openContainer instanceof ContainerChest
                && ((ContainerChest) players[0].openContainer).getLowerChestInventory() == replacement
                && replacement.isEmpty(), "Ordinary replacement inherited loot");
        players[0].closeScreen();
        LOG.info("CART_TRAVEL PASS native Nether round trip kept UUID, public buffer and all three private windows; ordinary replacement stayed empty");
    }

    private static EntityMinecartChest travel(EntityMinecartChest cart, WorldServer world, BlockPos destination) {
        Entity entity = cart.changeDimension(world.provider.getDimension(), (target, moving, yaw) ->
                moving.setLocationAndAngles(destination.getX() + .5, destination.getY(), destination.getZ() + .5, yaw, 0));
        check(entity instanceof EntityMinecartChest && world.getEntityFromUuid(cart.getUniqueID()) == entity,
                "Native destination did not accept the transferred cart");
        return (EntityMinecartChest) entity;
    }

    private static IInventory open(EntityMinecartChest cart, EntityPlayerMP player) {
        player.setPosition(cart.posX, cart.posY, cart.posZ + 1);
        player.interactOn(cart, EnumHand.MAIN_HAND);
        check(player.openContainer instanceof ContainerChest, "Managed cart did not open");
        IInventory menu = ((ContainerChest) player.openContainer).getLowerChestInventory();
        check("lootr".equals(menu.getDisplayName().getUnformattedText()), "Unexpected cart menu");
        return menu;
    }

    private static void verifyBalances(EntityMinecartChest cart, EntityPlayerMP[] players) {
        for (int i = 0; i < players.length; i++) {
            IInventory menu = open(cart, players[i]);
            check(matches(menu, 0, 3 - i) && matches(menu, 17, i), "Private allocations changed in transit");
            players[i].closeScreen();
        }
    }

    private static boolean matches(IInventory inv, int slot, int books) {
        ItemStack stack = inv.getStackInSlot(slot);
        return books == 0 ? stack.isEmpty() : stack.getItem() == Items.BOOK && stack.getCount() == books;
    }

    private static void check(boolean valid, String reason) {
        if (!valid) throw new IllegalStateException(reason);
    }
}
