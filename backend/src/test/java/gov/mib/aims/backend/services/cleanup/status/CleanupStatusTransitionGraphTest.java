package gov.mib.aims.backend.services.cleanup.status;

import gov.mib.aims.backend.model.CleanupStatus;
import gov.mib.aims.backend.services.cleanup.status.postaction.EnqueueNotifyCleanupCompletedPostAction;
import gov.mib.aims.backend.services.cleanup.status.precondition.CleanupReportExistsPrecondition;
import gov.mib.aims.backend.services.cleanup.status.precondition.IncidentExecutingPrecondition;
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

@Feature("Очистка последствий")
@DisplayName("Тестирование класса CleanupStatusTransitionGraph")
class CleanupStatusTransitionGraphTest extends BaseFunctionalTest {
    @Mock private IncidentExecutingPrecondition executing;
    @Mock private CleanupReportExistsPrecondition report;
    @Mock private EnqueueNotifyCleanupCompletedPostAction notifyCompleted;
    @InjectMocks private CleanupStatusTransitionGraph graph;

    @Test
    @DisplayName("Линейная очистка требует отчёт только перед завершением")
    void exposesLinearTransitions() {
        // Подготовка ожидаемой последовательности.
        snapshot("Статусы очистки", List.of(CleanupStatus.PREPARATION, CleanupStatus.EXECUTION, CleanupStatus.COMPLETED));
        // Действие.
        var first = Allure.step("Получить первый переход", () -> graph.getTransition(null, CleanupStatus.PREPARATION));
        var middle = Allure.step("Получить переход к исполнению", () -> graph.getTransition(CleanupStatus.PREPARATION, CleanupStatus.EXECUTION));
        var last = Allure.step("Получить переход к завершению", () -> graph.getTransition(CleanupStatus.EXECUTION, CleanupStatus.COMPLETED));
        // Проверка конфигурации и запрещённых обходов.
        equal("Проверить допустимость первого перехода", true, graph.isAllowed(null, CleanupStatus.PREPARATION));
        equal("Сравнить начальные предусловия с ожидаемым результатом", true, List.of(executing).equals(first.getPreconditions()));
        equal("Сравнить предусловия исполнения с ожидаемым результатом", true, List.of(executing).equals(middle.getPreconditions()));
        equal("Сравнить предусловия завершения с ожидаемым результатом", true, List.of(executing, report).equals(last.getPreconditions()));
        equal("Сравнить уведомление завершения с ожидаемым результатом", true, List.of(notifyCompleted).equals(last.getPostActions()));
        equal("Проверить запрет обхода стадии исполнения", false, graph.isAllowed(null, CleanupStatus.COMPLETED));
        equal("Сравнить отсутствующий переход с ожидаемым результатом", null, graph.getTransition(CleanupStatus.COMPLETED, CleanupStatus.EXECUTION));
        verifyNoInteractions(executing, report, notifyCompleted);
    }
}
