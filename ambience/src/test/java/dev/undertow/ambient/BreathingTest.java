package dev.undertow.ambient;

import java.util.ArrayList;
import java.util.List;

/** Verify the 20 Hz local sound scheduler without loading an audio device. */
public final class BreathingTest implements Breathing.Audio {
    private static final int REGULATOR=0, PULSE=1, HOLD=2;
    private record Cue(int tick,int type,float pitch,float volume) {}
    private final Breathing clock=new Breathing();
    private final AmbientOptions o=new AmbientOptions();
    private final List<Cue> air=new ArrayList<>(),beats=new ArrayList<>();
    private int tick;
    private boolean rig,waterBreathing;
    private float supply=1,panic,pressure=.5f,dust,pace;

    @Override public void play(int type,float pitch,float volume){
        assert type>=0 && type<=2 && pitch>0 && pitch<1.5f && volume>=0 && volume<=1;
        var list=type==PULSE?beats:air;
        assert list.isEmpty() || list.get(list.size()-1).tick<tick : "overlapping cues";
        list.add(new Cue(tick,type,pitch,volume));
    }
    private void swim(int ticks){
        for(int i=0;i<ticks;i++){
            clock.tick(o,this,rig,waterBreathing,supply,panic,pressure,dust,pace);
            tick++;
        }
    }
    private static void transitions(){
        var s=new BreathingTest();
        s.pressure=0;s.swim(180);
        assert s.air.isEmpty() && s.beats.isEmpty();
        s.pressure=.5f;s.swim(1);
        assert s.air.size()==1 && s.air.get(0).type==HOLD;
        s.rig=true;s.swim(79);
        assert s.air.size()==1 : "equipping must share the existing clock";
        s.swim(1);
        assert s.air.get(1).type==REGULATOR && s.air.get(1).tick==260;
        s.rig=false;s.swim(67);
        assert s.air.get(2).type==HOLD;
        s.pressure=0;s.swim(60);
        assert s.air.size()==3;
        s.pressure=.5f;s.waterBreathing=true;s.swim(1);
        assert s.air.get(3).type==REGULATOR;
        s.clock.reset();s.waterBreathing=false;s.swim(1);
        assert s.air.get(4).type==HOLD;
        s.rig=true;s.pressure=0;s.clock.reset();s.swim(73);
        assert s.air.get(5).type==REGULATOR && s.air.get(6).tick-s.air.get(5).tick==72;
    }
    private static void controls(){
        var s=new BreathingTest();
        s.o.mode=2;s.swim(1);
        assert s.air.get(0).type==REGULATOR;
        s.clock.reset();s.rig=true;s.o.mode=1;s.panic=1;s.o.heartbeat=false;s.swim(81);
        assert s.air.size()==4 && s.air.get(1).type==HOLD && s.beats.isEmpty();
        s.o.breath=false;s.o.heartbeat=true;s.swim(121);
        assert s.air.size()==4 && s.beats.size()==11;
        s.o.enabled=false;s.swim(90);
        assert s.air.size()==4 && s.beats.size()==11;
        s.o.enabled=true;s.o.breath=true;s.supply=0;s.swim(60);
        assert s.air.size()==4 && s.beats.size()>11 : "empty supply stops breathing, not pulse";
        s.supply=.5f;s.swim(1);
        assert s.air.size()==5 : "resupply should restore breathing";
        var quiet=new BreathingTest();var loud=new BreathingTest();
        quiet.o.volume=.25f;loud.o.volume=1;
        quiet.swim(1);loud.swim(1);
        assert quiet.air.get(0).volume*4==loud.air.get(0).volume;
    }
    private static void urgency(){
        var calm=new BreathingTest();calm.swim(300);
        assert calm.air.size()==4 && calm.beats.isEmpty();
        var silty=new BreathingTest();silty.dust=.8f;
        var quick=new BreathingTest();quick.pace=.18f;
        var confined=new BreathingTest();confined.pressure=1;
        var low=new BreathingTest();low.supply=.08f;
        var urgent=new BreathingTest();urgent.panic=1;
        for(var s:List.of(silty,quick,confined,low,urgent)){
            s.swim(300);
            assert s.air.get(1).tick<calm.air.get(1).tick && !s.beats.isEmpty();
            assert s.air.get(0).pitch>calm.air.get(0).pitch && s.air.get(0).volume>calm.air.get(0).volume;
        }
        assert urgent.air.get(1).tick==40 && urgent.beats.get(1).tick==12;
        assert urgent.beats.size()>confined.beats.size();
    }
    public static void main(String[] args){
        transitions();controls();urgency();
        System.out.println("Breathing passed. Shared clock, open water, rig, supply, mode, volume and urgency.");
    }
}
