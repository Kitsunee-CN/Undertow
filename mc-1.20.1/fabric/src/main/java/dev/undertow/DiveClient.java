package dev.undertow;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.undertow.Guideline.Point;
import dev.undertow.ambient.AmbientClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.object.builder.v1.client.model.FabricModelPredicateProviderRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;
import static dev.undertow.Undertow.*;

public final class DiveClient extends DiveView implements ClientModInitializer {
    private static final Identifier MASK=id("textures/gui/mask.png"), CONE=id("textures/gui/cone.png"), HAND=id("textures/gui/hand.png");
    private static KeyBinding torch,spool,grab;
    private static DiveFrame f;
    static void reset() {f=null;resetView();AmbientClient.disconnect();}
    static KeyBinding bind(String key,int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.undertow."+key,code,"category.undertow"));
    }
    @Override public void onInitializeClient() {
        FabricModelPredicateProviderRegistry.register(Cylinder.ITEM,id("fill"),(stack,w,e,seed)->Cylinder.level(stack)/4f);
        AmbientClient.register(KeyBindingHelper::registerKeyBinding);
        torch=bind("lamp",GLFW.GLFW_KEY_V);spool=bind("line",GLFW.GLFW_KEY_G);grab=bind("touch",GLFW.GLFW_KEY_H);
        ClientPlayNetworking.registerGlobalReceiver(SYNC,(client,handler,b,response)->{
            // Copy before dispatch. The network thread releases its buffer on return.
            byte[] data=new byte[b.readableBytes()];
            b.readBytes(data);
            client.execute(()->{
                if(client.getNetworkHandler()==handler)accept(data);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->reset());
        ClientTickEvents.END_CLIENT_TICK.register(DiveClient::tick);
        HudRenderCallback.EVENT.register(DiveClient::hud);
        WorldRenderEvents.AFTER_ENTITIES.register(DiveClient::rope);
    }
    private static void accept(byte[] data){
        if(data.length>0 && data[0]==2){
            DiveRules rules=DiveRules.readScreen(data);
            if(rules!=null)MinecraftClient.getInstance().setScreen(new DiveSettings(rules,data[1]==1));
            return;
        }
        f=receiveFrame(data,DiveClient::play);
    }
    public static Vec3d restrict(Vec3d motion){
        if(!restricted(f))return motion;
        var player=MinecraftClient.getInstance().player;
        if(player==null || player.isCreative() || player.isSpectator() || !player.isAlive() || !player.isSubmergedInWater())return motion;
        Point p=restrain(f,motion.x,motion.y,motion.z);
        // Drain the player's accumulated horizontal speed too, preventing a lunge on release.
        var velocity=player.getVelocity();
        player.setVelocity(p.x(),velocity.y,p.z());
        return vector(p);
    }
    private static void send(int a) {
        if(!ClientPlayNetworking.canSend(CONTROL))return;
        PacketByteBuf b=PacketByteBufs.create();b.writeByte(a);ClientPlayNetworking.send(CONTROL,b);
    }
    private static void play(int i,float pitch,float vol) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(AUDIO[i],pitch,vol));
    }
    private static void tick(MinecraftClient c) {
        if(c.isPaused())return;
        f=beginTick(f,c.player!=null,c.player!=null && c.player.isSubmergedInWater() && c.getCameraEntity()==c.player);
        while(torch.wasPressed()) if(diving)send(1);
        while(spool.wasPressed()) if(diving)send(2);
        while(grab.wasPressed()) {}
        movement(f,c.options.forwardKey.isPressed(),c.options.backKey.isPressed(),DiveClient::send);
        effects(f,grab.isPressed(),DiveClient::send);
        AmbientClient.tick(c,diving,diving?f.gas:1,diving?f.panic:0,diving?f.dust:0);
    }
    private static Vec3d vector(Point p) {return new Vec3d(p.x(),p.y(),p.z());}
    // True 3D depth-tested segments, no markers through rock or beyond silty water.
    private static void rope(WorldRenderContext ctx) {
        if(!diving || f==null || f.path.length<2 || ctx.consumers()==null)return;
        Vec3d cam=ctx.camera().getPos();
        MatrixStack.Entry mat=ctx.matrixStack().peek();
        VertexConsumer v=ctx.consumers().getBuffer(RenderLayer.getLines());
        trace(f,cam.x,cam.y,cam.z,(a,b,r,g,blue,alpha)->
            segment(v,mat,vector(a),vector(b),r,g,blue,alpha));
    }
    static void segment(VertexConsumer v,MatrixStack.Entry m,Vec3d a,Vec3d b,int r,int g,int blue,int alpha) {
        Vec3d n=b.subtract(a).normalize();
        vertex(v,m,a,n,r,g,blue,alpha);vertex(v,m,b,n,r,g,blue,alpha);
    }
    static void vertex(VertexConsumer v,MatrixStack.Entry m,Vec3d p,Vec3d n,int r,int g,int b,int alpha) {
        v.vertex(m.getPositionMatrix(),(float)p.x,(float)p.y,(float)p.z).color(r,g,b,alpha)
          .normal(m.getNormalMatrix(),(float)n.x,(float)n.y,(float)n.z).next();
    }

    private static final class Screen extends DiveHud {
        private final DrawContext ctx;
        private final MinecraftClient c;
        Screen(DrawContext ctx,MinecraftClient c) {
            super(ctx.getScaledWindowWidth(),ctx.getScaledWindowHeight());
            this.ctx=ctx;this.c=c;
        }
        @Override String txt(String key,Object... args) {
            return Text.translatable("undertow."+key,args).getString();
        }
        @Override String key(Button button) {
            var binding=switch(button) {
                case LAMP -> torch;
                case LINE -> spool;
                case TOUCH -> grab;
            };
            return binding.getBoundKeyLocalizedText().getString();
        }
        @Override int width(String text) {return c.textRenderer.getWidth(text);}
        @Override void label(int x,int y,String text,int color) {ctx.drawTextWithShadow(c.textRenderer,text,x,y,color);}
        @Override void fill(int x,int y,int endX,int endY,int color) {ctx.fill(x,y,endX,endY,color);}
        @Override double yaw() {return c.player.getYaw();}
        @Override Point eye() {
            var p=c.player.getEyePos();
            return new Point(p.x,p.y,p.z);
        }
        @Override void overlay(Layer layer,float opacity) {
            int ox=shake==0?0:Math.round((float)Math.sin(shake*2.3)*shake*.38f);
            int oy=shake==0?0:Math.round((float)Math.cos(shake*1.7)*shake*.28f);
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1,1,1,MathHelper.clamp(opacity,0,1));
            ctx.drawTexture(layer==Layer.CONE?CONE:layer==Layer.HAND?HAND:MASK,ox,oy,w,h,0,0,1024,512,1024,512);
            RenderSystem.setShaderColor(1,1,1,1);RenderSystem.disableBlend();
        }
    }
    public static void blackout(float dt) {
        float elapsed=blackoutTicks(f,dt);
        if(elapsed<0)return;
        MinecraftClient c=MinecraftClient.getInstance();
        if(c.player==null || c.player.isCreative() || c.player.isSpectator() || !c.player.isAlive()
            || !c.player.isSubmergedInWater() || c.getCameraEntity()!=c.player)return;
        var ctx=new DrawContext(c,c.getBufferBuilders().getEntityVertexConsumers());
        RenderSystem.setShaderColor(1,1,1,1);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0,0,700);
        new Screen(ctx,c).blackout(elapsed,c.options.hudHidden);
        ctx.getMatrices().pop();
        ctx.draw();
    }
    private static void hud(DrawContext ctx,float dt) {
        MinecraftClient c=MinecraftClient.getInstance();
        if(c.options.hudHidden || c.player==null)return;
        if(!diving)AmbientClient.hud(ctx);
        if(f==null)return;
        new Screen(ctx,c).display(f,dt);
    }
}
