package com.habitloop.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class IdempotencyKeysTest {

    @Test
    void acceptsValidHeaderAndReturnsItUnchanged() {
        assertThat(IdempotencyKeys.validateHeader("request-123:retry_1"))
                .isEqualTo("request-123:retry_1");
    }

    @Test
    void rejectsMissingOrInvalidHeader() {
        assertThatThrownBy(() -> IdempotencyKeys.validateHeader(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyKeys.validateHeader("bad key"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyKeys.validateHeader("x".repeat(256)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void derivesKeyFromEventId() {
        UUID eventId = UUID.randomUUID();

        assertThat(IdempotencyKeys.fromEventId(eventId)).isEqualTo(eventId.toString());
    }
}
