package dev.undertow.ambient;

import static java.lang.Math.*;

/** A 20 Hz spatial survey in world coordinates. Motion of the camera alone cannot disturb a wall. */
public final class CaveWater {
    public interface World {
        boolean wet(int x,int y,int z);
        /** null indicates a passable cell. NONE is a solid, non-dusty surface. */
        Sediment surface(int x,int y,int z);
        int sky(int x,int y,int z);
        int seaLevel();
    }
    public record Body(double x,double feet,double z,double top,double eye) {}
    private int clock;
    private float kick;
    private boolean splash;
    private Body previous;
    private int sheltered;
    private float target,pace;
    public float pressure,dust;
    public int tint=0xab9269;
    private static final int[] X={0,0,1,-1,0,0},Y={-1,1,0,0,0,0},Z={0,0,0,0,1,-1};

    public static float sat(double d){return (float)min(1,max(0,d));}
    private static int cell(double d){return (int)floor(d);}
    public float pace(){return pace;}
    public int time(){return clock;}
    public boolean splash(){return splash;}
    public void stopSilt(){kick=dust=0;splash=false;}
    public void clear(){clock=0;dry();}
    private void dry(){stopSilt();target=pressure=pace=0;previous=null;sheltered=0;}
    private void survey(World w,Body p,boolean enhance){
        int x=cell(p.x),y=cell(p.eye),z=cell(p.z);
        int roof=0;
        for(int i=1;i<=24;i++){
            Sediment s=w.surface(x,y+i,z);
            if(s!=null){roof=i;break;}
        }
        if(roof==0){target=0;return;}
        int close=0,enclosed=0;
        for(int i=2;i<6;i++)for(int j=1;j<=6;j++){
            if(w.surface(x+X[i]*j,y,z+Z[i]*j)!=null){
                if(j<=2)close++;
                enclosed++;
                break;
            }
        }
        double shade=1-sat(w.sky(x,y,z)/15.0);
        double depth=sat((w.seaLevel()-p.eye)/20);
        // Broad, shallow bridges, ice sheets and leaves should not sound like a cave.
        if(enclosed<2 && (shade<.75 || w.surface(x,y+roof,z)==Sediment.NONE)){target=0;return;}
        double tight=sat((roof<=2?.48:0)+close*.26);
        target=sat(.30*(roof<=10?1:.66)+.30*(enhance?tight:0)+.2*shade+.15*enclosed/4+.05*depth);
    }

    // A single kick at the swimmer, even in a one-block-high passage with six soft faces.
    private void stir(World w,Body p,AmbientOptions o,double vx,double vy,double vz){
        double speed=sqrt(vx*vx+vy*vy+vz*vz);
        if(speed<.013 || pace<.018)return;
        float sum=0,peak=0;
        int color=0xb59c74;
        for(int i=0;i<(o.walls?6:1);i++){
            int dx=X[i],dy=Y[i],dz=Z[i];
            double alignment=(dx*vx+dy*vy+dz*vz)/max(.001,speed);
            double reach=i==0?1.5:i==1?.80:.8+max(0,-alignment)*.4-max(0,alignment)*.2;
            double height=i==0?p.feet+.03:i==1?p.top-.03:(p.feet+p.top)*.5;
            int x=cell(p.x),y=cell(height),z=cell(p.z);
            if(!w.wet(x,y,z))continue;
            for(int j=1;j<=3;j++){
                int sx=x+dx*j,sy=y+dy*j,sz=z+dz*j;
                if(w.wet(sx,sy,sz))continue;
                Sediment material=w.surface(sx,sy,sz);
                if(material==null || material==Sediment.NONE)break;
                double distance=i==0?p.feet-sy-1:i==1?sy-p.top:
                    dx!=0?abs(sx+.5-p.x)-.8:abs(sz+.5-p.z)-.8;
                if(distance>=reach)break;
                float power=material.weight*sat(1-distance/reach)*(i==0?1:.82f);
                if(power>peak){peak=power;color=material.rgb;}
                sum+=power;
                break;
            }
        }
        if(peak<=0)return;
        float force=sat((pace-.012)*5.8)*min(1.1f,peak+.19f*(sum-peak));
        float strength=force*o.turbidity*(.65f+.52f*pressure);
        if(strength<.005f)return;
        kick=sat(kick+strength*.83f);
        tint=o.colors?color:0xb59c74;
        splash=true;
    }

    /** No stored cloud positions. Only the last movement and the current optical response survive a tick. */
    public void tick(World w,Body p,boolean immersed,boolean rig,AmbientOptions o){
        if(!o.enabled || !immersed){clear();return;}
        double vx=0,vy=0,vz=0;
        if(previous!=null){
            vx=p.x-previous.x;vy=p.feet-previous.feet;vz=p.z-previous.z;
            if(vx*vx+vy*vy+vz*vz>1.96){clear();vx=vy=vz=0;}
        }
        clock++;
        if(previous==null || clock%4==0)survey(w,p,o.narrow);
        previous=p;
        pace=.42f*pace+.58f*sat(sqrt(vx*vx+vy*vy+vz*vz));
        if(target>0)sheltered=min(8,sheltered+1);else sheltered=0;
        pressure+=((sheltered>=6?target:0)-pressure)*.13f;
        // Equipped divers use only the original server plume, visibility and mask.
        if(rig || !o.silt || o.turbidity<=0){stopSilt();return;}
        splash=false;
        kick*=.92f;
        if(target>0 && sheltered>=6 && clock%6==0)stir(w,p,o,vx,vy,vz);
        dust+=(kick-dust)*(kick>dust?.19f:.053f);
        if(dust<.001f && kick<.001f)stopSilt();
    }
}
