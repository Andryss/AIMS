package gov.mib.aims.backend.services.equipment;

import gov.mib.aims.backend.entity.EquipmentEntity;
import gov.mib.aims.backend.entity.EquipmentMovementItemEntity;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.repository.EquipmentMovementItemRepository;
import gov.mib.aims.backend.repository.EquipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Проверка и привязка физических экземпляров в транзакции выдачи или возврата.
 */
@Component
@RequiredArgsConstructor
class EquipmentMovementItems {

    private final EquipmentMovementItemRepository itemRepository;
    private final EquipmentRepository equipmentRepository;

    List<EquipmentEntity> lock(List<Long> ids) {
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(Objects::isNull)
                || new HashSet<>(ids).size() != ids.size()) {
            throw Errors.validationError("Выберите непустой список разных экземпляров оборудования");
        }
        var equipment = equipmentRepository.findAllByIdForUpdate(ids);
        if (equipment.size() != ids.size()) {
            throw Errors.equipmentNotFound();
        }
        return equipment;
    }

    void save(Long movementId, List<Long> ids) {
        itemRepository.saveAll(ids.stream().map(id -> {
            EquipmentMovementItemEntity item = new EquipmentMovementItemEntity();
            item.setMovementId(movementId);
            item.setEquipmentItemId(id);
            return item;
        }).toList());
    }
}
