package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.AppUserEntity;
import gov.mib.aims.backend.generated.model.UserSummary;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Управление пользователями")
@DisplayName("Тестирование класса UserMapper")
class UserMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    private final UserMapper mapper = new UserMapper();

    @Test
    @DisplayName("Сводка пользователя содержит идентификатор и логин")
    void summary() {
        // Подготовка данных.
        var user = AppUserEntity.builder().id(8L).login("operator").passwordHash("hidden").build();
        // Действие.
        var actual = Allure.step("Получить сводку пользователя", () -> mapper.toSummary(user));
        // Проверка представления API.
        equal("Сравнить с ожидаемым значением: сводка", new UserSummary().id(8L).login("operator"), actual);
        snapshot("Результат преобразования", actual);
    }
}
