package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.generated.model.TenderHistorySnapshot;
import gov.mib.aims.backend.generated.model.TenderResponse;
import gov.mib.aims.backend.generated.model.TenderStatusApi;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.HistoryRecord;
import gov.mib.aims.backend.model.TenderStatus;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с тендерами")
@DisplayName("Тестирование класса TenderMapper")
class TenderMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private TenderMapper mapper;

    @Test
    @DisplayName("Страница преобразует все реквизиты сущности и сохраняет пагинацию")
    void responseAndPage() {
        // Подготовка сущности и поведения часов.
        var completedAt = AT.plus(2, ChronoUnit.HOURS);
        var updatedAt = AT.plus(3, ChronoUnit.HOURS);
        var entity = new TenderEntity();
        entity.setId(7L);
        entity.setEquipmentType(EquipmentType.NEUTRALIZER);
        entity.setQuantity(3);
        entity.setConditions("Доставка завтра");
        entity.setIncidentId(42L);
        entity.setEquipmentMovementId(12L);
        entity.setStatus(TenderStatus.COMPLETED);
        entity.setCreatedByUserId(8L);
        entity.setCreatedAt(AT);
        entity.setUpdatedAt(updatedAt);
        entity.setCompletedAt(completedAt);
        var page = new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(completedAt)).thenReturn(UTC.plusHours(2));
        when(chronoService.toOffsetDateTime(updatedAt)).thenReturn(UTC.plusHours(3));
        snapshot("Исходная сущность", entity);
        // Действие.
        var actual = Allure.step("Преобразовать страницу сущностей", () -> mapper.toListResponse(page, Map.of(7L, 14L)));
        // Проверка всех полей API и метаданных.
        equal("Сравнить с ожидаемым значением: представление сущности", new TenderResponse().id(7L).winnerParticipantId(14L).equipmentType(EquipmentTypeApi.NEUTRALIZER)
                .quantity(3).conditions("Доставка завтра").incidentId(42L).equipmentMovementId(12L)
                .status(TenderStatusApi.COMPLETED).createdByUserId(8L).createdAt(UTC)
                .updatedAt(UTC.plusHours(3)).completedAt(UTC.plusHours(2)), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
    }

    @Test
    @DisplayName("Пустая страница сохраняет параметры запроса и нулевые итоги")
    void emptyPage() {
        // Подготовка данных: пустая страница с явными параметрами.
        // Действие: сформировать ответ API.
        var actual = Allure.step("Преобразовать пустую страницу", () -> mapper.toListResponse(Page.empty(PageRequest.of(1, 2)), Map.of()));
        // Проверка метаданных и отсутствия элементов.
        equal("Проверить ожидаемый состав элементов страницы", List.of(), actual.getItems());
        equal("Сравнить номер страницы с 1 и её размер с 2", List.of(1, 2), List.of(actual.getPage(), actual.getSize()));
        equal("Сравнить общее количество записей и страниц с нулём", List.of(0L, 0), List.of(actual.getTotalElements(), actual.getTotalPages()));
        verifyNoInteractions(chronoService);
    }

    @Test
    @DisplayName("История сохраняет снимок, автора, дату и параметры страницы")
    void history() {
        // Подготовка независимого снимка истории.
        var stored = new TenderHistorySnapshot().tender(new TenderResponse().id(7L));
        var page = new PageImpl<>(List.of(new HistoryRecord<>(17L, AT, 8L, stored)), PageRequest.of(1, 2), 5);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        // Действие.
        var actual = Allure.step("Преобразовать страницу истории", () -> mapper.toHistoryListResponse(page));
        // Проверка записи аудита и пагинации.
        equal("Сравнить с ожидаемым значением: идентификатор записи", 17L, actual.getItems().get(0).getId());
        equal("Сравнить с ожидаемым значением: автор изменения", 8L, actual.getItems().get(0).getChangedByUserId());
        equal("Сравнить с ожидаемым значением: время изменения", UTC, actual.getItems().get(0).getChangedAt());
        equal("Сравнить с ожидаемым значением: снимок", stored, actual.getItems().get(0).getSnapshot());
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
    }
}
