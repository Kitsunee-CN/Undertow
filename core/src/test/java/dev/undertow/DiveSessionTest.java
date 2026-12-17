package dev.undertow;

import dev.undertow.Guideline.Point;
import java.util.Arrays;

/** End-to-end shared tick, rescue and wire protocol checks without a game or a graphics context. */
public final class DiveSessionTest extends DiveSession {
    boolean submerged=true, free=false, dead;
    Point pos=new Point(0,0,0);
    int air,packets,plumes;
    Snag.Sample throat=Snag.Sample.OPEN;
    Snag.Sample passage(){return throat;}
    boolean record;
    DiveFrame lastFrame;
    DiveSessionTest(boolean demo) {super(demo);reset();}
    int seed(){return 100;}
    boolean activeArea(){return true;}
    boolean findRig(){return true;}
    void save(){}
    Point eyes(){return pos;}
    boolean underwater(){return submerged;}
    boolean creative(){return free;}
    boolean clear(Point a,Point b){return true;}
    void survey(Point p){terrain(3,1,false);}
    void particles(Point p){plumes++;}
    boolean atExit(){return false;}
    boolean refillSite(){return false;}
    boolean atGoal(Point p){return record;}
    boolean returnToDeck(){return true;}
    double waterLevel(Point p){return 5;}
    double currentPhase(){return 0;}
    void push(double x,double z){}
    void protectAir(){air++;}
    void drown(){if(dead)throw new AssertionError("double death");dead=true;}
    void tell(String key,Object... args){}
    boolean connected(){return true;}
    void transmit(byte[] body){
        DiveFrame f=lastFrame=DiveFrame.read(body);
        if(f==null || f.time!=d.ticks || f.breathless!=d.breathless || f.wet!=wet || f.station!=station
                || f.gas!=d.gas/Dive.CAPACITY || f.retrieving!=d.retrieving || f.used!=d.lineUsed)
            throw new AssertionError("frame mismatch");
        if(DiveFrame.read(Arrays.copyOf(body,body.length-1))!=null)throw new AssertionError("short frame");
        packets++;
    }
    private static void snagSequence(){
        for(int mode=0;mode<4;mode++){
            var s=new DiveSessionTest(false);
            s.throat=new Snag.Sample(1,3,false);
            s.rules.set(DiveRules.Key.snagChance,100);
            s.rules.set(DiveRules.Key.struggleSilt,mode==2?1:0);
            s.free=mode==3;
            for(int t=0;t<=5;t++){s.pos=new Point(0,0,t*.1);s.tick();}
            if(s.free){assert !s.snag.active() && s.plumes==0;continue;}
            assert s.lastFrame.snagged && s.lastFrame.sfx>=16 && s.snag.active() && s.d.silt==0;
            assert DiveView.restrain(s.lastFrame,.1,.005,.2).equals(new Point(0,.005,0));
            assert DiveView.restrain(s.lastFrame,0,0,-.2).z()<-.01;
            float gas=s.d.gas;
            for(int t=1;t<=16;t++){s.control(5);s.tick();}
            assert s.plumes==(mode==2?2:0);
            assert s.snag.active() && s.d.gas<gas;
            if(mode==1){
                for(int i=0;i<84;i++)s.tick();
            }else{
                for(int i=1;i<=20;i++){
                    s.control(6);
                    s.pos=new Point(0,0,.5-i*.01);
                    s.tick();
                    if(i<20)assert s.snag.active();
                }
            }
            assert s.snag.released() && !s.lastFrame.snagged && s.lastFrame.dust>0;
            assert !s.snag.active() && s.plumes==(mode==2?3:1);
            for(int i=0;i<340;i++){s.pos=new Point(0,0,i*.01);s.tick();}
            assert !s.snag.active() && s.d.silt<.01f;
        }
        System.out.println("Hard rock escape, timeout, struggle, creative, motion and release plume passed.");
    }
    public static void main(String[] args) {
        snagSequence();
        for(int forced=0;forced<=1;forced++){
            var demo=new DiveSessionTest(true);
            demo.rules.set(DiveRules.Key.lampFailure,0);
            demo.rules.set(DiveRules.Key.demoLampFailure,forced);
            demo.record=true;demo.tick();
            assert demo.d.goal && demo.d.warning==65*forced;
        }
        if(DiveFrame.read(DiveFrame.reset())!=null)throw new AssertionError("reset");
        for(boolean demo:new boolean[]{true,false}) for(int action=0;action<5;action++){
            DiveSessionTest s=new DiveSessionTest(demo);
            s.d.gas=.001f;
            if(action==4)s.free=true;
            for(int t=0;t<=440;t++){
                if(t==440) {
                    if(action==1)s.d.takeGas(CylinderGas.CAPACITY);
                    if(action==2)s.submerged=false;
                    if(action==3)s.free=true;
                }
                boolean active=s.tick();
                if(s.dead!=(t==440 && action==0) || active==s.dead)throw new AssertionError("death "+t);
                if(t==400 && action!=4 && Dive.darkness(s.d.breathless)!=255)throw new AssertionError("fade");
            }
            if(action!=0 && s.d.breathless!=-1)throw new AssertionError("rescue");
            if(s.packets<100 || s.air<440)throw new AssertionError("sync or air");
        }
        DiveSessionTest s=new DiveSessionTest(false);
        for(int i=0;i<200;i++){s.pos=new Point(i*.09,0,0);s.tick();}
        if(s.d.lineUsed<17)throw new AssertionError("laying");
        for(int i=199;i>=0;i--){s.pos=new Point(i*.09,0,0);s.tick();}
        if(s.d.lineUsed>.001)throw new AssertionError("retrieval");
        System.out.println("Shared session, ten depletion scenarios, reel and dive_v3 frames passed.");
    }
}
