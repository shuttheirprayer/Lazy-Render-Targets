package com.misanthropy.lazy_render_targets.mixin;

import com.misanthropy.lazy_render_targets.LazyTargets;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RenderTarget.class, remap = false, priority = 2000)
public abstract class RenderTargetMixin implements LazyTargets.Target {
    @Shadow
    public int width;
    @Shadow
    public int height;
    @Shadow
    public int viewWidth;
    @Shadow
    public int viewHeight;
    @Shadow
    @Final
    public boolean useDepth;
    @Shadow
    public int frameBufferId;
    @Shadow
    @Final
    private float[] clearChannels;
    @Shadow
    public int filterMode;
    @Shadow
    protected int colorTextureId;

    @Shadow
    public abstract void createBuffers(int width, int height, boolean clearError);

    @Shadow
    public abstract void destroyBuffers();

    @Shadow
    public abstract void setFilterMode(int filterMode);

    @Unique
    private byte lrt$kind;
    @Unique
    private boolean lrt$virtual;
    @Unique
    private boolean lrt$forcing;
    @Unique
    private boolean lrt$releasing;
    @Unique
    private boolean lrt$clearError;
    @Unique
    private boolean lrt$borrowed;
    @Unique
    private int lrt$filter = 9728;
    @Unique
    private long lrt$lastUse;

    @Override
    public boolean lrt$virtual() {
        return lrt$virtual;
    }

    @Override
    public boolean lrt$allocated() {
        return lrt$kind == LazyTargets.LAZY && !lrt$virtual && frameBufferId >= 0;
    }

    @Override
    public long lrt$lastUse() {
        return lrt$lastUse;
    }

    @Override
    public long lrt$bytes() {
        return (long) width * height * (useDepth ? 12L : 4L);
    }

    @Override
    public void lrt$allocate() {
        lrt$virtual = false;
        lrt$forcing = true;
        try {
            createBuffers(width, height, lrt$clearError);
            if (lrt$filter != 9728) {
                setFilterMode(lrt$filter);
            }
        } finally {
            lrt$forcing = false;
        }
        lrt$lastUse = LazyTargets.clock;
    }

    @Override
    public void lrt$release() {
        lrt$filter = filterMode;
        lrt$releasing = true;
        try {
            destroyBuffers();
        } finally {
            lrt$releasing = false;
        }
        lrt$virtual = true;
    }

    @Override
    public void lrt$touch() {
        lrt$use();
    }

    @Unique
    private void lrt$use() {
        if (lrt$kind == LazyTargets.LAZY) {
            if (lrt$virtual && RenderSystem.isOnRenderThread()) {
                LazyTargets.allocate(this);
            }
            lrt$lastUse = LazyTargets.clock;
        }
    }

    @Inject(method = "createBuffers", at = @At("HEAD"), cancellable = true, remap = false)
    private void lrt$create(int width, int height, boolean clearError, CallbackInfo ci) {
        if (lrt$forcing) {
            return;
        }
        if (lrt$kind == 0) {
            lrt$kind = LazyTargets.enabled ? LazyTargets.classify((RenderTarget) (Object) this) : LazyTargets.EAGER;
        }
        lrt$virtual = false;
        if (lrt$kind != LazyTargets.LAZY || !LazyTargets.enabled) {
            return;
        }
        int max = RenderSystem.maxSupportedTextureSize();
        if (width <= 0 || width > max || height <= 0 || height > max) {
            return;
        }
        viewWidth = width;
        viewHeight = height;
        this.width = width;
        this.height = height;
        lrt$clearError = clearError;
        lrt$filter = 9728;
        filterMode = 9728;
        lrt$virtual = true;
        LazyTargets.track(this);
        ci.cancel();
    }

    @Inject(method = "destroyBuffers", at = @At("HEAD"), remap = false)
    private void lrt$destroy(CallbackInfo ci) {
        if (!lrt$releasing) {
            lrt$virtual = false;
        }
    }

    @Inject(method = "_bindWrite", at = @At("HEAD"), remap = false)
    private void lrt$bindWrite(boolean setViewport, CallbackInfo ci) {
        lrt$use();
    }

    @Inject(method = "bindRead", at = @At("HEAD"), remap = false)
    private void lrt$bindRead(CallbackInfo ci) {
        lrt$use();
    }

    @Inject(method = "getColorTextureId", at = @At("HEAD"), remap = false)
    private void lrt$color(CallbackInfoReturnable<Integer> cir) {
        lrt$use();
    }

    @Inject(method = "getDepthTextureId", at = @At("HEAD"), remap = false)
    private void lrt$depth(CallbackInfoReturnable<Integer> cir) {
        lrt$use();
    }

    @Inject(method = "_blitToScreen", at = @At("HEAD"), remap = false)
    private void lrt$blit(int width, int height, boolean disableBlend, CallbackInfo ci) {
        if (lrt$virtual && !disableBlend && clearChannels[3] == 0.0F && RenderSystem.isOnRenderThread()) {
            colorTextureId = LazyTargets.emptyTexture();
            lrt$borrowed = true;
            return;
        }
        lrt$use();
    }

    @Inject(method = "_blitToScreen", at = @At("RETURN"), remap = false)
    private void lrt$blitDone(int width, int height, boolean disableBlend, CallbackInfo ci) {
        if (lrt$borrowed) {
            lrt$borrowed = false;
            if (lrt$virtual) {
                colorTextureId = -1;
            }
        }
    }

    @Inject(method = "copyDepthFrom", at = @At("HEAD"), remap = false)
    private void lrt$copyDepth(RenderTarget other, CallbackInfo ci) {
        lrt$use();
        ((LazyTargets.Target) other).lrt$touch();
    }

    @Inject(method = "setFilterMode(I)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void lrt$filter(int filterMode, CallbackInfo ci) {
        if (lrt$virtual) {
            lrt$filter = filterMode;
            this.filterMode = filterMode;
            ci.cancel();
        }
    }

    @Inject(method = "clear", at = @At("HEAD"), cancellable = true, remap = false)
    private void lrt$clear(boolean clearError, CallbackInfo ci) {
        if (lrt$virtual && RenderSystem.isOnRenderThread()) {
            GlStateManager._viewport(0, 0, viewWidth, viewHeight);
            GlStateManager._clearColor(clearChannels[0], clearChannels[1], clearChannels[2], clearChannels[3]);
            GlStateManager._glBindFramebuffer(36160, 0);
            ci.cancel();
        }
    }
}
