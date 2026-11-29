package dev.dsmnh.horizon.fix.opis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/** {@link OpisDemandGate} 的休眠与唤醒规则。 */
public class OpisDemandGateTest {

    @Test
    public void staysAsleepUntilSomethingNeedsIt() {
        OpisDemandGate gate = new OpisDemandGate();
        assertFalse(gate.awake());
        assertFalse(gate.evaluate(false, false, false, 1));
        assertFalse(gate.awake());
        assertEquals(0, gate.transitions());
    }

    @Test
    public void wakesOnFirstWindowAndSleepsOnLastClose() {
        OpisDemandGate gate = new OpisDemandGate();
        assertTrue(gate.evaluate(true, false, false, 10));
        assertTrue(gate.awake());
        assertTrue(gate.evaluate(false, false, false, 20));
        assertFalse(gate.awake());
        assertEquals(2, gate.transitions());
    }

    @Test
    public void samplingKeepsItAwakeAfterWindowCloses() {
        OpisDemandGate gate = new OpisDemandGate();
        gate.evaluate(true, true, false, 1);
        assertFalse(gate.evaluate(false, true, false, 2));
        assertTrue(gate.awake());
        assertTrue(gate.evaluate(false, false, false, 3));
        assertFalse(gate.awake());
    }

    @Test
    public void queuedRequestAloneWakesIt() {
        OpisDemandGate gate = new OpisDemandGate();
        assertTrue(gate.evaluate(false, false, true, 1));
        assertTrue(gate.awake());
        assertTrue(gate.evaluate(false, false, false, 2));
        assertFalse(gate.awake());
    }

    @Test
    public void reasonsListInFixedOrder() {
        List<String> reasons = OpisDemandGate.reasons(true, true, true);
        assertEquals(3, reasons.size());
        assertEquals("窗口订阅", reasons.get(0));
        assertEquals("服务端采样", reasons.get(1));
        assertEquals("请求处理中", reasons.get(2));
    }
}
