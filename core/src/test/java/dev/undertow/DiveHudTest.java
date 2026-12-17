package dev.undertow;

import java.util.ArrayList;
import java.util.List;
import dev.undertow.Guideline.Point;
import static dev.undertow.DiveView.*;

/** Exercises the actual draw calls of the shared HUD without a Minecraft or graphics dependency. */
public final class DiveHudTest extends DiveHud {
    private int alpha;
    private final List<String> texts=new ArrayList<>();
    private final List<Layer> overlays=new ArrayList<>();

    private DiveHudTest() {super(320,240);}
    private static void check(boolean ok,String message) {if(!ok)throw new AssertionError(message);}

    @Override String txt(String key,Object... args) {return key+(args.length==0?"":" "+args[0]);}
    @Override String key(Button button) {return button.name();}
    @Override int width(String text) {return text.length()*6;}
    @Override void label(int x,int y,String text,int color) {
        check(x>=0 && y>=0 && x+width(text)<=w && y+9<=h,"Label outside viewport");
        texts.add(text);
    }
    @Override void fill(int x,int y,int x1,int y1,int color) {
        check(x>=0 && x1<=w && y>=0 && y1<=h && x<=x1 && y<=y1,"Invalid bounds");
        if(x==0 && y==0 && x1==w && y1==h)alpha=color>>>24;
    }
    @Override void overlay(Layer layer,float opacity) {overlays.add(layer);}
    @Override double yaw() {return 0;}
    @Override Point eye() {return new Point(2,0,0);}

    private void fade() {
        for(boolean hidden:new boolean[]{true,false}) for(int t=0;t<440;t++) {
            texts.clear();alpha=0;
            blackout(t,hidden);
            int sec=22-t/20;
            check(alpha==Math.min(255,t*255/400),"Incorrect alpha at "+t);
            check(texts.size()==(hidden?0:sec>2?2:1),"Incorrect label count at "+t);
            if(!hidden)check(texts.get(0).equals("countdown "+sec),"Incorrect countdown at "+t);
        }
    }

    private void viewpoint() {
        // A valid dive_v3 snapshot with no nearby nodes and all one-shot cues.
        byte[] snapshot=new byte[DiveFrame.HEADER];
        snapshot[0]=snapshot[1]=1;snapshot[59]=7;
        var sounds=new ArrayList<Integer>();
        Audio audio=(id,pitch,vol)->sounds.add(id);
        var actions=new ArrayList<Integer>();
        DiveFrame f=receiveFrame(snapshot,audio);
        check(f!=null && sounds.equals(List.of(2,3,4)),"One-shot audio");
        f.gas=.5f;f.light=1;f.panic=1;f.sight=14;f.power=1;
        f.breathless=-1;f.near=true;f.retrieving=true;f.used=24;
        f.held=true;f.exit=new Point(0,1,2);
        check(beginTick(f,true,true)==f && diving,"No active frame");
        effects(f,true,actions::add);
        check(sounds.equals(List.of(2,3,4)),"Duplicate ambient sound from equipment HUD");
        check(actions.equals(List.of(3)) && gripping,"Grab command");
        texts.clear();
        display(f,0);
        check(texts.containsAll(List.of("gas 50%","reel 140m","winding","toward  ahead  up")),"HUD "+texts);
        check(overlays.equals(List.of(Layer.CONE,Layer.MASK)),"Overlay order");
        effects(f,false,actions::add);
        check(actions.equals(List.of(3,4)) && !gripping,"Release command");
        f.index=new int[]{4,5,7,8,15,16};
        f.path=new Point[]{eye(),new Point(2,1,0),new Point(2,2,0),
            new Point(3,2,0),new Point(50,3,0),new Point(51,3,0)};
        var colors=new ArrayList<Integer>();
        trace(f,2,0,0,(start,end,r,g,b,a)->{
            check(a>0 && a<=250,"Visibility");
            if(r==180)check(start.y()<end.y(),"Vertical arrow should point home");
            colors.add(r);
        });
        check(colors.equals(List.of(255,180,180,255)),"Line gaps and range");
        f.gas=0;f.breathless=397;
        for(int i=0;i<6;i++)beginTick(f,true,true);
        check(blackoutTicks(f,.5f)==400,"Interpolation should stop after three ticks");
        f.gas=.1f;
        check(blackoutTicks(f,.5f)<0,"Refill must clear fade");
        for(int i=0;i<75;i++)f=beginTick(f,true,true);
        check(f==null && !diving && range==14 && beam==0,"Expired snapshot");
        check(receiveFrame(DiveFrame.reset(),audio)==null && !diving,"Reset packet");
    }

    public static void main(String[] args) {
        var test=new DiveHudTest();
        test.fade();
        test.viewpoint();
        System.out.println("HUD passed. Both visibility modes, all 440 ticks, grip, audio, direction, line gaps and expiry.");
    }
}
