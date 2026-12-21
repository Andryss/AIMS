package gov.mib.aims.backend.services.tender;

import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.Permission;
import gov.mib.aims.backend.model.TenderStatus;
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

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@Feature("Работа с тендерами")
@DisplayName("Тестирование класса TenderWorkflow")
class TenderWorkflowTest extends BaseFunctionalTest {
    private static final Instant NOW = Instant.parse("2026-11-24T09:00:00Z");
    @Mock private CurrentUserService currentUserService;
    @Mock private ChronoService chronoService;
    @InjectMocks private TenderWorkflow workflow;

    @Test
    @DisplayName("Управляющий открывает сбор предложений и выбирает победителя")
    void opensOffersAndSelectsWinner() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED);
        when(currentUserService.hasPermission(Permission.TENDER_MANAGE)).thenReturn(true);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        var opened = Allure.step("Открыть сбор предложений", () -> workflow.changeStatus(entity, TenderStatus.COLLECTING_OFFERS, null));
        // Проверка первого перехода.
        equal("Проверить изменённый тендер", entity, opened);
        equal("Проверить открытие предложений", TenderStatus.COLLECTING_OFFERS, entity.getStatus());
        equal("Проверить дату открытия", NOW, entity.getUpdatedAt());
        // Выполнение следующего действия.
        Allure.step("Перевести тендер в ожидание поставки при выборе победителя", () -> workflow.selectWinner(entity));
        // Проверка результата.
        snapshot("Тендер после выбора победителя", entity);
        equal("Проверить ожидание поставки", TenderStatus.AWAITING_DELIVERY, entity.getStatus());
        equal("Проверить отсутствие завершения до поставки", null, entity.getCompletedAt());
    }

    @Test
    @DisplayName("Приёмка разрешённым сотрудником завершает тендер с фактической датой")
    void receivesDelivery() {
        // Подготовка данных.
        var entity = tender(TenderStatus.AWAITING_DELIVERY);
        when(currentUserService.hasPermission(Permission.TENDER_RECEIVE)).thenReturn(true);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        var result = Allure.step("Завершить тендер при приёмке", () -> workflow.receive(entity));
        // Проверка состояния.
        equal("Проверить изменённый тендер", entity, result);
        equal("Проверить завершённый статус", TenderStatus.COMPLETED, entity.getStatus());
        equal("Проверить дату завершения", NOW, entity.getCompletedAt());
        equal("Проверить дату изменения", NOW, entity.getUpdatedAt());
    }

    @Test
    @DisplayName("Автор потребности отменяет её с причиной без полномочий управляющего")
    void authorCancelsOwnNeed() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        Allure.step("Отменить собственную потребность с причиной", () -> workflow.changeStatus(
                entity, TenderStatus.CANCELLED, "Потребность отпала"));
        // Проверка результата.
        equal("Проверить отменённый статус", TenderStatus.CANCELLED, entity.getStatus());
        equal("Проверить дату отмены", NOW, entity.getUpdatedAt());
    }

    @Test
    @DisplayName("Отмена без причины отклоняется без изменения состояния")
    void rejectsBlankCancellation() {
        // Подготовка данных.
        var entity = tender(TenderStatus.COLLECTING_OFFERS); var before = snapshot("Исходный тендер", entity);
        when(currentUserService.hasPermission(Permission.TENDER_MANAGE)).thenReturn(true);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться отменить тендер без причины", () -> assertThrows(
                BaseException.class, () -> workflow.changeStatus(entity, TenderStatus.CANCELLED, "  ")));
        // Проверка отказа.
        assertRejected(entity, before, error, "validation.error");
    }

    @Test
    @DisplayName("Приёмка без права получения поставки сохраняет тендер незавершённым")
    void rejectsUnauthorizedReceipt() {
        // Подготовка данных.
        var entity = tender(TenderStatus.AWAITING_DELIVERY); var before = snapshot("Исходный тендер", entity);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться принять поставку без полномочий", () -> assertThrows(
                BaseException.class, () -> workflow.receive(entity)));
        // Проверка отказа.
        assertRejected(entity, before, error, "auth.access_denied");
    }

    @Test
    @DisplayName("До открытия предложений нельзя выбрать победителя или принять поставку")
    void rejectsPrematureOperations() {
        // Подготовка данных.
        var entity = tender(TenderStatus.NEED); var before = snapshot("Исходный тендер", entity);
        // Выполнение действий.
        BaseException winner = Allure.step("Попытаться выбрать победителя до сбора предложений", () ->
                assertThrows(BaseException.class, () -> workflow.selectWinner(entity)));
        BaseException receipt = Allure.step("Попытаться принять поставку до выбора победителя", () ->
                assertThrows(BaseException.class, () -> workflow.receive(entity)));
        // Проверка отказов.
        assertRejected(entity, before, winner, "tender.conflict");
        assertRejected(entity, before, receipt, "tender.conflict");
        Allure.step("Проверить отсутствие проверки полномочий для недопустимых операций", () -> verifyNoInteractions(currentUserService));
    }

    @Test
    @DisplayName("Завершённый тендер нельзя снова открыть")
    void rejectsInvalidTransition() {
        // Подготовка данных.
        var entity = tender(TenderStatus.COMPLETED); var before = snapshot("Исходный тендер", entity);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться повторно открыть завершённый тендер", () -> assertThrows(
                BaseException.class, () -> workflow.changeStatus(entity, TenderStatus.COLLECTING_OFFERS, null)));
        // Проверка отказа.
        assertRejected(entity, before, error, "validation.error");
    }

    private void assertRejected(TenderEntity entity, Object before, BaseException error, String message) {
        equal("Проверить причину отказа", message, error.getMessage());
        equal("Проверить сохранение исходного тендера", before, snapshot("Тендер после отказа", entity));
        Allure.step("Проверить отсутствие назначения времени изменения", () -> verifyNoInteractions(chronoService));
    }

    private TenderEntity tender(TenderStatus status) {
        var entity = new TenderEntity(); entity.setId(8L); entity.setStatus(status); entity.setCreatedByUserId(5L); return entity;
    }
}
