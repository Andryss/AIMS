package gov.mib.aims.backend.services.incident.status.postaction;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.dbqueue.DbQueueService;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyOperatorClarificationRequiredPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyOperatorClarificationRequiredProcessor;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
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

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса EnqueueNotifyOperatorClarificationPostAction")
class EnqueueNotifyOperatorClarificationPostActionTest extends BaseFunctionalTest {
    @Mock private DbQueueService queue;
    @InjectMocks private EnqueueNotifyOperatorClarificationPostAction action;

    @Test
    @DisplayName("Уведомление ставится в очередь с идентификатором инцидента и сокращённым комментарием")
    void enqueuesExpectedPayload() {
        // Подготовка данных перехода.
        var context = new IncidentTransitionContext(incident(IncidentStatus.READY_FOR_ANALYSIS), "  " + "я".repeat(125) + "  ");
        snapshot("Контекст перехода", context);
        // Действие.
        Allure.step("Выполнить действие после сохранения", () -> action.execute(context));
        // Проверка содержимого задачи, а не только факта обращения.
        var captured = org.mockito.ArgumentCaptor.forClass(NotifyOperatorClarificationRequiredPayload.class);
        verify(queue).produceTask(eq(NotifyOperatorClarificationRequiredProcessor.class), captured.capture());
        equal("Сравнить идентификатор инцидента с ожидаемым результатом", 42L, captured.getValue().getIncidentId());
        equal("Сравнить сокращённый комментарий с ожидаемым результатом", "я".repeat(120) + "…", captured.getValue().getCommentExcerpt());
        verifyNoMoreInteractions(queue);
    }
}
