package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.cart.CartEvents;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureMineshaftPieces;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Observe a stock mineshaft before the product's join hook and compare against its native same-seed source. */
@Mod.EventBusSubscriber(modid = "lootrserverprobe")
public final class NaturalCartProbe {
    private static final Logger LOG = LogManager.getLogger("lootr-cart-probe");
    private static final Map<UUID, NaturalCartProbe> originals = new LinkedHashMap<>();
    private final BlockPos pos;
    private final ResourceLocation table;
    private final long seed;
    private final String generator;

    static void begin(WorldServer world, EntityPlayerMP[] players) {
        check(trial(world), "Use a disposable CartNaturalTrial world");
        // Spawning the pack's start area places real mineshaft carts before console commands are available.
        check(!originals.isEmpty(), "No native mineshaft cart was observed while the pack generated spawn");
        Map<UUID, NaturalCartProbe> sample = new LinkedHashMap<>(originals);
        for (Map.Entry<UUID, NaturalCartProbe> entry : sample.entrySet()) {
            NaturalCartProbe origin = entry.getValue();
            world.getChunkFromBlockCoords(origin.pos);
            EntityMinecartChest cart = (EntityMinecartChest) world.getEntityFromUuid(entry.getKey());
            check(cart != null && origin.seed != 0 && cart.getLootTable() == null && cart.isEmpty()
                    && CartEvents.inspect(world, cart).contains("managed, 27 private slots"), "Naturally generated cart unavailable or unsealed");
            for (EntityPlayerMP player : players) origin.compareNative(cart, player, world);
            LOG.info("CART_NATURAL_MATCH generator={} table={} seed={} uuid={} pos={} players={} slots=27",
                    origin.generator, origin.table, origin.seed, cart.getUniqueID(), cart.getPosition(), players.length);
        }
        LOG.info("CART_NATURAL PASS carts={} players={} slots=27", sample.size(), players.length);
    }

    private NaturalCartProbe(EntityMinecartChest cart, String generator) {
        this.pos = cart.getPosition();
        this.table = cart.getLootTable();
        this.seed = cart.writeToNBT(new NBTTagCompound()).getLong("LootTableSeed");
        this.generator = generator;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void joining(EntityJoinWorldEvent event) {
        if (!(event.getEntity() instanceof EntityMinecartChest) || !(event.getWorld() instanceof WorldServer)
                || !trial((WorldServer)event.getWorld())) return;
        EntityMinecartChest cart = (EntityMinecartChest) event.getEntity();
        if (!LootTableList.CHESTS_ABANDONED_MINESHAFT.equals(cart.getLootTable())) return;
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            String generator = frame.getClassName();
            if (generator.equals(StructureMineshaftPieces.Corridor.class.getName())
                    || generator.startsWith("com.yungnickyoung.minecraft.bettermineshafts.world.generator.pieces.")) {
                originals.putIfAbsent(cart.getUniqueID(), new NaturalCartProbe(cart, generator));
                return;
            }
        }
    }

    private static boolean trial(WorldServer world) {
        return world.provider.getDimension() == 0
                && world.getSaveHandler().getWorldDirectory().getName().matches("CartNaturalTrial(-[0-9]+)?");
    }

    private void compareNative(EntityMinecartChest found, EntityPlayerMP player, WorldServer world) {
        EntityMinecartChest nativeControl = new EntityMinecartChest(world, found.posX, found.posY, found.posZ);
        nativeControl.setLootTable(table, seed);
        nativeControl.addLoot(player);
        player.setPosition(found.posX, found.posY, found.posZ + 1);
        player.interactOn(found, EnumHand.MAIN_HAND);
        check(player.openContainer instanceof ContainerChest, "Generated cart denied private interaction");
        IInventory menu = ((ContainerChest) player.openContainer).getLowerChestInventory();
        check(menu.getSizeInventory() == 27 && "lootr".equals(menu.getDisplayName().getUnformattedText())
                && !menu.isEmpty(), "Generated cart did not open a populated private menu");
        for (int i = 0; i < menu.getSizeInventory(); i++) {
            check(ItemStack.areItemStacksEqual(nativeControl.getStackInSlot(i), menu.getStackInSlot(i)),
                    "Native loot mismatch at slot " + i);
        }
        player.closeScreen();
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }
}
