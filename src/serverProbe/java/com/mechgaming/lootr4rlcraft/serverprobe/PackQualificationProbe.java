package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.chest.LockAccess;
import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Collects independent native chest provenance and tests markers before opening any inventory. */
public final class PackQualificationProbe extends CommandBase {
    private static final Logger LOG = LogManager.getLogger("lootr-pack-probe");
    private final Supplier<EntityPlayerMP> viewer;
    private final Map<TileEntityChest, String> born = new IdentityHashMap<>();
    private final Map<BlockPos, String> candidates = new HashMap<>();
    private WorldServer world;
    private boolean observing;
    private int reportAt;

    static void register(FMLServerStartingEvent event, Supplier<EntityPlayerMP> viewer) {
        PackQualificationProbe probe = new PackQualificationProbe(viewer);
        event.registerServerCommand(probe);
        MinecraftForge.EVENT_BUS.register(probe);
    }

    private PackQualificationProbe(Supplier<EntityPlayerMP> viewer) { this.viewer = viewer; }
    @Override public String getName() { return "lootrqapack"; }
    @Override public int getRequiredPermissionLevel() { return 4; }
    @Override public String getUsage(ICommandSender sender) {
        return "lootrqapack doomlike|recurrent|terrain blockX blockZ [recurrentTemplate]";
    }

    @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (sender != server || world != null || args.length < 3 || args.length > 4)
            throw new CommandException(getUsage(sender));
        WorldServer target = server.getWorld(0);
        if (!"PackMigration".equals(target.getSaveHandler().getWorldDirectory().getName()))
            throw new CommandException("This generator probe requires a disposable PackMigration world.");
        String mode = args[0];
        if (!("doomlike".equals(mode) || "recurrent".equals(mode) || "terrain".equals(mode))
                || (args.length == 4 && !"recurrent".equals(mode))) throw new CommandException(getUsage(sender));
        int x = parseInt(args[1], -100000, 100000);
        int z = parseInt(args[2], -100000, 100000);
        String template = args.length == 4 ? args[3] : "P_VillageBlacksmith";
        if (!template.matches("[a-zA-Z0-9_]+")) throw new CommandException("Expected a structure ID.");
        world = target;
        born.clear();
        candidates.clear();
        try {
            EntityPlayerMP actor = viewer.get();
            actor.setPosition(x + 0.5, 90, z + 0.5);
            // Observe vanilla/Forge population only for the terrain case. Preload independently for commands.
            observing = "terrain".equals(mode);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                target.getChunkProvider().provideChunk((x >> 4) + dx, (z >> 4) + dz);
            if (!"terrain".equals(mode)) {
                boolean doom = "doomlike".equals(mode);
                String commandName = doom ? "dldspawn" : "#gen";
                ICommand command = server.getCommandManager().getCommands().get(commandName);
                if (command == null) throw new CommandException("Installed generator command missing: " + commandName);
                observing = true;
                command.execute(server, actor, doom ? new String[0]
                        : new String[]{template, "-x", Integer.toString(x), "-z", Integer.toString(z)});
            }
            observing = false;
            Set<ChunkPos> watches = new HashSet<>();
            for (Map.Entry<TileEntityChest, String> entry : born.entrySet()) {
                TileEntityChest chest = entry.getKey();
                BlockPos pos = chest.getPos();
                if (chest.getWorld() != target || chest.isInvalid() || target.getTileEntity(pos) != chest) continue;
                boolean eligible = hasNativeSource(chest);
                for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
                    TileEntity adjacent = target.getTileEntity(pos.offset(side));
                    if (adjacent instanceof TileEntityChest && entry.getValue().equals(born.get(adjacent)))
                        eligible |= hasNativeSource((TileEntityChest) adjacent);
                }
                if (eligible) {
                    candidates.put(pos.toImmutable(), entry.getValue());
                    watches.add(new ChunkPos(pos));
                }
            }
            LOG.info("PACK SAMPLE mode={} blockX={} blockZ={} template={} constructed={} eligibleBeforeInteraction={}",
                    mode, x, z, "recurrent".equals(mode) ? template : "-", born.size(), candidates.size());
            if (candidates.isEmpty()) {
                LOG.warn("PACK NO SAMPLE: no surviving native table or fixed inventory for this site");
                world = null;
                return;
            }
            for (ChunkPos pos : watches) {
                for (int dx = -1; dx <= 2; dx++) for (int dz = -1; dz <= 2; dz++)
                    target.getChunkProvider().provideChunk(pos.x + dx, pos.z + dz);
                MinecraftForge.EVENT_BUS.post(new ChunkWatchEvent.Watch(target.getChunkFromChunkCoords(pos.x, pos.z), actor));
            }
            reportAt = target.getMinecraftServer().getTickCounter() + 100;
        } catch (RuntimeException | CommandException error) {
            world = null;
            throw error;
        } finally {
            observing = false;
            born.clear();
        }
    }

    // Check the table before calling any method that could cause native generation.
    private static boolean hasNativeSource(TileEntityChest chest) {
        return chest.getLootTable() != null || !chest.isEmpty();
    }

    @SubscribeEvent
    public void constructed(AttachCapabilitiesEvent<TileEntity> event) {
        if (!observing || !(event.getObject() instanceof TileEntityChest)) return;
        String source = null;
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            String type = frame.getClassName();
            if (type.equals(AnvilChunkLoader.class.getName())) return;
            if (source != null) continue;
            if (type.startsWith("jaredbgreat.dldungeons.")) source = "Doomlike";
            else if (type.startsWith("ivorius.reccomplex.world.gen.")) source = "RecurrentComplex";
            else if (type.startsWith("greymerk.roguelike.") || type.startsWith("com.github.fnar.roguelike.")) source = "Roguelike";
            else if (type.startsWith("com.lycanitesmobs.core.dungeon")) source = "Lycanites";
        }
        if (source != null) born.put((TileEntityChest) event.getObject(), source);
    }

    @SubscribeEvent
    public void report(TickEvent.WorldTickEvent event) {
        if (event.world != world || event.phase != TickEvent.Phase.END || world.getMinecraftServer().getTickCounter() < reportAt) return;
        Map<String, int[]> counts = new java.util.TreeMap<>();
        for (Map.Entry<BlockPos, String> entry : candidates.entrySet()) {
            BlockPos pos = entry.getKey();
            int[] totals = counts.computeIfAbsent(entry.getValue(), key -> new int[3]);
            totals[0]++;
            if (LockAccess.worldgenReady(world.getChunkFromBlockCoords(pos))) totals[1]++;
            if (ContainerLoot.isManaged(world.getTileEntity(pos))) totals[2]++;
            else LOG.warn("PACK MISSING {} original chest at {}", entry.getValue(), pos);
        }
        for (Map.Entry<String, int[]> entry : counts.entrySet()) {
            int[] totals = entry.getValue();
            LOG.info("PACK {} source={} eligible={} locksReady={} managedBeforeInteraction={}",
                    totals[0] == totals[1] && totals[0] == totals[2] ? "PASS" : "FAIL",
                    entry.getKey(), totals[0], totals[1], totals[2]);
        }
        world = null;
        candidates.clear();
    }
}
