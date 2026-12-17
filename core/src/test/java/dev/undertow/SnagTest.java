package dev.undertow;

import dev.undertow.Guideline.Point;
import dev.undertow.Snag.Sample;

public final class SnagTest {
    private static final Sample TUNNEL=new Sample(1,3,false);
    private static Point at(double z){return new Point(0,0,z);}
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static int noRoll(){throw new AssertionError("unexpected roll");}

    private static Sample shape(double floor,double ceiling,double width) {
        // Simulated collision boxes in world space, including a partial-height floor.
        double[][] shapes={
            {-6,floor-1,-6,6,floor,6},{-6,ceiling,-6,6,ceiling+1,6},
            {-1,0,-6,0,2,6},{width,0,-6,width+1,2,6}
        };
        return Snag.Section.measure(.40,0,.11,.71,false,(s,x0,y0,z0,x1,y1,z1)->{
            for(double[] b:shapes)
                if(x0<b[3] && y0<b[4] && z0<b[5] && x1>b[0] && y1>b[1] && z1>b[2])
                    s.box(b[0],b[1],b[2],b[3],b[4],b[5]);
        });
    }

    private static Snag enter(Sample tunnel,int roll,double step) {
        Snag s=new Snag();
        for(int i=0;i<=Math.ceil(.48/step);i++)
            s.tick(at(i*step),tunnel,true,false,5,5,()->roll);
        return s;
    }
    private static void odds() {
        check(shape(-5,1,1)==Sample.OPEN,"open floor");
        check(shape(0,5,1)==Sample.OPEN,"open ceiling");
        check(shape(-.50,1,1)==Sample.OPEN,"1.5 blocks");
        check(shape(0,2,1)==Sample.OPEN,"2 blocks");
        check(shape(0,1,1).equals(TUNNEL),"1 x 1 tunnel");
        check(Snag.odds(1,100,true)==1000,"percentage cap");
        for(int width=1;width<=3;width++) {
            int expected=width==1?100:width==2?50:20;
            Sample normal=shape(0,1,width), sprint=new Sample(width,3,true);
            check(normal.widthX()==width,"width");
            // Enumerate all rolls so fractional odds and slow swimming have deterministic coverage.
            int slow=0,usual=0,fast=0;
            for(int roll=0;roll<1000;roll++) {
                if(enter(sprint,roll,.03).started())slow++;
                if(enter(normal,roll,.18).started())usual++;
                if(enter(sprint,roll,.18).started())fast++;
            }
            check(slow==expected && usual==expected && fast==expected*3/2,"risk by speed");
        }
        Snag sideways=new Snag();
        for(int i=0;i<=5;i++)sideways.tick(new Point(.1*i,0,0),new Sample(3,1,false),true,false,5,5,()->99);
        check(sideways.active() && sideways.dx()==1 && sideways.dz()==0,"X travel checks Z width");
    }
    private static void pass() {
        Snag s=enter(TUNNEL,100,.1);
        check(!s.active(),"safe roll");
        for(int i=6;i<800;i++)s.tick(at(.1*i),i==40?Sample.OPEN:TUNNEL,true,false,5,5,SnagTest::noRoll);
        for(int i=0;i<6;i++)s.tick(at(80),Sample.OPEN,true,false,5,5,SnagTest::noRoll);
        for(int i=0;i<5;i++)s.tick(at(80+.1*i),TUNNEL,true,false,5,5,SnagTest::noRoll);
        s.tick(at(80.5),TUNNEL,true,false,5,5,()->0);
        check(s.started() && s.active(),"new passage");
        s.tick(at(80.4),Sample.OPEN,false,true,5,5,SnagTest::noRoll);
        check(s.released() && !s.active(),"backed clear");
        for(int i=0;i<10;i++)s.tick(at(80),Sample.OPEN,false,false,5,5,SnagTest::noRoll);
        for(int i=0;i<320;i++)s.tick(at(80-.1*i),TUNNEL,true,false,5,5,SnagTest::noRoll);
        for(int i=0;i<6;i++)s.tick(at(48),Sample.OPEN,false,false,5,5,SnagTest::noRoll);
        for(int i=0;i<=5;i++)s.tick(at(48-.1*i),TUNNEL,true,false,5,5,()->0);
        check(s.started() && s.dz()==-1,"post cooldown");
        s.tick(at(39),TUNNEL,true,false,5,5,SnagTest::noRoll);
        check(!s.active() && !s.released(),"teleport cancels");
    }
    private static void escape() {
        Snag s=enter(TUNNEL,0,.1);
        check(s.started() && s.active() && s.anchor().equals(at(.5)),"snag anchor");
        for(int t=1;t<=8;t++) {
            s.tick(at(.5),TUNNEL,true,false,5,5,SnagTest::noRoll);
            check(!s.started() && s.struggling()==(t==8),"struggle");
        }
        for(int t=1;t<=20;t++)s.tick(at(.5),TUNNEL,false,true,5,5,SnagTest::noRoll);
        check(s.active() && s.progress()==0,"no retreat");
        s.tick(at(.5),TUNNEL,true,true,5,5,SnagTest::noRoll);
        check(s.progress()==0,"still pushing");
        for(int t=1;t<=20;t++) {
            s.tick(at(.5-.01*t),TUNNEL,false,true,5,5,SnagTest::noRoll);
            if(t<20)check(s.progress()==t/20f,"escape progress");
            check(s.released()==(t==20) && s.active()==(t<20),"release pulse");
        }
        s.tick(at(.29),TUNNEL,false,true,5,5,SnagTest::noRoll);
        check(!s.released(),"release pulse lasts one tick");
        s=enter(TUNNEL,0,.1);
        for(int t=1;t<=100;t++) {
            s.tick(at(.5),TUNNEL,true,false,5,5,SnagTest::noRoll);
            check(s.released()==(t==100) && s.active()==(t<100),"five second timeout");
        }
        s=enter(TUNNEL,0,.1);
        s.tick(at(.5),Sample.EXEMPT,true,false,5,5,SnagTest::noRoll);
        check(!s.active() && !s.released(),"exempt");
        for(int i=0;i<50;i++)s.tick(at(.1*i),TUNNEL,true,false,0,5,SnagTest::noRoll);
    }
    public static void main(String[] args) {
        odds();pass();escape();
        System.out.println("Snag geometry, 9000 risk cases, one roll per passage, cooldown and escape passed.");
    }
}
