package gov.mib.aims.backend.services.dbqueue.processor;

import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.Role;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.notification.NotificationDispatcher;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import ru.yoomoney.tech.dbqueue.api.TaskExecutionResult;
import java.util.List;
import java.util.Optional;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Feature("Асинхронные уведомления")
@DisplayName("Тестирование класса NotifyAnalystsReanalysisRequiredProcessor")
class NotifyAnalystsReanalysisRequiredProcessorTest extends BaseFunctionalTest {
    @Mock private IncidentRepository incidents;
    @Mock private NotificationDispatcher notificationDispatcher;
    @InjectMocks private NotifyAnalystsReanalysisRequiredProcessor processor;

    @ParameterizedTest(name = "{displayName}: инцидент существует={0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("Уведомление отправляется адресатам только для существующего инцидента")
    void dispatchesExistingIncident(boolean exists) {
        // Подготовка данных и поведения зависимостей.
        when(incidents.existsById(42L)).thenReturn(exists);
        var payload = new NotifyAnalystsReanalysisRequiredPayload(42L, "добавить снимок");
        // Вызов.
        var result = Allure.step("Обработать задачу для инцидента 42", () -> processor.execute(payload));
        // Проверки адресата, текста и отсутствия доставки для пропавшего инцидента.
        equal("Сравнить результат обработки с завершением задачи", TaskExecutionResult.finish().getActionType(), result.getActionType());
        Allure.step("Проверить адресатов и сообщение уведомления", () -> {
            if (exists) {
                verify(notificationDispatcher).sendToRole(Role.ANALYST, "По инциденту №42 требуется повторный анализ: добавить снимок", EntityType.INCIDENT, 42L);
            } else {
                verifyNoInteractions(notificationDispatcher);
            }
        });
    }
}
