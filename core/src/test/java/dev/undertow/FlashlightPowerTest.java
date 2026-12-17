package dev.undertow;

public final class FlashlightPowerTest {
    public static void main(String[] args) {
        var spare = FlashlightPower.CHARGED;
        var cell = spare.toggle();
        assert spare.seconds() == 120 && !spare.on() && spare.bars() == 13;
        for (int remaining = 2400; remaining > 0; --remaining) {
            assert cell.on() && cell.ticks() == remaining;
            assert cell.seconds() == (int)Math.ceil(remaining / 20d);
            assert cell.bars() >= 1 && cell.bars() <= 13;
            if (remaining == 1077) {
                var stored = cell.toggle();
                assert !stored.on() && stored.drain().equals(stored);
                cell = new FlashlightPower(stored.ticks(), stored.on()).toggle();
                assert cell.ticks() == 1077 && cell.on();
            }
            cell = cell.drain();
        }
        assert cell.seconds() == 0 && cell.bars() == 0 && !cell.on();
        assert !cell.toggle().on() && cell.drain().equals(cell);
        assert spare.ticks() == 2400 && spare.toggle().on();
        assert new FlashlightPower(Integer.MIN_VALUE, true).equals(cell);
        assert new FlashlightPower(Integer.MAX_VALUE, false).equals(spare);
    }
}
