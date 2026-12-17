package dev.undertow;

import dev.undertow.Guideline.Point;
import java.util.function.IntSupplier;

/** One risk roll per continuous low passage, based on actual travel through it. */
final class Snag {
    record Sample(int widthX,int widthZ,boolean sprinting) {
        static final Sample OPEN=new Sample(0,0,false);
        static final Sample EXEMPT=new Sample(-1,-1,false);
    }

    /** Collect world-space collision boxes on a vertical line and two horizontal axes. */
    static final class Section {
        interface Scan {
            void collect(Section out,double x0,double y0,double z0,double x1,double y1,double z1);
        }
        private final double x,z,bottom,top;
        private double floor=Double.NEGATIVE_INFINITY,ceiling=Double.POSITIVE_INFINITY;
        private double west=Double.NEGATIVE_INFINITY,east=Double.POSITIVE_INFINITY;
        private double north=Double.NEGATIVE_INFINITY,south=Double.POSITIVE_INFINITY;

        private Section(double x,double z,double bottom,double top) {
            this.x=x;this.z=z;this.bottom=bottom;this.top=top;
        }

        static Sample measure(double x,double z,double bottom,double top,boolean sprinting,Scan scan) {
            Section s=new Section(x,z,bottom,top);
            // A floating overhang, a low ledge or a room with 1.5 blocks of clearance is safe.
            scan.collect(s,x-.01,bottom-.55,z-.01,x+.01,top+.55,z+.01);
            if(s.ceiling-s.floor>1.10)return Sample.OPEN;
            scan.collect(s,x-2.25,bottom+.01,z-.01,x+2.25,top-.01,z+.01);
            scan.collect(s,x-.01,bottom+.01,z-2.25,x+.01,top-.01,z+2.25);
            return new Sample(width(s.east-s.west),width(s.south-s.north),sprinting);
        }
        private static int width(double span) {return span<1.5?1:span<2.5?2:3;}

        void box(double x0,double y0,double z0,double x1,double y1,double z1) {
            boolean acrossX=x0<=x && x1>=x, acrossZ=z0<=z && z1>=z;
            if(acrossX && acrossZ) {
                if(y1<=bottom+.001)floor=Math.max(floor,y1);
                if(y0>=top-.001)ceiling=Math.min(ceiling,y0);
            }
            if(y1<=bottom+.01 || y0>=top-.01)return;
            if(acrossZ) {
                if(x1<=x)west=Math.max(west,x1);
                if(x0>=x)east=Math.min(east,x0);
            }
            if(acrossX) {
                if(z1<=z)north=Math.max(north,z1);
                if(z0>=z)south=Math.min(south,z0);
            }
        }
    }

    private static final int ESCAPE_TICKS=20, IMMUNITY=300;
    private static final double ENTRY=.48, FAST=.13;
    private Point last,entry,exit,anchor;
    private double dx,dz;
    private int cooldown,elapsed,reverse,openTicks;
    private boolean checked,active,started,released,struggling;

    boolean active(){return active;}
    boolean started(){return started;}
    boolean released(){return released;}
    boolean struggling(){return struggling;}
    float progress(){
        if(!active || reverse==0)return 0;
        return Math.min(reverse/(float)ESCAPE_TICKS,(float)Math.max(0,retreat(last)/.10));
    }
    private double retreat(Point p){return (anchor.x()-p.x())*dx+(anchor.z()-p.z())*dz;}
    Point anchor(){return anchor;}
    double dx(){return dx;}
    double dz(){return dz;}

    void reset() {
        last=entry=exit=anchor=null;
        dx=dz=0;
        elapsed=reverse=openTicks=cooldown=0;
        checked=active=started=released=struggling=false;
    }
    private void free() {
        released=true;active=false;
        cooldown=IMMUNITY;
        reverse=elapsed=0;
    }

    /** Tenths of a percent keep the 7.5% sprint risk exact at default settings. */
    static int odds(int width,int basePercent,boolean fastSprint) {
        int risk=Math.max(0,Math.min(100,basePercent))*(width==1?20:width==2?10:4);
        return Math.min(1000,fastSprint?risk*3/2:risk);
    }

    void tick(Point eye,Sample sample,boolean forward,boolean back,int basePercent,int maxSeconds,IntSupplier random) {
        if(basePercent<=0 || sample.widthX<0 || (last!=null && last.squaredDistanceTo(eye)>1.4*1.4)) {
            reset();return;
        }
        started=released=struggling=false;
        if(cooldown>0)cooldown--;
        Point prev=last;
        last=eye;
        if(sample.widthX==0) {
            if(active)free();
            entry=null;
            // A momentary opening between irregular ceiling shapes must not reroll the passage.
            if(exit==null)exit=eye;
            if(++openTicks>=6 || exit.squaredDistanceTo(eye)>=.45*.45)checked=false;
            return;
        }
        exit=null;openTicks=0;
        if(active) {
            elapsed++;
            double change=(prev.x()-eye.x())*dx+(prev.z()-eye.z())*dz;
            if(back && !forward && change>=-.018)reverse=Math.min(ESCAPE_TICKS,reverse+1);
            else reverse=0;
            if((reverse>=ESCAPE_TICKS && retreat(eye)>=.10) || elapsed>=20*Math.max(1,maxSeconds))free();
            else struggling=forward && elapsed%8==0;
            return;
        }
        if(checked)return;
        if(entry==null){entry=eye;return;}
        double x=eye.x()-entry.x(), z=eye.z()-entry.z(), distance=Math.hypot(x,z);
        if(distance<ENTRY)return;
        checked=true;
        if(cooldown>0)return;
        int width=Math.abs(x)>Math.abs(z)?sample.widthZ:sample.widthX;
        boolean fast=sample.sprinting && Math.hypot(eye.x()-prev.x(),eye.z()-prev.z())>=FAST;
        if(Math.floorMod(random.getAsInt(),1000)>=odds(width,basePercent,fast))return;
        dx=x/distance;dz=z/distance;
        anchor=eye;
        active=started=true;
        elapsed=reverse=0;
    }
}
