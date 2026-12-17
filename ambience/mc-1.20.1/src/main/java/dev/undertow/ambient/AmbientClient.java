package dev.undertow.ambient;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Consumer;
import org.lwjgl.glfw.GLFW;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.sound.SoundEvent;

/** Local client input, audio and render attachment. No registry or network access required. */
public final class AmbientClient {
    private AmbientClient(){}
    private static KeyBinding key;
    private static AmbientState state;
    private static ClientWorld level;
    private static WaterMap map;
    private static final PositionedSoundInstance[] playing=new PositionedSoundInstance[2];
    private static final String[] names={"breath","pulse","hold"};

    public static void register(Consumer<KeyBinding> register){
        key=new KeyBinding("key.undertow_ambient.settings",GLFW.GLFW_KEY_O,"category.undertow_ambient");
        register.accept(key);
    }
    private static void stop(int slot){
        if(playing[slot]==null)return;
        MinecraftClient.getInstance().getSoundManager().stop(playing[slot]);
        playing[slot]=null;
    }
    private static void play(int type,float pitch,float volume){
        if(volume<=0)return;
        var id=new Identifier("undertow_ambient",names[type]);
        int slot=type==1?1:0;
        stop(slot);
        playing[slot]=PositionedSoundInstance.master(SoundEvent.of(id),pitch,volume);
        MinecraftClient.getInstance().getSoundManager().play(playing[slot]);
    }
    public static void disconnect(){
        if(state!=null)state.clear();
        level=null;map=null;
        stop(0);stop(1);
    }
    public static void tick(MinecraftClient c){tick(c,false,1,0,0);}
    public static void tick(MinecraftClient c,boolean rig,float gas,float panic,float rigDust){
        if(c.world!=level || c.player==null){
            if(level!=null)disconnect();
            if(c.world==null || c.player==null)return;
            var dir=c.runDirectory.toPath().resolve("config");
            state=new AmbientState(dir);
            level=c.world;
            map=new WaterMap(level,Sediment.overrides(dir.resolve("undertow-materials.properties")));
        }
        if(c.isPaused() || key==null)return;
        while(key.wasPressed()){
            if(c.currentScreen==null)c.setScreen(new AmbientScreen(state.options,draft->{
                stop(0);stop(1);
                state.voice.reset();
                if(!state.save(draft) && c.player!=null)
                    c.player.sendMessage(Text.translatable("undertow_ambient.saveError"),false);
            }));
        }
        var p=c.player;
        boolean wet=p.isAlive() && !p.isSpectator() && p.isSubmergedInWater() && c.getCameraEntity()==p;
        boolean ability=wet && (p.canBreatheInWater() || p.hasStatusEffect(StatusEffects.WATER_BREATHING)
                || p.hasStatusEffect(StatusEffects.CONDUIT_POWER));
        float air=rig?gas:ability || p.isCreative()?1:CaveWater.sat((double)p.getAir()/Math.max(1,p.getMaxAir()));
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
    public static void hud(DrawContext ctx){
        if(level==null || MinecraftClient.getInstance().options.hudHidden)return;
        state.overlay(ctx.getScaledWindowWidth(),ctx.getScaledWindowHeight(),ctx::fill);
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
