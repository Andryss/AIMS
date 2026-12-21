package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.model.IncidentThreatAssessment;
import gov.mib.aims.backend.repository.AlienRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.mapping.IncidentMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import java.util.Optional;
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
@DisplayName("Тестирование класса IncidentThreatService")
class IncidentThreatServiceTest extends BaseFunctionalTest {
    @Mock private IncidentRepository incidents;
    @Mock private AlienRepository aliens;
    @Mock private IncidentThreatCalculator calculator;
    @Mock private IncidentMapper mapper;
    @Mock private IncidentHistoryService history;
    @Mock private ChronoService time;
    @InjectMocks private IncidentThreatService service;

    @Test
    @DisplayName("Расчёт использует угрозу привязанного вида и возвращает объяснение без записи")
    void calculatesWithoutSaving() {
        // Подготовка инцидента с известным видом.
        var entity = incident(IncidentStatus.READY_FOR_ANALYSIS);
        entity.setAlienId(100L);
        when(incidents.findById(42L)).thenReturn(Optional.of(entity));
        when(aliens.findById(100L)).thenReturn(Optional.of(AlienEntity.builder().id(100L).threatLevel((short) 5).build()));
        when(calculator.calculate(IncidentEventType.CONTACT_SUSPECT, 0, 5)).thenReturn(new IncidentThreatAssessment(5,
                List.of(new IncidentThreatAssessment.Contribution(IncidentThreatAssessment.Criterion.ALIEN_THREAT, 5))));
        var before = snapshot("Инцидент до расчёта", entity);
        // Действие.
        var result = Allure.step("Рассчитать предложение угрозы", () -> service.calculate(42L));
        // Проверка предложения, вклада и отсутствия изменения данных.
        equal("Сравнить предложенный уровень с ожидаемым результатом", 5, result.getCalculatedThreatLevel());
        equal("Сравнить критерий вклада с ожидаемым результатом", IncidentThreatContribution.CriterionEnum.ALIEN_THREAT, result.getContributions().get(0).getCriterion());
        equal("Сравнить значение вклада с ожидаемым результатом", 5, result.getContributions().get(0).getAdjustment());
        equal("Проверить неизменность состояния", before, snapshot("После расчёта", entity));
        verify(incidents, never()).save(any());
        verifyNoInteractions(history, mapper, time);
    }

    @Test
    @DisplayName("Расчёт без привязанного вида передаёт отсутствие базовой угрозы калькулятору")
    void calculatesWithoutAlien() {
        // Подготовка инцидента без вида.
        when(incidents.findById(42L)).thenReturn(Optional.of(incident(IncidentStatus.DRAFT)));
        when(calculator.calculate(IncidentEventType.CONTACT_SUSPECT, 0, null)).thenReturn(new IncidentThreatAssessment(3, List.of()));
        // Действие.
        var result = Allure.step("Рассчитать угрозу без вида", () -> service.calculate(42L));
        // Проверка базового предложения без чтения справочника.
        equal("Сравнить базовую угрозу с ожидаемым результатом", 3, result.getCalculatedThreatLevel());
        equal("Сравнить список вкладов калькулятора с ожидаемым результатом", List.of(), result.getContributions());
        verifyNoInteractions(aliens, history);
    }

    @Test
    @DisplayName("Принятая новая угроза сохраняется с временем и историей, повторная пропускается")
    void savesOnlyChangedThreat() {
        // Подготовка редактируемого инцидента.
        var entity = incident(IncidentStatus.READY_FOR_ANALYSIS);
        when(incidents.findByIdForUpdate(42L)).thenReturn(Optional.of(entity));
        when(time.localDateTimeNow()).thenReturn(NOW);
        when(incidents.save(entity)).thenReturn(entity);
        var mapped = new IncidentResponse().id(42L);
        when(mapper.toResponse(entity)).thenReturn(mapped);
        // Действие.
        var first = Allure.step("Принять угрозу пять", () -> service.setThreatLevel(42L, new SetIncidentThreatLevelRequest().threatLevel(5)));
        var repeated = Allure.step("Повторно принять ту же угрозу", () -> service.setThreatLevel(42L, new SetIncidentThreatLevelRequest().threatLevel(5)));
        // Проверка фактически сохранённого состояния и единственной записи.
        equal("Сравнить новую угрозу с ожидаемым результатом", 5, entity.getThreatLevel());
        equal("Сравнить время изменения с ожидаемым результатом", NOW, entity.getUpdatedAt());
        equal("Сравнить ответ первого изменения с ожидаемым результатом", mapped, first);
        equal("Сравнить ответ повтора с ожидаемым результатом", mapped, repeated);
        verify(incidents, times(1)).save(entity);
        verify(history, times(1)).record(entity);
        verify(time, times(1)).localDateTimeNow();
        verifyNoInteractions(calculator, aliens);
    }

    @Test
    @DisplayName("Завершённый или отсутствующий инцидент не допускает оценку угрозы")
    void rejectsClosedAndMissingIncident() {
        // Подготовка завершённого инцидента.
        var entity = incident(IncidentStatus.EXECUTION_COMPLETED);
        when(incidents.findById(42L)).thenReturn(Optional.of(entity));
        when(incidents.findByIdForUpdate(42L)).thenReturn(Optional.of(entity));
        var before = snapshot("Завершённый инцидент", entity);
        // Действие.
        var calculateError = Allure.step("Рассчитать завершённый инцидент", () -> assertThrows(BaseException.class, () -> service.calculate(42L)));
        var saveError = Allure.step("Изменить угрозу завершённого инцидента", () -> assertThrows(BaseException.class,
                () -> service.setThreatLevel(42L, new SetIncidentThreatLevelRequest().threatLevel(5))));
        var missing = Allure.step("Рассчитать отсутствующий инцидент", () -> assertThrows(BaseException.class, () -> service.calculate(99L)));
        // Проверка отказов и отсутствия изменений.
        equal("Сравнить код отказа расчёта с ожидаемым результатом", 409, calculateError.getCode());
        equal("Сравнить код отказа сохранения с ожидаемым результатом", 409, saveError.getCode());
        equal("Сравнить причину отсутствия с ожидаемым результатом", "incident.not_found", missing.getMessage());
        equal("Проверить неизменность состояния", before, snapshot("После отказов", entity));
        verify(incidents, never()).save(any());
        verifyNoInteractions(calculator, history, time, mapper, aliens);
    }
}
