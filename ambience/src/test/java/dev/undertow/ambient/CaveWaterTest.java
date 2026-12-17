package dev.undertow.ambient;

import java.util.Properties;
import static dev.undertow.ambient.Sediment.*;

/** Check that brief silt bursts only run when the original equipment HUD is absent. */
public final class CaveWaterTest {
    private static final class Tank implements CaveWater.World {
        Sediment bottom=NONE,ceiling=NONE,left=NONE,right=NONE,front,back;
        int sky;
        public Sediment surface(int x,int y,int z){
            if(y<0)return bottom;
            if(y>0)return ceiling;
            if(x<0)return left;
            if(x>0)return right;
            if(z>0)return front;
            if(z<0)return back;
            return null;
        }
        public boolean wet(int x,int y,int z){return surface(x,y,z)==null;}
        public int sky(int x,int y,int z){return sky;}
        public int seaLevel(){return 20;}
    }
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static CaveWater.Body at(double z){return new CaveWater.Body(.5,.20,z,.80,.60);}
    private static CaveWater swim(Tank t,AmbientOptions o,double speed,int ticks,boolean gear){
        CaveWater sim=new CaveWater();
        for(int i=0;i<ticks;i++)sim.tick(t,at(.5+i*speed),true,gear,o);
        return sim;
    }
    private static void surfaces(){
        var opts=new AmbientOptions();
        for(int i=0;i<6;i++){
            Tank t=new Tank();
            switch(i){
                case 0->t.bottom=CLAY;
                case 1->t.ceiling=CLAY;
                case 2->t.left=CLAY;
                case 3->t.right=CLAY;
                case 4->t.front=CLAY;
                case 5->t.back=CLAY;
            }
            CaveWater c=swim(t,opts,.035,6,false);
            check(c.dust>0 && c.tint==CLAY.rgb,"Missed surface "+i);
            if(i!=0){
                var disabled=opts.copy();
                disabled.walls=false;
                check(swim(t,disabled,.035,6,false).dust==0,"Walls switch ignored on face "+i);
            }
        }
        var mixed=new Tank();
        mixed.bottom=mixed.ceiling=mixed.left=mixed.right=CLAY;
        check(swim(mixed,opts,0,100,true).dust==0,"Stationary view changes stirred water");
        check(swim(mixed,opts,.012,100,false).dust==0,"Sub-threshold movement");
        var quick=swim(mixed,opts,.09,6,false);
        var slow=swim(mixed,opts,.04,6,false);
        check(quick.dust>slow.dust && slow.dust>0,"Pace");
        var plain=new Tank();
        plain.bottom=CLAY;
        var single=swim(plain,opts,.09,6,false);
        check(quick.dust<2*single.dust,"Density multiplied by wall count");
        check(swim(mixed,opts,.09,6,true).dust==0,"Equipment must only use the original visual effect");
        var o=opts.copy();
        o.colors=false;
        check(swim(plain,o,.09,6,false).tint!=CLAY.rgb,"Colour switch");
        o=opts.copy();o.narrow=false;
        check(swim(mixed,o,.09,60,false).pressure<swim(mixed,opts,.09,60,false).pressure,"Confined water");
        o=opts.copy();o.silt=false;
        check(swim(mixed,o,.09,60,false).dust==0,"Disabled silt");
        o=opts.copy();o.turbidity=0;
        check(swim(mixed,o,.09,60,false).dust==0,"Zero turbidity");
    }
    private static void scenarios(){
        var o=new AmbientOptions();
        var ocean=new Tank();
        ocean.bottom=MUD;
        ocean.ceiling=ocean.left=ocean.right=null;
        ocean.sky=15;
        var sea=swim(ocean,o,.17,160,false);
        check(sea.pressure==0 && sea.dust==0,"Open water");
        ocean.ceiling=NONE;
        check(swim(ocean,o,.17,160,false).dust==0,"Wide sheltered bridge");
        Tank glass=new Tank();
        var c=swim(glass,o,.12,60,true);
        check(c.dust==0,"Glass emitted sediment");
        var here=at(.5);
        Tank clay=new Tank();
        clay.bottom=CLAY;
        c=swim(clay,o,.17,36,false);
        check(c.dust>.4f && c.splash(),"Weak kick");
        for(int i=0;i<160;i++)c.tick(clay,at(.5+35*.17),true,false,o);
        check(c.dust<.001 && !c.splash(),"Idle swimming did not clear");
        c.tick(clay,here,true,false,o);
        check(c.dust==0,"Old trail still active");
        c=swim(clay,o,.17,36,false);
        c.tick(clay,at(.5+35*.17),true,true,o);
        check(c.dust==0 && !c.splash(),"Duplicate equipped silt");
        c.tick(clay,here,false,false,o);
        check(c.dust==0 && c.pressure==0,"Dry reset");
        o.enabled=false;
        c.tick(clay,here,true,false,o);
        check(c.dust==0 && c.pressure==0,"Disable failed");
    }
    private static void palette(){
        Properties custom=new Properties();
        String[] ids={"glass","mud","clay","soul_sand","sand","red_sand","gravel","grass_block","tuff","calcite","stone","deepslate"};
        Sediment[] expected={NONE,MUD,CLAY,SOUL,SAND,RED,GRAVEL,EARTH,TUFF,CHALK,STONE,SLATE};
        for(int i=0;i<ids.length;i++)
            check(Sediment.identify("minecraft:"+ids[i],false,false,false,custom)==expected[i],ids[i]);
        check(Sediment.identify("test:dunes",true,false,false,custom)==SAND,"Sand tag");
        check(Sediment.identify("test:peat",false,true,false,custom)==EARTH,"Dirt tag");
        check(Sediment.identify("test:rock",false,false,true,custom)==STONE,"Stone tag");
        custom.setProperty("test:rock","clay");
        check(Sediment.identify("test:rock",false,false,true,custom)==CLAY,"Material override");
        custom.setProperty("test:rock","invalid");
        check(Sediment.identify("test:rock",false,false,true,custom)==STONE,"Invalid override fallback");
    }
    public static void main(String[] args){
        surfaces();scenarios();palette();
        System.out.println("Cave water passed all six faces, pace, open water, equipment hand-off, no persistent trail and material overrides.");
    }
}
