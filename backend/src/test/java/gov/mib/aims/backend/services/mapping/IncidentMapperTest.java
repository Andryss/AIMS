package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.generated.model.CleanupStatusApi;
import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.generated.model.IncidentResponse;
import gov.mib.aims.backend.generated.model.IncidentStatusApi;
import gov.mib.aims.backend.model.CleanupStatus;
import gov.mib.aims.backend.model.IncidentEventType;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentMapper")
class IncidentMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    private static final LocalDateTime LOCAL = UTC.toLocalDateTime();
    @Mock private ChronoService chronoService;
    @InjectMocks private IncidentMapper mapper;

    @Test
    @DisplayName("Инцидент преобразует реквизиты, назначения, очистку и временные метки")
    void responseAndPage() {
        // Подготовка полного инцидента и часов.
        var createdAt = LOCAL.plusHours(1);
        var updatedAt = LOCAL.plusHours(2);
        var entity = FunctionalTestFixtures.incident(IncidentStatus.EXECUTING);
        entity.setDetectedAt(LOCAL);
        entity.setCreatedAt(createdAt);
        entity.setUpdatedAt(updatedAt);
        entity.setAlienId(6L);
        entity.setResponsibleUserId(8L);
        entity.setExecutorUserIds(new ArrayList<>(List.of(9L)));
        entity.setCleanupStatus(CleanupStatus.EXECUTION);
        entity.setCleanupReportId(12L);
        entity.setMonitoringAlertId(13L);
        when(chronoService.toOffsetDateTime(LOCAL)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(createdAt)).thenReturn(UTC.plusHours(1));
        when(chronoService.toOffsetDateTime(updatedAt)).thenReturn(UTC.plusHours(2));
        snapshot("Исходный инцидент", entity);
        // Действие.
        var actual = Allure.step("Преобразовать страницу инцидентов", () -> mapper.toListResponse(
                new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5)));
        // Проверка каждого публичного реквизита и независимости списков.
        equal("Сравнить с ожидаемым значением: инцидент", new IncidentResponse().id(42L).status(IncidentStatusApi.EXECUTING)
                .eventType(IncidentEventTypeApi.CONTACT_SUSPECT).location("Москва").detectedAt(UTC)
                .description("Замечен неизвестный объект").victimCount(0).threatLevel(3)
                .attachmentFileIds(List.of(101L, 102L)).createdAt(UTC.plusHours(1)).updatedAt(UTC.plusHours(2)).alienId(6L)
                .responsibleUserId(8L).executorUserIds(List.of(9L)).cleanupStatus(CleanupStatusApi.EXECUTION)
                .cleanupReportId(12L).monitoringAlertId(13L), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
        entity.getExecutorUserIds().clear();
        entity.getAttachmentFileIds().clear();
        equal("Сравнить с ожидаемым значением: исполнители сохранены", List.of(9L), actual.getItems().get(0).getExecutorUserIds());
        equal("Сравнить с ожидаемым значением: вложения сохранены", List.of(101L, 102L), actual.getItems().get(0).getAttachmentFileIds());
    }

    @Test
    @DisplayName("Отсутствующие исполнители и статус очистки остаются допустимыми")
    void absentAssignments() {
        // Подготовка инцидента без назначений.
        var entity = FunctionalTestFixtures.incident(IncidentStatus.DRAFT);
        entity.setExecutorUserIds(null);
        // Действие.
        var actual = Allure.step("Преобразовать инцидент без исполнителей", () -> mapper.toResponse(entity));
        // Проверка необязательных реквизитов.
        equal("Сравнить с ожидаемым значением: исполнители", List.of(), actual.getExecutorUserIds());
        equal("Сравнить с ожидаемым значением: очистка", null, actual.getCleanupStatus());
    }

    @Test
    @DisplayName("Все статусы и типы событий сохраняют значение при преобразовании API и модели")
    void enumConversions() {
        // Подготовка перечней доменных значений.
        // Действие и проверка соответствий в обе стороны.
        Allure.step("Преобразовать все статусы и типы событий", () -> {
            for (var status : IncidentStatus.values()) {
                equal("Сравнить с ожидаемым значением: статус api " + status, IncidentStatusApi.valueOf(status.name()), mapper.toApiStatus(status));
                equal("Сравнить с ожидаемым значением: статус модели " + status, status, mapper.toModelStatus(IncidentStatusApi.valueOf(status.name())));
            }
            for (var event : IncidentEventType.values()) {
                equal("Сравнить с ожидаемым значением: событие api " + event, IncidentEventTypeApi.valueOf(event.name()), mapper.toApiEventType(event));
                equal("Сравнить с ожидаемым значением: событие модели " + event, event, mapper.toModelEventType(IncidentEventTypeApi.valueOf(event.name())));
            }
            for (var status : CleanupStatus.values()) {
                equal("Сравнить с ожидаемым значением: очистка api " + status, CleanupStatusApi.valueOf(status.name()), mapper.toApiCleanupStatus(status));
            }
        });
    }

    @Test
    @DisplayName("Пустая страница сохраняет параметры запроса и нулевые итоги")
    void emptyPage() {
        // Подготовка данных: пустая страница с явными параметрами.
        // Действие: сформировать ответ API.
        var actual = Allure.step("Преобразовать пустую страницу", () -> mapper.toListResponse(Page.empty(PageRequest.of(1, 2))));
        // Проверка метаданных и отсутствия элементов.
        equal("Проверить ожидаемый состав элементов страницы", List.of(), actual.getItems());
        equal("Сравнить номер страницы с 1 и её размер с 2", List.of(1, 2), List.of(actual.getPage(), actual.getSize()));
        equal("Сравнить общее количество записей и страниц с нулём", List.of(0L, 0), List.of(actual.getTotalElements(), actual.getTotalPages()));
        verifyNoInteractions(chronoService);
    }

}
