package dev.undertow;
import java.util.*;
import dev.undertow.Guideline.Point;
import static dev.undertow.DiveView.*;
/** 1.3.0 reference trace. A fast pass over clay, a pause, leaving, and a slow return. */
public final class ClassicSiltTest extends DiveSession {
    private Point pos=new Point(.5,.55,.5);
    private int kicks;
    private DiveFrame frame;
    ClassicSiltTest(){super(false);reset();}
    int seed(){return 189;}
    boolean activeArea(){return true;}
    boolean findRig(){return true;}
    void save(){}
    Point eyes(){return pos;}
    boolean underwater(){return true;}
    boolean creative(){return false;}
    boolean clear(Point a,Point b){return true;}
    void survey(Point p){terrain(1,2,p.z()>=4 && p.z()<15);}
    void particles(Point p){kicks++;}
    boolean atExit(){return false;}
    boolean refillSite(){return false;}
    boolean atGoal(Point p){return false;}
    boolean returnToDeck(){return false;}
    double waterLevel(Point p){return 18;}
    double currentPhase(){return 0;}
    void push(double x,double z){}
    void protectAir(){}
    void drown(){throw new AssertionError();}
    void tell(String key,Object... args){}
    boolean connected(){return true;}
    void transmit(byte[] data){frame=receiveFrame(data,(id,p,v)->{});}
    class Screen extends DiveHud {
        Screen(){super(480,270);}
        int shade=0,bits=0;
        String txt(String k,Object...args){return k+Arrays.toString(args);}
        String key(Button b){return b.name();}
        int width(String s){return s.length()*6;}
        void label(int x,int y,String s,int c){}
        void fill(int x,int y,int x1,int y1,int c){
            if((c&0xffffff)==0x514937){assert x==0 && y==0 && x1==w && y1==h;shade=c>>>24;}
            if(c==0x40ded1a4){assert x1==x+1 && y1==y+1;bits++;}
        }
        void overlay(Layer l,float v){}
        double yaw(){return 0;}
        Point eye(){return pos;}
    }
    public static void main(String[] args){
        var trial=new ClassicSiltTest();
        double z=.5;
        int shaded=0;
        for(int t=1;t<=480;t++){
            if((t>30 && t<=90) || (t>150 && t<=190))z+=.20;
            if(t>330 && t<=430)z-=.08;
            trial.pos=new Point(.5,.55,z);
            if(!trial.tick())throw new AssertionError();
            var f=trial.frame=beginTick(trial.frame,true,true);
            effects(f,false,i->{});
            var hud=trial.new Screen();
            hud.display(f,.5f);
            if(hud.shade>0)shaded++;
            if(t==90){
                assert hud.shade==75 && hud.bits==83 && trial.kicks==7 : "Classic mask or particles suppressed";
                assert Math.abs(range-1.0947315)<.0001 : "Unexpected visibility";
            }
        }
        assert shaded==167 : "Classic silt visible for "+shaded+" ticks, expected 167";
        System.out.println("Classic 1.3.0 sediment, visibility and mask trace passed.");
    }
}
