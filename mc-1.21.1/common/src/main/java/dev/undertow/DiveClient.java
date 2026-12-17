package dev.undertow;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.undertow.Guideline.Point;
import dev.undertow.ambient.AmbientClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import static dev.undertow.Undertow.*;

public final class DiveClient extends DiveView {
    private static final ResourceLocation MASK=id("textures/gui/mask.png"), CONE=id("textures/gui/cone.png"), HAND=id("textures/gui/hand.png");
    private static KeyMapping torch,spool,grab;
    private static DiveFrame f;
    static void reset() {f=null;resetView();AmbientClient.disconnect();}
    private static Consumer<Controls> sender;

    static void registerKeys(Consumer<KeyMapping> register, Consumer<Controls> send) {
        AmbientClient.register(register);
        sender=send;
        register.accept(torch=new KeyMapping("key.undertow.lamp",GLFW.GLFW_KEY_V,"category.undertow"));
        register.accept(spool=new KeyMapping("key.undertow.line",GLFW.GLFW_KEY_G,"category.undertow"));
        register.accept(grab=new KeyMapping("key.undertow.touch",GLFW.GLFW_KEY_H,"category.undertow"));
    }
    // Both loaders dispatch play payloads on the main client thread.
    public static void receive(DivePacket packet) {
        accept(packet.data());
    }
    private static void accept(byte[] data){
        if(data.length>0 && data[0]==2){
            DiveRules rules=DiveRules.readScreen(data);
            if(rules!=null)Minecraft.getInstance().setScreen(new DiveSettings(rules,data[1]==1));
            return;
        }
        f=receiveFrame(data,DiveClient::play);
    }
    public static Vec3 restrict(Vec3 motion){
        if(!restricted(f))return motion;
        var player=Minecraft.getInstance().player;
        if(player==null || player.isCreative() || player.isSpectator() || !player.isAlive() || !player.isUnderWater())return motion;
        Point p=restrain(f,motion.x,motion.y,motion.z);
        // Drain the player's accumulated horizontal speed too, preventing a lunge on release.
        var velocity=player.getDeltaMovement();
        player.setDeltaMovement(p.x(),velocity.y,p.z());
        return vector(p);
    }
    private static void send(int a) {
        sender.accept(new Controls((byte)a));
    }
    private static void play(int i,float pitch,float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(AUDIO[i],pitch,vol));
    }
    static void tick(Minecraft c) {
        if(c.isPaused())return;
        f=beginTick(f,c.player!=null,c.player!=null && c.player.isUnderWater() && c.getCameraEntity()==c.player);
        while(torch.consumeClick()) if(diving)send(1);
        while(spool.consumeClick()) if(diving)send(2);
        while(grab.consumeClick()) {}
        movement(f,c.options.keyUp.isDown(),c.options.keyDown.isDown(),DiveClient::send);
        effects(f,grab.isDown(),DiveClient::send);
        AmbientClient.tick(c,diving,diving?f.gas:1,diving?f.panic:0,diving?f.dust:0);
    }
    private static Vec3 vector(Point p) {return new Vec3(p.x(),p.y(),p.z());}
    // True 3D depth-tested segments, no markers through rock or beyond silty water.
    static void rope(Camera camera,PoseStack pose,MultiBufferSource buffers) {
        if(!diving || f==null || f.path.length<2 || buffers==null || pose==null)return;
        Vec3 cam=camera.getPosition();
        PoseStack.Pose mat=pose.last();
        VertexConsumer v=buffers.getBuffer(RenderType.lines());
        trace(f,cam.x,cam.y,cam.z,(a,b,r,g,blue,alpha)->
            segment(v,mat,vector(a),vector(b),r,g,blue,alpha));
    }
    static void segment(VertexConsumer v,PoseStack.Pose m,Vec3 a,Vec3 b,int r,int g,int blue,int alpha) {
        Vec3 n=b.subtract(a).normalize();
        vertex(v,m,a,n,r,g,blue,alpha);vertex(v,m,b,n,r,g,blue,alpha);
    }
    static void vertex(VertexConsumer v,PoseStack.Pose m,Vec3 p,Vec3 n,int r,int g,int b,int alpha) {
        v.addVertex(m,(float)p.x,(float)p.y,(float)p.z).setColor(r,g,b,alpha)
          .setNormal(m,(float)n.x,(float)n.y,(float)n.z);
    }

    private static final class Screen extends DiveHud {
        private final GuiGraphics ctx;
        private final Minecraft c;
        Screen(GuiGraphics ctx,Minecraft c) {
            super(ctx.guiWidth(),ctx.guiHeight());
            this.ctx=ctx;this.c=c;
        }
        @Override String txt(String key,Object... args) {
            return Component.translatable("undertow."+key,args).getString();
        }
        @Override String key(Button button) {
            var binding=switch(button) {
                case LAMP -> torch;
                case LINE -> spool;
                case TOUCH -> grab;
            };
            return binding.getTranslatedKeyMessage().getString();
        }
        @Override int width(String text) {return c.font.width(text);}
        @Override void label(int x,int y,String text,int color) {ctx.drawString(c.font,text,x,y,color);}
        @Override void fill(int x,int y,int endX,int endY,int color) {ctx.fill(x,y,endX,endY,color);}
        @Override double yaw() {return c.player.getYRot();}
        @Override Point eye() {
            var p=c.player.getEyePosition();
            return new Point(p.x,p.y,p.z);
        }
        @Override void overlay(Layer layer,float opacity) {
            int ox=shake==0?0:Math.round((float)Math.sin(shake*2.3)*shake*.38f);
            int oy=shake==0?0:Math.round((float)Math.cos(shake*1.7)*shake*.28f);
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1,1,1,Mth.clamp(opacity,0,1));
            ctx.blit(layer==Layer.CONE?CONE:layer==Layer.HAND?HAND:MASK,ox,oy,w,h,0,0,1024,512,1024,512);
            RenderSystem.setShaderColor(1,1,1,1);RenderSystem.disableBlend();
        }
    }
    public static void blackout(float dt) {
        float elapsed=blackoutTicks(f,dt);
        if(elapsed<0)return;
        Minecraft c=Minecraft.getInstance();
        if(c.player==null || c.player.isCreative() || c.player.isSpectator() || !c.player.isAlive()
            || !c.player.isUnderWater() || c.getCameraEntity()!=c.player)return;
        var ctx=new GuiGraphics(c,c.renderBuffers().bufferSource());
        RenderSystem.setShaderColor(1,1,1,1);
        ctx.pose().pushPose();
        ctx.pose().translate(0,0,700);
        new Screen(ctx,c).blackout(elapsed,c.options.hideGui);
        ctx.pose().popPose();
        ctx.flush();
    }
    static void hud(GuiGraphics ctx,float dt) {
        Minecraft c=Minecraft.getInstance();
        if(c.options.hideGui || c.player==null)return;
        if(!diving)AmbientClient.hud(ctx);
        if(f==null)return;
        new Screen(ctx,c).display(f,dt);
    }
}
