import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;

/** Offline probe for Crucible's bundled Netty. No network connections or game state. */
public final class ThaumcraftChannelReplay {
    public static void main(String[] args) {
        final NullPointerException failure = new NullPointerException("synthetic outbound failure");
        EmbeddedChannel shared = new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                throw failure;
            }
        }, new ChannelInboundHandlerAdapter());
        EmbeddedChannel independent = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
        try {
            shared.writeAndFlush("outbound").addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
            independent.writeInbound("unrelated");
            try {
                shared.writeInbound("first");
                throw new AssertionError("Expected stored exception");
            } catch (NullPointerException ex) {
                if (ex != failure) throw ex;
            }
            shared.writeInbound("second");
            System.out.println("PASS: only the next inbound call on the same channel rethrows the failure");
        } finally {
            independent.finish();
            shared.finish();
        }
    }
}
