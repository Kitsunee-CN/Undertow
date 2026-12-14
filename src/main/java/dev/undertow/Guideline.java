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

    private static final int MAX_NODES=280;
    private static final double SPACING=.67;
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

    private boolean returning(Point eye) {
        if(size()<2 || motion.isEmpty()) return false;
        Point end=tail(), prev=get(size()-2);
        if(eye.squaredDistanceTo(end)>1.8*1.8 || eye.squaredDistanceTo(prev)>1.8*1.8) return false;
        double length=end.distanceTo(prev);
        double progress=along(eye,end,prev,length);
        if(progress<length*.52 || progress>length+.75) return false;
        // Reverse travel needs sustained displacement, not a wobble or a transverse crossing.
        for(Point old:motion) {
            double step=along(old,end,prev,length);
            if(step>length*.45 || old.squaredDistanceTo(end)>1.85*1.85) continue;
            double gain=progress-step;
            if(gain<.22 || gain<old.distanceTo(eye)*.58) continue;
            return clear.test(eye,end) && clear.test(eye,prev) && clear.test(end,prev);
        }
        return false;
    }

    void tick(Dive d, Point eye) {
        if(nodes.isEmpty()) nodes.add(eye);
        if(d.goal) d.laying=false;
        if(winding>0) winding--;
        Point last=motion.peekLast();
        if(last!=null && last.squaredDistanceTo(eye)>1.4*1.4) {
            interrupt(d);
            last=null;
        }
        if(returning(eye)) {
            Point segment=nodes.remove(size()-1);
            used=size()==1 ? 0 : Math.max(0,used-segment.distanceTo(tail()));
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
