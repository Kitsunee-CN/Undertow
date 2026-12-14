package dev.undertow;

import com.mojang.blaze3d.systems.RenderSystem;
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

public final class DiveClient implements ClientModInitializer {
    private static final Identifier MASK=id("textures/gui/mask.png"), CONE=id("textures/gui/cone.png");
    public static boolean diving;
    public static float mud,range=14,beam;
    private static float anxiety;
    private static int clock,airAt,beatAt,received;
    private static boolean gripping;
    private static KeyBinding torch,spool,grab;
    private static final int AQUA=0x9cfff3, PAPER=0xdef4f6, GOLD=0xffce72, CORAL=0xff765e;
    private static final class Frame {
        boolean wet,station,laying,near,held,goal,retrieving;
        int result,time,light,fail,sfx,breathless;
        float gas,depth,panic,dust,power,sight,roof,flow,used,reserve;
        Vec3d exit;
        Vec3d[] path;
        int[] index;
        Frame(PacketByteBuf b) {
            wet=b.readBoolean();station=b.readBoolean();result=b.readInt();breathless=b.readShort();
            gas=b.readFloat();depth=b.readFloat();panic=b.readFloat();dust=b.readFloat();power=b.readFloat();
            sight=b.readFloat();roof=b.readFloat();flow=b.readFloat();used=b.readFloat();reserve=b.readFloat();
            time=b.readInt();light=b.readUnsignedByte();fail=b.readUnsignedByte();
            laying=b.readBoolean();near=b.readBoolean();held=b.readBoolean();goal=b.readBoolean();sfx=b.readUnsignedByte();retrieving=(sfx&8)!=0;sfx&=7;
            exit=read(b);
            int n=Math.min(280,b.readUnsignedShort());path=new Vec3d[n];index=new int[n];
            for(int i=0;i<n;i++){index[i]=b.readUnsignedShort();path[i]=read(b);}
        }
        private static Vec3d read(PacketByteBuf b) {return new Vec3d(b.readDouble(),b.readDouble(),b.readDouble());}
    }
    private static Frame f;
    private static void reset() {
        diving=gripping=false;f=null;mud=beam=anxiety=0;range=14;airAt=beatAt=0;
    }
    static KeyBinding bind(String key,int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.undertow."+key,code,"category.undertow"));
    }
    @Override public void onInitializeClient() {
        FabricModelPredicateProviderRegistry.register(Cylinder.ITEM,id("fill"),(stack,w,e,seed)->Cylinder.level(stack)/4f);
        torch=bind("lamp",GLFW.GLFW_KEY_V);spool=bind("line",GLFW.GLFW_KEY_G);grab=bind("touch",GLFW.GLFW_KEY_H);
        ClientPlayNetworking.registerGlobalReceiver(SYNC,(client,handler,b,response)->{
            Frame next=b.readBoolean()?new Frame(b):null;
            client.execute(()->{
                if(client.getNetworkHandler()!=handler)return;
                if(next==null) {reset();return;}
                f=next;received=clock;
                if((next.sfx&1)!=0)play(2,1,.74f);
                if((next.sfx&2)!=0)play(3,1,.7f);
                if((next.sfx&4)!=0)play(4,1,.58f);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->reset());
        ClientTickEvents.END_CLIENT_TICK.register(DiveClient::tick);
        HudRenderCallback.EVENT.register(DiveClient::hud);
        WorldRenderEvents.AFTER_ENTITIES.register(DiveClient::rope);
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
        clock++;
        if(c.player==null || clock-received>80)reset();
        diving=f!=null && f.wet && c.player!=null && c.player.isSubmergedInWater() && c.getCameraEntity()==c.player;
        while(torch.wasPressed()) if(diving)send(1);
        while(spool.wasPressed()) if(diving)send(2);
        while(grab.wasPressed()) {}
        if(!diving) {gripping=false;anxiety=beam=mud=0;range=14;return;}
        if(grab.isPressed()) {if(!gripping || clock%5==0)send(3);gripping=true;}
        else if(gripping){send(4);gripping=false;}
        mud+=(f.dust-mud)*.32f;anxiety+=(f.panic-anxiety)*.23f;
        range+=(f.sight-range)*.35f;beam+=(f.power-beam)*.28f;
        if(clock>=airAt && f.gas>0) {
            play(0,.96f+.18f*anxiety,.44f+.35f*anxiety);
            airAt=clock+Math.round(68-28*anxiety);
        }
        if(clock>=beatAt && anxiety>.19) {
            play(1,.90f+.22f*anxiety,.08f+anxiety*.54f);
            beatAt=clock+Math.round(24-14*anxiety);
        }
    }
    // True 3D depth-tested segments, no markers through rock or beyond silty water.
    private static void rope(WorldRenderContext ctx) {
        if(!diving || f==null || f.path.length<2 || ctx.consumers()==null)return;
        Vec3d cam=ctx.camera().getPos();
        MatrixStack.Entry mat=ctx.matrixStack().peek();
        VertexConsumer v=ctx.consumers().getBuffer(RenderLayer.getLines());
        for(int i=1;i<f.path.length;i++) {
            if(f.index[i]!=f.index[i-1]+1)continue;
            Vec3d a=f.path[i-1].subtract(cam).add(0,-.145,0),b=f.path[i].subtract(cam).add(0,-.145,0);
            double distance=Math.min(a.length(),b.length());
            if(distance>range)continue;
            int alpha=(int)(250*MathHelper.clamp((range-distance)/Math.max(.6f,range*.36f),0,1));
            segment(v,mat,a,b,255,196,58,alpha);
            if(f.index[i]%5==0) {
                Vec3d mid=a.lerp(b,.5),dir=b.subtract(a).normalize();
                Vec3d wing=dir.crossProduct(new Vec3d(0,1,0)).normalize().multiply(.095);
                if(wing.lengthSquared()<.001)wing=new Vec3d(.095,0,0);
                Vec3d tip=mid.subtract(dir.multiply(.16)),tail=mid.add(dir.multiply(.075));
                segment(v,mat,tip,tail.add(wing),180,255,246,alpha);
                segment(v,mat,tip,tail.subtract(wing),180,255,246,alpha);
            }
        }
    }
    static void segment(VertexConsumer v,MatrixStack.Entry m,Vec3d a,Vec3d b,int r,int g,int blue,int alpha) {
        Vec3d n=b.subtract(a).normalize();
        vertex(v,m,a,n,r,g,blue,alpha);vertex(v,m,b,n,r,g,blue,alpha);
    }
    static void vertex(VertexConsumer v,MatrixStack.Entry m,Vec3d p,Vec3d n,int r,int g,int b,int alpha) {
        v.vertex(m.getPositionMatrix(),(float)p.x,(float)p.y,(float)p.z).color(r,g,b,alpha)
          .normal(m.getNormalMatrix(),(float)n.x,(float)n.y,(float)n.z).next();
    }
    private static String txt(String key,Object... args) {return Text.translatable("undertow."+key,args).getString();}
    private static String key(KeyBinding b) {return b.getBoundKeyLocalizedText().getString();}
    private static void label(DrawContext ctx,int x,int y,String text,int color) {
        ctx.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,text,x,y,color);
    }
    private static void banner(DrawContext ctx,int y,String s,int color) {
        var font=MinecraftClient.getInstance().textRenderer;
        int x=(ctx.getScaledWindowWidth()-font.getWidth(s))/2;
        ctx.fill(x-6,y-3,x+font.getWidth(s)+6,y+11,0xb0061118);
        label(ctx,x,y,s,color);
    }
    private static void overlay(DrawContext ctx,Identifier id,int w,int h,float alpha) {
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1,1,1,MathHelper.clamp(alpha,0,1));
        ctx.drawTexture(id,0,0,w,h,0,0,1024,512,1024,512);
        RenderSystem.setShaderColor(1,1,1,1);RenderSystem.disableBlend();
    }
    public static void blackout(float dt) {
        if(f==null || !f.wet || f.breathless<0 || f.gas>0)return;
        MinecraftClient c=MinecraftClient.getInstance();
        if(c.player==null || c.player.isCreative() || c.player.isSpectator() || !c.player.isAlive()
            || !c.player.isSubmergedInWater() || c.getCameraEntity()!=c.player)return;
        // Smooth the three-tick interval between authoritative server snapshots.
        float elapsed=f.breathless+MathHelper.clamp(clock-received+dt,0f,3f);
        int alpha=Dive.darkness(elapsed);
        var ctx=new DrawContext(c,c.getBufferBuilders().getEntityVertexConsumers());
        int w=ctx.getScaledWindowWidth(),h=ctx.getScaledWindowHeight();
        RenderSystem.setShaderColor(1,1,1,1);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0,0,700);
        if(alpha>0)ctx.fill(0,0,w,h,alpha<<24);
        if(!c.options.hudHidden) {
            int sec=Math.max(1,Dive.secondsLeft((int)elapsed));
            int y=Math.max(48,h/4);
            String title=txt("countdown",sec);
            int width=Math.max(106,c.textRenderer.getWidth(title)+16);
            int left=(w-width)/2;
            int tint=sec<=5?CORAL:GOLD;
            ctx.fill(left,y-5,left+width,y+16,0xd0081016);
            ctx.fill(left,y+14,left+width,y+16,0xff39282b);
            ctx.fill(left,y+14,left+MathHelper.ceil(width*Math.max(0,1-elapsed/Dive.LIMIT)),y+16,0xff000000|tint);
            label(ctx,(w-c.textRenderer.getWidth(title))/2,y,title,tint);
            if(sec>2) {
                String help=txt("breathe");
                label(ctx,(w-c.textRenderer.getWidth(help))/2,y+21,help,PAPER);
            }
        }
        ctx.getMatrices().pop();
        ctx.draw();
    }
    private static void hud(DrawContext ctx,float dt) {
        MinecraftClient c=MinecraftClient.getInstance();
        if(c.options.hudHidden || f==null || c.player==null)return;
        int w=ctx.getScaledWindowWidth(),h=ctx.getScaledWindowHeight(),x=Math.max(15,w/15),y=Math.max(13,h/13);
        if(!diving) {
            if(f.result>0)banner(ctx,y,txt("win"),AQUA);
            else if(f.station)banner(ctx,y,txt(f.goal?"deck":"task"),GOLD);
            else if(f.time==0)banner(ctx,y,txt("standby"),AQUA);
            return;
        }
        float pulse=(float)(.5+.5*Math.sin((clock+dt)*.21));
        overlay(ctx,CONE,w,h,.29f+.23f*f.roof+.22f*anxiety+.09f*pulse*anxiety+.12f*(1-beam));
        int dark=(int)(Math.min(.82,.63*(1-beam)*f.roof+.13*anxiety)*255);
        ctx.fill(0,0,w,h,(dark<<24)|0x010509);
        if(mud>.08) {
            int s=(int)(mud*77);ctx.fill(0,0,w,h,(s<<24)|0x514937);
            for(int i=0;i<84*mud;i++) {
                int u=(int)((i*97.17+w+11*Math.sin(i+clock*.028)+clock*.12)%w);
                int v=(int)((i*33.07+clock*(.09+i%4*.053))%h);
                ctx.fill(u,v,u+1,v+1,0x40ded1a4);
            }
        }
        overlay(ctx,MASK,w,h,1);
        int tone=f.gas<.20f?CORAL:f.gas<.45f?GOLD:AQUA;
        ctx.fill(x-5,y-4,x+83,y+27,0x9905151c);
        ctx.fill(x-5,y-4,x-4,y+27,0xff000000|tone);
        label(ctx,x,y,txt("gas")+" "+(int)Math.ceil(f.gas*100)+"%",tone);
        label(ctx,x+55,y,Math.round(Math.min(f.depth,999))+"m",PAPER);
        for(int i=0;i<16;i++)ctx.fill(x+i*5,y+11,x+i*5+4,y+14,i<f.gas*16?0xff000000|tone:0xff274047);
        label(ctx,x,y+17,txt("reel")+" "+(int)Math.max(0,Math.ceil(Dive.REEL-f.used))+"m",f.retrieving?AQUA:f.laying?GOLD:PAPER);
        String lamp=txt(f.light==1?"main":f.light==2?"backup":"unlit");
        if(f.light==2)lamp+=" "+Math.round(100*f.reserve)+"%";
        int edge=w-x-c.textRenderer.getWidth(lamp);
        label(ctx,edge,y,lamp,f.light==1?AQUA:GOLD);
        String tag=txt(!f.near?"missing":f.retrieving?(f.used<.01?"wound":"winding"):f.laying?"running":"beside");
        label(ctx,w-x-c.textRenderer.getWidth(tag),y+12,tag,!f.near?CORAL:f.retrieving?AQUA:GOLD);
        String alert=null;
        if(f.breathless>=0)alert=null;
        else if(f.gas<=0)alert=txt("nogas");
        else if(f.light==0)alert=txt(f.reserve>0?"lampout":"dark",key(torch));
        else if(f.fail>0 && f.light==1)alert=txt("fault",key(torch));
        else if(f.gas<.20)alert=txt("low");
        else if(mud>.52f)alert=txt("cloud");
        else if(f.flow>.5)alert=txt("surge");
        else if(f.time<150 && f.laying)alert=txt("buttons",key(spool),key(grab),key(torch));
        else if(f.goal && !f.held)alert=txt("return",key(grab));
        else if(!f.laying && !f.retrieving && f.near && !f.held)alert=txt("feel",key(grab),key(spool));
        if(alert!=null)banner(ctx,Math.max(y+33,h/4),alert,f.gas<=.2 || f.light==0 ? CORAL:GOLD);
        if(gripping) {
            String cue=txt("lostline");
            if(f.held) {
                Vec3d vec=f.exit;
                double yaw=MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(-vec.x,vec.z))-c.player.getYaw());
                String side=Math.abs(yaw)>140?"behind":Math.abs(yaw)<24?"ahead":yaw>0?"right":"left";
                cue=txt("toward")+"  "+(vec.horizontalLength()<.35?"":txt(side))+
                    (Math.abs(vec.y)>.47?"  "+txt(vec.y>0?"up":"down"):"");
                if(vec.length()<.45)cue=txt(f.index.length>0 && f.index[0]==0 && c.player.getEyePos().distanceTo(f.path[0])<.8?"start":"beside");
            }
            banner(ctx,h/2+22,cue,f.held?AQUA:CORAL);
        }
    }
}