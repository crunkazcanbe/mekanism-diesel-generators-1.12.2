package com.jambonbeurre78.mdg.client.render;

import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import org.lwjgl.util.vector.Vector3f;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 1.12.2 port looks for pipes / cables / tubes (drawn only, nothing flows through them): a flange plate where a line is
 * kept apart from a line of its own kind it runs into (each side draws half of the pair, a spectacle blind), a blind
 * flange cap on the open end of a dead-end line, and the support that holds a line: a saddle down onto what is under
 * it, a clamp to a wall beside it, or a hanger to what is above. Boxes in pixels of the cell, in the line's own texture.
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
final class ConnectorLooks {
    private static final FaceBakery BAKERY = new FaceBakery();

    private ConnectorLooks() {}

    static void add(List<BakedQuad> out, TextureAtlasSprite tex, int px, List<EnumFacing> blinds, List<EnumFacing> caps, List<EnumFacing> sleeves, @Nullable String support, @Nullable String core) {
        float lo = (16 - px) / 2f, hi = lo + px, fl = Math.max(0, lo - 2), fh = Math.min(16, hi + 2);
        for (EnumFacing d : sleeves) {                                                                      // floor sleeve: collar on the floor + a flange a little up the line
            box(out, tex, d, plate(d, Math.max(0, lo - 3), Math.min(16, hi + 3), 16 - 1, 16));
            box(out, tex, d, plate(d, fl, fh, 16 - 4, 16 - 2.5f));
        }
        for (EnumFacing d : blinds) box(out, tex, d, plate(d, fl, fh, 16 - 2, 16));                 // half of the blind flange pair, on the cell face
        for (EnumFacing d : caps) box(out, tex, d, plate(d, fl, fh, hi, Math.min(16, hi + 2.5f)));  // blind flange cap just past the end of the line
        if (support == null || support.isEmpty()) return;
        int c = support.indexOf(':');
        EnumFacing d = EnumFacing.byName(support.substring(0, c));
        float gap = Float.parseFloat(support.substring(c + 1));
        if (d == null) return;
        float w = Math.max(1, px / 4f);             // half width of a saddle / clamp bar
        if (d == EnumFacing.DOWN) {
            boolean alongX = "x".equals(core), alongZ = "z".equals(core);
            float ax0 = alongX ? 8 - 2 : lo, ax1 = alongX ? 8 + 2 : hi, az0 = alongZ ? 8 - 2 : lo, az1 = alongZ ? 8 + 2 : hi;
            if (!alongX && !alongZ) {
                ax0 = az0 = 8 - w;
                ax1 = az1 = 8 + w;
            }
            box(out, tex, new float[]{ax0, -gap, az0, ax1, lo, az1});                                       // saddle under the line
            box(out, tex, new float[]{Math.max(0, ax0 - 1), -gap, Math.max(0, az0 - 1), Math.min(16, ax1 + 1), -gap + 1, Math.min(16, az1 + 1)}); // foot plate
        } else if (d == EnumFacing.UP) {
            box(out, tex, new float[]{8 - 1, hi, 8 - 1, 8 + 1, 16 + gap, 8 + 1});                            // hanger rod
            box(out, tex, new float[]{8 - 2.5f, 16 + gap - 1, 8 - 2.5f, 8 + 2.5f, 16 + gap, 8 + 2.5f});       // its plate
        } else {
            float[] bar = plate(d, 8 - w, 8 + w, hi, 16 + gap);                                                // clamp bar to the wall
            box(out, tex, bar);
            box(out, tex, plate(d, Math.max(0, 8 - w - 1.5f), Math.min(16, 8 + w + 1.5f), 16 + gap - 1, 16 + gap)); // its wall plate
        }
    }

    /** a box across the line's section [a, b] on both cross axes, from depth s to e (pixels from the centre side toward d's face; 16 = the face) */
    private static float[] plate(EnumFacing d, float a, float b, float s, float e) {
        boolean pos = d.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
        float p0 = pos ? s : 16 - e, p1 = pos ? e : 16 - s;
        switch (d.getAxis()) {
            case X:
                return new float[]{p0, a, a, p1, b, b};
            case Y:
                return new float[]{a, p0, a, b, p1, b};
            default:
                return new float[]{a, a, p0, b, b, p1};
        }
    }

    /** a flange: its faces across the line (toward d and back) carry the whole plate texture */
    private static void box(List<BakedQuad> out, TextureAtlasSprite tex, EnumFacing d, float[] b) { bake(out, tex, d.getAxis(), b); }

    private static void box(List<BakedQuad> out, TextureAtlasSprite tex, float[] b) { bake(out, tex, null, b); }

    private static void bake(List<BakedQuad> out, TextureAtlasSprite tex, @Nullable EnumFacing.Axis across, float[] b) {
        Vector3f from = new Vector3f(b[0], b[1], b[2]), to = new Vector3f(b[3], b[4], b[5]);
        for (EnumFacing f : EnumFacing.values()) {
            float[] uv;
            switch (f.getAxis()) {
                case X:
                    uv = new float[]{b[2], 16 - b[4], b[5], 16 - b[1]};
                    break;
                case Y:
                    uv = new float[]{b[0], b[2], b[3], b[5]};
                    break;
                default:
                    uv = new float[]{b[0], 16 - b[4], b[3], 16 - b[1]};
            }
            for (int i = 0; i < 4; i++) uv[i] = Math.max(0, Math.min(16, uv[i]));
            if (f.getAxis() == across) uv = new float[]{0, 0, 16, 16};      // a flange face: the whole plate texture, its dark rim shows as the flange edge
            BlockPartFace part = new BlockPartFace(null, -1, "#side", new BlockFaceUV(uv, 0));
            out.add(BAKERY.makeBakedQuad(from, to, part, tex, f, ModelRotation.X0_Y0, null, false, true));
        }
    }
}
