package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.DetentionRequestEntity;
import gov.mib.aims.backend.generated.model.DetentionRequestHistoryEntry;
import gov.mib.aims.backend.generated.model.DetentionRequestHistorySnapshot;
import gov.mib.aims.backend.generated.model.DetentionRequestResponse;
import gov.mib.aims.backend.generated.model.DetentionRequestStatusApi;
import gov.mib.aims.backend.model.DetentionRequestStatus;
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
import java.time.temporal.ChronoUnit;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с заключениями")
@DisplayName("Тестирование класса DetentionRequestMapper")
class DetentionRequestMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    @Mock private ChronoService chronoService;
    @InjectMocks private DetentionRequestMapper mapper;

    @Test
    @DisplayName("Заявка под стражей получает плановую дату освобождения")
    void responseAndPage() {
        // Подготовка заявки и зависимых преобразований дат.
        var admittedAt = AT.plus(2, ChronoUnit.HOURS);
        var updatedAt = AT.plus(3, ChronoUnit.HOURS);
        var entity = request();
        entity.setAdmittedAt(admittedAt);
        entity.setUpdatedAt(updatedAt);
        var planned = admittedAt.plus(7, ChronoUnit.DAYS);
        when(chronoService.plus(admittedAt, 7, ChronoUnit.DAYS)).thenReturn(planned);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        when(chronoService.toOffsetDateTime(admittedAt)).thenReturn(UTC.plusHours(2));
        when(chronoService.toOffsetDateTime(updatedAt)).thenReturn(UTC.plusHours(3));
        when(chronoService.toOffsetDateTime(planned)).thenReturn(planned.atOffset(ZoneOffset.UTC));
        when(chronoService.toOffsetDateTime((Instant) null)).thenReturn(null);
        var page = new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5);
        // Действие.
        var actual = Allure.step("Преобразовать страницу заявок", () -> mapper.toListResponse(page));
        // Проверка всех реквизитов и расчёта планового освобождения.
        equal("Сравнить с ожидаемым значением: заявка", new DetentionRequestResponse().id(7L).incidentId(42L).subjectName("Субъект")
                .subjectDescription("Описание").alienId(6L).durationDays(7).status(DetentionRequestStatusApi.IN_CUSTODY)
                .createdByUserId(8L).reviewedByUserId(9L).createdAt(UTC)
                .updatedAt(UTC.plusHours(3)).admittedAt(UTC.plusHours(2))
                .plannedReleaseAt(planned.atOffset(ZoneOffset.UTC)), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
        verify(chronoService).plus(admittedAt, 7, ChronoUnit.DAYS);
    }

    @Test
    @DisplayName("До прибытия под стражу плановая дата освобождения отсутствует")
    void withoutAdmission() {
        // Подготовка заявки до прибытия.
        var entity = request();
        entity.setStatus(DetentionRequestStatus.ACCEPTED);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        // Действие.
        var actual = Allure.step("Преобразовать ожидающую заявку", () -> mapper.toResponse(entity));
        // Проверка отсутствующих дат.
        equal("Сравнить с ожидаемым значением: статус", DetentionRequestStatusApi.ACCEPTED, actual.getStatus());
        equal("Сравнить с ожидаемым значением: дата прибытия", null, actual.getAdmittedAt());
        equal("Сравнить с ожидаемым значением: дата освобождения", null, actual.getReleasedAt());
        equal("Сравнить с ожидаемым значением: плановая дата", null, actual.getPlannedReleaseAt());
        verify(chronoService).plus(null, 7, ChronoUnit.DAYS);
    }

    @Test
    @DisplayName("История заключения сохраняет автора, дату и снимок заявки")
    void history() {
        // Подготовка снимка истории.
        var stored = new DetentionRequestHistorySnapshot().request(new DetentionRequestResponse().id(7L))
                .transitionComment("Принять под стражу");
        var page = new PageImpl<>(List.of(new HistoryRecord<>(17L, AT, 8L, stored)), PageRequest.of(1, 2), 5);
        when(chronoService.toOffsetDateTime(AT)).thenReturn(UTC);
        // Действие.
        var actual = Allure.step("Преобразовать историю заключения", () -> mapper.toHistoryListResponse(page));
        // Проверка аудита и пагинации.
        equal("Сравнить с ожидаемым значением: запись истории", new DetentionRequestHistoryEntry().id(17L).changedAt(UTC).changedByUserId(8L)
                .snapshot(stored), actual.getItems().get(0));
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

    private DetentionRequestEntity request() {
        var entity = new DetentionRequestEntity();
        entity.setId(7L);
        entity.setIncidentId(42L);
        entity.setSubjectName("Субъект");
        entity.setSubjectDescription("Описание");
        entity.setAlienId(6L);
        entity.setDurationDays(7);
        entity.setStatus(DetentionRequestStatus.IN_CUSTODY);
        entity.setCreatedByUserId(8L);
        entity.setReviewedByUserId(9L);
        entity.setCreatedAt(AT);
        entity.setUpdatedAt(AT);
        return entity;
    }
}
