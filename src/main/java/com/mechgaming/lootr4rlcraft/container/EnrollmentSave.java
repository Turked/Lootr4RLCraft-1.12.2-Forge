package com.mechgaming.lootr4rlcraft.container;

import com.mechgaming.lootr4rlcraft.Lootr4RLCraft;
import com.mechgaming.lootr4rlcraft.Settings;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.chunk.storage.IChunkLoader;
import net.minecraft.world.chunk.storage.RegionFileCache;
import net.minecraft.world.storage.ThreadedFileIOBase;

/** The original physical source must stay sealed if a later player save survives a server crash. */
public final class EnrollmentSave {
    private EnrollmentSave() {}

    static boolean confirm(Chunk chunk, NBTTagCompound saved) {
        return confirm(chunk, level -> matchesContainers(chunk, saved, level));
    }

    /** Confirms enrollment in the actual region file before private items can enter player data. */
    public static boolean confirm(Chunk chunk, Predicate<NBTTagCompound> persistedLevel) {
        WorldServer world = (WorldServer) chunk.getWorld();
        IChunkLoader loader = world.getChunkProvider().chunkLoader;
        if (!(loader instanceof AnvilChunkLoader)) {
            Lootr4RLCraft.LOGGER.error("Cannot confirm enrollment at {} with chunk loader {}", chunk.getPos(), loader);
            return false;
        }
        AnvilChunkLoader anvil = (AnvilChunkLoader) loader;
        try {
            if (onDisk(anvil, chunk, persistedLevel)) {
                return true;
            }
            long start = System.nanoTime();
            // Anvil ignores submissions for coordinates already being written. Drain that writer
            // before submitting this revision, then read the region because Anvil logs IO failures.
            ThreadedFileIOBase io = ThreadedFileIOBase.getThreadedIOInstance();
            io.waitForFinish();
            anvil.saveChunk(world, chunk);
            io.waitForFinish();
            if (!onDisk(anvil, chunk, persistedLevel)) {
                throw new IOException("The region file does not contain the current enrollment");
            }
            Settings.debug("Confirmed enrollment in chunk {} after {} ms", chunk.getPos(),
                    (System.nanoTime() - start) / 1000000L);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            Lootr4RLCraft.LOGGER.error("Interrupted saving enrollment at {}", chunk.getPos(), interrupted);
        } catch (Exception failure) {
            Lootr4RLCraft.LOGGER.error("Cannot confirm private enrollment in chunk {}", chunk.getPos(), failure);
        }
        return false;
    }

    private static boolean onDisk(AnvilChunkLoader anvil, Chunk chunk, Predicate<NBTTagCompound> persistedLevel) throws IOException {
        if (!RegionFileCache.chunkExists(anvil.chunkSaveLocation, chunk.x, chunk.z)) {
            return false;
        }
        try (DataInputStream in = RegionFileCache.getChunkInputStream(anvil.chunkSaveLocation, chunk.x, chunk.z)) {
            if (in == null) {
                return false;
            }
            NBTTagCompound level = CompressedStreamTools.read(in).getCompoundTag("Level");
            return level.hasKey("xPos", 3) && level.hasKey("zPos", 3)
                    && level.getInteger("xPos") == chunk.x && level.getInteger("zPos") == chunk.z
                    && persistedLevel.test(level);
        }
    }

    private static boolean matchesContainers(Chunk chunk, NBTTagCompound saved, NBTTagCompound level) {
        NBTTagCompound disk = level.getCompoundTag("ForgeCaps").getCompoundTag("lootr4rlcraft:inventories");
        if (!disk.hasUniqueId(ContainerChunkData.ENROLLMENT)
                || !saved.getUniqueId(ContainerChunkData.ENROLLMENT).equals(disk.getUniqueId(ContainerChunkData.ENROLLMENT))
                || !disk.getCompoundTag("Containers").getKeySet().containsAll(saved.getCompoundTag("Containers").getKeySet())) {
            return false;
        }
        Map<BlockPos, NBTTagCompound> markers = new HashMap<>();
        for (TileEntity tile : chunk.getTileEntityMap().values()) {
            if (ContainerLoot.isManaged(tile)) {
                markers.put(tile.getPos(), tile.getTileData().getCompoundTag(ContainerLoot.MARKER));
            }
        }
        NBTTagList tiles = level.getTagList("TileEntities", 10);
        for (int i = 0; i < tiles.tagCount() && !markers.isEmpty(); i++) {
            NBTTagCompound tile = tiles.getCompoundTagAt(i);
            BlockPos pos = new BlockPos(tile.getInteger("x"), tile.getInteger("y"), tile.getInteger("z"));
            markers.remove(pos, tile.getCompoundTag("ForgeData").getCompoundTag(ContainerLoot.MARKER));
        }
        return markers.isEmpty();
    }
}
