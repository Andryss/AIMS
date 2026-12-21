package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.model.IncidentEventType;
import gov.mib.aims.backend.model.IncidentThreatAssessment.*;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentThreatCalculator")
class IncidentThreatCalculatorTest extends BaseFunctionalTest {
    @InjectMocks private IncidentThreatCalculator calculator;

    @Test
    @DisplayName("Тип события изменяет базовую угрозу с объяснением каждого вклада")
    void calculatesAllEventTypes() {
        // Подготовка ожидаемых поправок независимо от реализации калькулятора.
        Map<IncidentEventType, Integer> adjustments = Map.of(
                IncidentEventType.UNIDENTIFIED_SIGHTING, -1, IncidentEventType.CONTACT_SUSPECT, 0,
                IncidentEventType.ALIEN_ARTIFACT, 0, IncidentEventType.ALIEN_CAPTURE, 0,
                IncidentEventType.ILLEGAL_UFO_LANDING, 1, IncidentEventType.MEMORY_ANOMALY, 1,
                IncidentEventType.PROPERTY_DAMAGE, 1, IncidentEventType.ATTACK_ON_PEOPLE, 2,
                IncidentEventType.BIOLOGICAL_CONTAMINATION, 2, IncidentEventType.CRITICAL_INFRASTRUCTURE_DISRUPTION, 2);
        snapshot("Ожидаемые поправки событий", adjustments);
        for (var entry : adjustments.entrySet()) {
            // Действие.
            var result = Allure.step("Рассчитать угрозу для " + entry.getKey(), () -> calculator.calculate(entry.getKey(), null, null));
            // Проверка уровня и объяснения расчёта.
            equal("Сравнить с ожидаемым результатом уровень угрозы для " + entry.getKey(), 3 + entry.getValue(), result.calculatedThreatLevel());
            equal("Сравнить вклады критериев с ожидаемым результатом", List.of(new Contribution(Criterion.DEFAULT_THREAT, 3),
                    new Contribution(Criterion.EVENT_TYPE, entry.getValue()), new Contribution(Criterion.VICTIMS, 0)), result.contributions());
        }
    }

    @Test
    @DisplayName("Пострадавшие повышают угрозу, итог ограничен шкалой от одного до десяти")
    void appliesVictimBandsAndClamps() {
        // Подготовка граничных количеств пострадавших и ожидаемых поправок.
        var counts = List.of(0, 1, 2, 3, 9, 10);
        var adjustments = List.of(0, 1, 1, 2, 2, 3);
        for (int i = 0; i < counts.size(); i++) {
            int index = i;
            // Действие.
            var result = Allure.step("Рассчитать угрозу для числа пострадавших " + counts.get(i),
                    () -> calculator.calculate(IncidentEventType.CONTACT_SUSPECT, counts.get(index), 4));
            // Проверка уровня и вклада известного вида.
            equal("Сравнить уровень по пострадавшим с ожидаемым результатом", 4 + adjustments.get(i), result.calculatedThreatLevel());
            equal("Сравнить базовый вклад вида с ожидаемым результатом", new Contribution(Criterion.ALIEN_THREAT, 4), result.contributions().get(0));
        }
        // Действие для обеих границ шкалы.
        var minimum = Allure.step("Проверить нижнюю границу угрозы", () -> calculator.calculate(IncidentEventType.UNIDENTIFIED_SIGHTING, 0, 1));
        var maximum = Allure.step("Проверить верхнюю границу угрозы", () -> calculator.calculate(IncidentEventType.ATTACK_ON_PEOPLE, 10, 10));
        // Проверка ограничений шкалы.
        equal("Сравнить минимум угрозы с ожидаемым результатом", 1, minimum.calculatedThreatLevel());
        equal("Сравнить максимум угрозы с ожидаемым результатом", 10, maximum.calculatedThreatLevel());
        equal("Проверить сохранение вкладов до ограничения шкалы", List.of(new Contribution(Criterion.ALIEN_THREAT, 10),
                new Contribution(Criterion.EVENT_TYPE, 2), new Contribution(Criterion.VICTIMS, 3)), maximum.contributions());
    }
}
