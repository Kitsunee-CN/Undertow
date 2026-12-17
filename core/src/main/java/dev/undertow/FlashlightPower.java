package dev.undertow;

/** A flashlight owns its own cell. The last tick lights the beam before it runs out. */
record FlashlightPower(int ticks, boolean on) {
    static final int CAPACITY = 120 * 20;
    static final FlashlightPower CHARGED = new FlashlightPower(CAPACITY, false);
    static final String ENERGY_KEY = "UndertowFlashlightTicks";
    static final String SWITCH_KEY = "UndertowFlashlightOn";

    FlashlightPower {
        ticks = Math.max(0, Math.min(ticks, CAPACITY));
        on &= ticks > 0;
    }
    FlashlightPower toggle() { return new FlashlightPower(ticks, !on); }
    FlashlightPower drain() { return on ? new FlashlightPower(ticks - 1, true) : this; }
    int seconds() { return (ticks + 19) / 20; }
    int bars() { return (ticks * 13 + CAPACITY - 1) / CAPACITY; }
    int color() { return ticks <= CAPACITY / 5 ? 0xff765e : 0x78e9db; }
    String key() { return ticks == 0 ? "undertow.flashlight.empty" :
        on ? "undertow.flashlight.on" : "undertow.flashlight.off"; }
}
