package com.jambonbeurre78.mdg.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.pipe.ConnectorBlock;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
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
 * Pipes and cables: the original's multipart blockstates (core / arms / ports / glass) evaluated against the shape a
 * connector tile holds (ConnectorBlock.PARTS, "core=x,north=pipe,..."), baked the first time a shape is seen.
 * 1.12.2 port: the original has 6 x 3-valued side properties + core + glass + waterlogged per block (thousands of
 * listed states for each of 40 blocks); here the block has no listed properties at all.
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public final class LazyMultipartModel implements IBakedModel {
    private final Map<Block, List<Part>> parts = new ConcurrentHashMap<>();
    private final Map<String, IBakedModel> baked = new ConcurrentHashMap<>();
    private final LazyCellModel loader = new LazyCellModel();

    private static final class Part {
        final List<Map<String, Set<String>>> when;      // OR of ANDs; empty = always
        final String model;
        final int x, y;

        Part(List<Map<String, Set<String>>> when, String model, int x, int y) {
            this.when = when;
            this.model = model;
            this.x = x;
            this.y = y;
        }

        boolean test(Map<String, String> props) {
            if (this.when.isEmpty()) return true;
            for (Map<String, Set<String>> and : this.when) {
                boolean ok = true;
                for (Map.Entry<String, Set<String>> e : and.entrySet()) {
                    if (!e.getValue().contains(props.getOrDefault(e.getKey(), ""))) {
                        ok = false;
                        break;
                    }
                }
                if (ok) return true;
            }
            return false;
        }
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
        if (!(state instanceof IExtendedBlockState)) return Collections.emptyList();
        String key = ((IExtendedBlockState) state).getValue(ConnectorBlock.PARTS);
        if (key == null) return Collections.emptyList();
        Block block = state.getBlock();
        IBakedModel m = this.baked.computeIfAbsent(block.getRegistryName() + "#" + key, k -> bake(block, key));
        return m.getQuads(state, side, rand);
    }

    private IBakedModel bake(Block block, String key) {
        Map<String, String> props = new HashMap<>();
        for (String kv : key.split(",")) {
            int eq = kv.indexOf('=');
            if (eq > 0) props.put(kv.substring(0, eq), kv.substring(eq + 1));
        }
        // 1.12.2 port looks: blind flange sides draw the arm; the flanges, caps and supports are added below
        List<EnumFacing> blinds = new ArrayList<>(), caps = new ArrayList<>(), sleeves = new ArrayList<>();
        for (EnumFacing f : EnumFacing.values()) {
            String v = props.get(f.getName());
            if (ConnectorBlock.BLIND.equals(v)) {
                blinds.add(f);
                if (block instanceof ConnectorBlock) props.put(f.getName(), ((ConnectorBlock) block).armName());
            } else if (ConnectorBlock.SLEEVE.equals(v)) {
                sleeves.add(f);
                if (block instanceof ConnectorBlock) props.put(f.getName(), ((ConnectorBlock) block).armName());
            } else if (ConnectorBlock.CAP.equals(v)) {
                caps.add(f);
                props.put(f.getName(), "none");
            }
        }
        List<BakedQuad> general = new ArrayList<>();
        Map<EnumFacing, List<BakedQuad>> faces = new EnumMap<>(EnumFacing.class);
        for (EnumFacing f : EnumFacing.values()) faces.put(f, new ArrayList<>());
        TextureAtlasSprite particle = null;
        for (Part p : this.parts.computeIfAbsent(block, LazyMultipartModel::read)) {
            if (!p.test(props)) continue;
            IBakedModel m = this.loader.bakeNamed(p.model, ModelRotation.getModelRotation(p.x, p.y));
            if (m == null) continue;
            if (particle == null) particle = m.getParticleTexture();
            general.addAll(m.getQuads(null, null, 0));
            for (EnumFacing f : EnumFacing.values()) faces.get(f).addAll(m.getQuads(null, f, 0));
        }
        TextureAtlasSprite pt = particle != null ? particle : Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        if (block instanceof ConnectorBlock) ConnectorLooks.add(general, pt, ((ConnectorBlock) block).px, blinds, caps, sleeves, props.get("support"), props.get("core"));
        return new SimpleBakedModel(general, faces, true, true, pt, ItemCameraTransforms.DEFAULT, ItemOverrideList.NONE);
    }

    private static List<Part> read(Block block) {
        List<Part> out = new ArrayList<>();
        ResourceLocation rl = new ResourceLocation(block.getRegistryName().getNamespace(), "blockstates/" + block.getRegistryName().getPath() + ".json");
        try (Reader r = new InputStreamReader(Minecraft.getMinecraft().getResourceManager().getResource(rl).getInputStream(), StandardCharsets.UTF_8)) {
            JsonObject root = new JsonParser().parse(r).getAsJsonObject();
            for (JsonElement e : root.getAsJsonArray("multipart")) {
                JsonObject o = e.getAsJsonObject();
                List<Map<String, Set<String>>> when = new ArrayList<>();
                if (o.has("when")) {
                    JsonObject w = o.getAsJsonObject("when");
                    if (w.has("OR")) for (JsonElement a : w.getAsJsonArray("OR")) when.add(and(a.getAsJsonObject()));
                    else when.add(and(w));
                }
                JsonElement ap = o.get("apply");
                JsonObject a = ap.isJsonArray() ? ((JsonArray) ap).get(0).getAsJsonObject() : ap.getAsJsonObject();
                out.add(new Part(when, a.get("model").getAsString(), a.has("x") ? a.get("x").getAsInt() : 0, a.has("y") ? a.get("y").getAsInt() : 0));
            }
        } catch (Exception ex) {
            MDG.LOG.warn("no multipart blockstate for {}: {}", block.getRegistryName(), ex.toString());
        }
        return out;
    }

    private static Map<String, Set<String>> and(JsonObject o) {
        Map<String, Set<String>> m = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.entrySet())
            m.put(e.getKey(), new HashSet<>(Arrays.asList(e.getValue().getAsString().split("\\|"))));
        return m;
    }

    @Override
    public boolean isAmbientOcclusion() { return true; }

    @Override
    public boolean isGui3d() { return true; }

    @Override
    public boolean isBuiltInRenderer() { return false; }

    @Override
    public TextureAtlasSprite getParticleTexture() { return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite("minecraft:blocks/iron_block"); }

    @Override
    public ItemOverrideList getOverrides() { return ItemOverrideList.NONE; }
}
