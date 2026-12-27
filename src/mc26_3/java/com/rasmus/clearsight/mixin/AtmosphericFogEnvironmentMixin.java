package com.rasmus.clearsight.mixin;

import com.rasmus.clearsight.ClearSightFog;
import com.rasmus.clearsight.config.ClearSightConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.world.level.Level;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Rain also dims the whole world and pulls the fog in, by up to 256 blocks
 * at the far end. With the weather hidden, either would give it away, so
 * hiding weather skips both and the world keeps its clear-day colors and
 * view distance. On 26.3 the fog color is a Vector3fc, not a packed int.
 */
@Mixin(AtmosphericFogEnvironment.class)
public class AtmosphericFogEnvironmentMixin {

    @Shadow
    private float rainFogMultiplier;

    @Inject(method = "updateRainFogState", at = @At("HEAD"), cancellable = true)
    private void skipRainFog(Camera camera, ClientLevel level, DeltaTracker deltaTracker,
            CallbackInfo ci) {
        if (ClearSightConfig.get().hideWeather) {
            this.rainFogMultiplier = 0.0F;
            ci.cancel();
        }
    }

    @Inject(method = "applyWeatherDarken", at = @At("HEAD"), cancellable = true)
    private static void skipWeatherDarken(Vector3fc color, float rainLevel, float thunderLevel,
            CallbackInfoReturnable<Vector3fc> cir) {
        if (ClearSightConfig.get().hideWeather) {
            cir.setReturnValue(color);
        }
    }

    /**
     * The nether's thick fog is this same environment fed shorter
     * FOG_START/END_DISTANCE attributes by the dimension and its biomes
     * (basalt deltas shortest), so clearing the environmental planes here
     * covers every nether biome in one place. Distance fog removal clears
     * the environmental planes in every dimension; the render-distance
     * planes are handled in FogRendererMixin, which runs after vanilla
     * rewrites them.
     */
    @Inject(method = "setupFog", at = @At("TAIL"))
    private void clearFog(FogData fogData, Camera camera, ClientLevel level,
            float renderDistance, DeltaTracker deltaTracker, CallbackInfo ci) {
        ClearSightConfig config = ClearSightConfig.get();
        if (config.clearDistanceFog) {
            ClearSightFog.clearEnvironmental(fogData);
        } else if (config.clearNetherFog && level.dimension() == Level.NETHER) {
            ClearSightFog.clearEnvironmental(fogData);
        }
    }
}
