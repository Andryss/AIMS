package gov.mib.aims.backend.services.incident.status;

import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.incident.status.postaction.EnqueueNotifyAgentsPostAction;
import gov.mib.aims.backend.services.incident.status.postaction.EnqueueNotifyAnalystsPostAction;
import gov.mib.aims.backend.services.incident.status.postaction.EnqueueNotifyAnalystsReanalysisPostAction;
import gov.mib.aims.backend.services.incident.status.postaction.EnqueueNotifyIncidentPreparedPostAction;
import gov.mib.aims.backend.services.incident.status.postaction.EnqueueNotifyOperatorClarificationPostAction;
import gov.mib.aims.backend.services.incident.status.precondition.AlienLinkedPrecondition;
import gov.mib.aims.backend.services.incident.status.precondition.AssignmentCompletePrecondition;
import gov.mib.aims.backend.services.incident.status.precondition.AttachmentsExistPrecondition;
import gov.mib.aims.backend.services.incident.status.precondition.EquipmentReturnedPrecondition;
import gov.mib.aims.backend.services.incident.status.precondition.ResponsibleAgentPrecondition;
import gov.mib.aims.backend.services.incident.status.precondition.RolePrecondition;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentStatusTransitionGraph")
class IncidentStatusTransitionGraphTest extends BaseFunctionalTest {
    @Mock private AttachmentsExistPrecondition attachments;
    @Mock private RolePrecondition operator;
    @Mock private RolePrecondition analyst;
    @Mock private RolePrecondition agent;
    @Mock private AlienLinkedPrecondition alien;
    @Mock private AssignmentCompletePrecondition assignment;
    @Mock private EnqueueNotifyAnalystsPostAction notifyAnalysts;
    @Mock private EnqueueNotifyAgentsPostAction notifyAgents;
    @Mock private EnqueueNotifyOperatorClarificationPostAction notifyOperator;
    @Mock private EnqueueNotifyAnalystsReanalysisPostAction reanalysis;
    @Mock private EnqueueNotifyIncidentPreparedPostAction prepared;
    @Mock private ResponsibleAgentPrecondition responsible;
    @Mock private EquipmentReturnedPrecondition equipment;

    @Test
    @DisplayName("Граф связывает стадии анализа и исполнения с обязательными проверками")
    void exposesBusinessTransitions() {
        // Подготовка графа только с замоканными компонентами.
        var graph = new IncidentStatusTransitionGraph(attachments, operator, analyst, agent, alien, assignment,
                notifyAnalysts, notifyAgents, notifyOperator, reanalysis, prepared, responsible, equipment);
        // Действие.
        var analysis = Allure.step("Получить переход к анализу", () -> graph.getTransition(IncidentStatus.DRAFT, IncidentStatus.READY_FOR_ANALYSIS));
        var execution = Allure.step("Получить переход после анализа", () -> graph.getTransition(IncidentStatus.READY_FOR_ANALYSIS, IncidentStatus.READY_FOR_EXECUTION));
        var completion = Allure.step("Получить переход завершения", () -> graph.getTransition(IncidentStatus.EXECUTING, IncidentStatus.EXECUTION_COMPLETED));
        // Проверка конфигурации существенных переходов.
        equal("Проверить обязательность вложений и роли оператора для анализа", true, List.of(attachments, operator).equals(analysis.getPreconditions()));
        equal("Проверить наличие действия уведомления аналитиков", true, List.of(notifyAnalysts).equals(analysis.getPostActions()));
        equal("Проверить обязательность роли аналитика и привязанного вида для готовности", true, List.of(analyst, alien).equals(execution.getPreconditions()));
        equal("Проверить наличие действия уведомления агентов", true, List.of(notifyAgents).equals(execution.getPostActions()));
        equal("Проверить обязательность ответственного и возврата оборудования для завершения", true, List.of(responsible, equipment).equals(completion.getPreconditions()));
        equal("Проверить обязательность заполненных назначений для подготовки", true, List.of(agent, assignment).equals(graph.getTransition(IncidentStatus.PREPARATION_FOR_EXECUTION, IncidentStatus.PREPARED_FOR_EXECUTION).getPreconditions()));
        equal("Проверить наличие действия уведомления участников", true, List.of(prepared).equals(graph.getTransition(IncidentStatus.PREPARATION_FOR_EXECUTION, IncidentStatus.PREPARED_FOR_EXECUTION).getPostActions()));
        equal("Сравнить обратная связь оператору с ожидаемым результатом", true, List.of(notifyOperator).equals(graph.getTransition(IncidentStatus.READY_FOR_ANALYSIS, IncidentStatus.CLARIFICATION_REQUIRED).getPostActions()));
        equal("Сравнить повторный анализ с ожидаемым результатом", true, List.of(reanalysis).equals(graph.getTransition(IncidentStatus.READY_FOR_EXECUTION, IncidentStatus.REANALYSIS_REQUIRED).getPostActions()));
        equal("Сравнить разрешённый переход с ожидаемым результатом", true, graph.isAllowed(IncidentStatus.PREPARED_FOR_EXECUTION, IncidentStatus.EXECUTING));
        equal("Проверить запрет прямого исполнения черновика", false, graph.isAllowed(IncidentStatus.DRAFT, IncidentStatus.EXECUTING));
        equal("Сравнить отсутствующий переход с ожидаемым результатом", null, graph.getTransition(IncidentStatus.EXECUTION_COMPLETED, IncidentStatus.DRAFT));
        verifyNoInteractions(attachments, operator, analyst, agent, alien, assignment, responsible, equipment);
    }
}
