package com.artisan.cafe;

import com.artisan.cafe.service.impl.AfterCommitPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class AfterCommitPublisherTests extends IntegrationTestBase {

    private static final String TOPIC = "/topic/staff/orders";

    @Autowired
    PlatformTransactionManager transactionManager;

    private SimpMessagingTemplate messaging;
    private AfterCommitPublisher publisher;
    private TransactionTemplate transaction;

    @BeforeEach
    void setUpPublisher() {
        messaging = mock(SimpMessagingTemplate.class);
        publisher = new AfterCommitPublisher(messaging);
        transaction = new TransactionTemplate(transactionManager);
    }

    @Test
    void chiGuiIdVaTrangThaiSauKhiCommit() {
        transaction.executeWithoutResult(status -> {
            publisher.publish(TOPIC, 42L, "READY");
            verifyNoInteractions(messaging);
        });

        var payload = ArgumentCaptor.forClass(Object.class);
        verify(messaging).convertAndSend(eq(TOPIC), payload.capture());
        var message = json.readTree(json.writeValueAsString(payload.getValue()));
        assertThat(message).isEqualTo(json.readTree("""
                {"id":42,"status":"READY"}
                """));
    }

    @Test
    void rollbackKhongGuiTin() {
        transaction.executeWithoutResult(status -> {
            publisher.publish(TOPIC, 42L, "READY");
            status.setRollbackOnly();
        });
        verifyNoInteractions(messaging);
    }

    @Test
    void savepointRollbackChiBoTinDangKySauSavepoint() {
        var dataSource = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        var jdbc = new DataSourceTransactionManager(dataSource);
        var outer = new TransactionTemplate(jdbc);
        var nested = new TransactionTemplate(jdbc);
        nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
        outer.executeWithoutResult(status -> {
            publisher.publish(TOPIC, 42L, "READY");
            nested.executeWithoutResult(savepoint -> {
                publisher.publish(TOPIC, 43L, "READY");
                savepoint.setRollbackOnly();
            });
            verifyNoInteractions(messaging);
        });

        var payload = ArgumentCaptor.forClass(Object.class);
        verify(messaging).convertAndSend(eq(TOPIC), payload.capture());
        assertThat(json.readTree(json.writeValueAsString(payload.getValue())).get("id").asLong()).isEqualTo(42L);
        verifyNoMoreInteractions(messaging);
    }
}
