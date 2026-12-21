package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.IncidentSnapshot;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.mapping.IncidentSnapshotMapper;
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

@Feature("История изменений")
@DisplayName("Тестирование класса IncidentHistoryService")
class IncidentHistoryServiceTest extends BaseFunctionalTest {
    @Mock private EntityHistoryService history;
    @Mock private IncidentSnapshotMapper mapper;
    @InjectMocks private IncidentHistoryService service;

    @Test
    @DisplayName("История получает независимую модель снимка инцидента")
    void recordsMappedSnapshot() {
        // Подготовка сущности и модели хранения.
        var entity = incident(IncidentStatus.DRAFT);
        var state = IncidentSnapshot.builder().id(42L).status(IncidentStatus.DRAFT).build();
        when(mapper.toStorage(entity)).thenReturn(state);
        snapshot("Снимок хранения", state);
        // Действие.
        Allure.step("Записать историю инцидента", () -> service.record(entity));
        // Проверка переданного снимка и идентификатора.
        var captured = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(history).recordChange(eq(EntityType.INCIDENT), eq(42L), captured.capture());
        equal("Проверить сохранение независимого снимка", state, captured.getValue());
    }
}
