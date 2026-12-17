package dev.undertow;

/** Pure 20 Hz rules. All scales are for play, not a decompression model. */
public final class Dive {
    public static final float CAPACITY = 224f, BACKUP = 116f, REEL = 164f;
    public static final int FADE_TICKS=20*20, BLACK_TICKS=2*20, LIMIT=FADE_TICKS+BLACK_TICKS;
    // The gas depletion tick is instant zero. -1 means the timer is disarmed.
    int breathless=-1;
    boolean countDown(boolean submerged,boolean creative) {
        if(!submerged || creative || gas>0)breathless=-1;
        else if(breathless<LIMIT)breathless++;
        return breathless>=LIMIT;
    }
    static int secondsLeft(int ticks) {
        return ticks<0?0:Math.max(0,(LIMIT-ticks+19)/20);
    }
    static int darkness(float ticks) {
        return ticks>=FADE_TICKS?255:(int)(255*Math.max(0,ticks)/FADE_TICKS);
    }
    float takeGas(float offered) {
        if(!Float.isFinite(offered) || offered<=0 || gas>=CAPACITY)return 0;
        float amount=Math.min(offered,CAPACITY-gas);
        gas=Math.min(CAPACITY,gas+amount);
        if(gas>0)breathless=-1;
        return amount;
    }
    public float gas=CAPACITY, reserve=BACKUP, battery=148, stress, silt, depth, roof, flow;
    public float light=1, visibility=16, distance, lineUsed;
    public int ticks, surge, nextSurge, lamp=1, warning;
    public boolean laying=true, retrieving, goal, broken;
    final DiveRules rules;
    int lampSeed, lampTicks, handSeconds;
    boolean handBeam;
    private int faultAt, roll;
    void restoreLamp(int seed,int elapsed,int pending) {
        lampSeed=seed;
        lampTicks=Math.max(0,Math.min(2600,elapsed));
        warning=broken || battery<=0?0:Math.min(66,Math.max(0,pending));
        roll=Math.floorMod(seed,100);
        faultAt=800+Math.floorMod(Math.floorDiv(seed,100),1801);
    }
    boolean hasBackup(){return rules.on(DiveRules.Key.backupLamp) && reserve>0;}
    boolean hasMain(){return !broken && battery>0;}
    public Dive(int seed) {this(seed,new DiveRules());}
    Dive(int seed,DiveRules config) {
        rules=config;
        nextSurge = 360 + Math.floorMod(seed, 200);
        restoreLamp(seed,0,0);
    }
    private static float sat(float x) { return Math.min(1,Math.max(0,x)); }
    public void switchLight() {
        if(lamp==1)lamp=hasBackup()?2:0;
        else if(lamp==2)lamp=hasMain()?1:0;
        else lamp=hasMain()?1:hasBackup()?2:0;
    }
    public void fault() {
        if(hasMain() && warning==0) warning=66;
    }
    public void step(float pace, float meters, float cover, float narrow, float cloud, boolean contact, boolean holding) {
        ticks++;
        depth=Math.max(0,meters);
        distance+=Math.min(.6f,Math.max(0,pace));
        roof+=.065f*(sat(cover)-roof);
        float effort=sat((pace-.057f)*7.6f);
        if(ticks>=nextSurge && roof>.55f) {
            surge=103;
            nextSurge=ticks+495+(ticks*31)%230;
        }
        flow=surge>0 ? (float)Math.sin(Math.PI*surge--/103)*roof : 0;
        silt+=(cloud>silt?.19f:.053f)*(sat(cloud)-silt);
        if(lamp==2 && !hasBackup())lamp=hasMain()?1:0;
        if(lampTicks<2600)lampTicks++;
        if(lamp==1) battery=Math.max(0,battery-.05f);
        if(lamp==2) reserve=Math.max(0,reserve-.05f);
        // A single per-refill roll. Depletion is independent of a hardware failure.
        if(lampTicks>=faultAt && roof>.6f && roll<rules.get(DiveRules.Key.lampFailure))fault();
        if(warning>0 && --warning==0) {
            broken=true;
            if(lamp==1) lamp=0;
        }
        if((lamp==2 && reserve<=0) || (lamp==1 && battery<=0)) lamp=0;
        float power=lamp==1 ? 1 : lamp==2 ? .59f : 0;
        if(lamp==1 && warning>0) power*=.18f+.62f*(warning/66f);
        handBeam=handSeconds>0 && power<.59f;
        if(handBeam)power=.59f;
        light+=(power-light)*.16f;
        float budget=sat(1-gas/(CAPACITY*.34f));
        float fear=roof*(.10f+.18f*narrow+.16f*flow+.14f*effort+
                (contact ? 0 : .21f)+.32f*(1-light)) + .51f*silt + .48f*budget;
        if(holding && contact) fear-=.17f;
        if(pace<.055f) fear-=.105f;
        stress+=(sat(fear)-stress)*(fear>stress?.026f:.015f);
        float drain=(.77f+Math.min(depth,55)*.014f+.54f*effort+.22f*flow)*(1+.59f*stress);
        gas=Math.max(0,gas-drain/20);
        float clear=(1-roof)*22+roof*(2.4f+light*(handBeam?10.5f:12.4f));
        visibility=1.08f+(clear-1.08f)*(float)Math.pow(1-silt,1.82);
    }
}
