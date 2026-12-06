package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.container.GuardedChestContainer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import static com.mechgaming.lootr4rlcraft.serverprobe.CompatibilityProbe.require;

/** Read-only observation from before the first client joins through the second client logout. */
public final class SocketLogoutProbe {
    private static final Logger LOG = LogManager.getLogger("lootr-socket");
    private static SocketLogoutProbe active;
    private int playerJoins;
    private int bookSpawns;
    private boolean acknowledged;
    private boolean settled;
    private boolean restored;
    private int departures;

    static void arm() {
        require(active == null, "Socket observer already armed");
        active = new SocketLogoutProbe();
        MinecraftForge.EVENT_BUS.register(active);
        LOG.info("SOCKET_ARMED watching the spruce logout area");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void entity(EntityJoinWorldEvent event) {
        Entity entity = event.getEntity();
        if (event.getWorld().isRemote || entity.dimension != 0) return;
        if (entity instanceof EntityPlayer && "RenderTwo".equals(entity.getName())) playerJoins++;
        if (entity instanceof EntityItem && ((EntityItem) entity).getItem().getItem() == Items.BOOK
                && Math.abs(entity.posX - 100.5) < 32 && Math.abs(entity.posZ - 69.2) < 32) {
            bookSpawns++;
            LOG.error("SOCKET_BOOK_SPAWN pos={} canceled={}", entity.getPosition(), event.isCanceled());
        }
    }

    @SubscribeEvent
    public void command(CommandEvent event) {
        if (!(event.getSender() instanceof EntityPlayer) || !"RenderTwo".equals(event.getSender().getName())
                || !"say".equals(event.getCommand().getName()) || event.getParameters().length != 1
                || !event.getParameters()[0].startsWith("lootr-menu-check-")) return;
        EntityPlayer player = (EntityPlayer) event.getSender();
        if (!(player.openContainer instanceof GuardedChestContainer)) return;
        ContainerChest menu = (ContainerChest) player.openContainer;
        ItemStack cursor = player.inventory.getItemStack();
        acknowledged = cursor.getItem() == Items.BOOK && cursor.getCount() == 1
                && books(player.inventory) == 28 && books(menu.getLowerChestInventory()) == 0;
        LOG.info("SOCKET_ACK guarded=true held={} cursor={} private={} ok={}",
                books(player.inventory), cursor, books(menu.getLowerChestInventory()), acknowledged);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!acknowledged || !"RenderTwo".equals(event.player.getName())) return;
        departures++;
        if (departures == 1) settled = recovered(event.player);
        LOG.info("SOCKET_LOGOUT departure={} held={} cursor={} bookSpawns={}",
                departures, books(event.player.inventory), event.player.inventory.getItemStack(), bookSpawns);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (departures != 1 || !"RenderTwo".equals(event.player.getName())) return;
        restored = recovered(event.player);
        LOG.info("SOCKET_LOGIN recovered={} bookSpawns={}", restored, bookSpawns);
    }

    private static boolean recovered(EntityPlayer player) {
        return books(player.inventory) == 29 && player.inventory.getItemStack().isEmpty();
    }

    private static int books(IInventory inventory) {
        int total = 0;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack.getItem() == Items.BOOK) total += stack.getCount();
        }
        return total;
    }

    static void report() {
        SocketLogoutProbe result = active;
        require(result != null, "Arm the socket observer before joining");
        MinecraftForge.EVENT_BUS.unregister(result);
        active = null;
        boolean pass = result.acknowledged && result.settled && result.restored && result.departures == 2
                && result.playerJoins >= 2 && result.bookSpawns == 0;
        LOG.info("SOCKET_RESULT pass={} acknowledged={} settled={} restored={} departures={} playerJoins={} bookSpawns={}",
                pass, result.acknowledged, result.settled, result.restored, result.departures, result.playerJoins, result.bookSpawns);
        require(pass, "Incomplete socket custody or native book drop");
    }
}
