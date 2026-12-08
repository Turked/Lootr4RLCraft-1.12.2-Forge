package com.mechgaming.lootr4rlcraft.client;

import com.mechgaming.lootr4rlcraft.Lootr4RLCraft;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.data.TextureMetadataSection;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class ContainerTextureComposition implements IResourceManagerReloadListener {
    private final List<GeneratedTexture> modelTextures = new ArrayList<>();

    TexturePair addModel(ResourceLocation source, String art) {
        return addModel(source, art, 1, 1);
    }

    TexturePair addModel(ResourceLocation source, String art, int columns, int rows) {
        TexturePair pair = new TexturePair(new GeneratedTexture(source, overlay(art, false), columns, rows),
                new GeneratedTexture(source, overlay(art, true), columns, rows));
        modelTextures.add(pair.unopened);
        modelTextures.add(pair.opened);
        return pair;
    }

    @SubscribeEvent
    public void initialize(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftForge.EVENT_BUS.unregister(this);
        IResourceManager resources = Minecraft.getMinecraft().getResourceManager();
        if (resources instanceof IReloadableResourceManager) {
            // Forge 1.12 calls the listener immediately and again on each resource reload.
            ((IReloadableResourceManager) resources).registerReloadListener(this);
        } else {
            onResourceManagerReload(resources);
        }
    }

    @Override
    public void onResourceManagerReload(IResourceManager resources) {
        for (GeneratedTexture texture : modelTextures) {
            try {
                texture.loadTexture(resources);
            } catch (IOException | RuntimeException e) {
                texture.deleteGlTexture();
                Lootr4RLCraft.LOGGER.debug("Using native texture {} without overlay {}: {}",
                        texture.source, texture.art, e.toString());
            }
        }
    }

    static void registerSprite(TextureMap atlas, ResourceLocation sprite, ResourceLocation source,
            String art, boolean opened) {
        atlas.setTextureEntry(new ComposedSprite(atlas, sprite, source, overlay(art, opened)));
    }

    private static ResourceLocation overlay(String art, boolean opened) {
        return new ResourceLocation(Lootr4RLCraft.ID, "textures/overlays/" + art
                + (opened ? "_opened.png" : "_unopened.png"));
    }

    private static BufferedImage read(IResource resource) throws IOException {
        BufferedImage image = TextureUtil.readBufferedImage(resource.getInputStream());
        if (image == null) {
            throw new IOException("Invalid PNG: " + resource.getResourceLocation());
        }
        return image;
    }

    private static BufferedImage compose(IResourceManager resources, IResource base, ResourceLocation art,
            int columns, int rows) throws IOException {
        try (IResource layer = resources.getResource(art)) {
            BufferedImage result = OverlayPixels.compose(read(base), read(layer), columns, rows);
            if (result == null) {
                throw new IOException("Incompatible native and overlay dimensions");
            }
            return result;
        }
    }

    static final class TexturePair {
        private final GeneratedTexture unopened;
        private final GeneratedTexture opened;

        private TexturePair(GeneratedTexture unopened, GeneratedTexture opened) {
            this.unopened = unopened;
            this.opened = opened;
        }

        GeneratedTexture get(boolean isOpened) {
            GeneratedTexture texture = isOpened ? opened : unopened;
            return texture.available ? texture : null;
        }
    }

    static final class GeneratedTexture extends AbstractTexture {
        private final ResourceLocation source;
        private final ResourceLocation art;
        private final int columns;
        private final int rows;
        private boolean available;

        private GeneratedTexture(ResourceLocation source, ResourceLocation art, int columns, int rows) {
            this.source = source;
            this.art = art;
            this.columns = columns;
            this.rows = rows;
        }

        @Override
        public void loadTexture(IResourceManager resources) throws IOException {
            available = false;
            deleteGlTexture();
            try (IResource base = resources.getResource(source)) {
                TextureMetadataSection settings = base.getMetadata("texture");
                BufferedImage image = compose(resources, base, art, columns, rows);
                TextureUtil.uploadTextureImageAllocate(getGlTextureId(), image,
                        settings != null && settings.getTextureBlur(), settings != null && settings.getTextureClamp());
            }
            available = true;
        }

        void bind() {
            GlStateManager.bindTexture(getGlTextureId());
        }
    }

    private static final class ComposedSprite extends TextureAtlasSprite {
        private final TextureMap atlas;
        private final ResourceLocation source;
        private final ResourceLocation art;

        private ComposedSprite(TextureMap atlas, ResourceLocation sprite, ResourceLocation source, ResourceLocation art) {
            super(sprite.toString());
            this.atlas = atlas;
            this.source = source;
            this.art = art;
        }

        @Override
        public boolean hasCustomLoader(IResourceManager resources, ResourceLocation location) {
            return true;
        }

        @Override
        public boolean load(IResourceManager resources, ResourceLocation location,
                Function<ResourceLocation, TextureAtlasSprite> dependencies) {
            try (IResource base = resources.getResource(source)) {
                if (base.getMetadata("animation") != null) {
                    return true;
                }
                BufferedImage image = compose(resources, base, art, 1, 1);
                setIconWidth(image.getWidth());
                setIconHeight(image.getHeight());
                // Forge reads every requested mip slot, generating the levels left null.
                int[][] frame = new int[atlas.getMipmapLevels() + 1][];
                frame[0] = OverlayPixels.spritePixels(image);
                setFramesTextureData(Collections.singletonList(frame));
                return false; // Forge stitches this sprite and generates its mipmaps.
            } catch (IOException | RuntimeException e) {
                Lootr4RLCraft.LOGGER.debug("Using native sprite {} without overlay {}: {}", source, art, e.toString());
                return true;
            }
        }
    }
}
