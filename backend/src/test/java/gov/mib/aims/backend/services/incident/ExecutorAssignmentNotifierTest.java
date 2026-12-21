package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyExecutorsAssignedPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyExecutorsAssignedProcessor;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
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

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса ExecutorAssignmentNotifier")
class ExecutorAssignmentNotifierTest extends BaseFunctionalTest {
    @Mock private DbQueueService queue;
    @InjectMocks private ExecutorAssignmentNotifier notifier;

    @Test
    @DisplayName("Новые исполнители передаются в очередь, пустые назначения пропускаются")
    void enqueuesOnlyNonemptyAssignments() {
        // Подготовка назначений.
        var users = List.of(7L, 8L);
        snapshot("Новые исполнители", users);
        // Действие для отсутствующих назначений.
        Allure.step("Пропустить пустые назначения", () -> {
            notifier.notifyNewExecutors(42L, null);
            notifier.notifyNewExecutors(42L, List.of());
        });
        // Проверка отсутствия задач.
        verifyNoInteractions(queue);
        // Действие с новыми исполнителями.
        Allure.step("Уведомить новых исполнителей", () -> notifier.notifyNewExecutors(42L, users));
        // Проверка содержимого задачи.
        var captured = org.mockito.ArgumentCaptor.forClass(NotifyExecutorsAssignedPayload.class);
        verify(queue).produceTask(eq(NotifyExecutorsAssignedProcessor.class), captured.capture());
        equal("Сравнить инцидент задачи с ожидаемым результатом", 42L, captured.getValue().getIncidentId());
        equal("Сравнить список исполнителей задачи с ожидаемым результатом", users, captured.getValue().getExecutorUserIds());
    }
}
