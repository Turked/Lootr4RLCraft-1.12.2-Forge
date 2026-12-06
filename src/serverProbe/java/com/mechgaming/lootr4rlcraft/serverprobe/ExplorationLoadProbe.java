package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.container.ContainerChunkData;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Time complete server ticks around a repeatable workload on the real pack. No product instrumentation. */
public final class ExplorationLoadProbe {
    private static final Logger LOG = LogManager.getLogger("lootr-load");
    private static final String[] PHASES = {"idle-before", "explore", "revisit", "idle-after"};
    private static final int TICKS = 1200;
    private final long[] durations = new long[TICKS];
    private WorldServer world;
    private EntityPlayerMP[] actors;
    private long tickStart, cpuStart, wallStart, gcStart, peakHeap;
    private int phase, ticks, visits, newChunks;
    private int originX, originZ, freshX, freshZ;
    private long initialBytes;

    void begin(WorldServer target, EntityPlayerMP[] viewers) throws IOException {
        if (world != null) throw new IllegalStateException("Load trial already running");
        world = target;
        actors = viewers;
        phase = 0;
        originX = (world.getSpawnPoint().getX() >> 4) - 2;
        originZ = (world.getSpawnPoint().getZ() >> 4) - 2;
        freshX = originX + 223;
        freshZ = originZ + 157;
        while (world.getChunkProvider().isChunkGeneratedAt(freshX, freshZ)) freshX += 32;
        initialBytes = storageBytes();
        LOG.info("LOAD_BEGIN denseChunks=25 freshStart={},{} compressedDensePrivateBytes={} actors={}", freshX, freshZ, initialBytes, actors.length);
        startPhase();
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (world == null) return;
        try {
            if (event.phase == TickEvent.Phase.START) {
                tickStart = System.nanoTime();
                if (phase == 1 && ticks % 10 == 0 && visits < 100) {
                    visit(freshX + visits % 10, freshZ + visits / 10, true);
                } else if (phase == 2 && ticks % 3 == 0) {
                    int cell = visits % 25;
                    visit(originX + cell % 5, originZ + cell / 5, false);
                }
            } else if (tickStart != 0) {
                durations[ticks++] = System.nanoTime() - tickStart;
                tickStart = 0;
                peakHeap = Math.max(peakHeap, usedHeap());
                if (ticks == TICKS) finishPhase();
            }
        } catch (Exception failure) {
            LOG.error("LOAD_FAILED phase={} tick={}", PHASES[phase], ticks, failure);
            world = null;
            actors = null;
        }
    }

    private void visit(int x, int z, boolean explore) {
        if (!world.getChunkProvider().isChunkGeneratedAt(x, z)) newChunks++;
        Chunk chunk = world.getChunkProvider().provideChunk(x, z);
        for (EntityPlayerMP actor : actors) {
            actor.setPosition((x << 4) + 8, 210, (z << 4) + 8);
            MinecraftForge.EVENT_BUS.post(new ChunkWatchEvent.Watch(chunk, actor));
        }
        if (explore) world.getChunkProvider().queueUnload(chunk);
        visits++;
    }

    private void startPhase() {
        ticks = visits = newChunks = 0;
        wallStart = System.nanoTime();
        cpuStart = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
        gcStart = gcMillis();
        peakHeap = usedHeap();
        LOG.info("LOAD_PHASE_BEGIN phase={} heapUsedBytes={} loadedChunks={}", PHASES[phase], peakHeap,
                world.getChunkProvider().getLoadedChunkCount());
    }

    private void finishPhase() throws IOException {
        long elapsed = System.nanoTime() - wallStart;
        long cpu = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - cpuStart;
        Arrays.sort(durations);
        double mean = Arrays.stream(durations).average().getAsDouble();
        LOG.info(String.format(Locale.ROOT, "LOAD_PHASE_END phase=%s ticks=%d seconds=%.2f meanMS=%.2f p50MS=%.2f p95MS=%.2f p99MS=%.2f maxMS=%.2f serverThreadCpuMS=%d gcMS=%d heapEndBytes=%d heapPeakBytes=%d loadedChunks=%d visits=%d watches=%d newlyGeneratedTargets=%d",
                PHASES[phase], ticks, elapsed / 1e9, mean / 1e6, durations[599] / 1e6, durations[1139] / 1e6,
                durations[1187] / 1e6, durations[1199] / 1e6, cpu / 1000000, gcMillis() - gcStart, usedHeap(),
                peakHeap, world.getChunkProvider().getLoadedChunkCount(), visits, visits * actors.length, newChunks));
        if (phase < PHASES.length - 1) {
            phase++;
            startPhase();
        } else {
            long finalBytes = storageBytes();
            LOG.info("LOAD_RESULT densePrivateBytesBefore={} densePrivateBytesAfter={} delta={}", initialBytes, finalBytes, finalBytes - initialBytes);
            world = null;
            actors = null;
        }
    }

    private long storageBytes() throws IOException {
        long size = 0;
        boolean installed = Loader.isModLoaded("lootr4rlcraft");
        for (int dx = 0; dx < 5; dx++) {
            for (int dz = 0; dz < 5; dz++) {
                Chunk chunk = world.getChunkProvider().provideChunk(originX + dx, originZ + dz);
                if (installed) size += privateBytes(chunk);
            }
        }
        return size;
    }

    @Optional.Method(modid = "lootr4rlcraft")
    private static int privateBytes(Chunk chunk) throws IOException {
        ContainerChunkData store = chunk.getCapability(ContainerChunkData.CAPABILITY, null);
        NBTTagCompound data = (NBTTagCompound) ContainerChunkData.CAPABILITY.writeNBT(store, null);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompressedStreamTools.writeCompressed(data, bytes);
        return bytes.size();
    }

    private static long usedHeap() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static long gcMillis() {
        long result = 0;
        for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (collector.getCollectionTime() >= 0) result += collector.getCollectionTime();
        }
        return result;
    }
}
