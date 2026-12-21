package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.NotificationEntity;
import gov.mib.aims.backend.generated.model.NotificationItem;
import gov.mib.aims.backend.model.NotificationRecord;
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
import java.util.ArrayList;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с уведомлениями")
@DisplayName("Тестирование класса NotificationMapper")
class NotificationMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private NotificationMapper mapper;

    @Test
    @DisplayName("Прочитанное уведомление копирует ссылки и преобразует обе даты")
    void readNotification() {
        // Подготовка сохранённого уведомления и часов.
        var readAt = AT.plus(1, ChronoUnit.HOURS);
        var entity = NotificationEntity.builder().id(7L).message("Инцидент готов")
                .relatedEntities(new ArrayList<>(List.of("incident:42"))).readAt(readAt).createdAt(AT).build();
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(readAt)).thenReturn(UTC.plusHours(1));
        // Действие.
        var record = Allure.step("Получить независимую запись уведомления", () -> mapper.toRecord(entity));
        var actual = Allure.step("Преобразовать страницу уведомлений", () -> mapper.toListResponse(
                new PageImpl<>(List.of(record), PageRequest.of(1, 2), 5)));
        // Проверка полей, пагинации и копирования ссылок.
        equal("Сравнить с ожидаемым значением: уведомление", new NotificationItem().id(7L).message("Инцидент готов")
                .relatedEntities(List.of("incident:42")).read(true).readAt(UTC.plusHours(1)).createdAt(UTC), actual.getItems().get(0));
        equal("Сравнить с ожидаемым значением: запись уведомления",
                new NotificationRecord(7L, "Инцидент готов", List.of("incident:42"), true, readAt, AT), record);
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
        entity.getRelatedEntities().clear();
        equal("Сравнить с ожидаемым значением: связи независимы от сущности", List.of("incident:42"), record.relatedEntities());
    }

    @Test
    @DisplayName("Непрочитанное уведомление не получает дату прочтения")
    void unreadNotification() {
        // Подготовка сохранённого уведомления без даты прочтения.
        var entity = NotificationEntity.builder().id(7L).message("Новое сообщение").createdAt(AT).build();
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        // Действие.
        var record = Allure.step("Прочитать запись уведомления", () -> mapper.toRecord(entity));
        var actual = Allure.step("Преобразовать непрочитанное уведомление", () -> mapper.toItem(record));
        // Проверка признака и даты прочтения.
        equal("Сравнить с ожидаемым значением: прочитано", false, record.read());
        equal("Сравнить с ожидаемым значением: признак api", false, actual.getRead());
        equal("Сравнить с ожидаемым значением: дата прочтения", null, actual.getReadAt());
        verify(chronoService, never()).toOffsetDateTime((Instant) null);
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
