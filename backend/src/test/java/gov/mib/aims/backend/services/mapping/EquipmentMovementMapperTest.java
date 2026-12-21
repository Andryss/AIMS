package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.EquipmentMovementEntity;
import gov.mib.aims.backend.generated.model.EquipmentMovementHistoryEntry;
import gov.mib.aims.backend.generated.model.EquipmentMovementHistorySnapshot;
import gov.mib.aims.backend.generated.model.EquipmentMovementOperationApi;
import gov.mib.aims.backend.generated.model.EquipmentMovementResponse;
import gov.mib.aims.backend.generated.model.EquipmentMovementStatusApi;
import gov.mib.aims.backend.generated.model.EquipmentResponse;
import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.model.EquipmentMovementOperation;
import gov.mib.aims.backend.model.EquipmentMovementStatus;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.HistoryRecord;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentMovementMapper")
class EquipmentMovementMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private EquipmentMovementMapper mapper;

    @Test
    @DisplayName("Завершённое движение содержит реквизиты заявки и выбранное оборудование")
    void completedMovement() {
        // Подготовка данных и часов.
        var completedAt = AT.plus(1, ChronoUnit.HOURS);
        var entity = movement();
        entity.setCompletedAt(completedAt);
        var equipment = List.of(new EquipmentResponse().id(21L).model("M1"));
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(completedAt)).thenReturn(UTC.plusHours(1));
        // Действие.
        var actual = Allure.step("Преобразовать завершённое движение", () -> mapper.toResponse(entity, equipment));
        // Проверка всех реквизитов и результата выбора оборудования.
        equal("Сравнить с ожидаемым значением: заявка на движение", new EquipmentMovementResponse().id(7L)
                .operation(EquipmentMovementOperationApi.ISSUE).status(EquipmentMovementStatusApi.COMPLETED)
                .equipmentType(EquipmentTypeApi.NEURALYZER).quantity(1).incidentId(42L).responsibleUserId(8L)
                .sourceIssueMovementId(12L).createdByUserId(9L).comment("Выдать агенту").createdAt(UTC)
                .completedAt(UTC.plusHours(1)).equipment(equipment), actual);
        var page = new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5);
        var list = Allure.step("Собрать страницу готовых ответов", () -> mapper.toListResponse(page, List.of(actual)));
        equal("Проверить ожидаемый состав элементов страницы", List.of(actual), list.getItems());
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3), List.of(list.getPage(), list.getSize(), list.getTotalElements(), list.getTotalPages()));
    }

    @Test
    @DisplayName("Незавершённое движение не получает дату завершения")
    void pendingMovement() {
        // Подготовка заявки без даты завершения.
        var entity = movement();
        entity.setStatus(EquipmentMovementStatus.PENDING);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        // Действие.
        var actual = Allure.step("Преобразовать незавершённое движение", () -> mapper.toResponse(entity, List.of()));
        // Проверка отсутствующей даты и пустого списка оборудования.
        equal("Сравнить с ожидаемым значением: дата завершения", null, actual.getCompletedAt());
        equal("Сравнить с ожидаемым значением: статус", EquipmentMovementStatusApi.PENDING, actual.getStatus());
        equal("Сравнить с ожидаемым значением: оборудование", List.of(), actual.getEquipment());
        verify(chronoService, never()).toOffsetDateTime((Instant) null);
    }

    @Test
    @DisplayName("История движения сохраняет снимок и сведения об изменении")
    void history() {
        // Подготовка независимого снимка.
        var stored = new EquipmentMovementHistorySnapshot().transitionComment("Одобрено")
                .movement(new EquipmentMovementResponse().id(7L));
        var page = new PageImpl<>(List.of(new HistoryRecord<>(17L, AT, 8L, stored)), PageRequest.of(1, 2), 5);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        // Действие.
        var actual = Allure.step("Преобразовать историю движения", () -> mapper.toHistoryListResponse(page));
        // Проверка записи и метаданных.
        equal("Сравнить с ожидаемым значением: запись истории", new EquipmentMovementHistoryEntry().id(17L).changedAt(UTC)
                .changedByUserId(8L).snapshot(stored), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
    }

    private EquipmentMovementEntity movement() {
        var entity = new EquipmentMovementEntity();
        entity.setId(7L);
        entity.setOperation(EquipmentMovementOperation.ISSUE);
        entity.setStatus(EquipmentMovementStatus.COMPLETED);
        entity.setEquipmentType(EquipmentType.NEURALYZER);
        entity.setQuantity(1);
        entity.setIncidentId(42L);
        entity.setResponsibleUserId(8L);
        entity.setSourceIssueMovementId(12L);
        entity.setCreatedByUserId(9L);
        entity.setComment("Выдать агенту");
        entity.setCreatedAt(AT);
        return entity;
    }
}
