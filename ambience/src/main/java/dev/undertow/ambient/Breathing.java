package dev.undertow.ambient;

/** One sound clock shared by ordinary swimming and diving with a rig. */
public final class Breathing {
    public interface Audio {void play(int type,float pitch,float volume);}
    private int air,beat;
    public void reset(){air=beat=0;}
    public void tick(AmbientOptions o,Audio sound,boolean rig,boolean breathing,float supply,
                     float panic,float pressure,float dust,float pace) {
        if(!o.enabled || o.volume<=0 || (!rig && pressure<.075f)){reset();return;}
        float urgency=CaveWater.sat(Math.max(panic,pressure*.33+Math.min(.25,pace*1.35)
                +.27*dust+.66*Math.max(0,1-supply*2)));
        float gain=(rig?1:pressure)*o.volume;
        if(--air<=0 && o.breath && supply>0){
            boolean regulator=o.mode==2 || o.mode==0 && (rig || breathing);
            sound.play(regulator?0:2,.89f+.24f*urgency,(.48f+.44f*urgency)*gain);
            air=Math.round((regulator?72:88)-(regulator?29:48)*urgency);
        }
        if(--beat<=0 && o.heartbeat && urgency>.2f){
            sound.play(1,.85f+.28f*urgency,(.08f+.58f*urgency)*gain);
            beat=Math.round(25-13*urgency);
        }
    }
}
