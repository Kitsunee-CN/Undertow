package dev.undertow;

import dev.undertow.Guideline.Point;

/** Standalone Java 17 checks for reel geometry and line accounting. */
public final class GuidelineTest {
    private static void check(boolean ok, String what) {if(!ok) throw new AssertionError(what);}
    private final Dive d=new Dive(1);
    private boolean wall;
    private final Guideline line=new Guideline((a,b)->!wall);
    private Point eye;
    private void tick(Point p) {
        line.tick(d,p);
        eye=p;
        double sum=0;
        for(int i=1;i<line.size();i++)sum+=line.get(i).distanceTo(line.get(i-1));
        check(Math.abs(d.lineUsed-sum)<.00002 && d.lineUsed<=Dive.REEL,"Refund must match remaining length");
        check(!d.retrieving || !d.laying,"Conflicting reel status");
    }
    private void move(double x,double y,double z,int ticks) {
        Point a=eye;
        for(int i=1;i<=ticks;i++) {
            double t=i/(double)ticks;
            tick(new Point(a.x()+(x-a.x())*t,a.y()+(y-a.y())*t,a.z()+(z-a.z())*t));
        }
    }
    private void straight(int meters) {
        tick(new Point(0,0,0));
        move(meters,0,0,meters*10);
    }
    private void empty(String scenario) {
        check(line.size()==1 && d.lineUsed==0,scenario+" left "+d.lineUsed+" metres");
    }
    private void turn(boolean paused,boolean goal) {
        straight(105);
        check(d.laying && d.lineUsed>104,"Normal payout");
        d.laying=!paused;
        d.goal=goal;
        move(0,0,0,1050);
        empty("Straight return");
        check(d.retrieving && !d.laying,"Automatic reversal");
        for(int i=0;i<22;i++)tick(eye);
        check(!d.retrieving,"Retrieval indicator times out");
        check(line.resume(d,eye)!=goal,"Goal keeps reel locked");
    }
    private void full() {
        straight(185);
        check(!d.laying && d.lineUsed>163,"Finite line");
        check(!line.resume(d,eye),"Cannot restart at a distance");
        move(155,0,0,135);
        check(d.retrieving && d.lineUsed<156 && d.lineUsed>154,"Recover after running out");
        check(line.resume(d,eye),"Recovered cord can be reused");
        move(158,0,0,30);
        check(d.laying && d.lineUsed>157,"Restart should allow laying");
        move(0,0,0,790);
        empty("Reused line");
    }
    private void crossing() {
        straight(12);
        d.laying=false;
        float original=d.lineUsed;
        for(int i=0;i<200;i++)tick(new Point(12+.05*Math.sin(i),.04*Math.cos(i),0));
        check(d.lineUsed==original,"Idle jitter");
        move(12,0,3,30);
        move(5,0,3,70);
        move(5,0,-3,60);
        move(11.5,0,-3,65);
        move(11.5,0,3,60);
        check(d.lineUsed==original,"Unrelated or perpendicular crossing");
        move(12,0,0,30);
        wall=true;
        check(!line.resume(d,eye),"Resume through a wall");
        move(9,0,0,30);
        check(d.lineUsed==original,"Retrieve through a wall");
        move(12,0,0,30);
        wall=false;
        move(0,.35,0,120);
        empty("Offset return");
    }
    private void spatial() {
        straight(13);
        move(13,-15,0,150);
        move(25,-21,24,270);
        move(25,-21,40,160);
        move(25,-21,24,80);
        move(13,-15,0,135);
        move(13,0,0,75);
        move(0,0,0,65);
        empty("Vertical and diagonal turns");
    }
    private void course() {
        double[][] route={{0,0,1},{0,-3,3},{0,-5,10},{4,-8,15},{7,-8,16},{11,-8,16},
            {13,-8,16},{19,-11,20},{23,-12,19},{24,-14,23},{22,-17,30},{21,-19,36},
            {16,-18,40},{9,-17,40},{4,-16,38},{1,-17,33},{-3,-21,33},{-9,-24,37},
            {-17,-23,39},{-21,-21,36}};
        tick(new Point(0,0,1));
        for(int i=1;i<route.length;i++) {
            var p=route[i];
            move(p[0],p[1],p[2],(int)Math.ceil(eye.distanceTo(new Point(p[0],p[1],p[2]))*10));
        }
        check(d.laying && d.lineUsed>100,"Route payout");
        d.goal=true;
        for(int i=route.length-2;i>=0;i--) {
            var p=route[i];
            move(p[0]+.28,p[1]+.21,p[2]-.23,(int)Math.ceil(eye.distanceTo(new Point(p[0],p[1],p[2]))*8));
        }
        move(0,0,1,8);
        empty("Demo course with drift");
    }
    public static void main(String[] args) {
        new GuidelineTest().turn(false,false);
        new GuidelineTest().turn(true,false);
        new GuidelineTest().turn(true,true);
        new GuidelineTest().full();
        new GuidelineTest().crossing();
        new GuidelineTest().spatial();
        new GuidelineTest().course();
        System.out.println("All guideline checks passed.");
    }
}
