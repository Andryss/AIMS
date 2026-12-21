package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.generated.model.EquipmentHistorySnapshot;
import gov.mib.aims.backend.generated.model.EquipmentResponse;
import gov.mib.aims.backend.generated.model.EquipmentStatusApi;
import gov.mib.aims.backend.generated.model.EquipmentTypeApi;
import gov.mib.aims.backend.model.EquipmentStatus;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentMapper")
class EquipmentMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private EquipmentMapper mapper;

    @Test
    @DisplayName("Страница преобразует все реквизиты сущности и сохраняет пагинацию")
    void responseAndPage() {
        // Подготовка сущности и поведения часов.
        var entity = new EquipmentEntity();
        entity.setId(7L);
        entity.setType(EquipmentType.NEURALYZER);
        entity.setModel("M1");
        entity.setSerialNumber("SN-1");
        entity.setStatus(EquipmentStatus.ISSUED);
        entity.setHolderUserId(8L);
        entity.setCurrentIssueMovementId(12L);
        entity.setSourceTenderId(13L);
        entity.setCreatedAt(AT);
        var page = new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        snapshot("Исходная сущность", entity);
        // Действие.
        var actual = Allure.step("Преобразовать страницу сущностей", () -> mapper.toListResponse(page));
        // Проверка всех полей API и метаданных.
        equal("Сравнить с ожидаемым значением: представление сущности", new EquipmentResponse().id(7L).type(EquipmentTypeApi.NEURALYZER).model("M1")
                .serialNumber("SN-1").status(EquipmentStatusApi.ISSUED).holderUserId(8L)
                .currentIssueMovementId(12L).sourceTenderId(13L).createdAt(UTC), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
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

    @Test
    @DisplayName("История сохраняет снимок, автора, дату и параметры страницы")
    void history() {
        // Подготовка независимого снимка истории.
        var stored = new EquipmentHistorySnapshot().equipment(new EquipmentResponse().id(7L));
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
