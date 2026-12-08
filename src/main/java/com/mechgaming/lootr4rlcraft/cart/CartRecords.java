package com.mechgaming.lootr4rlcraft.cart;

import com.mechgaming.lootr4rlcraft.loot.ChestLootData;
import com.mechgaming.lootr4rlcraft.loot.RetiredLoot;
import com.mechgaming.lootr4rlcraft.container.EnrollmentSave;
import com.mechgaming.lootr4rlcraft.Lootr4RLCraft;
import com.mechgaming.lootr4rlcraft.Settings;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Random;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraftforge.common.util.FakePlayer;

/** The entity owns its physical buffer. Its UUID identifies private inventories across moves and dimensions. */
public final class CartRecords extends WorldSavedData {
    private static final String NAME = "lootr4rlcraft_carts";
    private static final String SOURCE = "lootr4rlcraft:cart_source";
    private NBTTagCompound carts = new NBTTagCompound();
    private final Map<EntityMinecartChest, WeakReference<ChestLootData>> loaded = new WeakHashMap<>();
    private final Map<EntityMinecartChest, UUID> confirmed = new WeakHashMap<>();

    public CartRecords(String name) { super(name); }

    public static CartRecords get(WorldServer world) {
        MapStorage storage = world.getMapStorage();
        CartRecords data = (CartRecords) storage.getOrLoadData(CartRecords.class, NAME);
        if (data == null) {
            data = new CartRecords(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    boolean contains(UUID id) { return carts.hasKey(id.toString(), 10); }

    void destroy(WorldServer world, EntityMinecartChest cart) {
        ChestLootData data = find(cart);
        if (data == null) return;
        RetiredLoot.get(world).add(cart.getUniqueID());
        data.destroy(world);
        carts.removeTag(cart.getUniqueID().toString());
        loaded.remove(cart);
        confirmed.remove(cart);
        cart.getEntityData().removeTag(SOURCE);
        markDirty();
    }

    @Nullable
    ChestLootData find(EntityMinecartChest cart) {
        UUID id = cart.getUniqueID();
        if (!contains(id)) return null;
        WeakReference<ChestLootData> reference = loaded.get(cart);
        ChestLootData data = reference == null ? null : reference.get();
        if (data == null) {
            data = ChestLootData.read(carts.getCompoundTag(id.toString()), this::markDirty);
            if (data == null) throw new IllegalStateException("Missing loot data for " + id);
            loaded.put(cart, new WeakReference<>(data));
        }
        return data;
    }

    void enroll(EntityMinecartChest cart) {
        UUID id = cart.getUniqueID();
        if (contains(id)) throw new IllegalArgumentException("This minecart already has a private inventory record.");
        NBTTagCompound entry = new NBTTagCompound();
        ChestLootData loot;
        if (cart.getLootTable() != null) {
            NBTTagCompound source = cart.writeToNBT(new NBTTagCompound());
            entry.setString("Table", cart.getLootTable().toString());
            entry.setLong("Seed", source.getLong("LootTableSeed"));
            loot = ChestLootData.createGenerated(entry, this::markDirty, cart.getSizeInventory());
            // Remove the pending physical roll before hoppers, drag or destruction can access it.
            cart.setLootTable(null, 0L);
        } else {
            NonNullList<ItemStack> template = NonNullList.withSize(cart.getSizeInventory(), ItemStack.EMPTY);
            for (int slot = 0; slot < template.size(); slot++) template.set(slot, cart.getStackInSlot(slot).copy());
            loot = ChestLootData.createFixed(entry, this::markDirty, template);
            cart.clear();
        }
        carts.setTag(id.toString(), entry);
        cart.getEntityData().setTag(SOURCE, sourceOf(entry));
        loaded.put(cart, new WeakReference<>(loot));
        markDirty();
    }

    // Only the immutable origin travels with the entity. Current allocations stay in the
    // world ledger and in their owner's player file, paired with that player's items.
    private static NBTTagCompound sourceOf(NBTTagCompound entry) {
        NBTTagCompound source = new NBTTagCompound();
        if (entry.hasKey("Table")) {
            source.setString("Table", entry.getString("Table"));
            source.setLong("Seed", entry.getLong("Seed"));
        }
        NBTTagCompound loot = entry.getCompoundTag(ChestLootData.KEY);
        NBTTagCompound origin = new NBTTagCompound();
        for (String key : loot.getKeySet()) {
            if (!"Players".equals(key)) origin.setTag(key, loot.getTag(key).copy());
        }
        source.setTag(ChestLootData.KEY, origin);
        return source;
    }

    void restore(EntityMinecartChest cart, boolean previouslyMarked) {
        String key = cart.getUniqueID().toString();
        NBTTagCompound entity = cart.getEntityData();
        if (!contains(cart.getUniqueID())) {
            if (!previouslyMarked || !entity.hasKey(SOURCE, 10)) return;
            NBTTagCompound entry = entity.getCompoundTag(SOURCE).copy();
            entry.getCompoundTag(ChestLootData.KEY).setTag("Players", new NBTTagCompound());
            // Validate before admitting an entity-supplied recovery record into world data.
            try {
                ChestLootData loot = ChestLootData.read(entry, this::markDirty);
                if (loot == null || loot.getSize() != cart.getSizeInventory()
                        || !(loot.isFixed() || loot.isGenerated() && entry.hasKey("Table", 8)
                             && !new ResourceLocation(entry.getString("Table")).getResourcePath().isEmpty()
                             && entry.hasKey("Seed", 4))) throw new IllegalStateException("Invalid minecart origin");
                carts.setTag(key, entry);
                loaded.put(cart, new WeakReference<>(loot));
                markDirty();
            } catch (IllegalArgumentException | IllegalStateException failure) {
                Lootr4RLCraft.LOGGER.error("Cannot restore private minecart {}", key, failure);
            }
            return;
        }
        NBTTagCompound entry = carts.getCompoundTag(key);
        cart.setLootTable(null, 0L);
        if (!previouslyMarked) removeOriginalStock(cart, entry.getCompoundTag(ChestLootData.KEY));
        // Migrate old managed entities that predate the recoverable source.
        entity.setTag(SOURCE, sourceOf(entry));
    }

    private static void removeOriginalStock(EntityMinecartChest cart, NBTTagCompound loot) {
        if (!"fixed".equals(loot.getString("Mode"))) return;
        NonNullList<ItemStack> original = NonNullList.withSize(cart.getSizeInventory(), ItemStack.EMPTY);
        ItemStackHelper.loadAllItems(loot.getCompoundTag("Template"), original);
        for (ItemStack expected : original) {
            if (expected.isEmpty()) continue;
            int remaining = expected.getCount();
            for (int slot = 0; remaining > 0 && slot < cart.getSizeInventory(); slot++) {
                ItemStack actual = cart.getStackInSlot(slot);
                if (ItemStack.areItemsEqual(actual, expected) && ItemStack.areItemStackTagsEqual(actual, expected)) {
                    remaining -= cart.decrStackSize(slot, Math.min(remaining, actual.getCount())).getCount();
                }
            }
        }
    }

    private boolean confirmEnrollment(EntityMinecartChest cart, WorldServer world, UUID record) {
        if (record.equals(confirmed.get(cart))) return true;
        if (!cart.addedToChunk || !cart.getEntityData().hasKey(SOURCE, 10)) return false;
        Chunk chunk = world.getChunkProvider().getLoadedChunk(cart.chunkCoordX, cart.chunkCoordZ);
        if (chunk == null) return false;
        NBTTagCompound source = cart.getEntityData().getCompoundTag(SOURCE);
        if (!EnrollmentSave.confirm(chunk, level -> {
            NBTTagList entities = level.getTagList("Entities", 10);
            for (int i = 0; i < entities.tagCount(); i++) {
                NBTTagCompound entity = entities.getCompoundTagAt(i);
                NBTTagCompound forge = entity.getCompoundTag("ForgeData");
                if (entity.hasUniqueId("UUID") && entity.getUniqueId("UUID").equals(cart.getUniqueID())
                        && forge.getBoolean(CartEvents.MARKER) && source.equals(forge.getTag(SOURCE))) return true;
            }
            return false;
        })) return false;
        confirmed.put(cart, record);
        return true;
    }

    @Nullable
    public IInventory open(EntityMinecartChest cart, EntityPlayerMP player) {
        UUID id = cart.getUniqueID();
        WorldServer world = player.getServerWorld();
        ChestLootData loot = find(cart);
        if (loot == null) throw new IllegalStateException("Missing private minecart record for " + id);
        if (cart.world != world || world.getEntityFromUuid(id) != cart || !confirmEnrollment(cart, world, loot.getId())) return null;
        Predicate<EntityPlayer> usable = viewer -> Settings.privateLootEnabled
                && viewer.world == cart.world && !(viewer instanceof FakePlayer)
                && world.getEntityFromUuid(id) == cart && cart.isUsableByPlayer(viewer);
        TextComponentTranslation title = new TextComponentTranslation("container.lootr4rlcraft.chest");
        if (loot.isFixed()) return loot.open(world, player, title, usable, cart::openInventory, cart::closeInventory);
        NBTTagCompound entry = carts.getCompoundTag(id.toString());
        ResourceLocation table = new ResourceLocation(entry.getString("Table"));
        long seed = entry.getLong("Seed");
        return loot.openGenerated(world, player, title, usable, cart::openInventory, cart::closeInventory, inv -> {
            LootContext context = new LootContext.Builder(world).withLootedEntity(cart)
                    .withLuck(player.getLuck()).withPlayer(player).build();
            world.getLootTableManager().getLootTableFromLocation(table)
                    .fillInventory(inv, seed == 0 ? new Random() : new Random(seed), context);
        });
    }

    @Override public void readFromNBT(NBTTagCompound nbt) {
        if (nbt.getInteger("Version") != 1 || !nbt.hasKey("Carts", 10)) {
            throw new IllegalStateException("Unsupported or damaged private minecart data");
        }
        loaded.clear();
        confirmed.clear();
        carts = nbt.getCompoundTag("Carts");
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger("Version", 1);
        nbt.setTag("Carts", carts.copy());
        return nbt;
    }
}
