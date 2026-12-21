package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.generated.model.CleanupStatusApi;
import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.generated.model.IncidentHistoryEntry;
import gov.mib.aims.backend.generated.model.IncidentHistorySnapshot;
import gov.mib.aims.backend.generated.model.IncidentStatusApi;
import gov.mib.aims.backend.model.CleanupStatus;
import gov.mib.aims.backend.model.HistoryRecord;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.IncidentSnapshot;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import gov.mib.aims.backend.support.FunctionalTestFixtures;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentSnapshotMapper")
class IncidentSnapshotMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    private static final LocalDateTime LOCAL = UTC.toLocalDateTime();
    @Mock private ChronoService chronoService;
    @Mock private IncidentMapper incidentMapper;
    @InjectMocks private IncidentSnapshotMapper mapper;

    @Test
    @DisplayName("Снимок хранения сохраняет все реквизиты и не зависит от коллекций сущности")
    void storageSnapshot() {
        // Подготовка исходного инцидента.
        var entity = FunctionalTestFixtures.incident(IncidentStatus.EXECUTING);
        entity.setAlienId(6L);
        entity.setResponsibleUserId(8L);
        entity.setExecutorUserIds(new ArrayList<>(List.of(9L)));
        entity.setCleanupStatus(CleanupStatus.EXECUTION);
        entity.setCleanupReportId(12L);
        entity.setMonitoringAlertId(13L);
        var expected = new IncidentSnapshot(42L, IncidentStatus.EXECUTING, IncidentEventType.CONTACT_SUSPECT,
                "Москва", entity.getDetectedAt(), "Замечен неизвестный объект", 0, 3, List.of(101L, 102L),
                6L, CleanupStatus.EXECUTION, 12L, 8L, List.of(9L), 5L, 13L, entity.getCreatedAt(), entity.getUpdatedAt());
        // Действие.
        var actual = Allure.step("Создать снимок хранения", () -> mapper.toStorage(entity));
        // Проверка всех реквизитов и независимости коллекций.
        equal("Сравнить с ожидаемым значением: снимок хранения", expected, actual);
        snapshot("Сохранённые реквизиты", actual);
        entity.getAttachmentFileIds().clear();
        entity.getExecutorUserIds().clear();
        equal("Сравнить с ожидаемым значением: вложения снимка", List.of(101L, 102L), actual.attachmentFileIds());
        equal("Сравнить с ожидаемым значением: исполнители снимка", List.of(9L), actual.executorUserIds());
        verifyNoInteractions(chronoService, incidentMapper);
    }

    @Test
    @DisplayName("Публичная история преобразует снимок, автора, дату и параметры страницы")
    void history() {
        // Подготовка снимка и преобразований соседних компонентов.
        var stored = new IncidentSnapshot(42L, IncidentStatus.EXECUTING, IncidentEventType.CONTACT_SUSPECT,
                "Москва", LOCAL, "Описание", 2, 4, List.of(11L), 6L, CleanupStatus.EXECUTION,
                12L, 8L, List.of(9L), 5L, 13L, LOCAL, LOCAL);
        when(incidentMapper.toApiStatus(IncidentStatus.EXECUTING)).thenReturn(IncidentStatusApi.EXECUTING);
        when(incidentMapper.toApiEventType(IncidentEventType.CONTACT_SUSPECT)).thenReturn(IncidentEventTypeApi.CONTACT_SUSPECT);
        when(incidentMapper.toApiCleanupStatus(CleanupStatus.EXECUTION)).thenReturn(CleanupStatusApi.EXECUTION);
        when(chronoService.toOffsetDateTime(LOCAL)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        var page = new PageImpl<>(List.of(new HistoryRecord<>(17L, AT, 8L, stored)), PageRequest.of(1, 2), 5);
        // Действие.
        var actual = Allure.step("Преобразовать историю инцидента", () -> mapper.toHistoryListResponse(page));
        // Проверка снимка и реквизитов аудита.
        var expected = new IncidentHistorySnapshot().status(IncidentStatusApi.EXECUTING)
                .eventType(IncidentEventTypeApi.CONTACT_SUSPECT).location("Москва").detectedAt(UTC)
                .description("Описание").victimCount(2).threatLevel(4).attachmentFileIds(List.of(11L))
                .alienId(6L).responsibleUserId(8L).executorUserIds(List.of(9L))
                .cleanupStatus(CleanupStatusApi.EXECUTION).cleanupReportId(12L);
        equal("Сравнить с ожидаемым значением: запись истории", new IncidentHistoryEntry().id(17L).changedAt(UTC).changedByUserId(8L)
                .snapshot(expected), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
    }
}
