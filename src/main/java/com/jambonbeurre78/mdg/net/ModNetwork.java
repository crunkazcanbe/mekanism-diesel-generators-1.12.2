package com.jambonbeurre78.mdg.net;

import com.jambonbeurre78.mdg.MDG;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.List;

/**
 * Our packets: HV wire sync (server -> client), cabinet actions (client -> server).
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public final class ModNetwork {
    public static final SimpleNetworkWrapper CH = NetworkRegistry.INSTANCE.newSimpleChannel(MDG.MODID);

    private ModNetwork() {}

    public static void init() {
        CH.registerMessage(HvSync.Handler.class, HvSync.class, 0, Side.CLIENT);
    }

    /** mode 0 = replace all, 1 = add, 2 = remove; pairs of connector positions */
    public static final class HvSync implements IMessage {
        public int mode;
        public List<BlockPos> pairs = new ArrayList<>();

        public HvSync() {}

        public HvSync(int mode, List<BlockPos> pairs) {
            this.mode = mode;
            this.pairs = pairs;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            mode = buf.readByte();
            int n = buf.readInt();
            pairs = new ArrayList<>(n);
            for (int i = 0; i < n; i++) pairs.add(BlockPos.fromLong(buf.readLong()));
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(mode);
            buf.writeInt(pairs.size());
            for (BlockPos p : pairs) buf.writeLong(p.toLong());
        }

        public static final class Handler implements IMessageHandler<HvSync, IMessage> {
            @Override
            public IMessage onMessage(HvSync m, MessageContext ctx) {
                net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> com.jambonbeurre78.mdg.client.render.HvWireRenderer.apply(m.mode, m.pairs));
                return null;
            }
        }
    }
}
