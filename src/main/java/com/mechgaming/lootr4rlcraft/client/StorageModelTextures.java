package com.mechgaming.lootr4rlcraft.client;

import com.mechgaming.lootr4rlcraft.Lootr4RLCraft;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.block.properties.IProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

public final class StorageModelTextures {
    private static final String VC = "variedcommodities";
    private static final String RUSTIC = "rustic";
    private final ClientProxy client;
    private final TextureChoice cabinet;
    private final TextureChoice tintedCabinet;
    private final TextureChoice doubleCabinet;
    private final TextureChoice tintedDoubleCabinet;
    private final TextureChoice barrelCaps;
    private final TextureChoice[] barrelStaves = new TextureChoice[6];
    private TextureManager lastManager;
    private Map<ResourceLocation, ITextureObject> textureEntries;

    StorageModelTextures(ClientProxy client, ContainerTextureComposition textures) {
        this.client = client;
        boolean rustic = Loader.isModLoaded(RUSTIC);
        cabinet = rustic ? cabinet(textures, "cabinet_color", "cabinet") : null;
        tintedCabinet = rustic ? cabinet(textures, "cabinet", "cabinet") : null;
        doubleCabinet = rustic ? cabinet(textures, "cabinet_double_color", "cabinet_double") : null;
        tintedDoubleCabinet = rustic ? cabinet(textures, "cabinet_double", "cabinet_double") : null;

        ResourceLocation caps = new ResourceLocation(VC, "textures/models/block/barrel.png");
        barrelCaps = Loader.isModLoaded(VC)
                ? new TextureChoice(caps, textures.addModel(caps, "variedcommodities/caps"), null) : null;
        if (barrelCaps != null) {
            String[] woods = {"oak", "spruce", "birch", "jungle", "acacia", "big_oak"};
            for (int i = 0; i < woods.length; i++) {
                String plank = "planks_" + woods[i] + ".png";
                ResourceLocation nativeKey = new ResourceLocation(VC, "textures/cache/" + plank);
                ResourceLocation base = new ResourceLocation("minecraft", "textures/blocks/" + plank);
                // VC builds these virtual atlases by repeating the native Minecraft plank sprite.
                barrelStaves[i] = new TextureChoice(nativeKey,
                        textures.addModel(base, "variedcommodities/staves", 4, 2), null);
            }
        }
    }

    private static TextureChoice cabinet(ContainerTextureComposition textures, String base, String style) {
        ResourceLocation source = new ResourceLocation(RUSTIC, "textures/models/" + base + ".png");
        String art = "rustic/" + style;
        return new TextureChoice(source, textures.addModel(source, art), textures.addModel(source, art + "_mirrored"));
    }

    @SubscribeEvent
    public void installRenderers(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftForge.EVENT_BUS.unregister(this);
        if (cabinet != null) {
            install("rustic.common.tileentity.TileEntityCabinet", "rustic.client.renderer.CabinetRenderer", true);
        }
        if (barrelCaps != null) {
            install("noppes.vc.blocks.tiles.TileBarrel", "noppes.vc.client.renderer.BlockBarrelRenderer", false);
        }
    }

    private void install(String tileName, String rendererName, boolean usesCabinet) {
        try {
            Class<? extends TileEntity> type = Class.forName(tileName, false,
                    StorageModelTextures.class.getClassLoader()).asSubclass(TileEntity.class);
            wrapRenderer(type, rendererName, usesCabinet);
        } catch (ClassNotFoundException | LinkageError | ClassCastException e) {
            Lootr4RLCraft.LOGGER.warn("Could not locate {}. Using its native rendering.", tileName, e);
        }
    }

    private <T extends TileEntity> void wrapRenderer(Class<T> type, String rendererName, boolean usesCabinet) {
        TileEntitySpecialRenderer<T> original = TileEntityRendererDispatcher.instance.getRenderer(type);
        if (original == null || !rendererName.equals(original.getClass().getName())) {
            return;
        }
        ClientRegistry.bindTileEntitySpecialRenderer(type, new TileEntitySpecialRenderer<T>() {
            @Override
            public void render(T tile, double x, double y, double z, float ticks, int damage, float alpha) {
                Boolean opened = damage < 0 ? client.getTileOpened(tile) : null;
                if (opened == null) {
                    original.render(tile, x, y, z, ticks, damage, alpha);
                    return;
                }
                TextureManager manager = usesCabinet ? TileEntityRendererDispatcher.instance.renderEngine
                        : Minecraft.getMinecraft().getTextureManager();
                try (TextureAliases aliases = new TextureAliases(entries(manager))) {
                    if (usesCabinet) {
                        boolean mirrored = isCabinetMirrored(tile);
                        aliases.use(cabinet, opened, mirrored);
                        aliases.use(tintedCabinet, opened, mirrored);
                        Boolean upperOpened = client.getOpenedForRendering(tile.getWorld(), tile.getPos().up());
                        if (upperOpened != null) {
                            boolean pairOpened = opened && upperOpened;
                            aliases.use(doubleCabinet, pairOpened, mirrored);
                            aliases.use(tintedDoubleCabinet, pairOpened, mirrored);
                        }
                    } else {
                        int wood = tile.getBlockMetadata();
                        aliases.use(barrelStaves[wood >= 0 && wood < barrelStaves.length ? wood : 0], opened);
                        aliases.use(barrelCaps, opened);
                    }
                    original.render(tile, x, y, z, ticks, damage, alpha);
                }
            }

            @Override
            public boolean isGlobalRenderer(T tile) {
                return original.isGlobalRenderer(tile);
            }

            @Override
            public void renderTileEntityFast(T tile, double x, double y, double z, float ticks,
                    int damage, float partial, BufferBuilder buffer) {
                original.renderTileEntityFast(tile, x, y, z, ticks, damage, partial, buffer);
            }
        });
    }

    private static boolean isCabinetMirrored(TileEntity tile) {
        // Rustic selects its mirrored model from this listed block property.
        for (Map.Entry<IProperty<?>, Comparable<?>> property :
                tile.getWorld().getBlockState(tile.getPos()).getProperties().entrySet()) {
            if ("mirror".equals(property.getKey().getName())) {
                return Boolean.TRUE.equals(property.getValue());
            }
        }
        return false;
    }

    private Map<ResourceLocation, ITextureObject> entries(TextureManager manager) {
        if (lastManager != manager) {
            lastManager = manager;
            textureEntries = null;
            if (manager != null) {
                try {
                    textureEntries = ReflectionHelper.getPrivateValue(TextureManager.class, manager,
                            "mapTextureObjects", "field_110585_a");
                } catch (RuntimeException e) {
                    Lootr4RLCraft.LOGGER.warn("Could not access the texture cache. Using native storage textures.", e);
                }
            }
        }
        return textureEntries;
    }

    private static final class TextureChoice {
        private final ResourceLocation nativeTexture;
        private final ContainerTextureComposition.TexturePair normal;
        private final ContainerTextureComposition.TexturePair mirrored;

        private TextureChoice(ResourceLocation nativeTexture, ContainerTextureComposition.TexturePair normal,
                ContainerTextureComposition.TexturePair mirrored) {
            this.nativeTexture = nativeTexture;
            this.normal = normal;
            this.mirrored = mirrored;
        }

        private ITextureObject select(boolean opened, boolean mirror) {
            return (mirror ? mirrored : normal).get(opened);
        }
    }

    // VC binds through Minecraft's texture manager directly. Alias only the textures in this native draw.
    private static final class TextureAliases implements AutoCloseable {
        private final Map<ResourceLocation, ITextureObject> entries;
        private final Map<ResourceLocation, ITextureObject> previous = new HashMap<>();

        private TextureAliases(Map<ResourceLocation, ITextureObject> entries) {
            this.entries = entries;
        }

        private void use(TextureChoice choice, boolean opened) {
            use(choice, opened, false);
        }

        private void use(TextureChoice choice, boolean opened, boolean mirrored) {
            if (entries == null) {
                return;
            }
            ITextureObject texture = choice.select(opened, mirrored);
            if (texture != null) {
                previous.put(choice.nativeTexture, entries.put(choice.nativeTexture, texture));
            }
        }

        @Override
        public void close() {
            previous.forEach((name, texture) -> {
                if (texture == null) {
                    entries.remove(name);
                } else {
                    entries.put(name, texture);
                }
            });
        }
    }
}
