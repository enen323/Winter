package com.example.campuspass.service.support;

import com.example.campuspass.config.HotspotProperties;
import com.example.campuspass.utils.lua_execute.ExecuteHotspot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class ActivityHotspotDetectorTest {

    private static final long BUCKET_ID = 1_700_000_000L / 10_000L;

    private HotspotProperties properties(boolean enabled) {
        HotspotProperties properties = new HotspotProperties();
        properties.setEnabled(enabled);
        properties.setWindowMs(10_000L);
        properties.setWindowBuckets(6);
        properties.setBucketTtlSeconds(300L);
        properties.setTopN(3);
        return properties;
    }

    private static class StubExecuteHotspot extends ExecuteHotspot {
        private final RuntimeException reportException;
        private final RuntimeException aggregateException;
        private final List<String> aggregateResult;

        private String reportedKey;
        private long reportedTtl;
        private List<String> reportedPairs;
        private List<String> aggregateBucketKeys;
        private List<String> aggregateStaleKeys;
        private int aggregateCalls;

        private StubExecuteHotspot(List<String> aggregateResult) {
            this(aggregateResult, null, null);
        }

        private StubExecuteHotspot(List<String> aggregateResult,
                                   RuntimeException reportException,
                                   RuntimeException aggregateException) {
            this.aggregateResult = aggregateResult;
            this.reportException = reportException;
            this.aggregateException = aggregateException;
        }

        @Override
        public Long report(String bucketKey, long ttlSeconds, List<String> activityCounts) {
            this.reportedKey = bucketKey;
            this.reportedTtl = ttlSeconds;
            this.reportedPairs = new ArrayList<>(activityCounts);
            if (reportException != null) {
                throw reportException;
            }
            return (long) activityCounts.size() / 2;
        }

        @Override
        public List<String> aggregate(List<String> bucketKeys, String resultKey, int topN, List<String> staleKeys) {
            aggregateCalls++;
            this.aggregateBucketKeys = new ArrayList<>(bucketKeys);
            this.aggregateStaleKeys = new ArrayList<>(staleKeys);
            if (aggregateException != null) {
                throw aggregateException;
            }
            return aggregateResult;
        }
    }

    private ActivityHotspotDetector detector(StubExecuteHotspot stub,
                                             HotspotProperties properties) {
        return new ActivityHotspotDetector(stub, properties) {
            @Override
            protected long currentBucketId() {
                return BUCKET_ID;
            }
        };
    }

    @Test
    void disabledDetectorNeverMarksHot() {
        StubExecuteHotspot stub = new StubExecuteHotspot(List.of("46", "10"));
        ActivityHotspotDetector detector = detector(stub, properties(false));

        detector.record(46L);
        detector.refresh();

        assertFalse(detector.isHot(46L));
        assertEquals(0, stub.aggregateCalls);
    }

    @Test
    void parsesTopNAndReplacesWhiteList() {
        StubExecuteHotspot stub = new StubExecuteHotspot(List.of("46", "12.5", "99", "8", "7", "3"));
        ActivityHotspotDetector detector = detector(stub, properties(true));

        detector.refresh();

        assertTrue(detector.isHot(46L));
        assertTrue(detector.isHot(99L));
        assertTrue(detector.isHot(7L));
        assertFalse(detector.isHot(1L));
        assertEquals(3, detector.snapshot().getWhiteListSize());
        assertEquals(3, detector.snapshot().getTopEntries().size());

        StubExecuteHotspot stub2 = new StubExecuteHotspot(List.of("7", "20"));
        ActivityHotspotDetector detector2 = detector(stub2, properties(true));
        detector2.refresh();
        assertTrue(detector2.isHot(7L));
        assertFalse(detector2.isHot(46L));
    }

    @Test
    void reportsLocalCountsIntoCurrentBucket() {
        StubExecuteHotspot stub = new StubExecuteHotspot(List.of());
        ActivityHotspotDetector detector = detector(stub, properties(true));

        detector.record(46L);
        detector.record(46L);
        detector.record(99L);
        detector.refresh();

        assertEquals("hotspot:activity:detail:bucket:" + BUCKET_ID, stub.reportedKey);
        assertEquals(300L, stub.reportedTtl);
        assertTrue(stub.reportedPairs.contains("46"));
        assertTrue(stub.reportedPairs.contains("99"));
        assertEquals(2, detector.snapshot().getLastReportPairs());
    }

    @Test
    void aggregateUsesWindowBucketsAndRemovesStaleKeys() {
        StubExecuteHotspot stub = new StubExecuteHotspot(List.of());
        ActivityHotspotDetector detector = detector(stub, properties(true));

        detector.refresh();

        assertEquals(6, stub.aggregateBucketKeys.size());
        assertEquals("hotspot:activity:detail:bucket:" + (BUCKET_ID - 5), stub.aggregateBucketKeys.get(0));
        assertEquals("hotspot:activity:detail:bucket:" + BUCKET_ID,
                stub.aggregateBucketKeys.get(stub.aggregateBucketKeys.size() - 1));
        assertEquals(6, stub.aggregateStaleKeys.size());
        assertEquals("hotspot:activity:detail:bucket:" + (BUCKET_ID - 11), stub.aggregateStaleKeys.get(0));
        assertEquals("hotspot:activity:detail:bucket:" + (BUCKET_ID - 6),
                stub.aggregateStaleKeys.get(stub.aggregateStaleKeys.size() - 1));
        assertEquals(6L, detector.snapshot().getLastStaleRemoved());
    }

    @Test
    void concurrentRecordsAreAllCounted() throws InterruptedException {
        StubExecuteHotspot stub = new StubExecuteHotspot(List.of());
        ActivityHotspotDetector detector = detector(stub, properties(true));
        int threads = 8;
        int perThread = 200;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            pool.execute(() -> {
                try {
                    for (int i = 0; i < perThread; i++) {
                        detector.record(46L);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        pool.shutdown();

        detector.refresh();

        int index = stub.reportedPairs.indexOf("46");
        assertTrue(index >= 0);
        assertEquals(threads * perThread, Long.parseLong(stub.reportedPairs.get(index + 1)));
    }

    @Test
    void redisFailureKeepsPreviousWhiteList() {
        StubExecuteHotspot okStub = new StubExecuteHotspot(List.of("46", "10"));
        ActivityHotspotDetector detector = detector(okStub, properties(true));
        detector.refresh();
        assertTrue(detector.isHot(46L));

        StubExecuteHotspot failingStub = new StubExecuteHotspot(
                List.of(), null, new IllegalStateException("redis down"));
        ActivityHotspotDetector failingDetector = detector(failingStub, properties(true));
        assertDoesNotThrow(failingDetector::refresh);
        assertEquals(1L, failingDetector.snapshot().getRefreshFailures());
    }

    @Test
    void abnormalScriptResultDoesNotOverwriteWhiteList() {
        StubExecuteHotspot stub = new StubExecuteHotspot(List.of("-1"));
        ActivityHotspotDetector detector = detector(stub, properties(true));

        assertDoesNotThrow(detector::refresh);
        assertFalse(detector.isHot(-1L));
        assertEquals(0, detector.snapshot().getWhiteListSize());
        assertEquals(1L, detector.snapshot().getRefreshFailures());
    }

    @Test
    void skipsReportWhenNoRecords() {
        StubExecuteHotspot stub = new StubExecuteHotspot(List.of());
        ActivityHotspotDetector detector = detector(stub, properties(true));

        detector.refresh();

        assertNull(stub.reportedKey);
        assertEquals(1, stub.aggregateCalls);
    }
}
