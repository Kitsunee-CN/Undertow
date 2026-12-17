package dev.undertow.ambient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

/** Client-local preferences. A screen edits its own copy until the player saves. */
public final class AmbientOptions {
    public boolean enabled=true, narrow=true, breath=true, heartbeat=true;
    public boolean silt=true, walls=true, colors=true;
    public boolean fog=true, compatibility=false;
    /** Quality: low, balanced, high. Audio: adaptive, freediving, regulator. */
    public int quality=2, mode=0;
    public float volume=.75f, turbidity=1f;

    public enum Key {
        enabled(o->o.enabled?1:0,(o,n)->o.enabled=n!=0),
        narrow(o->o.narrow?1:0,(o,n)->o.narrow=n!=0),
        fog(o->o.fog?1:0,(o,n)->o.fog=n!=0),
        quality(0,2,0,o->o.quality,(o,n)->o.quality=n),
        compatibility(o->o.compatibility?1:0,(o,n)->o.compatibility=n!=0),
        breath(o->o.breath?1:0,(o,n)->o.breath=n!=0),
        mode(0,2,0,o->o.mode,(o,n)->o.mode=n),
        volume(0,100,1,o->Math.round(o.volume*100),(o,n)->o.volume=n/100f),
        heartbeat(o->o.heartbeat?1:0,(o,n)->o.heartbeat=n!=0),
        silt(o->o.silt?1:0,(o,n)->o.silt=n!=0),
        walls(o->o.walls?1:0,(o,n)->o.walls=n!=0),
        colors(o->o.colors?1:0,(o,n)->o.colors=n!=0),
        turbidity(0,200,1,o->Math.round(o.turbidity*100),(o,n)->o.turbidity=n/100f);

        final int min,max;
        final boolean slider;
        private final ToIntFunction<AmbientOptions> read;
        private final ObjIntConsumer<AmbientOptions> write;
        Key(ToIntFunction<AmbientOptions> read,ObjIntConsumer<AmbientOptions> write) {
            this(0,1,0,read,write);
        }
        Key(int min,int max,int slider,ToIntFunction<AmbientOptions> read,ObjIntConsumer<AmbientOptions> write) {
            this.min=min;this.max=max;this.slider=slider!=0;this.read=read;this.write=write;
        }
        int get(AmbientOptions o){return read.applyAsInt(o);}
        void set(AmbientOptions o,int n){write.accept(o,Math.max(min,Math.min(max,n)));}
        void cycle(AmbientOptions o){int value=get(o);set(o,value==max?min:value+1);}
        double fraction(AmbientOptions o){return (get(o)-min)/(double)(max-min);}
        void adjust(AmbientOptions o,double fraction){set(o,min+(int)Math.round(fraction*(max-min)));}
        boolean toggle(){return max==1;}
        boolean active(AmbientOptions o) {
            if(this==enabled)return true;
            if(!o.enabled)return false;
            return switch(this) {
                case fog -> !o.compatibility;
                case mode -> o.breath;
                case volume -> o.breath || o.heartbeat;
                case walls,colors,turbidity,quality -> o.silt;
                default -> true;
            };
        }
    }

    private static final Key[] KEYS=Key.values();
    AmbientOptions copy(){
        AmbientOptions out=new AmbientOptions();
        for(Key k:KEYS)k.set(out,k.get(this));
        return out;
    }
    boolean matches(AmbientOptions other){
        for(Key k:KEYS)if(k.get(this)!=k.get(other))return false;
        return true;
    }

    public static AmbientOptions load(Path file) {
        var result=new AmbientOptions();
        var values=new Properties();
        try(var in=Files.newBufferedReader(file,StandardCharsets.UTF_8)){
            values.load(in);
        }catch(IOException | IllegalArgumentException | SecurityException ignored){
            return result;
        }
        for(Key key:KEYS){
            String raw=values.getProperty(key.name());
            if(raw==null)continue;
            raw=raw.trim();
            if(key.toggle()){
                if("true".equalsIgnoreCase(raw))key.set(result,1);
                if("false".equalsIgnoreCase(raw))key.set(result,0);
            }else{
                try{key.set(result,Integer.parseInt(raw));}
                catch(NumberFormatException ignored){ /* Keep the default for this key. */ }
            }
        }
        return result;
    }

    public boolean save(Path file) {
        Path tmp=null;
        try {
            var target=file.toAbsolutePath();
            Files.createDirectories(target.getParent());
            tmp=Files.createTempFile(target.getParent(),"undertow-ambient-",".tmp");
            var values=new Properties();
            AmbientOptions safe=copy();
            for(Key key:KEYS){
                int n=key.get(safe);
                values.setProperty(key.name(),key.toggle()?Boolean.toString(n==1):Integer.toString(n));
            }
            try(var out=Files.newBufferedWriter(tmp,StandardCharsets.UTF_8)){
                values.store(out,"Undertow | volume and turbidity in percent");
            }
            try{Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);}
            return true;
        }catch(IOException | SecurityException ex){return false;}
        finally{
            if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(IOException | SecurityException ignored){}
        }
    }
}
