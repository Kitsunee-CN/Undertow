package dev.undertow.ambient;

import java.nio.file.Files;
import java.nio.file.Path;

/** Integration of the shared client, brief local fog, and equipment gating. */
public final class AmbientStateTest {
    private static final CaveWater.World water=new CaveWater.World(){
        public boolean wet(int x,int y,int z){return x==0 && y==0;}
        public Sediment surface(int x,int y,int z){return wet(x,y,z)?null:Sediment.CLAY;}
        public int sky(int x,int y,int z){return 0;}
        public int seaLevel(){return 63;}
    };
    public static void main(String[] args) throws Exception{
        Path dir=Files.createTempDirectory("undertow-client");
        try{
            var state=new AmbientState(dir);
            var body=new CaveWater.Body(.5,.1,.5,.7,.5);
            int[] sounds={0};
            Breathing.Audio audio=(i,p,v)->{if(i!=1)sounds[0]++;};
            state.options.colors=false;
            for(int t=0;t<30;t++){
                body=new CaveWater.Body(.5,.1,.5+t*.16,.7,.5);
                state.tick(water,body,true,false,false,1,0,0,audio);
            }
            assert state.water.dust>.5f && state.particles()==9;
            float d=state.limit(96);
            assert d>1 && d<6 && state.limit(.75f)==.75f;
            var drawn=new java.util.ArrayList<Integer>();
            AmbientState.Fill fill=(x,y,w,h,color)->drawn.add(color);
            state.overlay(320,240,fill);
            assert drawn.size()==1+(int)Math.ceil(84*state.water.dust);
            assert (drawn.get(0)&0xffffff)==0x514937 && drawn.get(1)==0x40ded1a4;
            drawn.clear();
            state.options.compatibility=true;
            state.overlay(320,240,fill);
            assert state.limit(96)==96 && drawn.isEmpty() && state.particles()==9;
            state.options.compatibility=false;
            state.tick(water,body,true,true,false,1,0,.96f,audio);
            state.overlay(320,240,fill);
            assert state.limit(96)==96 && drawn.isEmpty() && state.particles()==0;
            assert sounds[0]==1;
            state.tick(water,body,false,false,false,1,0,0,audio);
            assert state.limit(96)==96 && state.water.dust==0;
            state.options.turbidity=0;
            assert state.save(state.options);
            assert new AmbientState(dir).options.turbidity==0;
            state.clear();
            assert state.limit(96)==96;
            var file=dir.resolve("undertow-materials.properties");
            Files.writeString(file,"# fixture\nmod:block = clay\nminecraft:ice=NONE\n");
            assert Sediment.identify("mod:block",false,false,false,Sediment.overrides(file))==Sediment.CLAY;
        }finally{
            Files.deleteIfExists(dir.resolve("undertow-ambient.properties"));
            Files.deleteIfExists(dir.resolve("undertow-materials.properties"));
            Files.delete(dir);
        }
        System.out.println("Client passed: gear bypass, classic motes, surfacing, settings and materials.");
    }
}
