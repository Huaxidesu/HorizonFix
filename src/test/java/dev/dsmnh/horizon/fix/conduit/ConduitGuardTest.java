package dev.dsmnh.horizon.fix.conduit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** {@link ConduitGuard} 的拦截判定。 */
public class ConduitGuardTest {

    @Test
    public void skipsWhenInventoryIsNull() {
        ConduitGuard.Decision decision = ConduitGuard.decide(() -> null);
        assertEquals(ConduitGuard.Decision.SKIP_NULL_INVENTORY, decision);
        assertTrue(ConduitGuard.skips(decision));
    }

    @Test
    public void proceedsWhenInventoryIsPresent() {
        ConduitGuard.Decision decision = ConduitGuard.decide(() -> new Object());
        assertEquals(ConduitGuard.Decision.PROCEED, decision);
        assertFalse(ConduitGuard.skips(decision));
    }

    @Test
    public void proceedsWhenLookupThrows() {
        ConduitGuard.Decision decision = ConduitGuard.decide(() -> {
            throw new IllegalStateException("world unloaded");
        });
        assertEquals(ConduitGuard.Decision.PROCEED_LOOKUP_FAILED, decision);
        assertFalse(ConduitGuard.skips(decision));
    }

    @Test
    public void proceedsWhenLookupThrowsError() {
        ConduitGuard.Decision decision = ConduitGuard.decide(() -> {
            throw new StackOverflowError("boom");
        });
        assertEquals(ConduitGuard.Decision.PROCEED_LOOKUP_FAILED, decision);
        assertFalse(ConduitGuard.skips(decision));
    }

    @Test
    public void proceedsWhenLookupIsMissing() {
        ConduitGuard.Decision decision = ConduitGuard.decide(null);
        assertEquals(ConduitGuard.Decision.PROCEED_LOOKUP_FAILED, decision);
        assertFalse(ConduitGuard.skips(decision));
    }
}
