package com.mechgaming.lootr4rlcraft.serverprobe;

import com.mojang.authlib.GameProfile;
import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

final class QaServerPlayers {
    private QaServerPlayers() {}

    static EntityPlayerMP[] create(WorldServer world) {
        EntityPlayerMP[] result = new EntityPlayerMP[3];
        for (int i = 0; i < result.length; i++) {
            EntityPlayerMP actor = new EntityPlayerMP(world.getMinecraftServer(), world,
                    new GameProfile(new UUID(0x1f55054d37734a01L, 900 + i), "LootrProbe" + i), new PlayerInteractionManager(world));
            actor.interactionManager.setGameType(GameType.SURVIVAL);
            NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND) {
                private final Channel loopback = new EmbeddedChannel();
                @Override public Channel channel() { return loopback; }
            };
            new NetHandlerPlayServer(world.getMinecraftServer(), network, actor) {
                @Override public void sendPacket(Packet<?> packet) { /* Server-side actors have no remote client. */ }
            };
            result[i] = actor;
        }
        return result;
    }
}
