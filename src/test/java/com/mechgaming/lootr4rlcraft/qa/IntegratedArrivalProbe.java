package com.mechgaming.lootr4rlcraft.qa;

import com.google.common.util.concurrent.ListenableFuture;
import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import com.mechgaming.lootr4rlcraft.chest.LockAccess;
import com.mechgaming.lootr4rlcraft.Lootr4RLCraft;
import com.mechgaming.lootr4rlcraft.network.ChestViews;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.BlockRail;
import net.minecraft.block.BlockRailBase;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketMultiBlockChange;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Visits the saved virgin bonus chest, tracks a rolling chest cart, and clicks a real Mimic fixture. */
public final class IntegratedArrivalProbe {
    private static final Logger LOG = LogManager.getLogger("LootrArrivalProbe");
    private static final BlockPos CART = new BlockPos(124,160,72), MIMIC = new BlockPos(142,160,72);
    private final BlockPos starter;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final String cases = System.getProperty("lootr.arrivalCases", "all");
    private int age;
    private boolean firstStarter, starterGold, cartFirstTarget, cartInitialGold, cartFrame, mimicFrame;
    private String phase = "title", hud = "", starterFirstHud, mimicFirstHud;
    private UUID cartId;
    private double movementStart;
    private ListenableFuture<?> task;
    private Object settings;
    private Field chance;
    private double oldChance;
    private RuntimeException renderFailure;
    private volatile String firstUse;
    private volatile boolean starterReadyAtClick, starterUseCanceled;
    private boolean firstUseSent, secondUseSent;
    private volatile BlockPos placed;
    private Field nativeDelay;
    private int oldDelay;
    private TileEntityChest pendingServerTile;
    private TileEntity firstClientTile;
    private boolean withdrawnFrame;
    private boolean mimicEntityFrame;

    IntegratedArrivalProbe(String position) {
        String[] xyz = position.split(",");
        starter = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void text(RenderGameOverlayEvent.Text event) { hud = String.join(" ", event.getLeft()); }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void used(PlayerInteractEvent.RightClickBlock event) {
        if (event.getWorld().isRemote || !starter.equals(event.getPos()) || firstUse != null) return;
        boolean enrolled = ContainerLoot.isManaged(event.getWorld().getTileEntity(starter));
        starterReadyAtClick = enrolled;
        starterUseCanceled = event.isCanceled();
        firstUse = "enrolled=" + enrolled + ", Locks ready=" + LockAccess.worldgenReady(event.getWorld().getChunkFromBlockCoords(starter))
                + ", native accessible=" + LockAccess.canOpen(event.getWorld(), starter) + ", event canceled=" + event.isCanceled();
        LOG.info("First network starter use: {}", firstUse);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void frame(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL || mc.player == null || mc.currentScreen != null) return;
        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null) return;
        try {
            if ("placement-target".equals(phase) && !firstStarter && hit.typeOfHit == RayTraceResult.Type.BLOCK
                    && hit.getBlockPos().equals(placed)) {
                capture("pending-placement-first-target");
                LOG.info("Watched placement first native model cache: {}", cachedTile(placed));
                starterFirstHud = hud;
                firstStarter = true;
            } else if ("starter".equals(phase) && hit.typeOfHit == RayTraceResult.Type.BLOCK && starter.equals(hit.getBlockPos())) {
                if (!firstStarter) {
                    firstStarter = true;
                    starterFirstHud = hud;
                    firstClientTile = mc.world.getTileEntity(starter);
                    capture("starter-first-target");
                }
                if (!starterGold && hud.contains("Unopened")) {
                    starterGold = true;
                    capture("starter-first-gold");
                }
            } else if ("withdrawal-result".equals(phase) && !withdrawnFrame && hit.typeOfHit == RayTraceResult.Type.BLOCK
                    && starter.equals(hit.getBlockPos()) && !hud.contains("Lootr")) {
                require(firstClientTile != null && firstClientTile == mc.world.getTileEntity(starter), "Native client tile replaced during withdrawal");
                capture("starter-withdrawn");
                withdrawnFrame = true;
            } else if ("approach-cart".equals(phase) && cartId != null && hit.entityHit instanceof EntityMinecartChest
                    && cartId.equals(hit.entityHit.getUniqueID())) {
                if (!cartFirstTarget) {
                    capture("cart-first-target");
                    cartFirstTarget = true;
                }
                if (!cartInitialGold && hud.contains("Unopened")) {
                    capture("cart-first-gold");
                    cartInitialGold = true;
                }
            } else if (("rolling-gold".equals(phase) || "rolling-gray".equals(phase)) && !cartFrame && task.isDone()
                    && hit.entityHit instanceof EntityMinecartChest && cartId.equals(hit.entityHit.getUniqueID())
                    && Math.abs(hit.entityHit.posX - movementStart) >= .18) {
                capture(phase);
                require(hud.contains("rolling-gold".equals(phase) ? "Unopened" : "Opened"), "Wrong moving cart HUD [" + hud + "]");
                LOG.info("{} cart {} started x={}, frame x={}, previous tick x={}", phase, cartId, movementStart,
                        hit.entityHit.posX, hit.entityHit.lastTickPosX);
                require(Math.abs(hit.entityHit.posX - hit.entityHit.lastTickPosX) > .001, "Cart already stopped at the sampled frame");
                cartFrame = true;
            } else if ("mimic-look".equals(phase) && !mimicFrame && hit.typeOfHit == RayTraceResult.Type.BLOCK
                    && MIMIC.equals(hit.getBlockPos())) {
                capture("mimic-before");
                LOG.info("Mimic first native model cache: {}", cachedTile(MIMIC));
                mimicFirstHud = hud;
                mimicFrame = true;
            } else if ("mimic-result".equals(phase) && !mimicEntityFrame
                    && mc.world.isAirBlock(MIMIC) && mc.world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(MIMIC).grow(5),
                            e -> e.getClass().getName().equals("artifacts.common.entity.EntityMimic")).size() == 1) {
                capture("mimic-entity");
                require(!hud.contains("Lootr") && mc.player.openContainer == mc.player.inventoryContainer,
                        "Native Mimic replacement retained a managed HUD or opened a menu");
                mimicEntityFrame = true;
            }
        } catch (RuntimeException failure) { renderFailure = failure; }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || "done".equals(phase)) return;
        try {
            if (renderFailure != null) throw renderFailure;
            require(++age <= 1200, "Timed out at " + phase + ", ray=" + mc.objectMouseOver + ", HUD=" + hud);
            if ("title".equals(phase)) {
                if (age < 40 || mc.currentScreen == null) return;
                require(new File(mc.mcDataDir, "saves/CandidateWorld2/level.dat").isFile(), "Requires the stopped lifecycle world");
                next("join");
                mc.launchIntegratedServer("CandidateWorld2", "CandidateWorld2", null);
                return;
            }
            MinecraftServer server = mc.getIntegratedServer();
            if (server == null || mc.player == null) return;
            UUID viewer = mc.player.getUniqueID();
            switch (phase) {
                case "join":
                    if (age < 50) return;
                    mc.displayGuiScreen(null);
                    if ("mimic".equals(cases)) { next("start-mimic"); break; }
                    if ("moving".equals(cases)) { next("start-cart"); break; }
                    require(mc.world.getChunkProvider().getLoadedChunk(starter.getX() >> 4, starter.getZ() >> 4) == null,
                            "Starter already loaded before first arrival");
                    if ("withdrawal".equals(cases) || "placement".equals(cases)) {
                        task = server.callFromMainThread(() -> {
                            nativeDelay = Class.forName("melonslise.locks.common.event.LocksDelayEvents").getField("delay");
                            oldDelay = nativeDelay.getInt(null);
                            nativeDelay.setInt(null, 200);
                            LOG.info("{} fixture sets native pending interval to 200 ticks; original={}", cases, oldDelay);
                            return null;
                        });
                        next("withdrawal-approach");
                        break;
                    }
                    approachStarter();
                    break;
                case "withdrawal-approach":
                    if (!task.isDone()) return;
                    task.get();
                    task = null;
                    approachStarter();
                    if ("placement".equals(cases)) next("placement-watch");
                    break;
                case "placement-watch":
                    if (mc.world.getChunkProvider().getLoadedChunk(starter.getX() >> 4, starter.getZ() >> 4) == null) return;
                    task = server.callFromMainThread(() -> {
                        placeRuinsChest(server.getWorld(0), server.getPlayerList().getPlayerByUUID(viewer));
                        return null;
                    });
                    next("placement-target");
                    break;
                case "placement-target":
                    if (!task.isDone()) return;
                    task.get();
                    if (!firstStarter) return;
                    task = server.callFromMainThread(() -> {
                        WorldServer world = server.getWorld(0);
                        TileEntity tile = world.getTileEntity(placed);
                        require(tile != null && tile.getTileData().hasKey("lootr4rlcraft:pending_registration")
                                && !ContainerLoot.isManaged(tile) && !LockAccess.worldgenReady(world.getChunkFromBlockCoords(placed)),
                                "The rendered placement was no longer pending Locks");
                        nativeDelay.setInt(null, oldDelay);
                        return null;
                    });
                    next("placement-check");
                    break;
                case "placement-check":
                    if (!task.isDone()) return;
                    task.get();
                    require(starterFirstHud.contains("Unopened"), "First frame lacked the pending placement HUD");
                    Files.write(new File(mc.mcDataDir, "pending-placement-passed.txt").toPath(),
                            ("First frame of the newly generated pending Ruins chest at " + placed + " [" + starterFirstHud + "]")
                                    .getBytes(StandardCharsets.UTF_8));
                    next("done");
                    mc.shutdown();
                    break;
                case "starter":
                    if ("withdrawal".equals(cases) && firstStarter) {
                        require(starterFirstHud.contains("Unopened"), "Pending starter lacked its gold HUD before withdrawal");
                        task = server.callFromMainThread(() -> {
                            WorldServer world = server.getWorld(0);
                            pendingServerTile = (TileEntityChest) world.getTileEntity(starter);
                            require(pendingServerTile != null && pendingServerTile.getTileData().hasKey("lootr4rlcraft:pending_registration")
                                    && !ContainerLoot.isManaged(pendingServerTile) && !LockAccess.worldgenReady(world.getChunkFromBlockCoords(starter)),
                                    "The real fixture must still be pending native Locks");
                            require(new ResourceLocation("minecraft:chests/spawn_bonus_chest").equals(pendingServerTile.getLootTable())
                                    && pendingServerTile.writeToNBT(new net.minecraft.nbt.NBTTagCompound()).getLong("LootTableSeed")
                                            == 6155829991934503600L, "Different virgin starter source");
                            pendingServerTile.setLootTable(null, 0);
                            pendingServerTile.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 2).setStackDisplayName("QA withdrawn starter"));
                            pendingServerTile.markDirty();
                            return null;
                        });
                        next("withdrawal-result");
                        break;
                    }
                    if ("starter".equals(cases) && firstStarter && !firstUseSent) {
                        RayTraceResult firstHit = mc.objectMouseOver;
                        require(firstHit != null && starter.equals(firstHit.getBlockPos()), "Lost starter before first click");
                        firstUseSent = true;
                        mc.playerController.processRightClickBlock(mc.player, mc.world, starter, firstHit.sideHit, firstHit.hitVec, EnumHand.MAIN_HAND);
                    }
                    if (!starterGold) return;
                    String first = "First targeted starter HUD [" + starterFirstHud + "], later gold=" + starterGold;
                    String verdict = starterFirstHud.contains("Unopened") ? "passed" : "failed";
                    Files.write(new File(mc.mcDataDir, "starter-first-visibility-" + verdict + ".txt").toPath(), first.getBytes(StandardCharsets.UTF_8));
                    if ("starter".equals(cases)) { next("starter-menu"); break; }
                    next("start-cart");
                    break;
                case "withdrawal-result":
                    if (!task.isDone()) return;
                    task.get();
                    if (!withdrawnFrame) return;
                    task = server.callFromMainThread(() -> {
                        WorldServer world = server.getWorld(0);
                        ItemStack stack = pendingServerTile.getStackInSlot(0);
                        require(pendingServerTile == world.getTileEntity(starter) && !ContainerLoot.isManaged(pendingServerTile)
                                && stack.getItem() == Items.EMERALD && stack.getCount() == 2 && "QA withdrawn starter".equals(stack.getDisplayName()),
                                "Withdrawal changed native identity or named contents");
                        nativeDelay.setInt(null, oldDelay);
                        return null;
                    });
                    next("withdrawal-cleanup");
                    break;
                case "withdrawal-cleanup":
                    if (!task.isDone()) return;
                    task.get();
                    if (age % 10 != 0) return;
                    task = server.callFromMainThread(() -> !pendingServerTile.getTileData().hasKey("lootr4rlcraft:pending_registration"));
                    next("withdrawal-marker");
                    break;
                case "withdrawal-marker":
                    if (!task.isDone()) return;
                    if (!Boolean.TRUE.equals(task.get())) { next("withdrawal-cleanup"); return; }
                    Files.write(new File(mc.mcDataDir, "starter-withdrawal-passed.txt").toPath(),
                            "Actual ray and same native tile changed from gold to no Lootr HUD; marker cleared and two named emeralds remained.".getBytes(StandardCharsets.UTF_8));
                    next("done");
                    mc.shutdown();
                    break;
                case "starter-menu":
                    if (firstUse == null) return;
                    require(starterReadyAtClick || starterUseCanceled, "Pending starter click was not canceled");
                    if (mc.player.openContainer instanceof ContainerChest) {
                        IInventory menu = ((ContainerChest) mc.player.openContainer).getLowerChestInventory();
                        require("lootr".equals(menu.getDisplayName().getUnformattedText()) && menu.getSizeInventory() == 27,
                                "Starter opened ordinary storage");
                        require(starterReadyAtClick || secondUseSent, "Pending starter exposed a menu before the second click");
                        String summary = firstUse + "; opened managed 27-slot menu; second click=" + secondUseSent;
                        LOG.info(summary);
                        Files.write(new File(mc.mcDataDir, "starter-access-passed.txt").toPath(), summary.getBytes(StandardCharsets.UTF_8));
                        mc.player.closeScreen();
                        next("done");
                        mc.shutdown();
                        break;
                    }
                    if (starterReadyAtClick || secondUseSent) return;
                    if (task == null) {
                        task = server.callFromMainThread(() -> ContainerLoot.isManaged(server.getWorld(0).getTileEntity(starter)));
                    } else if (task.isDone()) {
                        boolean ready = Boolean.TRUE.equals(task.get());
                        task = null;
                        if (ready) {
                            RayTraceResult after = mc.objectMouseOver;
                            require(after != null && starter.equals(after.getBlockPos()), "Lost starter after enrollment");
                            secondUseSent = true;
                            mc.playerController.processRightClickBlock(mc.player, mc.world, starter, after.sideHit, after.hitVec, EnumHand.MAIN_HAND);
                        }
                    }
                    break;
                case "start-cart":
                    task = server.callFromMainThread(() -> {
                        WorldServer world = server.getWorld(0);
                        if (!"moving".equals(cases)) require(ContainerLoot.isManaged(world.getTileEntity(starter)), "Generated starter did not register on arrival");
                        for (int x = 122; x <= 126; x++) {
                            BlockPos rail = new BlockPos(x,160,72);
                            require(world.isAirBlock(rail), "Unexpected occupied rail path " + rail);
                            world.setBlockState(rail.down(), Blocks.STONE.getDefaultState());
                            world.setBlockState(rail, Blocks.RAIL.getDefaultState().withProperty(BlockRail.SHAPE, BlockRailBase.EnumRailDirection.EAST_WEST));
                        }
                        EntityMinecartChest cart = onlyCart(world);
                        cartId = cart.getUniqueID();
                        EntityPlayerMP actor = server.getPlayerList().getPlayerByUUID(viewer);
                        actor.connection.setPlayerLocation(cart.posX, 160, 69.2, 0, 18);
                        return null;
                    });
                    next("approach-cart");
                    break;
                case "approach-cart":
                    if (!task.isDone()) return;
                    task.get();
                    Entity cart = clientCart();
                    if (cart == null || mc.objectMouseOver == null || mc.objectMouseOver.entityHit != cart) return;
                    if (!cartInitialGold) return;
                    roll(server, .11, "rolling-gold");
                    break;
                case "rolling-gold":
                case "rolling-gray":
                    if (!task.isDone()) return;
                    task.get();
                    Entity rolling = clientCart();
                    if (rolling == null) return;
                    mc.player.rotationYaw = (float) Math.toDegrees(Math.atan2(mc.player.posX - rolling.posX, rolling.posZ - mc.player.posZ));
                    if (!cartFrame) return;
                    if ("rolling-gold".equals(phase)) {
                        mc.playerController.interactWithEntity(mc.player, rolling, EnumHand.MAIN_HAND);
                        next("cart-menu");
                    } else {
                        next("start-mimic");
                    }
                    break;
                case "start-mimic":
                    mc.getConnection().getNetworkManager().channel().pipeline().addBefore("packet_handler", "lootr-qa-observe", new ChannelInboundHandlerAdapter() {
                        @Override public void channelRead(ChannelHandlerContext context, Object packet) throws Exception {
                            observePacket(packet);
                            super.channelRead(context, packet);
                        }
                    });
                    task = server.callFromMainThread(() -> {
                            WorldServer world = server.getWorld(0);
                            require(world.isAirBlock(MIMIC), "Occupied Mimic fixture");
                            world.setBlockState(MIMIC, Blocks.CHEST.getDefaultState());
                            ((TileEntityChest) world.getTileEntity(MIMIC)).setLootTable(new ResourceLocation("minecraft:chests/simple_dungeon"), 123);
                            ContainerLoot.convert(world, MIMIC, false);
                            require(ContainerLoot.isManaged(world.getTileEntity(MIMIC)), "Mimic fixture enrollment failed");
                            settings = Class.forName("artifacts.common.ModConfig").getField("general").get(null);
                            chance = settings.getClass().getField("unlootedChestMimicRatio");
                            oldChance = chance.getDouble(settings);
                            chance.setDouble(settings, 1);
                            EntityPlayerMP actor = server.getPlayerList().getPlayerByUUID(viewer);
                            actor.setGameType(GameType.SURVIVAL);
                            world.setBlockState(MIMIC.north(3).down(), Blocks.STONE.getDefaultState());
                            actor.connection.setPlayerLocation(142.5,160,69.2,0,18);
                            return null;
                    });
                    next("mimic-ready");
                    break;
                case "cart-menu":
                    if (age < 20 || !(mc.player.openContainer instanceof ContainerChest)) return;
                    IInventory inv = ((ContainerChest) mc.player.openContainer).getLowerChestInventory();
                    require("lootr".equals(inv.getDisplayName().getUnformattedText()) && inv.getSizeInventory() == 27
                            && inv.getStackInSlot(0).getItem() == Items.BOOK && inv.getStackInSlot(0).getCount() == 3, "Wrong moving cart menu");
                    mc.player.closeScreen();
                    roll(server, -.11, "rolling-gray");
                    break;
                case "mimic-ready":
                    if (!task.isDone()) return;
                    task.get();
                    next("mimic-look");
                    break;
                case "mimic-look":
                    if (!mimicFrame) return;
                    String mimicVisibility = mimicFirstHud.contains("Unopened") ? "passed" : "failed";
                    Files.write(new File(mc.mcDataDir, "mimic-first-visibility-" + mimicVisibility + ".txt").toPath(),
                            ("First targeted Mimic fixture HUD [" + mimicFirstHud + "]").getBytes(StandardCharsets.UTF_8));
                    RayTraceResult hit = mc.objectMouseOver;
                    mc.playerController.processRightClickBlock(mc.player, mc.world, MIMIC, hit.sideHit, hit.hitVec, EnumHand.MAIN_HAND);
                    next("mimic-result");
                    break;
                case "mimic-result":
                    if (!mimicEntityFrame) return;
                    task = server.callFromMainThread(() -> { chance.setDouble(settings, oldChance); return null; });
                    next("finish");
                    break;
                case "finish":
                    if (!task.isDone()) return;
                    task.get();
                    String results = "cases=" + cases + ", starter first target HUD [" + starterFirstHud + "], later gold=" + starterGold
                            + ", moving cart gray verified=" + cartFrame + ", first targeted Mimic fixture HUD [" + mimicFirstHud
                            + "], native Mimic removed chest without opening private inventory";
                    Files.write(new File(mc.mcDataDir, "arrival-results.txt").toPath(), results.getBytes(StandardCharsets.UTF_8));
                    LOG.info(results);
                    next("done");
                    mc.shutdown();
                    break;
                default: throw new IllegalStateException(phase);
            }
        } catch (Exception failure) {
            LOG.error("Integration failed at " + phase, failure);
            try { Files.write(new File(mc.mcDataDir, "arrival-failed.txt").toPath(), (phase + " " + failure)
                    .getBytes(StandardCharsets.UTF_8)); } catch (Exception e) { LOG.error("Saving failure", e); }
            next("done");
            mc.shutdown();
        }
    }

    private void roll(MinecraftServer server, double velocity, String stage) {
        task = server.callFromMainThread(() -> {
            EntityMinecartChest cart = onlyCart(server.getWorld(0));
            movementStart = cart.posX;
            cart.motionX = velocity;
            cart.velocityChanged = true;
            return null;
        });
        cartFrame = false;
        next(stage);
    }

    private void approachStarter() {
        mc.player.sendChatMessage("/tp " + mc.player.getName() + " " + (starter.getX()+.5) + " "
                + starter.getY() + " " + (starter.getZ()-2.8) + " 0 18");
        next("starter");
    }

    private void placeRuinsChest(WorldServer world, EntityPlayerMP actor) throws Exception {
        BlockPos center = new BlockPos(starter.getX() - 4, 160, starter.getZ());
        net.minecraft.world.chunk.Chunk chunk = world.getChunkFromBlockCoords(center);
        require(world.getPlayerChunkMap().isPlayerWatchingChunk(actor, chunk.x, chunk.z)
                && !LockAccess.worldgenReady(chunk), "Needs an already watched chunk waiting for native Locks");
        File template = new File(mc.mcDataDir, "lootr-placement.tml");
        Files.write(template.toPath(), ("dimensions=1,1,1\nembed_into_distance=0\nrule1=0,100,MediumChest\n"
                + "layer\n1\nendlayer\n").getBytes(StandardCharsets.UTF_8));
        Class<?> type = Class.forName("atomicstryker.ruins.common.RuinTemplate");
        Object generator = type.getConstructor(java.io.PrintWriter.class,String.class,String.class,boolean.class)
                .newInstance(new java.io.PrintWriter(new java.io.StringWriter()), template.getCanonicalPath(), template.getName(), false);
        type.getMethod("doBuild", net.minecraft.world.World.class, java.util.Random.class, int.class, int.class, int.class,
                int.class, boolean.class, boolean.class).invoke(generator, world, new java.util.Random(8301),
                        center.getX(), center.getY(), center.getZ(), 0, false, false);
        for (BlockPos pos : BlockPos.getAllInBox(center.add(-1,-2,-1), center.add(1,2,1))) {
            if (!(world.getTileEntity(pos) instanceof TileEntityChest)) continue;
            require(placed == null, "Several possible Ruins targets");
            placed = pos.toImmutable();
        }
        require(placed != null, "Ruins did not place its native chest");
        world.setBlockState(placed.north(3).down(), Blocks.STONE.getDefaultState());
        actor.connection.setPlayerLocation(placed.getX()+.5, placed.getY(), placed.getZ()-2.8, 0, 18);
        LOG.info("Installed Ruins generated {} in watched chunk {} prior to native Locks readiness", placed, chunk.getPos());
    }

    private String cachedTile(BlockPos target) {
        try {
            Field chunks = Lootr4RLCraft.proxy.getClass().getDeclaredField("chunks");
            chunks.setAccessible(true);
            Map<?, ?> chunk = (Map<?, ?>) ((Map<?, ?>) chunks.get(Lootr4RLCraft.proxy)).get(ChunkPos.asLong(target.getX() >> 4, target.getZ() >> 4));
            Object entry = chunk == null ? null : chunk.get(target);
            TileEntity live = mc.world.getTileEntity(target);
            if (entry == null) return "absent; live=" + live;
            Field tile = entry.getClass().getDeclaredField("tile");
            tile.setAccessible(true);
            return "stored=" + tile.get(entry) + "; live=" + live + "; same object=" + (tile.get(entry) == live);
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
    }

    private static void observePacket(Object packet) {
        if (packet instanceof SPacketBlockChange && MIMIC.equals(((SPacketBlockChange) packet).getBlockPosition())) {
            LOG.info("Mimic wire: native block {}", ((SPacketBlockChange) packet).getBlockState());
        } else if (packet instanceof SPacketMultiBlockChange) {
            for (SPacketMultiBlockChange.BlockUpdateData update : ((SPacketMultiBlockChange) packet).getChangedBlocks()) {
                if (MIMIC.equals(update.getPos())) LOG.info("Mimic wire: native batch {}", update.getBlockState());
            }
        } else if (packet instanceof FMLProxyPacket && Lootr4RLCraft.ID.equals(((FMLProxyPacket) packet).channel())) {
            ByteBuf bytes = ((FMLProxyPacket) packet).payload().duplicate();
            if (!bytes.isReadable() || bytes.readByte() != 0) return;
            ChestViews.View view = new ChestViews.View();
            view.fromBytes(bytes);
            if (view.getChunkX() == MIMIC.getX() >> 4 && view.getChunkZ() == MIMIC.getZ() >> 4)
                LOG.info("Mimic wire: indicator snapshot={} target={}", view.isSnapshot(), view.getStates().get(MIMIC));
        }
    }

    private Entity clientCart() {
        for (Entity entity : mc.world.loadedEntityList) if (entity.getUniqueID().equals(cartId)) return entity;
        return null;
    }
    private static EntityMinecartChest onlyCart(WorldServer world) {
        List<EntityMinecartChest> carts = world.getEntitiesWithinAABB(EntityMinecartChest.class, new AxisAlignedBB(CART).grow(5));
        require(carts.size() == 1, "Expected one row cart, found " + carts.size());
        return carts.get(0);
    }
    private void capture(String stage) {
        LOG.info("{} tickAge={} HUD [{}] ray {} {}", stage, age, hud, mc.objectMouseOver,
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, "arrival-" + stage + ".png", mc.displayWidth, mc.displayHeight,
                        mc.getFramebuffer()).getUnformattedText());
    }
    private void next(String next) { phase = next; age = 0; }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
