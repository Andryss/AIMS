package gov.mib.aims.backend.services.detention;

import gov.mib.aims.backend.entity.DetentionRequestEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.DetentionRequestStatus;
import gov.mib.aims.backend.model.Permission;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@Feature("Работа с заключениями")
@DisplayName("Тестирование класса DetentionRequestWorkflow")
class DetentionRequestWorkflowTest extends BaseFunctionalTest {
    private static final Instant NOW = Instant.parse("2026-11-24T09:00:00Z");
    @Mock private CurrentUserService currentUserService;
    @Mock private ChronoService chronoService;
    @InjectMocks private DetentionRequestWorkflow workflow;

    @Test
    @DisplayName("Принятие заявки фиксирует проверившего, а заключение — фактическую дату")
    void acceptsAndAdmitsSubject() {
        // Подготовка данных.
        var entity = request(DetentionRequestStatus.NEW);
        when(currentUserService.hasPermission(Permission.DETENTION_PROCESS)).thenReturn(true);
        when(currentUserService.getCurrentUserId()).thenReturn(7L);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        var accepted = Allure.step("Принять новую заявку", () -> workflow.changeStatus(entity, DetentionRequestStatus.ACCEPTED, null));
        // Проверка принятия до следующего перехода.
        equal("Проверить принятую заявку", entity, accepted);
        equal("Проверить статус принятия", DetentionRequestStatus.ACCEPTED, entity.getStatus());
        equal("Проверить проверившего сотрудника", 7L, entity.getReviewedByUserId());
        equal("Проверить отсутствие заключения при принятии", null, entity.getAdmittedAt());
        // Выполнение следующего действия.
        Allure.step("Зафиксировать фактическое заключение", () -> workflow.changeStatus(entity, DetentionRequestStatus.IN_CUSTODY, null));
        // Проверка фактического заключения.
        snapshot("Заявка после заключения", entity);
        equal("Проверить статус заключения", DetentionRequestStatus.IN_CUSTODY, entity.getStatus());
        equal("Проверить дату заключения", NOW, entity.getAdmittedAt());
        equal("Проверить дату изменения", NOW, entity.getUpdatedAt());
    }

    @Test
    @DisplayName("Освобождение по окончании срока фиксирует дату без обязательной причины")
    void releasesAfterTerm() {
        // Подготовка данных.
        var entity = request(DetentionRequestStatus.IN_CUSTODY);
        entity.setAdmittedAt(NOW.minus(10, ChronoUnit.DAYS));
        when(currentUserService.hasPermission(Permission.DETENTION_PROCESS)).thenReturn(true);
        when(chronoService.now()).thenReturn(NOW);
        when(chronoService.plus(entity.getAdmittedAt(), 10, ChronoUnit.DAYS)).thenReturn(NOW);
        when(chronoService.isBefore(NOW, NOW)).thenReturn(false);
        // Выполнение действия.
        Allure.step("Освободить субъекта по окончании срока", () -> workflow.changeStatus(entity, DetentionRequestStatus.RELEASED, null));
        // Проверка результата.
        equal("Проверить статус освобождения", DetentionRequestStatus.RELEASED, entity.getStatus());
        equal("Проверить дату освобождения", NOW, entity.getReleasedAt());
        equal("Проверить сохранение даты заключения", NOW.minus(10, ChronoUnit.DAYS), entity.getAdmittedAt());
    }

    @Test
    @DisplayName("Автор с правом редактирования отменяет собственную новую заявку")
    void authorCancelsOwnNewRequest() {
        // Подготовка данных.
        var entity = request(DetentionRequestStatus.NEW);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(currentUserService.hasPermission(Permission.DETENTION_EDIT)).thenReturn(true);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        Allure.step("Отменить собственную заявку с причиной", () -> workflow.changeStatus(
                entity, DetentionRequestStatus.CANCELLED, "Заключение больше не требуется"));
        // Проверка результата.
        equal("Проверить отмену", DetentionRequestStatus.CANCELLED, entity.getStatus());
        equal("Проверить дату отмены", NOW, entity.getUpdatedAt());
        equal("Проверить отсутствие фактического заключения", null, entity.getAdmittedAt());
    }

    @Test
    @DisplayName("Отклонение заявки с причиной фиксирует проверившего сотрудника")
    void rejectsRequestWithReason() {
        // Подготовка данных.
        var entity = request(DetentionRequestStatus.NEW);
        when(currentUserService.hasPermission(Permission.DETENTION_PROCESS)).thenReturn(true);
        when(currentUserService.getCurrentUserId()).thenReturn(7L);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        Allure.step("Отклонить заявку с обоснованием", () -> workflow.changeStatus(
                entity, DetentionRequestStatus.REJECTED, "Нет оснований"));
        // Проверка результата.
        equal("Проверить отклонённый статус", DetentionRequestStatus.REJECTED, entity.getStatus());
        equal("Проверить сотрудника рассмотрения", 7L, entity.getReviewedByUserId());
    }

    @Test
    @DisplayName("Досрочное освобождение без причины сохраняет прежнее состояние")
    void rejectsEarlyReleaseWithoutReason() {
        // Подготовка данных.
        var entity = request(DetentionRequestStatus.IN_CUSTODY); entity.setAdmittedAt(NOW);
        var before = snapshot("Исходная заявка", entity);
        var planned = NOW.plus(10, ChronoUnit.DAYS);
        when(currentUserService.hasPermission(Permission.DETENTION_PROCESS)).thenReturn(true);
        when(chronoService.now()).thenReturn(NOW);
        when(chronoService.plus(NOW, 10, ChronoUnit.DAYS)).thenReturn(planned);
        when(chronoService.isBefore(NOW, planned)).thenReturn(true);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться освободить досрочно без причины", () -> assertThrows(
                BaseException.class, () -> workflow.changeStatus(entity, DetentionRequestStatus.RELEASED, " ")));
        // Проверка отказа.
        equal("Проверить обязательную причину", "validation.error", error.getMessage());
        equal("Проверить неизменность состояния", before, snapshot("Заявка после отказа", entity));
    }

    @Test
    @DisplayName("Принятие без полномочий отклоняется без изменения состояния")
    void rejectsUnauthorizedTransition() {
        // Подготовка данных.
        var entity = request(DetentionRequestStatus.NEW);
        var before = snapshot("Исходная заявка", entity);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться принять заявку без полномочий", () -> assertThrows(
                BaseException.class, () -> workflow.changeStatus(entity, DetentionRequestStatus.ACCEPTED, null)));
        // Проверка отказа.
        equal("Проверить запрет доступа", "auth.access_denied", error.getMessage());
        equal("Проверить неизменность заявки", before, snapshot("Заявка после отказа", entity));
        Allure.step("Проверить отсутствие назначения времени", () -> verifyNoInteractions(chronoService));
    }

    @Test
    @DisplayName("Освобождённую заявку нельзя повторно принять")
    void rejectsInvalidTransition() {
        // Подготовка данных.
        var entity = request(DetentionRequestStatus.RELEASED);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться повторно принять освобождённую заявку", () -> assertThrows(
                BaseException.class, () -> workflow.changeStatus(entity, DetentionRequestStatus.ACCEPTED, null)));
        // Проверка отказа.
        equal("Проверить недопустимый переход", "validation.error", error.getMessage());
        equal("Проверить сохранение статуса", DetentionRequestStatus.RELEASED, entity.getStatus());
        Allure.step("Проверить отсутствие дальнейших обращений", () -> verifyNoInteractions(currentUserService, chronoService));
    }

    private DetentionRequestEntity request(DetentionRequestStatus status) {
        var entity = new DetentionRequestEntity(); entity.setId(8L); entity.setCreatedByUserId(5L);
        entity.setStatus(status); entity.setDurationDays(10); return entity;
    }
}
