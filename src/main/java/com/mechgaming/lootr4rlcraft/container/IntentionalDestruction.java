package com.mechgaming.lootr4rlcraft.container;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** A break event runs before native removal. Defer cleanup until that removal can be verified. */
public final class IntentionalDestruction {
    private static final int WARNING_INTERVAL = 40;
    private static final Map<EntityPlayerMP, Integer> WARNED = new WeakHashMap<>();
    private static final Queue<Runnable> AFTER_BREAK = new ArrayDeque<>();

    public static boolean allowed(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP) || player instanceof FakePlayer || player.isSpectator()) {
            return false;
        }
        if (player.isSneaking()) {
            return true;
        }
        EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
        int tick = player.ticksExisted;
        Integer last = WARNED.put(serverPlayer, tick);
        if (last == null || tick - last >= WARNING_INTERVAL) {
            player.sendStatusMessage(new TextComponentTranslation("message.lootr4rlcraft.destroy"), false);
        }
        return false;
    }

    public static void afterBreak(Runnable verifyAndCleanUp) {
        AFTER_BREAK.add(verifyAndCleanUp);
    }

    @SubscribeEvent
    public void beforeWorldTick(TickEvent.WorldTickEvent event) {
        // Finish network-driven breaks before the next chunk unload pass.
        if (event.phase == TickEvent.Phase.START && event.world instanceof WorldServer) finishPending();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void endTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) finishPending();
    }

    private static void finishPending() {
        Runnable task;
        while ((task = AFTER_BREAK.poll()) != null) task.run();
    }
}
