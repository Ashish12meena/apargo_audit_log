package com.apargo.services.audit.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.apargo.services.audit.TestEvents;
import com.apargo.services.audit.application.ingest.BatchResult;
import com.apargo.services.audit.application.ingest.IngestBatchService;
import com.apargo.services.audit.application.port.out.TransientFailureException;
import com.apargo.services.audit.common.enums.LogStream;
import com.apargo.services.audit.infrastructure.config.AuditProperties;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** The circuit opens after 5 failed batches, for 10 s (the defaults). */
class StreamBatchHandlerTest {

    private static final BatchResult STORED = new BatchResult(1, 1, 0, 0);

    private final TestClock clock = new TestClock();
    private final IngestBatchService ingest = mock(IngestBatchService.class);
    private final ConsumerCircuitBreaker breaker =
            new ConsumerCircuitBreaker(AuditProperties.defaults(), clock, new SimpleMeterRegistry());
    private final StreamBatchHandler handler = new StreamBatchHandler(ingest, breaker);

    @Test
    void stopsCallingTheStoreAfterRepeatedFailures() {
        openCircuit();

        assertThat(breaker.isOpen()).isTrue();
        assertRefused();
        verify(ingest, times(5)).ingest(any(), any());
    }

    @Test
    void refusedBatchesDoNotKeepTheCircuitOpen() {
        openCircuit();
        doReturn(STORED).when(ingest).ingest(any(), any());

        clock.advanceSeconds(9);
        assertRefused();
        assertThat(breaker.consecutiveFailures()).isEqualTo(5);

        clock.advanceSeconds(2);
        handle();
        assertThat(breaker.isOpen()).isFalse();
        assertThat(breaker.consecutiveFailures()).isZero();
    }

    @Test
    void opensAgainWhenTheStoreIsStillDown() {
        openCircuit();

        clock.advanceSeconds(11);
        assertRefused();
        verify(ingest, times(6)).ingest(any(), any());
        assertThat(breaker.isOpen()).isTrue();
    }

    private void openCircuit() {
        when(ingest.ingest(any(), any())).thenThrow(new TransientFailureException("mongo down", null));
        for (int i = 0; i < 5; i++) {
            assertRefused();
        }
    }

    private void assertRefused() {
        assertThatThrownBy(this::handle).isInstanceOf(TransientFailureException.class);
    }

    private void handle() {
        handler.handle(LogStream.AUDIT, List.of());
    }

    private static final class TestClock extends Clock {

        private Instant now = TestEvents.NOW;

        void advanceSeconds(long seconds) {
            now = now.plusSeconds(seconds);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
