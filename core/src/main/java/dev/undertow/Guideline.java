package dev.undertow;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.function.BiPredicate;

/** A finite reel. Navigation can touch any segment, but only the free end can wind back in. */
final class Guideline {
    record Point(double x, double y, double z) {
        double squaredDistanceTo(Point p) {
            double a=x-p.x, b=y-p.y, c=z-p.z;
            return a*a+b*b+c*c;
        }
        double distanceTo(Point p) { return Math.sqrt(squaredDistanceTo(p)); }
    }

    static final int MAX_NODES=280;
    private static final double SPACING=.67;
    private static final int LOOKBACK=5;
    private final ArrayList<Point> nodes=new ArrayList<>();
    private final ArrayDeque<Point> motion=new ArrayDeque<>();
    private final BiPredicate<Point,Point> clear;
    private double used;
    private int winding;

    Guideline(BiPredicate<Point,Point> clear) {this.clear=clear;}
    int size() {return nodes.size();}
    Point get(int i) {return nodes.get(i);}
    private Point tail() {return get(size()-1);}

    void interrupt(Dive d) {
        motion.clear();
        winding=0;
        d.retrieving=false;
    }

    boolean resume(Dive d, Point eye) {
        if(d.goal || nodes.isEmpty() || size()>=MAX_NODES || tail().distanceTo(eye)>=2.2 ||
            used+Math.max(SPACING,tail().distanceTo(eye))>Dive.REEL || !clear.test(eye,tail())) return false;
        interrupt(d);
        d.laying=true;
        return true;
    }

    private void append(Dive d, Point p) {
        double length=tail().distanceTo(p);
        if(used+length>Dive.REEL || size()>=MAX_NODES) {
            d.laying=false;
            return;
        }
        used+=length;
        nodes.add(p);
        // Do not interpret travel before the new anchor as a turn back.
        motion.clear();
    }

    /** Signed progress from the free end towards the preceding anchor, in blocks. */
    private static double along(Point p, Point end, Point prev, double length) {
        return ((p.x-end.x)*(prev.x-end.x)+(p.y-end.y)*(prev.y-end.y)+
            (p.z-end.z)*(prev.z-end.z))/length;
    }

    /** Distance to the finite segment, including the rounded ends. */
    private static double distanceSq(Point p,Point end,Point prev,double length,double progress) {
        if(progress<=0)return p.squaredDistanceTo(end);
        if(progress>=length)return p.squaredDistanceTo(prev);
        return Math.max(0,p.squaredDistanceTo(end)-progress*progress);
    }

    private boolean movingBack(Point eye,Point end,Point prev,double length,double progress,
                               double reachSq,boolean grip) {
        // Even a manual grab needs deliberate travel. Do not reuse old motion after stopping.
        if(progress<=along(motion.peekLast(),end,prev,length)+.0001)return false;
        for(Point old:motion) {
            double start=along(old,end,prev,length);
            double gain=progress-start;
            if(gain<(grip?.12:.22) || gain<old.distanceTo(eye)*(grip?.25:.4))continue;
            if(distanceSq(old,end,prev,length,start)<=reachSq)return true;
        }
        return false;
    }

    private boolean reachable(Point eye,int first,double dist) {
        // A nearer run through a junction must not pull the free end across the junction.
        double bound=Math.sqrt(dist)+2.6;
        for(int i=size()-1;i>0;i--) {
            if(Math.abs(i-first)<3)continue;
            Point a=get(i),b=get(i-1);
            if(eye.squaredDistanceTo(a)>bound*bound)continue;
            double len=a.distanceTo(b);
            if(distanceSq(eye,a,b,len,along(eye,a,b,len))+.01<dist && clear.test(eye,a))return false;
        }
        // All skipped anchors and the continuous path to the end must still be visible.
        if(!clear.test(eye,tail()))return false;
        for(int i=size()-1;i>=first;i--) {
            if(!clear.test(eye,get(i-1)) || !clear.test(get(i),get(i-1)))return false;
        }
        return true;
    }

    private int returning(Point eye,double radius,boolean catchUp,boolean grip) {
        if(size()<2 || motion.isEmpty())return 0;
        double reach=radius+(winding>0?.4:0), best=reach*reach;
        int last=size()-1, first=Math.max(1,last-((catchUp||grip)?LOOKBACK-1:0)),match=0;
        double span=0;
        for(int i=last;i>=first && span<LOOKBACK*SPACING;i--) {
            Point end=get(i),prev=get(i-1);
            double length=end.distanceTo(prev);
            span+=length;
            double progress=along(eye,end,prev,length);
            if(progress<length*.52 || progress>length+.75)continue;
            double sq=distanceSq(eye,end,prev,length,progress);
            if(sq>best || (match!=0 && sq>=best))continue;
            if(!movingBack(eye,end,prev,length,progress,reach*reach,grip))continue;
            best=sq;
            match=i;
        }
        return match!=0 && reachable(eye,match,best)?size()-match:0;
    }

    void tick(Dive d, Point eye) {
        tick(d,eye,true,2.4,true,false);
    }

    void tick(Dive d, Point eye,boolean autoReel,double radius,boolean catchUp,boolean grip) {
        if(nodes.isEmpty()) nodes.add(eye);
        if(d.goal) d.laying=false;
        if(winding>0) winding--;
        Point last=motion.peekLast();
        if(last!=null && last.squaredDistanceTo(eye)>1.4*1.4) {
            interrupt(d);
            last=null;
        }
        // While paying out, only the active segment can signal a reversal. A hairpin
        // can run parallel to older segments without being a return trip.
        if(!autoReel && !grip)interrupt(d);
        int count=returning(eye,radius,catchUp && !d.laying,grip);
        if(count>0) {
            for(int i=0;i<count;i++) {
                Point segment=nodes.remove(size()-1);
                used=size()==1 ? 0 : Math.max(0,used-segment.distanceTo(tail()));
            }
            d.laying=false;
            winding=20;
        } else if(d.laying) {
            Point end=tail();
            double dist=end.distanceTo(eye);
            if(dist>=SPACING) {
                if(dist>2.6) d.laying=false;
                else if(clear.test(eye,end)) append(d,eye);
                else if(last!=null && end.distanceTo(last)>.08 && clear.test(last,end) && clear.test(eye,last))
                    append(d,last);
                else if(dist>1.3) d.laying=false;
            }
        }
        if(motion.size()>=24) motion.removeFirst();
        motion.addLast(eye);
        d.lineUsed=(float)used;
        d.retrieving=winding>0;
    }
}
