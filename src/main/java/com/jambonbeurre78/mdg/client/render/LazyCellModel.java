package com.jambonbeurre78.mdg.client.render;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.FormedPartBlock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.property.IExtendedBlockState;

import javax.annotation.Nullable;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every formed part block of every machine shares this one model. It bakes the cell model a part needs (named in
 * blockstates/&lt;part&gt;.json, "cell=N,facing=F" variants as the original ships them) the first time that cell is drawn,
 * then keeps it. The original bakes all of its ~23,000 cell models x 4 facings at load: far too much for a 1.12 pack
 * of ~900 mods, so nothing is baked before it is on screen. The textures are stitched up front (formed_textures.txt).
 * The cell index comes from the extended state (FormedPartBlock.CELL), never a listed property: a listed 0..1000 cell
 * property would build millions of state-table entries per block.
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public final class LazyCellModel implements IBakedModel {
    private static final FaceBakery FACES = new FaceBakery();
    /** per part block: variant key -> model name + y rotation, parsed once from its blockstate file */
    private final Map<FormedPartBlock, Map<String, String[]>> variants = new ConcurrentHashMap<>();
    /** per part block: (cell << 2 | facing) -> baked model */
    private final Map<FormedPartBlock, Map<Integer, IBakedModel>> baked = new ConcurrentHashMap<>();
    private final Map<ResourceLocation, ModelBlock> modelJson = new ConcurrentHashMap<>();

    @Override
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
        if (!(state instanceof IExtendedBlockState) || !(state.getBlock() instanceof FormedPartBlock)) return Collections.emptyList();
        Integer cell = ((IExtendedBlockState) state).getValue(FormedPartBlock.CELL);
        if (cell == null || cell < 0) return Collections.emptyList();
        FormedPartBlock block = (FormedPartBlock) state.getBlock();
        EnumFacing facing = state.getValue(FormedPartBlock.FACING);
        IBakedModel m = this.baked.computeIfAbsent(block, b -> new ConcurrentHashMap<>())
                .computeIfAbsent(cell << 2 | facing.getHorizontalIndex(), k -> bake(block, cell, facing));
        return m == null ? Collections.emptyList() : m.getQuads(state, side, rand);
    }

    @Nullable
    private IBakedModel bake(FormedPartBlock block, int cell, EnumFacing facing) {
        try {
            String[] v = this.variants.computeIfAbsent(block, this::readVariants).get("cell=" + cell + ",facing=" + facing.getName());
            if (v == null) return EMPTY;
            ModelBlock model = load(new ResourceLocation(v[0]));
            if (model == null) return EMPTY;
            return bakeModel(model, ModelRotation.getModelRotation(0, Integer.parseInt(v[1])));
        } catch (Exception e) {
            MDG.LOG.warn("cell model {} #{} failed: {}", block.getRegistryName(), cell, e.toString());
            return EMPTY;
        }
    }

    /** one named model ("modid:path"), rotated; cached per name + rotation (used by LazyMultipartModel too) */
    private final Map<String, IBakedModel> named = new ConcurrentHashMap<>();

    @Nullable
    public IBakedModel bakeNamed(String model, ModelRotation rot) {
        return this.named.computeIfAbsent(model + "@" + rot.name(), k -> {
            ModelBlock m = load(new ResourceLocation(model));
            return m == null ? EMPTY : bakeModel(m, rot);
        });
    }

    private Map<String, String[]> readVariants(FormedPartBlock block) {
        Map<String, String[]> out = new HashMap<>();
        ResourceLocation rl = new ResourceLocation(MDG.MODID, "blockstates/" + block.getRegistryName().getPath() + ".json");
        try (Reader r = new InputStreamReader(Minecraft.getMinecraft().getResourceManager().getResource(rl).getInputStream(), StandardCharsets.UTF_8)) {
            JsonObject vs = new JsonParser().parse(r).getAsJsonObject().getAsJsonObject("variants");
            for (Map.Entry<String, JsonElement> e : vs.entrySet()) {
                JsonObject o = e.getValue().isJsonArray() ? e.getValue().getAsJsonArray().get(0).getAsJsonObject() : e.getValue().getAsJsonObject();
                out.put(e.getKey(), new String[]{o.get("model").getAsString(), o.has("y") ? o.get("y").getAsString() : "0"});
            }
        } catch (Exception e) {
            MDG.LOG.warn("no cell blockstate for {}: {}", block.getRegistryName(), e.toString());
        }
        return out;
    }

    /** "modid:path" (1.12 blockstate style) -> models/block/path.json, parents resolved */
    @Nullable
    private ModelBlock load(ResourceLocation name) {
        ModelBlock m = this.modelJson.get(name);
        if (m != null) return m;
        String path = name.getPath();
        if (!path.startsWith("block/") && !path.startsWith("item/")) path = "block/" + path;
        ResourceLocation file = new ResourceLocation(name.getNamespace(), "models/" + path + ".json");
        try (Reader r = new InputStreamReader(Minecraft.getMinecraft().getResourceManager().getResource(file).getInputStream(), StandardCharsets.UTF_8)) {
            m = ModelBlock.deserialize(r);
            m.name = name.toString();
            ResourceLocation parent = m.getParentLocation();
            if (parent != null && !parent.getPath().startsWith("builtin/")) m.parent = load(parent);
            this.modelJson.put(name, m);
            return m;
        } catch (Exception e) {
            MDG.LOG.warn("cell model {} unreadable: {}", file, e.toString());
            return null;
        }
    }

    private static TextureAtlasSprite sprite(String name) {
        TextureMap map = Minecraft.getMinecraft().getTextureMapBlocks();
        return name == null || name.startsWith("#") ? map.getMissingSprite() : map.getAtlasSprite(new ResourceLocation(name).toString());
    }

    /** vanilla ModelBakery#bakeModel */
    private static IBakedModel bakeModel(ModelBlock model, ModelRotation rot) {
        SimpleBakedModel.Builder b = new SimpleBakedModel.Builder(model, ItemOverrideList.NONE).setTexture(sprite(model.resolveTextureName("particle")));
        for (BlockPart part : model.getElements()) {
            for (EnumFacing f : part.mapFaces.keySet()) {
                BlockPartFace face = part.mapFaces.get(f);
                TextureAtlasSprite tex = sprite(model.resolveTextureName(face.texture));
                BakedQuad q = FACES.makeBakedQuad(part.positionFrom, part.positionTo, face, tex, f, rot, part.partRotation, false, part.shade);
                if (face.cullFace == null) b.addGeneralQuad(q);
                else b.addFaceQuad(rot.rotateFace(face.cullFace), q);
            }
        }
        return b.makeBakedModel();
    }

    /** every texture the cell models use: stitched at load (they are no longer found by baking) */
    public static void stitch(TextureMap map) {
        ResourceLocation rl = new ResourceLocation(MDG.MODID, "formed_textures.txt");
        try (java.io.BufferedReader r = new java.io.BufferedReader(new InputStreamReader(
                Minecraft.getMinecraft().getResourceManager().getResource(rl).getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) if (!line.trim().isEmpty()) map.registerSprite(new ResourceLocation(line.trim()));
        } catch (Exception e) {
            MDG.LOG.warn("formed_textures.txt missing: {}", e.toString());
        }
    }

    private static final IBakedModel EMPTY = new SimpleBakedModel(Collections.emptyList(), emptyFaces(), true, true,
            null, ItemCameraTransforms.DEFAULT, ItemOverrideList.NONE) {
        @Override
        public TextureAtlasSprite getParticleTexture() { return particle(); }
    };

    private static Map<EnumFacing, List<BakedQuad>> emptyFaces() {
        Map<EnumFacing, List<BakedQuad>> m = new EnumMap<>(EnumFacing.class);
        for (EnumFacing f : EnumFacing.values()) m.put(f, Collections.emptyList());
        return m;
    }

    private static TextureAtlasSprite particle() { return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite("minecraft:blocks/iron_block"); }

    @Override
    public boolean isAmbientOcclusion() { return true; }

    @Override
    public boolean isGui3d() { return true; }

    @Override
    public boolean isBuiltInRenderer() { return false; }

    @Override
    public TextureAtlasSprite getParticleTexture() { return particle(); }

    @Override
    public ItemOverrideList getOverrides() { return ItemOverrideList.NONE; }
}
