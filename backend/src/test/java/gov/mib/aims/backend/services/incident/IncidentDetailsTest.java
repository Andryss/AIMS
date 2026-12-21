package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentDetails")
class IncidentDetailsTest extends BaseFunctionalTest {
    @Test
    @DisplayName("Основные сведения применяются без изменения статуса и назначений")
    void appliesAndComparesDetails() {
        // Подготовка сведений с отличиями от инцидента.
        var entity = incident(IncidentStatus.DRAFT);
        entity.setResponsibleUserId(7L);
        var details = new IncidentDetails(IncidentEventType.ATTACK_ON_PEOPLE, "Казань", NOW, "Нападение", 2);
        equal("Проверить различие сведений до применения", false, details.matches(entity));
        // Действие.
        Allure.step("Применить сведения к инциденту", () -> details.applyTo(entity));
        // Проверка полей и сохранения процессных данных.
        equal("Сравнить совпадение всех основных сведений с ожидаемым результатом", true, details.matches(entity));
        equal("Сравнить место события с ожидаемым результатом", "Казань", entity.getLocation());
        equal("Сравнить тип события с ожидаемым результатом", IncidentEventType.ATTACK_ON_PEOPLE, entity.getEventType());
        equal("Сравнить время события с ожидаемым результатом", NOW, entity.getDetectedAt());
        equal("Сравнить описание с ожидаемым результатом", "Нападение", entity.getDescription());
        equal("Сравнить число пострадавших с ожидаемым результатом", 2, entity.getVictimCount());
        equal("Проверить сохранение статуса", IncidentStatus.DRAFT, entity.getStatus());
        equal("Проверить сохранение ответственного", 7L, entity.getResponsibleUserId());
        entity.setVictimCount(3);
        equal("Проверить обнаружение изменения числа пострадавших", false, details.matches(entity));
    }
}
