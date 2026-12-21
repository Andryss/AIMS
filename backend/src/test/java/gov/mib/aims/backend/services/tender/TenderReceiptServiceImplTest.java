package gov.mib.aims.backend.services.tender;

import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.EquipmentType;
import gov.mib.aims.backend.model.TenderParticipantStatus;
import gov.mib.aims.backend.repository.TenderParticipantRepository;
import gov.mib.aims.backend.repository.TenderRepository;
import gov.mib.aims.backend.services.equipment.EquipmentRegistrationService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Feature("Работа с тендерами")
@DisplayName("Тестирование класса TenderReceiptServiceImpl")
class TenderReceiptServiceImplTest extends BaseFunctionalTest {
    @Mock private TenderRepository repository;
    @Mock private TenderParticipantRepository participantRepository;
    @Mock private EquipmentRegistrationService registrationService;
    @Mock private TenderHistoryService historyService;
    @Mock private TenderWorkflow workflow;
    @InjectMocks private TenderReceiptServiceImpl service;

    @Test
    @DisplayName("Полная поставка регистрирует каждый экземпляр с происхождением из тендера")
    void receivesFullDelivery() {
        // Подготовка данных.
        var tender = prepare(2);
        when(participantRepository.existsByTenderIdAndStatus(8L, TenderParticipantStatus.WINNER)).thenReturn(true);
        var request = new ReceiveTenderRequest().equipment(List.of(item("А", "SN-1"), item("Б", "SN-2"))).comment("Принято");
        var first = new EquipmentResponse().id(11L); var second = new EquipmentResponse().id(12L);
        when(registrationService.register(EquipmentType.NEURALYZER, "А", "SN-1", 8L, EquipmentHistoryEventApi.RECEIVED)).thenReturn(first);
        when(registrationService.register(EquipmentType.NEURALYZER, "Б", "SN-2", 8L, EquipmentHistoryEventApi.RECEIVED)).thenReturn(second);
        var mapped = new TenderResponse().id(8L);
        when(historyService.record(tender, "Принято")).thenReturn(mapped);
        snapshot("Реквизиты поставки", request);
        // Выполнение действия.
        var result = Allure.step("Принять полную поставку двух экземпляров", () -> service.receive(8L, request));
        // Проверка состава ответа, происхождения и сохранения.
        equal("Проверить тендер в ответе", mapped, result.getTender());
        equal("Проверить порядок зарегистрированного оборудования", List.of(first, second), result.getEquipment());
        Allure.step("Проверить обработку тендера и регистрацию каждого экземпляра", () -> {
            verify(workflow).receive(tender);
            verify(registrationService).register(EquipmentType.NEURALYZER, "А", "SN-1", 8L, EquipmentHistoryEventApi.RECEIVED);
            verify(registrationService).register(EquipmentType.NEURALYZER, "Б", "SN-2", 8L, EquipmentHistoryEventApi.RECEIVED);
            verify(repository).saveAndFlush(tender); verify(historyService).record(tender, "Принято");
        });
    }

    @Test
    @DisplayName("Без победителя приёмка не регистрирует оборудование")
    void rejectsDeliveryWithoutWinner() {
        // Подготовка данных.
        prepare(1);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться принять поставку без выбранного победителя", () -> assertThrows(
                BaseException.class, () -> service.receive(8L, new ReceiveTenderRequest().equipment(List.of(item("А", "SN"))))));
        // Проверка отказа.
        assertRejected(error, "tender.conflict");
    }

    @Test
    @DisplayName("Неполная поставка отклоняется до регистрации экземпляров")
    void rejectsPartialDelivery() {
        // Подготовка данных.
        prepare(2);
        when(participantRepository.existsByTenderIdAndStatus(8L, TenderParticipantStatus.WINNER)).thenReturn(true);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться принять один экземпляр вместо двух", () -> assertThrows(
                BaseException.class, () -> service.receive(8L, new ReceiveTenderRequest().equipment(List.of(item("А", "SN"))))));
        // Проверка отказа.
        assertRejected(error, "validation.error");
    }

    @Test
    @DisplayName("Отсутствующие реквизиты экземпляра отклоняются до регистрации всей поставки")
    void rejectsNullItem() {
        // Подготовка данных.
        prepare(2);
        when(participantRepository.existsByTenderIdAndStatus(8L, TenderParticipantStatus.WINNER)).thenReturn(true);
        var request = new ReceiveTenderRequest().equipment(Arrays.asList(item("А", "SN"), null));
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться принять поставку с отсутствующими реквизитами", () -> assertThrows(
                BaseException.class, () -> service.receive(8L, request)));
        // Проверка отказа и защиты от частичной регистрации.
        assertRejected(error, "validation.error");
    }

    private TenderEntity prepare(int quantity) {
        var entity = new TenderEntity(); entity.setId(8L); entity.setEquipmentType(EquipmentType.NEURALYZER); entity.setQuantity(quantity);
        when(repository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity)); return entity;
    }

    private ReceiveTenderEquipmentRequest item(String model, String serial) {
        return new ReceiveTenderEquipmentRequest().model(model).serialNumber(serial);
    }

    private void assertRejected(BaseException error, String message) {
        exception(error); equal("Проверить причину отказа", message, error.getMessage());
        Allure.step("Проверить отсутствие регистрации, сохранения и истории", () -> {
            verifyNoInteractions(registrationService, historyService); verify(repository, never()).saveAndFlush(any());
        });
    }
}
