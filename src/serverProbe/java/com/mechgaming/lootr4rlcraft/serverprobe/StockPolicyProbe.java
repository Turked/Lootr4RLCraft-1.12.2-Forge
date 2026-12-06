package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mechgaming.lootr4rlcraft.Settings;
import com.mechgaming.lootr4rlcraft.container.ContainerLoot;
import java.util.function.Supplier;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.apache.logging.log4j.LogManager;

/** Operator-policy regression on the known migrated, named diamond fixture. */
final class StockPolicyProbe extends CommandBase {
    private static final BlockPos FIXED = new BlockPos(-218, 241, 252);
    private final Supplier<EntityPlayerMP[]> viewers;

    StockPolicyProbe(Supplier<EntityPlayerMP[]> viewers) { this.viewers = viewers; }
    @Override public String getName() { return "lootrqapolicy"; }
    @Override public int getRequiredPermissionLevel() { return 4; }
    @Override public String getUsage(ICommandSender sender) { return "lootrqapolicy restricted|suspended|restored"; }

    @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        WorldServer world = server.getWorld(0);
        if (sender != server || args.length != 1 || !"PackMigration".equals(world.getSaveHandler().getWorldDirectory().getName()))
            throw new CommandException(getUsage(sender));
        require(ContainerLoot.isManaged(world.getTileEntity(FIXED)), "Migrated marker missing");
        EntityPlayerMP[] actors = viewers.get();
        try {
            if ("suspended".equals(args[0]) || "restored".equals(args[0])) {
                for (int i = 0; i < 2; i++) {
                    require(world.getSaveHandler().getPlayerNBTManager().readPlayerData(actors[i]) != null,
                            "Missing native QA player file " + actors[i].getUniqueID());
                    require(heldDiamonds(actors[i]) == (i == 0 ? 2 : 0), "Native inventory balance was incorrect");
                }
            }
            switch (args[0]) {
                case "restricted":
                    require(!Settings.allowInspect && !Settings.blockAllowed("minecraft:chest", "native")
                                    && Settings.blockAllowed("minecraft:trapped_chest", "native"),
                            "Expected inspect disabled, chest excluded, trapped chest included");
                    IInventory fixed = open(actors[0], world, 5);
                    require(actors[0].inventory.addItemStackToInventory(fixed.decrStackSize(3, 2)), "Withdrawal failed");
                    require(fixed.getStackInSlot(3).getCount() == 3, "Withdrawal balance");
                    actors[0].closeScreen();
                    open(actors[1], world, 5);
                    actors[1].closeScreen();
                    require(heldDiamonds(actors[0]) == 2 && heldDiamonds(actors[1]) == 0, "Native withdrawal balance");
                    for (int i = 0; i < 2; i++) world.getSaveHandler().getPlayerNBTManager().writePlayerData(actors[i]);
                    break;
                case "suspended":
                    require(!Settings.privateLootEnabled, "Global enablePrivateLoot must be false");
                    activate(actors[0], world);
                    require(actors[0].openContainer == actors[0].inventoryContainer, "Disabled private menu was accessible");
                    break;
                case "restored":
                    require(Settings.privateLootEnabled && Settings.allowInspect
                                    && Settings.blockAllowed("minecraft:chest", "native"), "Restore stock product defaults");
                    open(actors[0], world, 3);
                    open(actors[1], world, 5);
                    break;
                default:
                    throw new CommandException(getUsage(sender));
            }
            LogManager.getLogger("lootr-policy-probe").info("POLICY PASS mode={} existingMarker=true nativeBalances=2,0 private={}",
                    args[0], "suspended".equals(args[0]) ? "access-denied" : "3,5");
        } finally {
            for (EntityPlayerMP actor : actors) if (actor.openContainer != actor.inventoryContainer) actor.closeScreen();
        }
    }

    private static int heldDiamonds(EntityPlayerMP actor) {
        int count = 0;
        for (ItemStack item : actor.inventory.mainInventory)
            if (item.getItem() == Items.DIAMOND && "PackMigration fixed".equals(item.getDisplayName())) count += item.getCount();
        return count;
    }

    private static void activate(EntityPlayerMP actor, WorldServer world) {
        actor.setPosition(FIXED.getX() + 0.5, FIXED.getY(), FIXED.getZ() + 1.0);
        actor.interactionManager.processRightClickBlock(actor, world, ItemStack.EMPTY, EnumHand.MAIN_HAND,
                FIXED, EnumFacing.SOUTH, 0.5F, 0.5F, 0.5F);
    }

    private static IInventory open(EntityPlayerMP actor, WorldServer world, int expected) throws CommandException {
        activate(actor, world);
        require(actor.openContainer instanceof ContainerChest, "Existing private menu did not open");
        IInventory actual = ((ContainerChest) actor.openContainer).getLowerChestInventory();
        ItemStack item = actual.getStackInSlot(3);
        require(actual.getSizeInventory() == 27 && item.getItem() == Items.DIAMOND && item.getCount() == expected
                && "PackMigration fixed".equals(item.getDisplayName()), "Saved named diamond balance was incorrect");
        return actual;
    }

    private static void require(boolean condition, String reason) throws CommandException {
        if (!condition) throw new CommandException(reason);
    }
}
