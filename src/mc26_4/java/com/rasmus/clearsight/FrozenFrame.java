package com.rasmus.clearsight;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import org.joml.Vector4f;

/**
 * The last world frame, kept on the GPU and drawn over the server
 * reconfiguration screen so a proxy transfer looks like standing still in
 * the world instead of a menu background flash. Everything degrades to
 * vanilla: a failed capture just drops the frame, and the screen itself is
 * never replaced or closed, so its connection ticking and disconnect
 * button stay vanilla's problem.
 */
public final class FrozenFrame {

    public static final Identifier ID = Identifier.fromNamespaceAndPath("clearsight", "frozen_frame");

    /**
     * After this long on the reconfiguration screen its vanilla text and
     * disconnect button render on top of the frozen frame, so a stuck
     * transfer is visible and escapable instead of a frozen world with no
     * explanation.
     */
    public static final long FOREGROUND_BUDGET_MS = 10_000L;

    private static TextureResources texture;
    private static int width;
    private static int height;
    private static volatile int backgroundColor = 0xFF000000;
    private static volatile long capturedAt;

    private FrozenFrame() {
    }

    /** Render thread only: reads the main target and the render state. */
    public static void capture() {
        Minecraft minecraft = Minecraft.getInstance();
        try {
            RenderTarget target = minecraft.gameRenderer.mainRenderTarget();
            GpuTexture source = target.getColorTexture();
            if (source == null) {
                return;
            }
            Vector4f fog = minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.fogData.color;
            backgroundColor = ARGB.colorFromFloat(1.0F, fog.x, fog.y, fog.z);
            if (!drawable() || width != target.width || height != target.height) {
                release();
                width = target.width;
                height = target.height;
                var device = RenderSystem.getDevice();
                GpuTexture copy = device.createTexture("clearsight frozen frame",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                        source.getFormat(), width, height, 1, 1);
                texture = new TextureResources(copy, device.createTextureView(copy),
                        RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST));
                minecraft.getTextureManager().registerProvider(ID, new ExternalTextureProvider(texture));
            }
            RenderSystem.getDevice().createCommandEncoder()
                    .copyTextureToTexture(source, texture.texture(), 0, 0, 0, 0, 0, width, height);
            capturedAt = Util.getMillis();
        } catch (Exception e) {
            // A failure after register would otherwise orphan the texture
            // in the manager; full release is the only leak-free answer.
            release();
        }
    }

    public static boolean drawable() {
        return texture != null && !texture.texture().isClosed();
    }

    public static boolean foregroundFresh() {
        return Util.getMillis() - capturedAt < FOREGROUND_BUDGET_MS;
    }

    public static int backgroundColor() {
        return backgroundColor;
    }

    /**
     * Stretch-fit; the negative source height flips the bottom-up
     * framebuffer. A window resize mid-transfer stretches for a moment,
     * which beats carrying gui-scale crop math.
     */
    public static void blit(GuiGraphicsExtractor graphics, int screenWidth, int screenHeight) {
        graphics.blit(GuiPipeline.OPAQUE_TEXTURED_BACKGROUND, ID,
                0, 0, 0.0F, (float) height, screenWidth, screenHeight, width, -height, width, height);
    }

    // The manager only borrows the texture, so closing it is ours to do.
    public static void release() {
        Minecraft.getInstance().getTextureManager().release(ID);
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }
}
