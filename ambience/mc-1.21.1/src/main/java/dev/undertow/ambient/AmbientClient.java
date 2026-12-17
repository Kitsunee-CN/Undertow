package dev.undertow.ambient;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Consumer;
import org.lwjgl.glfw.GLFW;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** Local client input, audio and render attachment. No registry or network access required. */
public final class AmbientClient {
    private AmbientClient(){}
    private static KeyMapping key;
    private static AmbientState state;
    private static ClientLevel level;
    private static WaterMap map;
    private static final SimpleSoundInstance[] playing=new SimpleSoundInstance[2];
    private static final String[] names={"breath","pulse","hold"};

    public static void register(Consumer<KeyMapping> register){
        key=new KeyMapping("key.undertow_ambient.settings",GLFW.GLFW_KEY_O,"category.undertow_ambient");
        register.accept(key);
    }
    private static void stop(int slot){
        if(playing[slot]==null)return;
        Minecraft.getInstance().getSoundManager().stop(playing[slot]);
        playing[slot]=null;
    }
    private static void play(int type,float pitch,float volume){
        if(volume<=0)return;
        var id=ResourceLocation.fromNamespaceAndPath("undertow_ambient",names[type]);
        int slot=type==1?1:0;
        stop(slot);
        playing[slot]=SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id),pitch,volume);
        Minecraft.getInstance().getSoundManager().play(playing[slot]);
    }
    public static void disconnect(){
        if(state!=null)state.clear();
        level=null;map=null;
        stop(0);stop(1);
    }
    public static void tick(Minecraft c){tick(c,false,1,0,0);}
    public static void tick(Minecraft c,boolean rig,float gas,float panic,float rigDust){
        if(c.level!=level || c.player==null){
            if(level!=null)disconnect();
            if(c.level==null || c.player==null)return;
            var dir=c.gameDirectory.toPath().resolve("config");
            state=new AmbientState(dir);
            level=c.level;
            map=new WaterMap(level,Sediment.overrides(dir.resolve("undertow-materials.properties")));
        }
        if(c.isPaused() || key==null)return;
        while(key.consumeClick()){
            if(c.screen==null)c.setScreen(new AmbientScreen(state.options,draft->{
                stop(0);stop(1);
                state.voice.reset();
                if(!state.save(draft) && c.player!=null)
                    c.player.displayClientMessage(Component.translatable("undertow_ambient.saveError"),false);
            }));
        }
        var p=c.player;
        boolean wet=p.isAlive() && !p.isSpectator() && p.isUnderWater() && c.getCameraEntity()==p;
        boolean ability=wet && (p.canBreatheUnderwater() || p.hasEffect(MobEffects.WATER_BREATHING)
                || p.hasEffect(MobEffects.CONDUIT_POWER));
        float air=rig?gas:ability || p.isCreative()?1:CaveWater.sat((double)p.getAirSupply()/Math.max(1,p.getMaxAirSupply()));
        var body=new CaveWater.Body(p.getX(),p.getY(),p.getZ(),p.getBoundingBox().maxY,p.getEyeY());
        state.tick(map,body,wet,rig,ability,air,panic,rigDust,AmbientClient::play);
        int count=state.particles();
        if(count>0){
            var random=ThreadLocalRandom.current();
            for(int i=0;i<count;i++){
                level.addParticle(ParticleTypes.UNDERWATER,
                        p.getX()+random.nextGaussian()*.7,p.getEyeY()-.26+random.nextGaussian()*.48,
                        p.getZ()+random.nextGaussian()*.7,
                        random.nextGaussian()*.05,random.nextGaussian()*.05,random.nextGaussian()*.05);
            }
        }
        if(!wet || (!rig && state.water.pressure<.075f)){stop(0);stop(1);}
        else if(air<=0)stop(0);
    }
    public static void hud(GuiGraphics ctx){
        if(level==null || Minecraft.getInstance().options.hideGui)return;
        state.overlay(ctx.guiWidth(),ctx.guiHeight(),ctx::fill);
    }
    public static void fog(){
        if(level==null || !state.fog())return;
        float far=RenderSystem.getShaderFogEnd(),end=state.limit(far);
        if(end<far){
            RenderSystem.setShaderFogStart(Math.min(Math.max(0,RenderSystem.getShaderFogStart()),end*.12f));
            RenderSystem.setShaderFogEnd(end);
        }
        var rgb=RenderSystem.getShaderFogColor();
        RenderSystem.setShaderFogColor(state.color(rgb[0],16),state.color(rgb[1],8),state.color(rgb[2],0),rgb[3]);
    }
}
