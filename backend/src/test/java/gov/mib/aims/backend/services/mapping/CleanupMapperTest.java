package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.CleanupReportEntity;
import gov.mib.aims.backend.generated.model.CleanupReportResponse;
import gov.mib.aims.backend.generated.model.CleanupStatusApi;
import gov.mib.aims.backend.model.CleanupStatus;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.when;

@Feature("Очистка последствий")
@DisplayName("Тестирование класса CleanupMapper")
class CleanupMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    private static final LocalDateTime LOCAL = UTC.toLocalDateTime();
    @Mock private ChronoService chronoService;
    @InjectMocks private CleanupMapper mapper;

    @Test
    @DisplayName("Отчёт очистки сохраняет реквизиты и независимые вложения")
    void response() {
        // Подготовка данных и часов.
        var entity = CleanupReportEntity.builder().id(7L).incidentId(42L).description("Очищено")
                .attachmentFileIds(new ArrayList<>(List.of(11L))).createdByUserId(8L).createdAt(LOCAL).build();
        when(chronoService.toOffsetDateTime(LOCAL)).thenReturn(UTC);
        // Действие.
        var actual = Allure.step("Преобразовать отчёт очистки", () -> mapper.toReportResponse(entity));
        // Проверка всех полей и независимости списка.
        equal("Сравнить с ожидаемым значением: отчёт", new CleanupReportResponse().id(7L).incidentId(42L).description("Очищено")
                .attachmentFileIds(List.of(11L)).createdByUserId(8L).createdAt(UTC), actual);
        entity.getAttachmentFileIds().clear();
        equal("Сравнить с ожидаемым значением: вложения сохранены", List.of(11L), actual.getAttachmentFileIds());
    }

    @Test
    @DisplayName("Каждый статус очистки API имеет доменное соответствие")
    void statuses() {
        // Подготовка перечня статусов API.
        var statuses = CleanupStatusApi.values();
        // Действие и проверка каждого соответствия.
        for (var status : statuses) {
            var actual = Allure.step("Преобразовать статус " + status, () -> mapper.toModelCleanupStatus(status));
            equal("Сравнить с ожидаемым значением: доменный статус", CleanupStatus.valueOf(status.name()), actual);
        }
    }
}
