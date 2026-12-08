package com.mechgaming.lootr4rlcraft.client;

import com.mechgaming.lootr4rlcraft.Lootr4RLCraft;
import com.mechgaming.lootr4rlcraft.chest.InstancedChestTile;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.entity.RenderMinecart;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.tileentity.TileEntityChestRenderer;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class SingleChestTextures {
    private static final String QUARK_TILE = "vazkii.quark.decoration.tile.TileCustomChest";
    private static final String QUARK_RENDERER = "vazkii.quark.decoration.client.render.RenderTileCustomChest";
    private final ClientProxy client;
    private final Map<ResourceLocation, ContainerTextureComposition.TexturePair> chestTextures = new HashMap<>();
    private TextureManager nativeTextures;
    private ChestTextureManager openedTextures;
    private ChestTextureManager unopenedTextures;

    SingleChestTextures(ClientProxy client, ContainerTextureComposition textures) {
        this.client = client;
        addAtlases(textures, "minecraft", "textures/entity/chest/", "normal");
        addAtlases(textures, "minecraft", "textures/entity/chest/", "trapped");
        if (Loader.isModLoaded("quark")) {
            for (String wood : new String[] {"spruce", "birch", "jungle", "acacia", "dark_oak"}) {
                addAtlases(textures, "quark", "textures/blocks/chests/", wood);
                addAtlases(textures, "quark", "textures/blocks/chests/", wood + "_trap");
            }
        }
    }

    private void addAtlases(ContainerTextureComposition textures, String mod, String folder, String name) {
        ResourceLocation single = new ResourceLocation(mod, folder + name + ".png");
        ResourceLocation large = new ResourceLocation(mod, folder + name + "_double.png");
        chestTextures.put(single, textures.addModel(single, "chest/single"));
        chestTextures.put(large, textures.addModel(large, "chest/double"));
    }

    void register() {
        MinecraftForge.EVENT_BUS.register(this);
        RenderingRegistry.registerEntityRenderingHandler(EntityMinecartChest.class, manager ->
                new RenderMinecart<EntityMinecartChest>(manager) {
                    @Override
                    protected void renderCartContents(EntityMinecartChest cart, float ticks, IBlockState cargo) {
                        Boolean opened = cargo.getBlock() == Blocks.CHEST ? client.getMinecartOpened(cart) : null;
                        if (opened == null) {
                            super.renderCartContents(cart, ticks, cargo);
                        } else {
                            withChestTexture(opened, () -> super.renderCartContents(cart, ticks, cargo));
                        }
                    }
                });
    }

    @SubscribeEvent
    public void installRenderers(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // The first client tick runs after the mods have bound their native renderers.
        MinecraftForge.EVENT_BUS.unregister(this);
        String vanillaRenderer = TileEntityChestRenderer.class.getName();
        wrapRenderer(TileEntityChest.class, vanillaRenderer);
        wrapRenderer(InstancedChestTile.class, vanillaRenderer);
        if (Loader.isModLoaded("quark")) {
            try {
                Class<? extends TileEntityChest> type = Class.forName(QUARK_TILE, false,
                        SingleChestTextures.class.getClassLoader()).asSubclass(TileEntityChest.class);
                wrapRenderer(type, QUARK_RENDERER);
            } catch (ClassNotFoundException | LinkageError | ClassCastException e) {
                Lootr4RLCraft.LOGGER.warn("Could not locate the Quark chest tile. Using Quark's native rendering.", e);
            }
        }
    }

    private <T extends TileEntityChest> void wrapRenderer(Class<T> type, String expected) {
        TileEntitySpecialRenderer<T> original = TileEntityRendererDispatcher.instance.getRenderer(type);
        if (original == null || !expected.equals(original.getClass().getName())) {
            return;
        }
        ClientRegistry.bindTileEntitySpecialRenderer(type, new TileEntitySpecialRenderer<T>() {
            @Override
            public void render(T chest, double x, double y, double z, float ticks, int damage, float alpha) {
                Boolean opened = damage < 0 ? getModelOpened(chest) : null;
                if (opened == null) {
                    original.render(chest, x, y, z, ticks, damage, alpha);
                } else {
                    withChestTexture(opened, () -> original.render(chest, x, y, z, ticks, damage, alpha));
                }
            }

            @Override
            public boolean isGlobalRenderer(T chest) {
                return original.isGlobalRenderer(chest);
            }

            @Override
            public void renderTileEntityFast(T chest, double x, double y, double z, float ticks,
                    int damage, float partial, BufferBuilder buffer) {
                original.renderTileEntityFast(chest, x, y, z, ticks, damage, partial, buffer);
            }
        });
    }

    private Boolean getModelOpened(TileEntityChest chest) {
        Boolean opened = client.getTileOpened(chest);
        if (opened == null) {
            return null;
        }
        // The native renderer draws the joined model from the half with a positive-axis neighbor.
        chest.checkForAdjacentChests();
        TileEntityChest partner = chest.adjacentChestXPos != null ? chest.adjacentChestXPos : chest.adjacentChestZPos;
        if (partner == null) {
            return opened;
        }
        Boolean other = client.getTileOpened(partner);
        return other == null ? null : opened && other;
    }

    private void withChestTexture(boolean opened, Runnable render) {
        TileEntityRendererDispatcher dispatcher = TileEntityRendererDispatcher.instance;
        TextureManager previous = dispatcher.renderEngine;
        if (previous == null) {
            render.run();
            return;
        }
        TextureManager base = previous instanceof ChestTextureManager
                ? ((ChestTextureManager) previous).delegate : previous;
        if (nativeTextures != base) {
            nativeTextures = base;
            openedTextures = new ChestTextureManager(base, true);
            unopenedTextures = new ChestTextureManager(base, false);
        }
        // Both chest TESRs bind through this dispatcher, including the worldless minecart cargo tile.
        dispatcher.renderEngine = opened ? openedTextures : unopenedTextures;
        try {
            render.run();
        } finally {
            dispatcher.renderEngine = previous;
        }
    }

    private final class ChestTextureManager extends TextureManager {
        private final TextureManager delegate;
        private final boolean opened;

        private ChestTextureManager(TextureManager delegate, boolean opened) {
            super(Minecraft.getMinecraft().getResourceManager());
            this.delegate = delegate;
            this.opened = opened;
        }

        @Override
        public void bindTexture(ResourceLocation location) {
            ContainerTextureComposition.TexturePair pair = chestTextures.get(location);
            ContainerTextureComposition.GeneratedTexture texture = pair == null ? null : pair.get(opened);
            if (texture == null) {
                delegate.bindTexture(location);
            } else {
                texture.bind();
            }
        }
    }
}
