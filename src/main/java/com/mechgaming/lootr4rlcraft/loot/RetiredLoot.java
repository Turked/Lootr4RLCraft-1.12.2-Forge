package com.mechgaming.lootr4rlcraft.loot;

import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

/** Retain IDs only, so offline player checkpoints and stale cart recovery data cannot restore destroyed loot. */
public final class RetiredLoot extends WorldSavedData {
    private static final String NAME = "lootr4rlcraft_retired";
    private NBTTagCompound ids = new NBTTagCompound();

    public RetiredLoot(String name) {
        super(name);
    }

    public static RetiredLoot get(WorldServer world) {
        MapStorage storage = world.getMapStorage();
        RetiredLoot retired = (RetiredLoot) storage.getOrLoadData(RetiredLoot.class, NAME);
        if (retired == null) {
            retired = new RetiredLoot(NAME);
            storage.setData(NAME, retired);
        }
        return retired;
    }

    public boolean contains(UUID id) {
        return ids.getBoolean(id.toString());
    }

    public void add(UUID id) {
        ids.setBoolean(id.toString(), true);
        markDirty();
    }

    void prune(NBTTagCompound checkpoints) {
        checkpoints.getKeySet().removeIf(ids::getBoolean);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        ids = tag.getCompoundTag("Ids").copy();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setTag("Ids", ids.copy());
        return tag;
    }
}
