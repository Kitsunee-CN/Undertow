package dev.undertow;

import java.util.Locale;

/** Standalone Java 17 gameplay checks. No Minecraft classes or external test framework required. */
public final class DiveTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void advance(Dive d, int ticks, float pace, float depth, float ceiling,
                                float narrow, float cloud, boolean contact, boolean grip) {
        for (int i = 0; i < ticks; i++) {
            float gas = d.gas;
            d.step(pace, depth, ceiling, narrow, cloud, contact, grip);
            check(d.gas >= 0 && d.gas <= gas, "Gas must be nonnegative and never increase in water");
            check(d.stress >= 0 && d.stress <= 1, "Stress outside range");
            check(d.silt >= 0 && d.silt <= 1, "Silt outside range");
            check(d.visibility >= 1 && d.visibility <= 22.01f, "Visibility outside range");
        }
    }

    private static void effortAndWater() {
        Dive shallow = new Dive(0), deep = new Dive(0), sprint = new Dive(0), cave = new Dive(0);
        advance(shallow, 240, .06f, 2, 0, 0, 0, true, false);
        advance(deep, 240, .06f, 30, 0, 0, 0, true, false);
        advance(sprint, 240, .21f, 30, 0, 0, 0, true, false);
        advance(cave, 240, .06f, 30, 1, .65f, 0, true, false);
        check(Dive.CAPACITY > shallow.gas && shallow.gas > deep.gas && deep.gas > sprint.gas,
            "Depth and sprinting should increase consumption");
        check(cave.visibility < deep.visibility && cave.stress > deep.stress && cave.gas < deep.gas,
            "Ceiling and constriction should reduce visibility and increase stress and drain");
        check(Math.abs(sprint.distance - 50.4f) < .02f, "Distance in blocks");
        advance(sprint, 6000, .21f, 30, 0, 0, 0, false, false);
        check(sprint.gas == 0, "An extended dive must exhaust gas without underflow");
    }

    private static void siltAndPanic() {
        Dive linked = new Dive(77), lost = new Dive(77), grip = new Dive(77);
        advance(linked, 150, .12f, 18, 1, .5f, 0, true, false);
        advance(grip, 150, .12f, 18, 1, .5f, 0, true, true);
        advance(lost, 150, .12f, 18, 1, .5f, 0, false, false);
        check(lost.stress > linked.stress && linked.stress > grip.stress, "Line contact and grip");
        float before = lost.stress;
        advance(lost, 75, .12f, 18, 1, .5f, 1, false, false);
        check(lost.stress > before && lost.visibility < 1.2f && lost.silt > .98f,
            "Cloud should obscure view and increase fear");
        advance(lost, 160, 0, 18, 1, .5f, 0, true, true);
        check(lost.silt < .01f && lost.visibility > 14 && lost.stress < .15f,
            "Rest and restored line contact should allow recovery after the cloud dissipates");
    }

    private static void lampAndSurge() {
        Dive dark = new Dive(0), ready = new Dive(0), open = new Dive(0);
        dark.fault();
        ready.fault();
        advance(dark, 65, .1f, 18, 1, .3f, 0, true, false);
        check(!dark.broken && dark.warning == 1 && dark.lamp == 1, "Fault warning before blackout");
        ready.switchLight();
        advance(ready, 100, .1f, 18, 1, .3f, 0, true, false);
        advance(dark, 35, .1f, 18, 1, .3f, 0, true, false);
        check(dark.broken && dark.lamp == 0 && dark.visibility < 2.6f, "Unattended main lamp failure");
        check(ready.broken && ready.lamp == 2 && ready.visibility > dark.visibility &&
            ready.reserve < Dive.BACKUP && dark.reserve == Dive.BACKUP, "Switch before failure");
        dark.switchLight();
        advance(dark, 40, .1f, 18, 1, .3f, 0, true, false);
        check(dark.lamp == 2 && dark.visibility > 9, "Switch after failure");
        advance(dark, 2500, .1f, 18, 1, .3f, 0, true, false);
        check(dark.reserve == 0 && dark.lamp == 0, "Backup exhaustion");
        Dive cave = new Dive(0);
        advance(cave, 411, .08f, 11, 1, .2f, 0, true, false);
        advance(open, 411, .08f, 11, 0, .2f, 0, true, false);
        check(cave.flow > .98f && open.flow == 0, "Surge should be confined to the cave");
        advance(cave, 75, .08f, 11, 1, .2f, 0, true, false);
        check(cave.flow == 0 && cave.surge == 0 && cave.nextSurge > cave.ticks, "Surge subsides");
        advance(cave, 850, .08f, 11, 1, .2f, 0, true, false);
        advance(open, 925, .08f, 11, 0, .2f, 0, true, false);
        check(cave.broken && !open.broken, "Automatic cave fault timing");
    }

    // Course approximation at 20 Hz. A wrong turn adds a round trip to a blind branch.
    // This models input to Dive, not player movement, pathfinding or cloud spawning.
    private static Dive route(int seed, float speed, int extra) {
        Dive d = new Dive(seed);
        int ticks = Math.round((210 + extra) * 20 / speed);
        float pace = (210 + extra) / (float)ticks;
        for (int i = 0; i < ticks; i++) {
            float x = i * pace;
            boolean branch = x >= 58 && x < 58 + extra;
            float progress = x < 58 ? x : branch ? 58 : x - extra;
            boolean home = progress >= 105;
            float along = home ? 210 - progress : progress;
            float depth = Math.min(23, 2 + along * .23f);
            float narrow = along > 18 && along < 26 ? 1 : .33f;
            float cloud = branch || (speed > 2.36f && narrow == 1) ? .9f : 0;
            if (home && !d.goal) { d.goal = true; d.fault(); }
            if (d.warning > 0 && d.lamp == 1) d.switchLight();
            advance(d, 1, pace, depth, 1, narrow, cloud, !branch, home);
        }
        check(d.goal && d.broken && Math.abs(d.distance - (210 + extra)) < .1f, "Route model");
        return d;
    }

    private static void balance() {
        for (int seed : new int[]{0, 177, -1, 809}) {
            Dive direct = route(seed, 2, 0);
            Dive indirect = route(seed, 2, 30);
            Dive slow = route(seed, 1.5f, 0);
            Dive lost = route(seed, 1.5f, 60);
            Dive fast = route(seed, 3, 0);
            Dive rushed = route(seed, 3, 30);
            check(direct.ticks == 2100 && direct.gas > 0 && direct.reserve > 0, "105 s direct route");
            check(direct.gas > indirect.gas && fast.gas > rushed.gas, "Detours should cost gas");
            check(lost.gas == 0 && direct.gas > slow.gas, "Long, slow detour should exhaust air");
            System.out.printf(Locale.ROOT,
                "seed %d, remaining gas %% | 2 m/s direct %.1f, +30 m %.1f | 1.5 m/s direct %.1f, +60 m %.1f | 3 m/s direct %.1f, +30 m %.1f%n",
                seed, percent(direct), percent(indirect), percent(slow), percent(lost), percent(fast), percent(rushed));
        }
    }

    private static float percent(Dive d) {return 100 * d.gas / Dive.CAPACITY;}

    private static void depletion() {
        // Both the demo and natural dives must use precisely this server clock.
        for(boolean demo:new boolean[]{true,false}) {
            Dive d=new Dive(1);
            d.goal=demo;
            check(!d.countDown(true,false) && d.breathless==-1,"Healthy air supply");
            d.gas=.0001f;
            advance(d,1,.1f,17,1,.4f,0,true,false);
            check(d.gas==0,"Depletion tick");
            int previous=0;
            for(int i=0;i<=440;i++) {
                boolean dead=d.countDown(true,false);
                check(d.breathless==i && dead==(i==440),"Wrong death tick "+i);
                check(Dive.secondsLeft(i)==22-i/20,"Life readout "+i);
                int alpha=Dive.darkness(i);
                check(alpha>=previous && alpha<=255 && (alpha==255)==(i>=400),"Fade "+i);
                previous=alpha;
            }
        }
        check(Dive.darkness(-1)==0 && Dive.darkness(0)==0 && Dive.darkness(200)==127,"Fade endpoints");
        Dive d=new Dive(28);
        d.gas=0;
        for(int i=0;i<1000;i++)check(!d.countDown(true,true) && d.breathless==-1,"Creative blackout");
        for(int i=0;i<440;i++)check(!d.countDown(true,false),"Early death");
        check(!d.countDown(false,false) && d.breathless==-1,"Surface during final second");
        check(!d.countDown(true,false) && d.breathless==0,"Re-entry");
        for(int i=0;i<402;i++)check(!d.countDown(true,false),"Early time limit");
        check(!d.countDown(true,true) && d.breathless==-1,"Switch to creative");
        for(int i=0;i<440;i++)check(!d.countDown(true,false),"Creative timer reset");
        for(float empty:new float[]{0,-1,Float.NaN,Float.POSITIVE_INFINITY}) {
            check(d.takeGas(empty)==0 && d.breathless==439,"No gas in cylinder");
        }
        check(d.takeGas(112)==112 && d.gas==112 && d.breathless==-1,"Last moment refill");
        check(!d.countDown(true,false) && d.breathless==-1,"Refill cancels death");
        check(d.takeGas(100.25f)==100.25f && d.gas==212.25f,"Partial top-up");
        check(d.takeGas(112)==11.75f && d.gas==224,"Conserve reserve when nearly full");
        check(d.takeGas(112)==0 && d.gas==224,"Full rig");
        System.out.println("Depletion checks passed. Fade 400 ticks + fully black 40 ticks. Creative, surfacing, gas transfer passed.");
    }

    public static void main(String[] args) {
        depletion();
        effortAndWater();
        siltAndPanic();
        lampAndSurge();
        balance();
        System.out.println("All standalone dive gameplay checks passed.");
    }
}
