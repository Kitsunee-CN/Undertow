package dev.undertow;

import java.util.Arrays;
import java.util.StringJoiner;
import java.util.function.BiConsumer;
import java.util.function.ToIntFunction;

/** One schema for command arguments, world data, and the two client screens. */
final class DiveRules {
    enum Key {
        lampFailure(0,100,30,"%"), backupLamp(true), demoLampFailure(true),
        snags(true), snagChance(0,100,5,"%"), snagSeconds(1,10,5,"s"), struggleSilt(true),
        autoReel(true), reelRadius(12,40,24,"m"), catchUp(true);
        final int min,max,initial;
        final String unit;
        Key(boolean start){this(0,1,start?1:0,"");}
        Key(int min,int max,int initial,String unit){
            this.min=min;this.max=max;this.initial=initial;this.unit=unit;
        }
        boolean toggle(){return unit.isEmpty();}
        boolean valid(int n){return n>=min && n<=max;}
        String format(int n){
            if(toggle())return n==1?"on":"off";
            return (this==reelRadius?n/10+"."+n%10:String.valueOf(n))+unit;
        }
    }
    static final Key[] KEYS=Key.values();
    private final int[] values=new int[KEYS.length];
    DiveRules(){defaults();}
    boolean isDefault(){
        for(Key k:KEYS)if(get(k)!=k.initial)return false;
        return true;
    }
    void defaults(){for(Key k:KEYS)set(k,k.initial);}
    int get(Key k){return values[k.ordinal()];}
    boolean on(Key k){return get(k)==1;}
    double radius(){return get(Key.reelRadius)/10.0;}
    void set(Key k,int v){
        if(!k.valid(v))throw new IllegalArgumentException(k.name());
        values[k.ordinal()]=v;
    }
    void load(ToIntFunction<String> read){
        for(Key k:KEYS){
            int n=read.applyAsInt(k.name());
            set(k,k.valid(n)?n:k.initial);
        }
    }
    void save(BiConsumer<String,Integer> write){
        for(Key k:KEYS)write.accept(k.name(),get(k));
    }
    // Submit an entire edit atomically. Reject stale screens if another operator saved first.
    String token(){
        var out=new StringJoiner("_");
        for(int v:values)out.add(Integer.toString(v));
        return out.toString();
    }
    boolean apply(String original,String next){
        if(!token().equals(original) || next.length()>64)return false;
        String[] split=next.split("_",-1);
        if(split.length!=KEYS.length)return false;
        int[] parsed=new int[KEYS.length];
        try {
            for(int i=0;i<KEYS.length;i++)
                if(!KEYS[i].valid(parsed[i]=Integer.parseInt(split[i])))return false;
        } catch(NumberFormatException error){return false;}
        System.arraycopy(parsed,0,values,0,values.length);
        return true;
    }
    // Separate message kind on the server -> client dive channel. Never resets a running dive.
    byte[] screen(boolean edit){
        byte[] data=new byte[2+KEYS.length];
        data[0]=2;data[1]=(byte)(edit?1:0);
        for(Key k:KEYS)data[2+k.ordinal()]=(byte)get(k);
        return data;
    }
    static DiveRules readScreen(byte[] data){
        if(data.length!=KEYS.length+2 || data[0]!=2 || (data[1]&~1)!=0)return null;
        DiveRules r=new DiveRules();
        for(Key k:KEYS) {
            int n=Byte.toUnsignedInt(data[k.ordinal()+2]);
            if(!k.valid(n))return null;
            r.set(k,n);
        }
        return r;
    }

    enum Preset {
        calm(0), easy(10), standard(30), hard(60), extreme(100);
        final int chance;
        Preset(int chance){this.chance=chance;}
    }
    void preset(Preset p){
        defaults();
        set(Key.lampFailure,p.chance);
        if(p==Preset.calm){set(Key.snags,0);set(Key.demoLampFailure,0);}
        if(p==Preset.extreme)set(Key.backupLamp,0);
    }
    String presetName(){
        for(Preset p:Preset.values()){
            DiveRules candidate=new DiveRules();candidate.preset(p);
            if(Arrays.equals(candidate.values,values))return p.name();
        }
        return "custom";
    }
}
