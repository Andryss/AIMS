package gov.mib.aims.backend.services.history;

import gov.mib.aims.backend.entity.EntityHistoryEntity;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.HistoryRecord;
import gov.mib.aims.backend.repository.EntityHistoryRepository;
import gov.mib.aims.backend.services.ObjectMapperWrapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static gov.mib.aims.backend.support.FunctionalTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("История изменений")
@DisplayName("Тестирование класса HistoryReader")
class HistoryReaderTest extends BaseFunctionalTest {
    @Mock private EntityHistoryRepository repository;
    @Mock private ObjectMapperWrapper mapper;
    @InjectMocks private HistoryReader reader;

    @Test
    @DisplayName("Хронологическая страница декодирует снимок и сохраняет метаданные аудита")
    void readsAndDecodesSnapshot() {
        // Подготовка записи аудита.
        var now = java.time.Instant.parse("2026-11-24T09:00:00Z");
        var entry = EntityHistoryEntity.builder().id(10L).entityId(42L).entityType(EntityType.INCIDENT)
                .changedByUserId(7L).changedAt(now).snapshot("stored").build();
        when(repository.findByEntityTypeAndEntityIdOrderByChangedAtAscIdAsc(EntityType.INCIDENT, 42L, PageRequest.of(1, 5)))
                .thenReturn(new PageImpl<>(List.of(entry), PageRequest.of(1, 5), 6));
        when(mapper.readValue("stored", String.class)).thenReturn("decoded");
        snapshot("Запись хранилища", entry);
        // Действие.
        var result = Allure.step("Прочитать вторую страницу истории", () -> reader.read(EntityType.INCIDENT, 42L, 1, 5, String.class));
        // Проверка снимка и пагинации.
        equal("Сравнить данные истории с ожидаемым результатом", List.of(new HistoryRecord<>(10L, now, 7L, "decoded")), result.getContent());
        equal("Сравнить общее число записей с ожидаемым результатом", 6L, result.getTotalElements());
        equal("Сравнить номер страницы с ожидаемым результатом", 1, result.getNumber());
    }

    @Test
    @DisplayName("Пустая история не требует декодирования снимков")
    void returnsEmptyHistory() {
        // Подготовка пустой страницы.
        when(repository.findByEntityTypeAndEntityIdOrderByChangedAtAscIdAsc(EntityType.INCIDENT, 42L, PageRequest.of(0, 5)))
                .thenReturn(Page.empty());
        // Действие.
        var result = Allure.step("Прочитать отсутствующую историю", () -> reader.read(EntityType.INCIDENT, 42L, 0, 5, String.class));
        // Проверка пустого результата.
        equal("Проверить отсутствие записей", List.of(), result.getContent());
        verifyNoInteractions(mapper);
    }
}
