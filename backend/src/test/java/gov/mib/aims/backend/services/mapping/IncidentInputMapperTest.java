package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.CreateIncidentRequest;
import gov.mib.aims.backend.generated.model.IncidentEventTypeApi;
import gov.mib.aims.backend.generated.model.UpdateIncidentRequest;
import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.incident.IncidentDetails;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.exception;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentInputMapper")
class IncidentInputMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    private static final LocalDateTime LOCAL = UTC.toLocalDateTime();
    @Mock private ChronoService chronoService;
    @Mock private IncidentMapper incidentMapper;
    @InjectMocks private IncidentInputMapper mapper;

    @Test
    @DisplayName("Создание и изменение нормализуют текст и точность времени одинаково")
    void normalizeRequests() {
        // Подготовка запросов и управляемых преобразований типа и времени.
        var detected = UTC.withNano(123456789);
        var local = LOCAL.withNano(123456789);
        var truncated = LOCAL.withNano(123456000);
        var create = new CreateIncidentRequest().eventType(IncidentEventTypeApi.CONTACT_SUSPECT)
                .location("  Москва  ").detectedAt(detected).description("  Описание  ").victimCount(2);
        var update = new UpdateIncidentRequest().eventType(IncidentEventTypeApi.CONTACT_SUSPECT)
                .location("  Москва  ").detectedAt(detected).description("  Описание  ").victimCount(2);
        when(incidentMapper.toModelEventType(IncidentEventTypeApi.CONTACT_SUSPECT)).thenReturn(IncidentEventType.CONTACT_SUSPECT);
        when(chronoService.toLocalDateTime(detected)).thenReturn(local);
        when(chronoService.truncate(local, ChronoUnit.MICROS)).thenReturn(truncated);
        // Действие.
        var created = Allure.step("Подготовить сведения создания", () -> mapper.from(create));
        var updated = Allure.step("Подготовить сведения изменения", () -> mapper.from(update));
        // Проверка всех нормализованных значений.
        var expected = new IncidentDetails(
                IncidentEventType.CONTACT_SUSPECT, "Москва", truncated, "Описание", 2);
        equal("Сравнить с ожидаемым значением: сведения создания", expected, created);
        equal("Сравнить с ожидаемым значением: сведения изменения", expected, updated);
        verify(chronoService, times(2)).truncate(local, ChronoUnit.MICROS);
    }

    @Test
    @DisplayName("Пустое место инцидента отклоняется до преобразования даты")
    void blankLocation() {
        // Подготовка запроса с пустым обязательным полем.
        var request = new CreateIncidentRequest().eventType(IncidentEventTypeApi.CONTACT_SUSPECT)
                .location("   ").detectedAt(UTC).description("Описание").victimCount(0);
        // Действие.
        var error = Allure.step("Отклонить пустое место инцидента", () -> assertThrows(
                BaseException.class, () -> mapper.from(request)));
        // Проверка бизнес-ошибки и отсутствия дальнейших преобразований.
        equal("Сравнить с ожидаемым значением: сообщение для пользователя", "Укажите место и описание инцидента", error.getHumanMessage());
        exception(error);
        verifyNoInteractions(chronoService);
    }
}
