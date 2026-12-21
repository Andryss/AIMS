package gov.mib.aims.backend.services.incident.status.precondition;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.EquipmentMovementStatus;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.repository.EquipmentMovementRepository;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.services.incident.IncidentTransitionContext;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса EquipmentReturnedPrecondition")
class EquipmentReturnedPreconditionTest extends BaseFunctionalTest {
    @Mock private EquipmentMovementRepository movements;
    @Mock private EquipmentRepository equipment;
    @InjectMocks private EquipmentReturnedPrecondition condition;

    @Test
    @DisplayName("Открытые движения и выданное оборудование блокируют завершение")
    void rejectsOpenMovementAndIssuedEquipment() {
        // Подготовка незавершённых движений.
        var context = new IncidentTransitionContext(incident(IncidentStatus.EXECUTING), null);
        var statuses = List.of(EquipmentMovementStatus.PENDING, EquipmentMovementStatus.PROCESSING);
        when(movements.existsByIncidentIdAndStatusIn(42L, statuses)).thenReturn(true);
        // Действие.
        var movementError = Allure.step("Завершить инцидент с открытым движением", () -> assertThrows(BaseException.class,
                () -> condition.check(context)));
        // Проверка отказа без дальнейшего чтения оборудования.
        equal("Сравнить код конфликта движений с ожидаемым результатом", 409, movementError.getCode());
        verifyNoInteractions(equipment);
        // Подготовка выданного оборудования и действие.
        when(movements.existsByIncidentIdAndStatusIn(42L, statuses)).thenReturn(false);
        when(equipment.existsIssuedByIncidentId(42L)).thenReturn(true);
        var issuedError = Allure.step("Завершить инцидент с выданным оборудованием", () -> assertThrows(BaseException.class,
                () -> condition.check(context)));
        // Проверка конфликта оборудования.
        equal("Сравнить код конфликта оборудования с ожидаемым результатом", 409, issuedError.getCode());
        // Подготовка возвращённого оборудования и действие.
        when(equipment.existsIssuedByIncidentId(42L)).thenReturn(false);
        var before = snapshot("Инцидент", context.incident());
        Allure.step("Проверить инцидент после возврата оборудования", () -> condition.check(context));
        // Проверка неизменности инцидента.
        equal("Проверить неизменность состояния", before, snapshot("После проверки", context.incident()));
    }
}
