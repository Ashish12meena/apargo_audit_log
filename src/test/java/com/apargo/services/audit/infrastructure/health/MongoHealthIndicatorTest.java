package com.apargo.services.audit.infrastructure.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import com.apargo.services.audit.infrastructure.config.AuditProperties;
import com.apargo.services.audit.infrastructure.config.MongoConfig;
import com.mongodb.client.MongoClient;

class MongoHealthIndicatorTest {

    /** The driver alone would wait 30 s for each client. */
    @Test
    void answersDownQuicklyWhenMongoIsUnreachable() {
        AuditProperties properties = new Binder(new MapConfigurationPropertySource(Map.of(
                "audit.mongo.write-uri", "mongodb://127.0.0.1:1",
                "audit.mongo.server-selection-timeout", "200ms"))).bind("audit", AuditProperties.class).get();
        MongoConfig config = new MongoConfig();

        try (MongoClient write = config.auditWriteMongoClient(properties, "test");
                MongoClient read = config.auditReadMongoClient(properties, "test")) {
            MongoHealthIndicator indicator =
                    new MongoHealthIndicator(write.getDatabase("audit"), read.getDatabase("audit"));

            Health health = assertTimeoutPreemptively(Duration.ofSeconds(10), indicator::health);

            assertThat(health.getStatus()).isEqualTo(Status.DOWN);
            assertThat(health.getDetails()).containsEntry("write", "DOWN").containsEntry("read", "DOWN");
        }
    }
}
