package dev.undertow.ambient;

import java.nio.file.Path;

/** Local breath clock plus brief visual feedback for swimming without a rig. */
final class AmbientState {
    final CaveWater water=new CaveWater();
    final Breathing voice=new Breathing();
    AmbientOptions options;
    private final Path settings;
    private boolean swimming;

    AmbientState(Path dir){
        settings=dir.resolve("undertow-ambient.properties");
        options=AmbientOptions.load(settings);
    }
    boolean save(AmbientOptions draft){
        options=draft;
        if(!options.enabled)water.clear();
        if(!options.silt || options.turbidity==0)water.stopSilt();
        return options.save(settings);
    }
    void clear(){swimming=false;water.clear();voice.reset();}
    void tick(CaveWater.World world,CaveWater.Body player,boolean wet,boolean rig,boolean ability,
              float air,float panic,float rigDust,Breathing.Audio sound){
        swimming=wet && !rig;
        water.tick(world,player,wet,rig,options);
        if(wet)voice.tick(options,sound,rig,ability,air,panic,water.pressure,rig?rigDust:water.dust,water.pace());
        else voice.reset();
    }
    boolean fog(){
        return swimming && options.enabled && options.fog && !options.compatibility &&
                (water.pressure>.005f || water.dust>.005f);
    }
    float limit(float far){
        if(!fog() || far<=1.08f)return far;
        float open=1-water.pressure;
        float cave=Math.min(far,14.8f+81.2f*open*open);
        return Math.min(far,1.08f+(cave-1.08f)*(float)Math.pow(1-water.dust,1.82));
    }
    float color(float original,int channel){
        float murk=((water.tint>>channel)&255)/255f;
        float color=original*(1-.25f*water.pressure);
        return color+(murk*(.09f+original*.6f)-color)*water.dust*.82f;
    }
    int particles(){return water.splash()?3+3*options.quality:0;}
    @FunctionalInterface interface Fill {void fill(int x,int y,int x2,int y2,int color);}
    /** Same opacity, drift and full-detail grain count as the 1.3 mask. No gear HUD. */
    void overlay(int w,int h,Fill ctx){
        float mud=water.dust;
        if(!swimming || !options.enabled || !options.silt || options.compatibility ||
                mud<=.08f || w<1 || h<1)return;
        int clock=water.time();
        int tint=options.colors?((water.tint&0xfefefe)>>1):0x514937;
        ctx.fill(0,0,w,h,((int)(mud*77)<<24)|tint);
        for(int i=0;i<28*(options.quality+1)*mud;i++){
            int u=(int)((i*97.17+w+11*Math.sin(i+clock*.028)+clock*.12)%w);
            int v=(int)((i*33.07+clock*(.09+i%4*.053))%h);
            ctx.fill(u,v,u+1,v+1,0x40ded1a4);
        }
    }
}
