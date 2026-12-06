package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.chest.LockAccess;
import com.mechgaming.lootr4rlcraft.container.ContainerChunkData;
import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.block.BlockChest;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Compare the complete seeded native roll with each opener's guarded private menu. */
final class TableParityProbe extends CommandBase {
    private static final Logger LOG = LogManager.getLogger("lootr-table-parity");
    private final Supplier<EntityPlayerMP[]> players;
    private final Map<String, Integer> compared = new TreeMap<>();
    private int mismatches;
    private int locked;
    private int obstructed;
    private boolean ran;

    TableParityProbe(Supplier<EntityPlayerMP[]> players) { this.players = players; }
    @Override public String getName() { return "lootrqaparity"; }
    @Override public int getRequiredPermissionLevel() { return 4; }
    @Override public String getUsage(ICommandSender sender) { return "lootrqaparity"; }

    @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        WorldServer world = server.getWorld(0);
        Path root = world.getSaveHandler().getWorldDirectory().toPath();
        if (sender != server || args.length != 0 || ran || !"TableParity".equals(root.getFileName().toString()))
            throw new CommandException("Requires a fresh disposable TableParity copy");
        ran = true;
        EntityPlayerMP[] actors = players.get();
        int generated = 0, scripted = 0;
        try {
            for (int i = 0; i < actors.length; i++)
                actors[i].getEntityAttribute(SharedMonsterAttributes.LUCK).setBaseValue(i * 2);
            for (String line : Files.readAllLines(root.resolve("data/parity-positions.txt"))) {
                String[] parts = line.split(" ");
                BlockPos pos = new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                world.getChunkFromBlockCoords(pos);
                if (compare(world, actors, pos, parts[3])) generated++;
            }
            for (String name : Files.readAllLines(root.resolve("data/parity-tables.txt"))) {
                BlockPos pos = new BlockPos(-223 + 2 * (scripted % 6), 236, 242 + 4 * (scripted / 6));
                require(world.isAirBlock(pos), "Occupied scripted fixture site " + pos);
                world.setBlockState(pos, Blocks.CHEST.getDefaultState(), 3);
                TileEntityChest chest = (TileEntityChest) world.getTileEntity(pos);
                chest.setLootTable(new ResourceLocation(name), 120029L + scripted);
                ContainerLoot.convert(world, pos, false);
                require(compare(world, actors, pos, identity(chest).toString()), "Scripted fixture unavailable " + name);
                scripted++;
            }
            for (EntityPlayerMP actor : actors) world.getSaveHandler().getPlayerNBTManager().writePlayerData(actor);
            LOG.info("PARITY sources={}", compared);
            require(generated >= 100 && scripted >= 4, "Too few samples");
            LOG.info("PARITY_RESULT {} generated={} scripted={} actors={} luck=0,2,4 locked={} obstructed={} mismatchedInventories={}",
                    mismatches == 0 ? "PASS" : "FAIL", generated, scripted, actors.length, locked, obstructed, mismatches);
        } catch (IOException | RuntimeException error) {
            LOG.error("PARITY_RESULT FAIL", error);
        }
    }

    private boolean compare(WorldServer world, EntityPlayerMP[] actors, BlockPos pos, String key) {
        TileEntityChest tile = (TileEntityChest) world.getTileEntity(pos);
        require(ContainerLoot.isManaged(tile) && identity(tile).toString().equals(key), "Original marker missing at " + pos);
        if (!LockAccess.canOpen(world, pos)) {
            locked++;
            return false;
        }
        if (((BlockChest) tile.getBlockType()).getLockableContainer(world, pos) == null) {
            obstructed++;
            return false;
        }
        Chunk chunk = world.getChunkFromBlockCoords(pos);
        ContainerChunkData store = chunk.getCapability(ContainerChunkData.CAPABILITY, null);
        NBTTagCompound records = (NBTTagCompound) ContainerChunkData.CAPABILITY.writeNBT(store, null);
        NBTTagCompound part = records.getCompoundTag("Containers").getCompoundTag(key).getTagList("Parts", 10).getCompoundTagAt(0);
        NBTTagCompound source = part.getCompoundTag("Source");
        require(source.hasKey("id") && part.getCompoundTag("lootr4rlcraft").getCompoundTag("Players").getKeySet().isEmpty(),
                "Missing source or already allocated " + pos);
        String table = source.hasKey("LootTable") ? source.getString("LootTable") : "fixed";
        if (!table.equals("fixed")) require(source.getLong("LootTableSeed") != 0, "Requires an original nonzero native seed");
        boolean nonempty = false;
        for (EntityPlayerMP actor : actors) {
            actor.setPosition(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1);
            TileEntityChest nativeControl = new TileEntityChest();
            nativeControl.setWorld(world);
            nativeControl.readFromNBT(source.copy());
            nativeControl.fillWithLoot(actor);
            require(ContainerLoot.open(actor, pos) && actor.openContainer instanceof ContainerChest, "Private open failed at " + pos);
            IInventory managed = ((ContainerChest) actor.openContainer).getLowerChestInventory();
            require(managed.getSizeInventory() == 27 && "lootr".equals(managed.getDisplayName().getUnformattedText()), "Wrong menu");
            boolean matched = true;
            for (int slot = 0; slot < 27; slot++) {
                ItemStack expected = nativeControl.getStackInSlot(slot);
                nonempty |= !expected.isEmpty();
                ItemStack actual = managed.getStackInSlot(slot);
                if (!ItemStack.areItemStacksEqual(expected, actual)) {
                    if (matched && mismatches < 12)
                        LOG.warn("PARITY_DIFF {} {} luck={} slot={} native={} private={}", table, pos, actor.getLuck(),
                                slot, expected.serializeNBT(), actual.serializeNBT());
                    matched = false;
                }
            }
            if (!matched) mismatches++;
            actor.closeScreen();
        }
        if (table.startsWith("loottweaker:")) require(nonempty, "Empty controls for scripted table " + table);
        compared.merge(table, 1, Integer::sum);
        return true;
    }

    private static UUID identity(TileEntityChest tile) {
        return tile.getTileData().getCompoundTag(ContainerLoot.MARKER).getUniqueId("Id");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
