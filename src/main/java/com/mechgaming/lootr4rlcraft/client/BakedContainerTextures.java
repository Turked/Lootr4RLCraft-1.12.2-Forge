package com.mechgaming.lootr4rlcraft.client;

import com.mechgaming.lootr4rlcraft.Lootr4RLCraft;
import com.mechgaming.lootr4rlcraft.Settings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BlockModelRenderer;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BakedQuadRetextured;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

public final class BakedContainerTextures {
    private static final ResourceLocation BARREL = new ResourceLocation("charm", "barrel");
    private static final ResourceLocation CRATE = new ResourceLocation("charm", "crate");
    private static final ResourceLocation BOOKSHELF = new ResourceLocation("charm", "bookshelf_chest");
    private static final ResourceLocation RUSTIC_BARREL = new ResourceLocation("rustic", "barrel");
    private static final Map<String, String> CHARM_TEXTURES = new HashMap<>();
    private static final Map<String, String> RUSTIC_BARREL_TEXTURES = new HashMap<>();

    static {
        for (String wood : new String[] {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"}) {
            addTexture("crate_top_" + wood, "crate_top_barrel_bottom");
            addTexture("crate_side_" + wood, "crate_side");
            addTexture("barrel_" + wood + "_top", "barrel_top");
            addTexture("barrel_" + wood + "_bottom", "crate_top_barrel_bottom");
            addTexture("barrel_" + wood + "_side", "barrel_side");
        }
        for (int fullness = 0; fullness < 10; fullness++) {
            addTexture("bookshelf_chest_" + fullness, "bookshelf_chest");
        }
        RUSTIC_BARREL_TEXTURES.put("rustic:blocks/barrel", "rustic/barrel");
        RUSTIC_BARREL_TEXTURES.put("minecraft:blocks/planks_oak", "rustic/planks_oak");
    }

    private final ClientProxy client;
    private final boolean charmLoaded;
    private final boolean rusticLoaded;
    private volatile Map<String, TextureAtlasSprite[]> charmSprites = Collections.emptyMap();
    private volatile Map<String, TextureAtlasSprite[]> rusticBarrelSprites = Collections.emptyMap();
    private boolean installAttempted;

    BakedContainerTextures(ClientProxy client) {
        this.client = client;
        charmLoaded = Loader.isModLoaded("charm");
        rusticLoaded = Loader.isModLoaded("rustic");
    }

    private static void addTexture(String name, String art) {
        CHARM_TEXTURES.put("charm:blocks/" + name, "charm/" + art);
    }

    private static ResourceLocation texture(ResourceLocation nativeSprite, boolean opened) {
        return new ResourceLocation(Lootr4RLCraft.ID, "composed/" + nativeSprite.getResourceDomain() + "/"
                + nativeSprite.getResourcePath() + (opened ? "_opened" : "_unopened"));
    }

    @SubscribeEvent
    public void registerSprites(TextureStitchEvent.Pre event) {
        TextureMap atlas = event.getMap();
        if (atlas == Minecraft.getMinecraft().getTextureMapBlocks()) {
            if (charmLoaded) registerSprites(atlas, CHARM_TEXTURES);
            if (rusticLoaded) registerSprites(atlas, RUSTIC_BARREL_TEXTURES);
        }
    }

    private static void registerSprites(TextureMap atlas, Map<String, String> textures) {
        textures.forEach((name, art) -> {
            ResourceLocation nativeSprite = new ResourceLocation(name);
            ResourceLocation base = new ResourceLocation(nativeSprite.getResourceDomain(),
                    "textures/" + nativeSprite.getResourcePath() + ".png");
            ContainerTextureComposition.registerSprite(atlas, texture(nativeSprite, false), base, art, false);
            ContainerTextureComposition.registerSprite(atlas, texture(nativeSprite, true), base, art, true);
        });
    }

    @SubscribeEvent
    public void readSprites(TextureStitchEvent.Post event) {
        TextureMap atlas = event.getMap();
        if (atlas == Minecraft.getMinecraft().getTextureMapBlocks()) {
            if (charmLoaded) charmSprites = readSprites(atlas, CHARM_TEXTURES);
            if (rusticLoaded) rusticBarrelSprites = readSprites(atlas, RUSTIC_BARREL_TEXTURES);
        }
    }

    private static Map<String, TextureAtlasSprite[]> readSprites(TextureMap atlas, Map<String, String> textures) {
        Map<String, TextureAtlasSprite[]> loaded = new HashMap<>();
        for (String name : textures.keySet()) {
            ResourceLocation nativeSprite = new ResourceLocation(name);
            loaded.put(name, new TextureAtlasSprite[] {
                    findSprite(atlas, nativeSprite, false), findSprite(atlas, nativeSprite, true)
            });
        }
        return loaded;
    }

    private static TextureAtlasSprite findSprite(TextureMap atlas, ResourceLocation nativeSprite, boolean opened) {
        TextureAtlasSprite sprite = atlas.getAtlasSprite(texture(nativeSprite, opened).toString());
        return sprite == atlas.getMissingSprite() ? null : sprite;
    }

    private Map<String, TextureAtlasSprite[]> spritesFor(ResourceLocation id) {
        if (RUSTIC_BARREL.equals(id)) return rusticBarrelSprites;
        if (BARREL.equals(id) || CRATE.equals(id) || BOOKSHELF.equals(id)) return charmSprites;
        return Collections.emptyMap();
    }

    void refreshBlock(WorldClient world, BlockPos pos) {
        if (!Settings.indicators || spritesFor(world.getBlockState(pos).getBlock().getRegistryName()).isEmpty()) {
            return;
        }

        if (!installAttempted) {
            Minecraft mc = Minecraft.getMinecraft();
            BlockRendererDispatcher nativeDispatcher = mc.getBlockRendererDispatcher();
            installAttempted = true;
            try {
                // Forge 1.12 gives the dispatcher a position, before the baked model loses that context.
                ReflectionHelper.setPrivateValue(Minecraft.class, mc,
                        new ContainerDispatcher(mc, nativeDispatcher), "blockRenderDispatcher", "field_175618_aM");
            } catch (RuntimeException e) {
                Lootr4RLCraft.LOGGER.warn("Could not install baked container textures. Using native textures.", e);
            }
        }
        world.markBlockRangeForRenderUpdate(pos, pos);
    }

    private final class ContainerDispatcher extends BlockRendererDispatcher {
        private final BlockRendererDispatcher original;

        private ContainerDispatcher(Minecraft minecraft, BlockRendererDispatcher original) {
            super(original.getBlockModelShapes(), minecraft.getBlockColors());
            this.original = original;
        }

        @Override
        public boolean renderBlock(IBlockState state, BlockPos pos, IBlockAccess world, BufferBuilder buffer) {
            Map<String, TextureAtlasSprite[]> sprites = spritesFor(state.getBlock().getRegistryName());
            if (Settings.indicators && !sprites.isEmpty() && state.getRenderType() == EnumBlockRenderType.MODEL) {
                Boolean opened = client.getOpenedForRendering(world, pos);
                if (opened != null) {
                    if (world.getWorldType() != WorldType.DEBUG_ALL_BLOCK_STATES) {
                        try {
                            state = state.getActualState(world, pos);
                        } catch (Exception ignored) {
                            // The native dispatcher also falls back to the listed state.
                        }
                    }
                    IBakedModel model = original.getModelForState(state);
                    IBlockState extended = state.getBlock().getExtendedState(state, world, pos);
                    return original.getBlockModelRenderer().renderModel(world,
                            new ContainerModel(model, sprites, opened), extended, pos, buffer, true);
                }
            }
            return original.renderBlock(state, pos, world, buffer);
        }

        @Override
        public void renderBlockDamage(IBlockState state, BlockPos pos, TextureAtlasSprite texture, IBlockAccess world) {
            original.renderBlockDamage(state, pos, texture, world);
        }

        @Override
        public void renderBlockBrightness(IBlockState state, float brightness) {
            original.renderBlockBrightness(state, brightness);
        }

        @Override
        public IBakedModel getModelForState(IBlockState state) {
            return original.getModelForState(state);
        }

        @Override
        public BlockModelRenderer getBlockModelRenderer() {
            return original.getBlockModelRenderer();
        }

        @Override
        public void onResourceManagerReload(IResourceManager manager) {
            original.onResourceManagerReload(manager);
        }
    }

    private static final class ContainerModel extends BakedModelWrapper<IBakedModel> {
        private final Map<String, TextureAtlasSprite[]> sprites;
        private final int appearance;

        private ContainerModel(IBakedModel model, Map<String, TextureAtlasSprite[]> sprites, boolean opened) {
            super(model);
            this.sprites = sprites;
            this.appearance = opened ? 1 : 0;
        }

        @Override
        public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long seed) {
            List<BakedQuad> nativeQuads = super.getQuads(state, side, seed);
            List<BakedQuad> retextured = null;
            for (int i = 0; i < nativeQuads.size(); i++) {
                BakedQuad quad = nativeQuads.get(i);
                TextureAtlasSprite[] pair = sprites.get(quad.getSprite().getIconName());
                TextureAtlasSprite replacement = pair == null ? null : pair[appearance];
                if (replacement != null) {
                    if (retextured == null) {
                        retextured = new ArrayList<>(nativeQuads);
                    }
                    retextured.set(i, new BakedQuadRetextured(quad, replacement));
                }
            }
            return retextured == null ? nativeQuads : retextured;
        }
    }
}
