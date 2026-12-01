package kr.ac.jbnu.se.tetris.network.server;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.RejectedExecutionException;

/** Writes one HTTP response and closes the connection using the original event-loop rules. */
final class ServerHttpResponses {
    static final String TEXT_PLAIN = "text/plain; charset=utf-8";

    private ServerHttpResponses() { }

    static void respond(ChannelHandlerContext ctx, HttpResponseStatus status, String body) {
        respond(ctx, status, body, TEXT_PLAIN);
    }

    static void respondOnEventLoop(ChannelHandlerContext ctx, HttpResponseStatus status, String body) {
        respondOnEventLoop(ctx, status, body, TEXT_PLAIN);
    }

    static void respondOnEventLoop(ChannelHandlerContext ctx, HttpResponseStatus status, String body,
            String contentType) {
        try { ctx.executor().execute(() -> respond(ctx, status, body, contentType)); }
        catch (RejectedExecutionException rejected) { ctx.channel().close(); }
    }

    static void respond(ChannelHandlerContext ctx, HttpResponseStatus status, String body,
            String contentType) {
        if (!ctx.channel().isActive()) return;
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status,
                Unpooled.wrappedBuffer(bytes));
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, contentType);
        response.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, bytes.length);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }
}
