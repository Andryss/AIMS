package gov.mib.aims.backend.services.incident.status.precondition;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.model.IncidentStatus;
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
@DisplayName("Тестирование класса AttachmentsExistPrecondition")
class AttachmentsExistPreconditionTest extends BaseFunctionalTest {
    @Mock private gov.mib.aims.backend.services.validation.AttachmentValidator validator;
    @InjectMocks private AttachmentsExistPrecondition condition;

    @Test
    @DisplayName("Проверяются все вложения, ошибка валидатора передаётся вызывающему коду")
    void validatesAttachmentsAndPropagatesFailure() {
        // Подготовка исходных данных.
        var entity = incident(IncidentStatus.DRAFT);
        snapshot("Вложения", entity.getAttachmentFileIds());
        // Действие.
        Allure.step("Проверить вложения", () -> condition.check(new IncidentTransitionContext(entity, null)));
        // Проверка успешного обращения с точным набором файлов.
        verify(validator).assertAllExist(List.of(101L, 102L));
        // Подготовка отказа и повторное действие.
        var rejected = Errors.fileNotFound();
        doThrow(rejected).when(validator).assertAllExist(entity.getAttachmentFileIds());
        var error = Allure.step("Повторить проверку при отсутствии файла", () -> assertThrows(BaseException.class,
                () -> condition.check(new IncidentTransitionContext(entity, null))));
        // Проверка причины отказа.
        equal("Проверить передачу исходной ошибки", rejected, error);
    }
}
