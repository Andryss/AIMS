package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.entity.EquipmentMovementItemEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.repository.EquipmentMovementItemRepository;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentMovementItems")
class EquipmentMovementItemsTest extends BaseFunctionalTest {
    @Mock private EquipmentMovementItemRepository itemRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @InjectMocks private EquipmentMovementItems service;

    @Test
    @DisplayName("Выбранные экземпляры блокируются и возвращаются в порядке хранилища")
    void locksSelectedItems() {
        // Подготовка данных.
        EquipmentEntity first = new EquipmentEntity(); first.setId(11L);
        EquipmentEntity second = new EquipmentEntity(); second.setId(12L);
        when(equipmentRepository.findAllByIdForUpdate(List.of(12L, 11L))).thenReturn(List.of(first, second));
        // Выполнение действия.
        var result = Allure.step("Заблокировать экземпляры 12 и 11", () -> service.lock(List.of(12L, 11L)));
        // Проверка результата.
        snapshot("Заблокированные экземпляры", result);
        equal("Проверить идентификаторы возвращённых экземпляров", List.of(11L, 12L),
                result.stream().map(EquipmentEntity::getId).toList());
        Allure.step("Проверить блокировку выбранных экземпляров", () ->
                verify(equipmentRepository).findAllByIdForUpdate(List.of(12L, 11L)));
    }

    @Test
    @DisplayName("Пустые, повторные и отсутствующие идентификаторы отклоняются до блокировки")
    void rejectsMalformedSelection() {
        // Подготовка данных.
        List<List<Long>> selections = Arrays.asList(null, List.of(), List.of(1L, 1L), Arrays.asList(1L, null));
        // Выполнение действия и проверка отказов.
        for (List<Long> selection : selections) {
            snapshot("Некорректный выбор", selection);
            BaseException error = Allure.step("Попытаться заблокировать некорректный набор", () ->
                    assertThrows(BaseException.class, () -> service.lock(selection)));
            equal("Проверить код отказа", 400, error.getCode());
            equal("Проверить причину отказа", "validation.error", error.getMessage());
        }
        Allure.step("Проверить отсутствие обращения к хранилищам", () ->
                verifyNoInteractions(equipmentRepository, itemRepository));
    }

    @Test
    @DisplayName("Неполный набор из хранилища отклоняется без сохранений")
    void rejectsMissingEquipment() {
        // Подготовка данных.
        when(equipmentRepository.findAllByIdForUpdate(List.of(11L))).thenReturn(List.of());
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться заблокировать отсутствующий экземпляр", () ->
                assertThrows(BaseException.class, () -> service.lock(List.of(11L))));
        // Проверка результата.
        equal("Проверить отсутствие оборудования", "equipment.not_found", error.getMessage());
        equal("Проверить код отказа", 404, error.getCode());
        Allure.step("Проверить отсутствие сохранений позиций", () -> verifyNoInteractions(itemRepository));
    }

    @Test
    @DisplayName("Каждый выбранный экземпляр сохраняется в составе заданной заявки")
    @SuppressWarnings({"rawtypes", "unchecked"})
    void savesMovementItems() {
        // Подготовка данных.
        List<Long> ids = List.of(11L, 12L);
        // Выполнение действия.
        Allure.step("Сохранить состав заявки 8", () -> service.save(8L, ids));
        // Проверка сохранённых аргументов.
        ArgumentCaptor<Iterable<EquipmentMovementItemEntity>> captor = ArgumentCaptor.forClass((Class) Iterable.class);
        Allure.step("Получить сохранённые позиции", () -> verify(itemRepository).saveAll(captor.capture()));
        var saved = (List<EquipmentMovementItemEntity>) captor.getValue();
        snapshot("Сохранённые позиции", saved);
        equal("Проверить связь каждой позиции с заявкой", List.of(8L, 8L),
                saved.stream().map(EquipmentMovementItemEntity::getMovementId).toList());
        equal("Проверить выбранные экземпляры", ids,
                saved.stream().map(EquipmentMovementItemEntity::getEquipmentItemId).toList());
    }
}
