package dev.undertow;

import dev.undertow.Guideline.Point;
import java.util.ArrayDeque;
import static dev.undertow.DiveRules.Key.*;

/** One authoritative 20 Hz simulation. All calls into a game version live in Session. */
abstract class DiveSession {
    static final Point ZERO=new Point(0,0,0);
    private record Plume(Point pos,int time,float size) {}
    private final ArrayDeque<Plume> clouds=new ArrayDeque<>();
    final boolean station;
    final DiveRules rules;
    final Snag snag=new Snag();
    private int input, inputAge;
    Snag.Sample passage(){return Snag.Sample.OPEN;}
    void constrain(Point eye){}
    int flashlight(){return 0;}
    Guideline line;
    Dive d;
    Point bearing=ZERO;
    private Point last;
    private double surface;
    private int dry,cooldown,grip,age;
    int result,sound;
    private float cover,narrow,pace;
    private boolean soft,emergencyExit;
    boolean wet,contact,holding;

    DiveSession(boolean station){this(station,new DiveRules());}
    DiveSession(boolean station,DiveRules rules){this.station=station;this.rules=rules;}
    abstract int seed();
    abstract boolean activeArea();
    abstract boolean findRig();
    abstract void save();
    abstract Point eyes();
    abstract boolean underwater();
    abstract boolean creative();
    abstract boolean clear(Point a,Point b);
    abstract void survey(Point eye);
    abstract void particles(Point eye);
    abstract boolean atExit();
    abstract boolean refillSite();
    abstract boolean atGoal(Point eye);
    abstract boolean returnToDeck();
    abstract double waterLevel(Point eye);
    abstract double currentPhase();
    abstract void push(double x,double z);
    abstract void protectAir();
    abstract void drown();
    abstract void tell(String key,Object... args);
    abstract boolean connected();
    abstract void transmit(byte[] body);

    final void reset() {
        d=new Dive(seed(),rules);
        line=new Guideline(this::clear);
        clouds.clear();last=null;grip=0;snag.reset();input=inputAge=0;dry=0;pace=0;sound=cooldown=0;
        wet=holding=contact=false;
    }
    final void restore(float gas,float main,float backup) {
        d.gas=clamp(gas,0,Dive.CAPACITY);
        d.battery=clamp(main,0,148);
        d.reserve=clamp(backup,0,Dive.BACKUP);
        d.broken=d.battery<=0;
        if(!d.hasMain())d.lamp=d.hasBackup()?2:0;
    }
    private static float clamp(float x,float min,float max) {
        return Float.isFinite(x)?Math.max(min,Math.min(x,max)):min;
    }
    final boolean readyForSupply() {
        return activeArea() && (station||findRig());
    }
    final void control(int cmd) {
        if(!wet)return;
        if(cmd==3){grip=12;return;}
        if(cmd==4){grip=0;return;}
        if(cmd>=5 && cmd<=7){
            if(snag.active()){input=cmd;inputAge=7;}
            return;
        }
        if(cooldown>0)return;
        if(cmd==1)d.switchLight();
        else if(cmd==2) {
            if(d.goal){tell("locked");cooldown=20;return;}
            if(d.laying)d.laying=false;
            else if(!line.resume(d,eyes())){tell("end");cooldown=20;return;}
        } else return;
        cooldown=6;sound|=1;
    }
    final void terrain(int ceiling,int walls,boolean loose) {
        cover=ceiling==0?0:ceiling<=10?1:.65f;
        narrow=Math.min(1,(ceiling>0 && ceiling<=2?.52f:0)+walls*.26f);
        soft=loose;
    }
    private void restriction(Point eye) {
        boolean eligible=rules.on(snags) && rules.get(snagChance)>0 && !creative();
        snag.tick(eye,eligible?passage():Snag.Sample.EXEMPT,input==5,input==6,
            eligible?rules.get(snagChance):0,rules.get(snagSeconds),this::seed);
        if(inputAge>0 && --inputAge==0)input=0;
        if(snag.started()) {
            sound|=16;
            d.stress=Math.min(1,d.stress+.22f);
        }
        if(snag.active())constrain(eye);
        else input=inputAge=0;
        boolean struggle=snag.struggling() && rules.on(struggleSilt);
        // Separate from the soft-floor kick: a release ALWAYS creates a real plume.
        if(snag.released() || struggle) {
            clouds.add(new Plume(eye,d.ticks,snag.released()?.86f:.28f));
            particles(eye);
            if(snag.released())sound|=1;
        }
    }
    private float silt(Point eye) {
        while(!clouds.isEmpty() && d.ticks-clouds.getFirst().time>210)clouds.removeFirst();
        if(d.ticks%6==0 && soft && cover>0 && (pace>.118 || d.flow>.44f)) {
            float kick=clamp((pace-.105f)*6.4f+d.flow*.50f,.10f,1);
            clouds.add(new Plume(eye,d.ticks,kick));
            particles(eye);
        }
        float density=0;
        for(Plume c:clouds) {
            float a=(d.ticks-c.time)/210f;
            double r=3.65+1.7*a;
            density+=c.size*.83f*Math.max(0,1-c.pos.squaredDistanceTo(eye)/(r*r))*(1-a)*(1-a);
        }
        return Math.min(1,density);
    }
    private void reel(Point eye) {
        boolean winding=d.retrieving;
        line.tick(d,eye,rules.on(autoReel),rules.radius(),rules.on(catchUp),grip>0);
        if(!winding && d.retrieving)sound|=1;
        double reach=rules.radius()+(d.retrieving?.4:0);
        double best=reach*reach;
        int nearest=-1;
        for(int i=0;i<line.size();i++) {
            Point p=line.get(i);
            double sq=p.squaredDistanceTo(eye);
            if(sq<best && clear(eye,p)){nearest=i;best=sq;}
        }
        contact=nearest>=0;
        holding=contact && grip>0;
        if(holding && d.laying){d.laying=false;sound|=1;}
        bearing=ZERO;
        if(contact) {
            int i=Math.max(0,nearest-3);
            while(i<nearest && !clear(eye,line.get(i)))i++;
            Point p=line.get(i);
            bearing=new Point(p.x()-eye.x(),p.y()-eye.y(),p.z()-eye.z());
        }
    }
    private void finish() {
        tell("success",d.ticks/20,Math.round(d.distance),Math.round(d.gas/Dive.CAPACITY*100));
        if(!returnToDeck()){tell("changed");emergencyExit=true;return;}
        reset();result=130;
    }
    final boolean tick() {
        if(emergencyExit||!activeArea())return false;
        age++;
        if(!station && !findRig()){tell("lost");return false;}
        if(result>0)result--;
        if(cooldown>0)cooldown--;
        boolean wasWet=wet;
        wet=underwater();
        Point eye=eyes();
        if(!wet) {
            d.countDown(false,creative());
            if(station && d.goal && atExit())finish();
            else if(++dry>=100 && (d.ticks>0 || d.gas<Dive.CAPACITY || d.battery<148 || d.reserve<Dive.BACKUP) && refillSite()) {
                reset();save();tell("refill");
            }
            last=null;grip=0;snag.reset();input=inputAge=0;
            if(wasWet)line.interrupt(d);
            if(wasWet || age%10==1)sync();
            if(wasWet)save();
            return true;
        }
        dry=0;
        if(last==null) {
            if(d.ticks==0)surface=waterLevel(eye);
            last=eye;result=0;
        }
        if(d.ticks%4==0 || !wasWet)survey(eye);
        pace=.68f*pace+.32f*(float)Math.min(.38,eye.distanceTo(last));
        restriction(eye);
        if(snag.active())eye=eyes();
        reel(eye);
        if(grip>0)grip--;
        float density=silt(eye);
        if(station && !d.goal && atGoal(eye)) {
            d.goal=true;d.laying=false;
            if(rules.on(demoLampFailure))d.fault();
            sound|=1;tell("found");
        }
        d.handSeconds=flashlight();
        d.step(pace,(float)(surface-eye.y()),cover,narrow,density,contact,holding);
        if(d.warning==65)sound|=2;
        if(d.surge==102)sound|=4;
        if(!snag.active() && d.flow>.09 && age%4==0) {
            double scale=(holding?.008:.042)*d.flow,phase=currentPhase();
            push(scale*Math.cos(phase),scale*Math.sin(phase));
        }
        protectAir();
        int was=d.breathless;
        if(d.countDown(true,creative())) {
            save();drown();return false;
        }
        if(d.ticks%10==0 || d.breathless==0)save();
        if(age%3==0 || !wasWet || sound!=0 || (was>=0)!=(d.breathless>=0)
            || (d.breathless>=0 && d.breathless%20==0))sync();
        last=eye;
        return true;
    }
    final void sync() {
        if(!connected())return;
        transmit(DiveFrame.encode(this,eyes()));
        sound=0;
    }
}
