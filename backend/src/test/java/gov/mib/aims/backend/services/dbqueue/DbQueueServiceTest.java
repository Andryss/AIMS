package gov.mib.aims.backend.services.dbqueue;

import gov.mib.aims.backend.config.dbqueue.QueueProducerBase;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyAnalystsIncidentReadyPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyAnalystsIncidentReadyProcessor;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyCleanupCompletedPayload;
import gov.mib.aims.backend.services.dbqueue.processor.NotifyCleanupCompletedProcessor;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import ru.yoomoney.tech.dbqueue.api.EnqueueParams;
import java.util.List;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.mockito.Mockito.*;

@Feature("Асинхронные уведомления")
@DisplayName("Тестирование класса DbQueueService")
class DbQueueServiceTest extends BaseFunctionalTest {
    @Mock private QueueProducerBase<NotifyAnalystsIncidentReadyPayload> producer;
    @Mock private QueueProducerBase<NotifyCleanupCompletedPayload> otherProducer;

    @Test
    @DisplayName("Фасад выбирает производителя по классу обработчика и передаёт payload")
    void dispatchesToMatchingProducer() {
        // Подготовка.
        doReturn(NotifyAnalystsIncidentReadyProcessor.class).when(producer).getProcessorClass();
        doReturn(NotifyCleanupCompletedProcessor.class).when(otherProducer).getProcessorClass();
        var service = new DbQueueService(List.of(otherProducer, producer));
        var payload = new NotifyAnalystsIncidentReadyPayload(42L);
        // Вызов.
        Allure.step("Поставить задачу аналитикам для инцидента 42", () ->
                service.produceTask(NotifyAnalystsIncidentReadyProcessor.class, payload));
        // Проверки.
        var captured = ArgumentCaptor.forClass(EnqueueParams.class);
        Allure.step("Проверить передачу задачи подходящему производителю", () -> verify(producer).enqueue(captured.capture()));
        equal("Сравнить payload с исходной задачей", payload, captured.getValue().getPayload());
        Allure.step("Проверить отсутствие постановки задачи в очередь очистки", () ->
                verify(otherProducer, never()).enqueue(any()));
    }
}
