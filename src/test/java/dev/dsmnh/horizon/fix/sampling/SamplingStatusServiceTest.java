package dev.dsmnh.horizon.fix.sampling;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/** {@link SamplingStatusService} 的快照与覆盖缺项处理。 */
public class SamplingStatusServiceTest {

    private static SamplingStatusService.Adapter adapter(String name, final List<SamplingStatusService.Entry> entries,
            final Throwable failure) {
        return new SamplingStatusService.Adapter() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public List<SamplingStatusService.Entry> read(long nowMs) {
                if (failure instanceof RuntimeException) throw (RuntimeException) failure;
                if (failure != null) throw new RuntimeException(failure);
                return entries;
            }
        };
    }

    private static SamplingStatusService.Entry running(SamplingStatusService.Tool tool, long startedAt) {
        return new SamplingStatusService.Entry(tool, "采样", "玩家 xxxx", startedAt, true);
    }

    @Test
    public void mergesRunningEntriesInOrder() {
        SamplingStatusService service = new SamplingStatusService()
                .add(adapter("A", Arrays.asList(running(SamplingStatusService.Tool.OPIS, 1000L)), null))
                .add(adapter("B", Arrays.asList(running(SamplingStatusService.Tool.SPARK, 1000L)), null));

        SamplingStatusService.Snapshot snapshot = service.collect(61000L);

        assertEquals(2, snapshot.entries().size());
        assertTrue(snapshot.complete());
        assertEquals("1 分钟", snapshot.entries().get(0).duration(61000L));
    }

    @Test
    public void finishedEntriesAreDropped() {
        SamplingStatusService.Entry finished = new SamplingStatusService.Entry(
                SamplingStatusService.Tool.JFR, "录制", "JVM", 0L, false);
        SamplingStatusService service = new SamplingStatusService()
                .add(adapter("JFR", Arrays.asList(finished), null));

        assertEquals(0, service.collect(1L).entries().size());
    }

    @Test
    public void failingAdapterBecomesGapWithoutDroppingOthers() {
        SamplingStatusService service = new SamplingStatusService()
                .add(adapter("Spark", new ArrayList<SamplingStatusService.Entry>(), new IllegalStateException("版本不符")))
                .add(adapter("Opis", Arrays.asList(running(SamplingStatusService.Tool.OPIS, 1L)), null));

        SamplingStatusService.Snapshot snapshot = service.collect(2L);

        assertEquals(1, snapshot.entries().size());
        assertFalse(snapshot.complete());
        assertEquals("Spark：版本不符", snapshot.gaps().get(0));
    }

    @Test
    public void missingAdapterReportsGap() {
        SamplingStatusService service = new SamplingStatusService()
                .add(adapter("Timings", Collections.<SamplingStatusService.Entry>emptyList(), new IllegalStateException("类未找到")));

        SamplingStatusService.Snapshot snapshot = service.collect(1L);

        assertFalse(snapshot.complete());
        assertEquals("Timings：类未找到", snapshot.gaps().get(0));
    }

    @Test
    public void unknownStartTimeIsReportedAsUnknown() {
        SamplingStatusService.Entry entry = new SamplingStatusService.Entry(
                SamplingStatusService.Tool.VANILLA_DEBUG, "分析", "控制台", 0L, true);
        assertEquals("时长未知", entry.duration(90000L));
    }
}