package com.mechgaming.lootr4rlcraft.qa;

import com.google.common.util.concurrent.ListenableFuture;
import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.gen.feature.WorldGeneratorBonusChest;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Two stock-pack JVMs open the same single-player save. The second never provisions fixtures. */
public final class IntegratedLifecycleProbe {
    private static final Logger LOG = LogManager.getLogger("LootrIntegratedProbe");
    private static final String WORLD = "CandidateWorld2";
    private static final BlockPos ORDINARY = new BlockPos(148, 160, 72);
    private final boolean reload;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final String name = mc.getSession().getUsername();
    private final FamilySweep families;
    private String phase = "title", hud = "";
    private int age;
    private int rowChecks;
    private ListenableFuture<?> setup;
    private volatile TileEntity bonus;
    private boolean recordedBonus;

    IntegratedLifecycleProbe(String mode) {
        reload = "reload".equals(mode);
        if (!reload && !"initial".equals(mode)) throw new IllegalArgumentException(mode);
        families = new FamilySweep(mc.mcDataDir, name, 1, false, 4, 6, 10, 11, 13);
    }

    @SubscribeEvent
    public void created(AttachCapabilitiesEvent<TileEntity> event) {
        if (reload || bonus != null || !(event.getObject() instanceof TileEntityChest)) return;
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            if (frame.getClassName().equals(WorldGeneratorBonusChest.class.getName())) {
                bonus = event.getObject();
                break;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void hud(RenderGameOverlayEvent.Text event) {
        hud = String.join(" ", event.getLeft());
        families.sampleText(mc, hud);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void rendered(RenderGameOverlayEvent.Post event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.ALL) families.completedFrame(mc);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || "done".equals(phase)) return;
        try {
            if (++age > 2400) throw new IllegalStateException("Timeout in " + phase + " HUD [" + hud + "] ray " + mc.objectMouseOver);
            if ("title".equals(phase)) {
                if (age < 40 || mc.currentScreen == null) return;
                File level = new File(mc.mcDataDir, "saves/" + WORLD + "/level.dat");
                require(reload == level.isFile(), "Wrong initial/reload world state " + level);
                WorldSettings settings = reload ? null : new WorldSettings(826189, GameType.CREATIVE, false,
                        false, WorldType.FLAT).enableCommands().enableBonusChest();
                next("join");
                mc.launchIntegratedServer(WORLD, WORLD, settings);
                return;
            }
            MinecraftServer server = mc.getIntegratedServer();
            if (mc.player == null || server == null) return;
            switch (phase) {
                case "join":
                    if (age < 60) return;
                    mc.displayGuiScreen(null);
                    final UUID playerId = mc.player.getUniqueID();
                    setup = server.callFromMainThread(() -> {
                        WorldServer world = server.getWorld(0);
                        if (!reload) {
                            world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
                            world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                            world.setWorldTime(6000);
                            require(world.isAirBlock(ORDINARY), "Ordinary fixture position occupied");
                            world.setBlockState(ORDINARY.down(), Blocks.STONE.getDefaultState());
                            world.setBlockState(ORDINARY.north(3).down(), Blocks.STONE.getDefaultState());
                            world.setBlockState(ORDINARY, Blocks.CHEST.getDefaultState());
                            ((IInventory) world.getTileEntity(ORDINARY)).setInventorySlotContents(0, new ItemStack(Items.PAPER, 7));
                            world.getTileEntity(ORDINARY).markDirty();
                            require(server.getCommandManager().executeCommand(server, "lootrqa row") == 1, "Cannot provision native row");
                        }
                        EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(playerId);
                        player.connection.setPlayerLocation(103.5, 160, 69.2, 0, 18);
                        return null;
                    });
                    next("prepared");
                    break;
                case "prepared":
                    if (!setup.isDone()) return;
                    setup.get();
                    if (age % 20 != 0) return;
                    require(++rowChecks < 50, "Server probe failed to provision the row");
                    setup = server.callFromMainThread(() -> ContainerLoot.isManaged(server.getWorld(0)
                            .getTileEntity(new BlockPos(140, 161, 72))));
                    next("row");
                    break;
                case "row":
                    if (!setup.isDone()) return;
                    if (!Boolean.TRUE.equals(setup.get())) { next("prepared"); return; }
                    families.begin(reload ? "server-restart" : "initial");
                    next("family");
                    break;
                case "family":
                    if (!families.tick(mc, hud)) return;
                    mc.player.sendChatMessage("/tp " + name + " 148.5 160 69.2 0 18");
                    next("ordinary-look");
                    break;
                case "ordinary-look":
                    RayTraceResult ray = mc.objectMouseOver;
                    if (age < 25 || ray == null || ray.typeOfHit != RayTraceResult.Type.BLOCK
                            || !ORDINARY.equals(ray.getBlockPos())) return;
                    require(!hud.contains("Lootr"), "Ordinary player storage showed a managed label");
                    mc.playerController.processRightClickBlock(mc.player, mc.world, ORDINARY, ray.sideHit, ray.hitVec, EnumHand.MAIN_HAND);
                    next("ordinary-menu");
                    break;
                case "ordinary-menu":
                    if (age < 20 || !(mc.player.openContainer instanceof ContainerChest)) return;
                    IInventory ordinary = ((ContainerChest) mc.player.openContainer).getLowerChestInventory();
                    require(ordinary.getSizeInventory() == 27 && !"lootr".equals(ordinary.getDisplayName().getUnformattedText())
                            && ordinary.getStackInSlot(0).getItem() == Items.PAPER && ordinary.getStackInSlot(0).getCount() == 7,
                            "Ordinary seven-paper chest lost its native menu or contents");
                    mc.player.closeScreen();
                    setup = server.callFromMainThread(() -> {
                        require(!ContainerLoot.isManaged(server.getWorld(0).getTileEntity(ORDINARY)), "Ordinary chest enrolled");
                        if (!reload && bonus != null && bonus.getWorld() == server.getWorld(0)) {
                            recordedBonus = ContainerLoot.isManaged(bonus);
                            LOG.info("Native bonus generator tile {} managed={}", bonus.getPos(), recordedBonus);
                        }
                        return null;
                    });
                    next("save");
                    break;
                case "save":
                    if (!setup.isDone()) return;
                    setup.get();
                    String message = (reload ? "reload" : "initial") + ": five real private menus, ordinary seven-paper menu, "
                            + mc.player.inventory.mainInventory.stream().filter(s -> s.getItem() == Items.BOOK)
                                    .mapToInt(ItemStack::getCount).sum() + " carried books, bonus confirmed=" + recordedBonus;
                    require(mc.player.inventory.mainInventory.stream().filter(s -> s.getItem() == Items.BOOK)
                            .mapToInt(ItemStack::getCount).sum() == 5, "Expected exactly five withdrawn books");
                    Files.write(new File(mc.mcDataDir, "integrated-" + (reload ? "reload" : "initial") + "-passed.txt").toPath(),
                            message.getBytes(StandardCharsets.UTF_8));
                    LOG.info(message);
                    next("done");
                    mc.shutdown();
                    break;
                default: throw new IllegalStateException(phase);
            }
        } catch (Exception failure) {
            LOG.error("Integrated probe failed during " + phase, failure);
            try { Files.write(new File(mc.mcDataDir, "integrated-" + (reload ? "reload" : "initial") + "-failed.txt").toPath(),
                    (phase + " " + failure).getBytes(StandardCharsets.UTF_8)); } catch (Exception e) { LOG.error("Saving failure", e); }
            next("done");
            mc.shutdown();
        }
    }

    private void next(String next) { phase = next; age = 0; }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
