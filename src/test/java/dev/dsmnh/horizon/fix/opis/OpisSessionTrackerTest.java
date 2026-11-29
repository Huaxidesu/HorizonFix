package dev.dsmnh.horizon.fix.opis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** {@link OpisSessionTracker} 的计时与播报规则。 */
public class OpisSessionTrackerTest {

    private static final long MINUTE = 60L * 1000L;

    private final List<String> announced = new ArrayList<String>();
    private final List<String> logged = new ArrayList<String>();

    private OpisSessionTracker tracker() {
        return new OpisSessionTracker(new OpisSessionTracker.Listener() {

            @Override
            public void announce(String message) {
                announced.add(message);
            }

            @Override
            public void log(String message) {
                logged.add(message);
            }
        });
    }

    @Test
    public void announcesOnlyOnceWhenWindowStaysOpen() {
        OpisSessionTracker tracker = tracker();
        tracker.update("a", "Alice", true, false, 0L);
        tracker.update("a", "Alice", true, false, MINUTE * 2L);
        tracker.update("a", "Alice", true, false, MINUTE * 4L);

        assertEquals(1, announced.size());
        assertEquals("玩家 Alice 开始使用 Opis。", announced.get(0));
    }

    @Test
    public void announcesEveryFiveMinutes() {
        OpisSessionTracker tracker = tracker();
        tracker.update("a", "Alice", true, false, 0L);
        tracker.update("a", "Alice", true, false, MINUTE * 5L);
        tracker.update("a", "Alice", true, false, MINUTE * 10L);
        tracker.update("a", "Alice", true, false, MINUTE * 14L);

        assertEquals(3, announced.size());
        assertEquals("玩家 Alice 已运行 Opis 5 分钟。", announced.get(1));
        assertEquals("玩家 Alice 已运行 Opis 10 分钟。", announced.get(2));
    }

    @Test
    public void overlappingActivitiesShareOneSession() {
        OpisSessionTracker tracker = tracker();
        tracker.update("a", "Alice", true, false, 0L);
        tracker.update("a", "Alice", true, true, MINUTE);
        int overlapping = tracker.session("a").activities(MINUTE).size();
        tracker.update("a", "Alice", false, true, MINUTE * 2L);

        // 窗口与采样重叠期间只算一个会话；采样单独继续时不重新开播报。
        assertEquals(1, announced.size());
        assertNotNull(tracker.session("a"));
        assertEquals(2, overlapping);
        assertEquals(1, tracker.session("a").activities(MINUTE * 2L).size());
        assertEquals(OpisSessionTracker.Activity.SAMPLING,
                tracker.session("a").activities(MINUTE * 2L).get(0));
    }

    @Test
    public void layerRequestKeepsSessionAliveOnlyWhileFresh() {
        OpisSessionTracker tracker = tracker();
        tracker.touchLayer("a", "Alice", 0L);
        assertEquals(1, announced.size());
        assertTrue(tracker.update("a", "Alice", false, false, OpisSessionTracker.LAYER_ACTIVE_MS - 1L));
        assertFalse(tracker.update("a", "Alice", false, false, OpisSessionTracker.LAYER_ACTIVE_MS + 1L));
        assertNull(tracker.session("a"));
    }

    @Test
    public void recoveryAfterLongStallAnnouncesOnce() {
        OpisSessionTracker tracker = tracker();
        tracker.update("a", "Alice", true, false, 0L);
        tracker.update("a", "Alice", true, false, MINUTE * 17L);
        tracker.update("a", "Alice", true, false, MINUTE * 17L + 100L);

        assertEquals(2, announced.size());
        assertEquals("玩家 Alice 已运行 Opis 17 分钟。", announced.get(1));
    }

    @Test
    public void logoutEndsOnlyThatSession() {
        OpisSessionTracker tracker = tracker();
        tracker.update("a", "Alice", true, false, 0L);
        tracker.update("b", "Bob", true, false, 0L);
        tracker.remove("a", "玩家登出", MINUTE);

        assertNull(tracker.session("a"));
        assertNotNull(tracker.session("b"));
        assertEquals(2, announced.size());
        assertTrue(logged.get(0).contains("Alice"));
    }

    @Test
    public void reconnectReusesSameSessionKey() {
        OpisSessionTracker tracker = tracker();
        tracker.update("uuid-a", "Alice", true, false, 0L);
        tracker.remove("uuid-a", "玩家登出", MINUTE);
        tracker.update("uuid-a", "Alice", true, false, MINUTE * 2L);

        assertEquals(2, announced.size());
        assertEquals(MINUTE * 2L, tracker.session("uuid-a").startMs());
    }
}