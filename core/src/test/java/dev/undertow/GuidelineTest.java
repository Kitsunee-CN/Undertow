package dev.undertow;

import dev.undertow.Guideline.Point;

/** Standalone Java 17 checks for reel geometry and line accounting. */
public final class GuidelineTest {
    private static void check(boolean ok, String what) {if(!ok) throw new AssertionError(what);}
    private final Dive d=new Dive(1);
    private boolean wall;
    private Point blocked;
    private boolean autoReel=true,catchUp=true,grip;
    private double radius=2.4;
    private final Guideline line=new Guideline((a,b)->!wall && !a.equals(blocked) && !b.equals(blocked));
    private Point eye;
    private void tick(Point p) {
        line.tick(d,p,autoReel,radius,catchUp,grip);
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
    private void radius() {
        straight(14);
        d.laying=false;
        radius=1.8;
        move(14,2.36,0,24);
        move(13.6,2.36,0,4);
        check(d.lineUsed==14,"Custom entry radius");
        radius=2.4;
        move(14,2.36,0,4);
        move(13.6,2.36,0,4);
        check(d.retrieving,"Capture a segment even with one endpoint beyond reach");
        move(13.2,2.72,0,5);
        move(8,2.72,0,52);
        check(d.lineUsed<8.4,"Extra tolerance after winding begins");
        for(int i=0;i<25;i++)tick(eye);
        float before=d.lineUsed;
        move(7,2.72,0,10);
        check(d.lineUsed==before,"Re-entry needs normal radius");
        move(7,2.25,0,5);
        move(0,2.25,0,70);
        empty("Resume after drift");
    }
    private void catchUp(boolean manual) {
        straight(14);
        d.laying=false;
        autoReel=!manual;
        catchUp=false;
        tick(new Point(12.5,0,0));
        move(12,0,0,5);
        check(d.lineUsed==14,"Disabled recovery and no teleport refunds");
        catchUp=!manual;
        grip=manual;
        for(int i=0;i<30;i++)tick(eye);
        check(d.lineUsed==14,"No stationary refunds");
        blocked=line.get(line.size()-2);
        move(11.5,0,0,5);
        check(d.lineUsed==14,"Hidden intermediate anchor");
        blocked=null;
        move(11,0,0,5);
        check(d.retrieving && d.lineUsed<11.5,"Recover missed anchors near the tail");
        grip=false;
        float before=d.lineUsed;
        move(10.2,0,0,8);
        check((before==d.lineUsed)==manual,"H is required while automatic winding is disabled");
        grip=manual;
        move(0,0,0,102);
        empty("Recover full length from missed anchors");
    }
    private void hairpin() {
        straight(14);
        move(14,0,1.4,14);
        move(7,0,1.4,70);
        check(d.lineUsed>22 && d.laying,"Do not wind while placing a parallel return leg");
        d.laying=false;
        float before=d.lineUsed;
        move(7,0,0,14);
        move(10,0,0,30);
        check(before==d.lineUsed,"Do not wind another run at a junction");
        move(7,0,1.4,35);
        move(14,0,1.4,70);
        move(14,0,0,14);
        move(0,0,0,140);
        empty("Two parallel branches");
    }
    private void drift() {
        straight(14);
        d.laying=false;
        move(13.5,0,1,5);
        check(d.retrieving,"Accept 45 percent return component");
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
        new GuidelineTest().radius();
        new GuidelineTest().catchUp(false);
        new GuidelineTest().catchUp(true);
        new GuidelineTest().hairpin();
        new GuidelineTest().drift();
        System.out.println("All guideline checks passed.");
    }
}
