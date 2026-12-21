package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.IncidentHistoryListResponse;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.HistoryRecord;
import gov.mib.aims.backend.model.IncidentSnapshot;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.history.HistoryReader;
import gov.mib.aims.backend.services.mapping.IncidentSnapshotMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("История изменений")
@DisplayName("Тестирование класса EntityHistoryQueryServiceImpl")
class EntityHistoryQueryServiceImplTest extends BaseFunctionalTest {
    @Mock private IncidentRepository repository;
    @Mock private HistoryReader reader;
    @Mock private IncidentSnapshotMapper mapper;
    @InjectMocks private EntityHistoryQueryServiceImpl service;

    @Test
    @DisplayName("История существующего инцидента преобразуется в публичную страницу")
    void listsIncidentHistory() {
        // Подготовка страницы истории и ответа маппера.
        when(repository.existsById(42L)).thenReturn(true);
        Page<HistoryRecord<IncidentSnapshot>> page = new PageImpl<>(List.of(new HistoryRecord<>(1L, null, 7L,
                IncidentSnapshot.builder().id(42L).build())));
        when(reader.read(EntityType.INCIDENT, 42L, 0, 10, IncidentSnapshot.class)).thenReturn(page);
        var response = new IncidentHistoryListResponse();
        when(mapper.toHistoryListResponse(page)).thenReturn(response);
        snapshot("История", page.getContent());
        // Действие.
        var actual = Allure.step("Прочитать историю инцидента", () -> service.listIncidentHistory(42L, 0, 10));
        // Проверка ответа и переданного типа снимка.
        equal("Сравнить ответ истории с ожидаемым результатом", response, actual);
        verify(mapper).toHistoryListResponse(page);
    }

    @Test
    @DisplayName("Для отсутствующего инцидента история не читается")
    void rejectsMissingIncident() {
        // Подготовка отсутствующего инцидента: репозиторий возвращает false.
        // Действие.
        var error = Allure.step("Прочитать историю отсутствующего инцидента", () -> assertThrows(BaseException.class,
                () -> service.listIncidentHistory(42L, 0, 10)));
        // Проверка отказа и отсутствия чтения истории.
        equal("Сравнить причину отказа с ожидаемым результатом", "incident.not_found", error.getMessage());
        verifyNoInteractions(reader, mapper);
    }
}
