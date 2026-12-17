package dev.undertow;

import static dev.undertow.DiveRules.Key.*;

public final class RulesTest {
    private static void swim(Dive d,int count,float roof){
        for(int i=0;i<count;i++)d.step(.1f,10,roof,.3f,0,true,false);
    }
    public static void main(String[] args){
        var r=new DiveRules();
        String before=r.token();
        assert r.isDefault() && r.presetName().equals("standard");
        for(var p:DiveRules.Preset.values()){
            var edit=new DiveRules();
            edit.preset(p);
            assert edit.presetName().equals(p.name());
            for(boolean acl:new boolean[]{true,false}){
                byte[] bytes=edit.screen(acl);
                assert DiveRules.readScreen(bytes).token().equals(edit.token());
                assert DiveFrame.read(bytes)==null;
                bytes[2]=-1;
                assert DiveRules.readScreen(bytes)==null;
            }
        }
        assert !r.apply(before,"0_1_1_1_5_99_0_1_24_1") && before.equals(r.token());
        assert !r.apply(before,"0_1_1_1_5_3_0_1_24_x") && before.equals(r.token());
        var other=new DiveRules();
        other.set(reelRadius,32);
        assert r.apply(before,other.token()) && r.radius()==3.2;
        assert !r.apply(before,before) && !r.isDefault();
        r.load(k->-1);
        assert r.isDefault();
        for(int chance:new int[]{0,1,30,60,100}){
            r.set(lampFailure,chance);
            int faults=0;
            for(int i=0;i<100;i++){
                Dive d=new Dive(i,r);
                swim(d,799,1);assert d.warning==0;
                swim(d,67,1);
                if(d.broken)faults++;
            }
            assert faults==chance;
        }
        Dive max=new Dive(180099,r);
        swim(max,2599,1);assert max.warning==0;
        swim(max,1,1);assert max.warning==65;
        Dive resumed=new Dive(0,r);
        resumed.restoreLamp(max.lampSeed,max.lampTicks,max.warning);
        swim(resumed,65,1);assert resumed.broken;
        Dive open=new Dive(0,r);swim(open,2200,0);assert !open.broken;
        r.set(lampFailure,0);
        swim(open,810,1);assert !open.broken && open.battery==0 && open.lamp==0;
        Dive torch=new Dive(0,r);
        torch.handSeconds=120;
        swim(torch,200,1);
        assert !torch.handBeam && torch.light==1;
        torch.switchLight();swim(torch,200,1);
        float backup=torch.visibility;
        assert !torch.handBeam && Math.abs(torch.light-.59)<.001;
        torch.broken=true;torch.switchLight();swim(torch,200,1);
        assert torch.lamp==0 && torch.handBeam && torch.visibility<backup;
        assert Math.abs(torch.visibility-8.595)<.01;
        r.set(backupLamp,0);
        torch.switchLight();assert torch.lamp==0 && !torch.hasBackup();
        torch.handSeconds=0;swim(torch,200,1);assert torch.visibility<2.5;
        System.out.println("World settings, stale edits, exact per-dive odds, persisted fault, battery and fallback passed.");
    }
}
