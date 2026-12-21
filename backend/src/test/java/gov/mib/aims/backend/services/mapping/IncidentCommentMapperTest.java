package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.IncidentCommentEntity;
import gov.mib.aims.backend.generated.model.IncidentCommentResponse;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentCommentMapper")
class IncidentCommentMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private IncidentCommentMapper mapper;

    @Test
    @DisplayName("Страница комментариев содержит текст, автора и дату")
    void responseAndPage() {
        // Подготовка данных и часов.
        var entity = IncidentCommentEntity.builder().id(7L).incidentId(42L).authorUserId(8L)
                .text("Сведения уточнены").createdAt(AT).build();
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        var page = new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5);
        // Действие.
        var actual = Allure.step("Преобразовать страницу комментариев", () -> mapper.toListResponse(page));
        // Проверка всех полей и пагинации.
        equal("Сравнить с ожидаемым значением: комментарий", new IncidentCommentResponse().id(7L).incidentId(42L).authorUserId(8L)
                .text("Сведения уточнены").createdAt(UTC), actual.getItems().get(0));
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
