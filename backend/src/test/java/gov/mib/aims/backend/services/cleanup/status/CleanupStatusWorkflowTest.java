package gov.mib.aims.backend.services.cleanup.status;

import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.model.CleanupStatus;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.status.StatusTransition;
import gov.mib.aims.backend.services.status.StatusTransitionPostAction;
import gov.mib.aims.backend.services.status.StatusTransitionPrecondition;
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
@DisplayName("Тестирование класса CleanupStatusWorkflow")
class CleanupStatusWorkflowTest extends BaseFunctionalTest {
    @Mock private CleanupStatusTransitionGraph graph;
    @Mock private ChronoService time;
    @Mock private StatusTransition<IncidentEntity, CleanupStatus> transition;
    @Mock private StatusTransitionPrecondition<IncidentEntity> precondition;
    @Mock private StatusTransitionPostAction<IncidentEntity> postAction;
    @InjectMocks private CleanupStatusWorkflow workflow;

    @Test
    @DisplayName("Статус изменяется после проверки, уведомление выполняется после сохранения")
    void mutatesThenRunsPostAction() {
        // Подготовка данных перехода.
        var entity = incident(IncidentStatus.EXECUTING);
        entity.setCleanupStatus(CleanupStatus.EXECUTION);
        when(graph.getTransition(CleanupStatus.EXECUTION, CleanupStatus.COMPLETED)).thenReturn(transition);
        when(transition.getPreconditions()).thenReturn(List.of(precondition));
        when(transition.getPostActions()).thenReturn(List.of(postAction));
        when(transition.getTo()).thenReturn(CleanupStatus.COMPLETED);
        when(time.localDateTimeNow()).thenReturn(NOW);
        snapshot("Инцидент до перехода", entity);
        // Действие.
        var result = Allure.step("Завершить очистку", () -> workflow.changeStatus(entity, CleanupStatus.COMPLETED));
        // Проверка изменённого состояния без уведомления.
        equal("Сравнить изменённый инцидент с ожидаемым результатом", entity, result);
        equal("Сравнить статус очистки с ожидаемым результатом", CleanupStatus.COMPLETED, entity.getCleanupStatus());
        equal("Сравнить время изменения с ожидаемым результатом", NOW, entity.getUpdatedAt());
        verify(precondition).check(entity);
        verifyNoInteractions(postAction);
        verify(transition, never()).getPostActions();
        // Действие после сохранения.
        Allure.step("Выполнить действия сохранённого перехода", () -> workflow.afterSave(entity, CleanupStatus.EXECUTION));
        // Проверка чтения и выполнения post-action только после сохранения.
        verify(transition, times(1)).getPostActions();
        verify(postAction, times(1)).execute(entity);
    }

    @Test
    @DisplayName("Отсутствующий переход и отказ предусловия не меняют инцидент")
    void rejectsWithoutMutation() {
        // Подготовка исходного инцидента.
        var entity = incident(IncidentStatus.EXECUTING);
        var before = snapshot("До отказа", entity);
        // Действие.
        var absent = Allure.step("Запросить отсутствующий переход", () -> assertThrows(BaseException.class,
                () -> workflow.changeStatus(entity, CleanupStatus.COMPLETED)));
        var afterSave = Allure.step("Запросить отсутствующие действия после сохранения", () -> assertThrows(BaseException.class,
                () -> workflow.afterSave(entity, CleanupStatus.EXECUTION)));
        // Проверка отказов.
        equal("Сравнить код отсутствующего перехода с ожидаемым результатом", 400, absent.getCode());
        equal("Сравнить код отсутствующего действия с ожидаемым результатом", 400, afterSave.getCode());
        // Подготовка отказавшего предусловия и действие.
        when(graph.getTransition(null, CleanupStatus.COMPLETED)).thenReturn(transition);
        when(transition.getPreconditions()).thenReturn(List.of(precondition));
        doThrow(Errors.cleanupNotAllowed()).when(precondition).check(entity);
        var denied = Allure.step("Запросить переход при отказе предусловия", () -> assertThrows(BaseException.class,
                () -> workflow.changeStatus(entity, CleanupStatus.COMPLETED)));
        // Проверка неизменности и отсутствия побочных эффектов.
        equal("Сравнить причину отказа предусловия с ожидаемым результатом", "cleanup.not_allowed", denied.getMessage());
        equal("Проверить неизменность состояния", before, snapshot("После отказов", entity));
        verifyNoInteractions(time, postAction);
    }
}
