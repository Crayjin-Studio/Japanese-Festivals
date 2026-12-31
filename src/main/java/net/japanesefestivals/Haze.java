package net.japanesefestivals;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.*;

/**
 * A small picture that the smoke is drawn into before it is laid over the level. Clouds cover the whole sky many times over
 * and have no sharp edges, so a third of the resolution looks the same for a ninth of the work.
 */
final class Haze {
    private Haze() {}
    /** What the smoke lets through, with a copy of the depth of the level, and the light that it throws back. */
    private static TextureTarget through,light;

    private static TextureTarget fit(TextureTarget t,int w,int h,boolean depth) {
        if(t!=null && t.width==w && t.height==h) return t;
        if(t==null) t=new TextureTarget(w,h,depth,Minecraft.ON_OSX);
        else t.resize(w,h,Minecraft.ON_OSX);
        // Hundreds of faint layers add up, which would show as steps in eight bits.
        GlStateManager._bindTexture(t.getColorTextureId());
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D,0,GL30.GL_RGBA16F,w,h,0,GL11.GL_RGBA,GL11.GL_FLOAT,(java.nio.ByteBuffer)null);
        t.setFilterMode(GL11.GL_LINEAR);
        return t;
    }
    /** Runs both passes in the small picture and lays them over the bound one. "Solid" holds the depth of the level. */
    static void draw(RenderTarget solid,Runnable shade,Runnable glow) {
        int bound=GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int small=Math.clamp(Math.round(solid.height/360f),2,6),w=Math.max(1,solid.width/small),h=Math.max(1,solid.height/small);
        through=fit(through,w,h,true);
        light=fit(light,w,h,false);
        if(solid.isStencilEnabled() && !through.isStencilEnabled()) { through.enableStencil();through=fit(through,w,h,true); }

        light.setClearColor(0,0,0,1);
        light.clear(Minecraft.ON_OSX);
        through.setClearColor(1,1,1,1);
        through.clear(Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,solid.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,through.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0,0,solid.width,solid.height,0,0,w,h,GL11.GL_DEPTH_BUFFER_BIT,GL11.GL_NEAREST);
        through.bindWrite(true);
        shade.run();
        attach(light.getColorTextureId());
        glow.run();
        attach(through.getColorTextureId());

        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER,bound);
        RenderSystem.viewport(0,0,solid.width,solid.height);
        // The backup that Minecraft offers has room for one matrix and may be in use.
        var lens=new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting=RenderSystem.getVertexSorting();
        var stack=RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(),sorting);
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ZERO,GlStateManager.DestFactor.SRC_COLOR);
        cover(through.getColorTextureId());
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE);
        cover(light.getColorTextureId());
        RenderSystem.enableDepthTest();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(lens,sorting);
    }
    private static void attach(int texture) { GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,GL11.GL_TEXTURE_2D,texture,0); }
    private static void cover(int texture) {
        RenderSystem.setShaderTexture(0,texture);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        b.addVertex(-1,-1,0).setUv(0,0);b.addVertex(1,-1,0).setUv(1,0);b.addVertex(1,1,0).setUv(1,1);b.addVertex(-1,1,0).setUv(0,1);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
