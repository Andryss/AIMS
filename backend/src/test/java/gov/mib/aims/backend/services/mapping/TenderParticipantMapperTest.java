package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.TenderParticipantEntity;
import gov.mib.aims.backend.generated.model.TenderParticipantResponse;
import gov.mib.aims.backend.generated.model.TenderParticipantStatusApi;
import gov.mib.aims.backend.model.TenderParticipantStatus;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с тендерами")
@DisplayName("Тестирование класса TenderParticipantMapper")
class TenderParticipantMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private TenderParticipantMapper mapper;

    @Test
    @DisplayName("Страница преобразует все реквизиты сущности и сохраняет пагинацию")
    void responseAndPage() {
        // Подготовка сущности и поведения часов.
        var updatedAt = AT.plus(1, ChronoUnit.HOURS);
        var entity = new TenderParticipantEntity();
        entity.setId(7L);
        entity.setTenderId(12L);
        entity.setName("Поставщик");
        entity.setProposal("Доставка завтра");
        entity.setStatus(TenderParticipantStatus.WINNER);
        entity.setCreatedByUserId(8L);
        entity.setCreatedAt(AT);
        entity.setUpdatedAt(updatedAt);
        var page = new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(updatedAt)).thenReturn(UTC.plusHours(1));
        snapshot("Исходная сущность", entity);
        // Действие.
        var actual = Allure.step("Преобразовать страницу сущностей", () -> mapper.toListResponse(page));
        // Проверка всех полей API и метаданных.
        equal("Сравнить с ожидаемым значением: представление сущности", new TenderParticipantResponse().id(7L).tenderId(12L).name("Поставщик").proposal("Доставка завтра")
                .status(TenderParticipantStatusApi.WINNER).createdByUserId(8L).createdAt(UTC)
                .updatedAt(UTC.plusHours(1)), actual.getItems().get(0));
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

}
