package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.*;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.repository.EquipmentMovementItemRepository;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.services.mapping.EquipmentMapper;
import gov.mib.aims.backend.services.mapping.EquipmentMovementMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.mockito.Mockito.*;

@Feature("Работа с оборудованием")
@DisplayName("Тестирование класса EquipmentMovementResponseAssembler")
class EquipmentMovementResponseAssemblerTest extends BaseFunctionalTest {
    @Mock private EquipmentMovementItemRepository itemRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private EquipmentMapper equipmentMapper;
    @Mock private EquipmentMovementMapper mapper;
    @InjectMocks private EquipmentMovementResponseAssembler service;

    @Test
    @DisplayName("Пакетная сборка группирует экземпляры по заявкам и сохраняет порядок страницы")
    void assemblesBatchedPage() {
        // Подготовка данных.
        EquipmentMovementEntity first = movement(1L), second = movement(2L), empty = movement(3L);
        EquipmentEntity equipment = new EquipmentEntity(); equipment.setId(11L);
        EquipmentResponse equipmentResponse = new EquipmentResponse().id(11L);
        when(itemRepository.findAllByMovementIdInOrderByIdAsc(List.of(2L, 1L, 3L)))
                .thenReturn(List.of(item(1L, 11L), item(2L, 11L)));
        when(equipmentRepository.findAllById(List.of(11L))).thenReturn(List.of(equipment));
        when(equipmentMapper.toResponse(equipment)).thenReturn(equipmentResponse);
        var firstResponse = new EquipmentMovementResponse().id(1L);
        var secondResponse = new EquipmentMovementResponse().id(2L);
        var emptyResponse = new EquipmentMovementResponse().id(3L);
        when(mapper.toResponse(first, List.of(equipmentResponse))).thenReturn(firstResponse);
        when(mapper.toResponse(second, List.of(equipmentResponse))).thenReturn(secondResponse);
        when(mapper.toResponse(empty, List.of())).thenReturn(emptyResponse);
        // Выполнение действия.
        var result = Allure.step("Собрать страницу заявок 2, 1 и 3", () -> service.toResponses(List.of(second, first, empty)));
        // Проверка группировки, порядка и пакетной загрузки.
        snapshot("Собранная страница", result);
        equal("Проверить порядок заявок", List.of(secondResponse, firstResponse, emptyResponse), result);
        Allure.step("Проверить состав каждой заявки и однократное чтение общего экземпляра", () -> {
            verify(equipmentRepository).findAllById(List.of(11L));
            verify(equipmentMapper).toResponse(equipment);
            verify(mapper).toResponse(first, List.of(equipmentResponse));
            verify(mapper).toResponse(second, List.of(equipmentResponse));
            verify(mapper).toResponse(empty, List.of());
        });
    }

    @Test
    @DisplayName("Одна заявка собирается с пустым составом")
    void assemblesSingleMovement() {
        // Подготовка данных.
        EquipmentMovementEntity movement = movement(1L);
        var mapped = new EquipmentMovementResponse().id(1L);
        when(mapper.toResponse(movement, List.of())).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Собрать карточку заявки без экземпляров", () -> service.toResponse(movement));
        // Проверка результата.
        equal("Проверить карточку заявки", mapped, result);
        Allure.step("Проверить чтение состава только выбранной заявки", () ->
                verify(itemRepository).findAllByMovementIdInOrderByIdAsc(List.of(1L)));
    }

    @Test
    @DisplayName("Пустая страница не вызывает загрузку связанных данных")
    void skipsEmptyPage() {
        // Подготовка данных.
        List<EquipmentMovementEntity> movements = List.of();
        // Выполнение действия.
        var result = Allure.step("Собрать пустую страницу", () -> service.toResponses(movements));
        // Проверка результата.
        equal("Проверить пустой ответ", List.of(), result);
        Allure.step("Проверить отсутствие запросов", () -> verifyNoInteractions(itemRepository, equipmentRepository, equipmentMapper, mapper));
    }

    private EquipmentMovementEntity movement(Long id) {
        EquipmentMovementEntity value = new EquipmentMovementEntity(); value.setId(id); return value;
    }

    private EquipmentMovementItemEntity item(Long movementId, Long equipmentId) {
        EquipmentMovementItemEntity value = new EquipmentMovementItemEntity();
        value.setMovementId(movementId); value.setEquipmentItemId(equipmentId); return value;
    }
}
