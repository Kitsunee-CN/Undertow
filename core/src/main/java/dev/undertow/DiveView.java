package dev.undertow;

import dev.undertow.Guideline.Point;
import java.util.function.IntConsumer;

/** Shared state of the local player's camera. Updated only on the client thread. */
public abstract class DiveView {
    // The two render mixins read these through DiveClient.
    public static boolean diving;
    public static float mud,range=14,beam;
    static float anxiety;
    static boolean gripping;
    static int clock;
    private static int received,motion;
    static int shake;

    @FunctionalInterface interface Audio {
        void play(int id,float pitch,float volume);
    }
    @FunctionalInterface interface Lines {
        void segment(Point from,Point to,int r,int g,int b,int alpha);
    }

    static void resetView() {
        diving=gripping=false;
        mud=beam=anxiety=0;
        range=14;
        motion=shake=0;
    }
    static DiveFrame receiveFrame(byte[] data,Audio audio) {
        DiveFrame f=DiveFrame.read(data);
        if(f==null) {resetView();return null;}
        received=clock;
        if((f.sfx&1)!=0)audio.play(2,1,.74f);
        if((f.sfx&2)!=0)audio.play(3,1,.7f);
        if((f.sfx&4)!=0)audio.play(4,1,.58f);
        if((f.sfx&16)!=0){
            audio.play(5,.72f,.72f);
            audio.play(2,.73f,.64f);
            shake=8;
        }
        return f;
    }
    static DiveFrame beginTick(DiveFrame f,boolean hasPlayer,boolean immersed) {
        clock++;
        if(shake>0)shake--;
        if(!hasPlayer || clock-received>80) {resetView();return null;}
        diving=f!=null && f.wet && immersed;
        return f;
    }
    static void effects(DiveFrame f,boolean grab,IntConsumer send) {
        if(!diving || f==null) {gripping=false;anxiety=beam=mud=0;range=14;return;}
        if(grab) {if(!gripping || clock%5==0)send.accept(3);gripping=true;}
        else if(gripping) {send.accept(4);gripping=false;}
        mud+=(f.dust-mud)*.32f;anxiety+=(f.panic-anxiety)*.23f;
        range+=(f.sight-range)*.35f;beam+=(f.power-beam)*.28f;
        // Continuous audio is owned by the same Breathing clock with or without a rig.
    }
    static boolean restricted(DiveFrame f){
        return diving && f!=null && f.snagged && clock-received<=10;
    }
    static void movement(DiveFrame f,boolean forward,boolean back,IntConsumer send) {
        if(!restricted(f)){motion=0;return;}
        int next=forward?5:back?6:7;
        if(next!=motion || clock%3==0)send.accept(next);
        motion=next;
    }
    /** No velocity buildup while pushing forward. A slow retreat still works with a rotated camera. */
    static Point restrain(DiveFrame f,double x,double y,double z){
        double dot=x*f.snagX+z*f.snagZ;
        double retreat=Math.max(-.019,Math.min(0,dot));
        return new Point(retreat*f.snagX,y,retreat*f.snagZ);
    }
    static float blackoutTicks(DiveFrame f,float partialTick) {
        if(f==null || !f.wet || f.breathless<0 || f.gas>0)return -1;
        // Interpolate only as far as the next expected server snapshot.
        return f.breathless+Math.max(0f,Math.min(3f,clock-received+partialTick));
    }

    private static Point relative(Point p,double x,double y,double z) {
        return new Point(p.x()-x,p.y()-y-.145,p.z()-z);
    }
    private static double length(Point p) {
        return Math.sqrt(p.x()*p.x()+p.y()*p.y()+p.z()*p.z());
    }
    private static Point unit(double x,double y,double z) {
        double length=Math.sqrt(x*x+y*y+z*z);
        return length<1e-4 ? new Point(0,0,0) : new Point(x/length,y/length,z/length);
    }
    private static Point move(Point a,Point dir,double by) {
        return new Point(a.x()+by*dir.x(),a.y()+by*dir.y(),a.z()+by*dir.z());
    }
    /** Draw only consecutive visible line segments. Arrowheads point towards the previous anchor. */
    static void trace(DiveFrame f,double x,double y,double z,Lines lines) {
        if(!diving || f==null || f.path.length<2)return;
        Point b=relative(f.path[0],x,y,z);
        for(int i=1;i<f.path.length;i++) {
            Point a=b;
            b=relative(f.path[i],x,y,z);
            if(f.index[i]!=f.index[i-1]+1)continue;
            double distance=Math.min(length(a),length(b));
            if(distance>range)continue;
            int alpha=(int)(250*Math.min(1,(range-distance)/Math.max(.6f,range*.36f)));
            lines.segment(a,b,255,196,58,alpha);
            if(f.index[i]%5==0) {
                double dx=b.x()-a.x(),dy=b.y()-a.y(),dz=b.z()-a.z();
                Point mid=new Point(a.x()+dx*.5,a.y()+dy*.5,a.z()+dz*.5);
                Point dir=unit(dx,dy,dz);
                Point wing=unit(-dir.z(),0,dir.x());
                if(wing.x()==0 && wing.z()==0)wing=new Point(1,0,0);
                Point tip=move(mid,dir,-.16),tail=move(mid,dir,.075);
                lines.segment(tip,move(tail,wing,.095),180,255,246,alpha);
                lines.segment(tip,move(tail,wing,-.095),180,255,246,alpha);
            }
        }
    }
}
