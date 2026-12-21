package gov.mib.aims.backend.services.cleanup.status.postaction;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyCleanupCompletedPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyCleanupCompletedProcessor;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Очистка последствий")
@DisplayName("Тестирование класса EnqueueNotifyCleanupCompletedPostAction")
class EnqueueNotifyCleanupCompletedPostActionTest extends BaseFunctionalTest {
    @Mock private DbQueueService queue;
    @InjectMocks private EnqueueNotifyCleanupCompletedPostAction action;

    @Test
    @DisplayName("Завершение очистки создаёт задачу уведомления по инциденту")
    void enqueuesCompletion() {
        // Подготовка исходного инцидента.
        var entity = incident(IncidentStatus.EXECUTING);
        snapshot("Инцидент", entity);
        // Действие.
        Allure.step("Выполнить уведомление о завершении очистки", () -> action.execute(entity));
        // Проверка данных задачи.
        var captured = org.mockito.ArgumentCaptor.forClass(NotifyCleanupCompletedPayload.class);
        verify(queue).produceTask(eq(NotifyCleanupCompletedProcessor.class), captured.capture());
        equal("Сравнить идентификатор инцидента с ожидаемым результатом", 42L, captured.getValue().getIncidentId());
        verifyNoMoreInteractions(queue);
    }
}
