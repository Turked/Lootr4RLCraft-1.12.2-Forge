package com.mechgaming.lootr4rlcraft.serverprobe;

import java.io.IOException;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import org.apache.logging.log4j.LogManager;

@Mod(modid = "lootrstockbenchmark", name = "Lootr stock benchmark fixture", version = "1", acceptableRemoteVersions = "*")
public final class StockBenchmarkMod {
    @Mod.EventHandler
    public void starting(FMLServerStartingEvent event) {
        ExplorationLoadProbe probe = new ExplorationLoadProbe();
        MinecraftForge.EVENT_BUS.register(probe);
        event.registerServerCommand(new CommandBase() {
            @Override public String getName() { return "lootrqabench"; }
            @Override public String getUsage(ICommandSender sender) { return "lootrqabench"; }
            @Override public int getRequiredPermissionLevel() { return 4; }
            @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
                WorldServer world = server.getWorld(0);
                if (sender != server || args.length != 0 || !"MatchedBenchmark".equals(world.getSaveHandler().getWorldDirectory().getName()))
                    throw new CommandException("Requires the console of a disposable MatchedBenchmark world");
                LogManager.getLogger("lootr-load").info("MATCHED_LOAD productInstalled={}", Loader.isModLoaded("lootr4rlcraft"));
                try {
                    probe.begin(world, QaServerPlayers.create(world));
                } catch (IOException error) {
                    throw new CommandException("Benchmark setup failed: " + error);
                }
            }
        });
    }
}
