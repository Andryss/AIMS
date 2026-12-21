package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.entity.StoredFileEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.AlienPrediction;
import gov.mib.aims.backend.model.FileDownload;
import gov.mib.aims.backend.model.IncidentStatus;
import gov.mib.aims.backend.repository.AlienRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.repository.StoredFileRepository;
import gov.mib.aims.backend.services.alien.AlienService;
import gov.mib.aims.backend.services.classification.AlienClassifier;
import gov.mib.aims.backend.services.file.FileService;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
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
@DisplayName("Тестирование класса IncidentAlienClassificationService")
class IncidentAlienClassificationServiceTest extends BaseFunctionalTest {
    @Mock private IncidentRepository incidents;
    @Mock private AlienRepository aliens;
    @Mock private AlienService alienService;
    @Mock private FileService files;
    @Mock private StoredFileRepository metadata;
    @Mock private AlienClassifier classifier;
    @InjectMocks private IncidentAlienClassificationService service;

    @Test
    @DisplayName("Распознавание использует только уникальные изображения и возвращает найденный вид")
    void classifiesImagesAndResolvesSpecies() {
        // Подготовка вложений разных типов с повтором изображения.
        var entity = incident(IncidentStatus.READY_FOR_ANALYSIS);
        entity.setAttachmentFileIds(List.of(101L, 102L, 101L, 103L, 104L));
        when(incidents.findById(42L)).thenReturn(Optional.of(entity));
        when(metadata.findAllById(entity.getAttachmentFileIds())).thenReturn(List.of(
                StoredFileEntity.builder().id(101L).contentType(" IMAGE/PNG ; charset=binary").build(),
                StoredFileEntity.builder().id(102L).contentType("application/pdf").build(),
                StoredFileEntity.builder().id(103L).contentType(null).build()));
        byte[] image = {1, 2, 3};
        when(files.download(101L)).thenReturn(new FileDownload(image, "image/png", "photo.png"));
        when(classifier.predict(org.mockito.ArgumentMatchers.<List<Supplier<byte[]>>>any())).thenAnswer(call -> {
            List<Supplier<byte[]>> images = call.getArgument(0);
            equal("Сравнить число уникальных доступных изображений с ожидаемым результатом", 1, images.size());
            equal("Сравнить содержимое изображения с ожидаемым результатом", image, images.get(0).get());
            return new AlienPrediction("grey", 0.75, true);
        });
        when(aliens.findByClassificationKey("grey")).thenReturn(Optional.of(AlienEntity.builder().id(100L).build()));
        var alien = new AlienResponse().id(100L);
        when(alienService.getById(100L)).thenReturn(alien);
        var before = snapshot("Инцидент до распознавания", entity);
        // Действие.
        var result = Allure.step("Распознать вид по изображениям", () -> service.classify(42L));
        // Проверка вида, уверенности и отсутствия записи инцидента.
        equal("Сравнить результат распознавания с ожидаемым результатом", IncidentAlienClassificationResponse.StatusEnum.MATCH, result.getStatus());
        equal("Сравнить уверенность в процентах с ожидаемым результатом", 75.0, result.getConfidence());
        equal("Сравнить найденный вид с ожидаемым результатом", alien, result.getAlien());
        equal("Проверить неизменность инцидента", before, snapshot("После распознавания", entity));
        verify(files, times(1)).download(101L);
        verifyNoMoreInteractions(files);
        verify(incidents, never()).save(any());
    }

    @Test
    @DisplayName("Низкая уверенность и неизвестный ключ модели возвращают отсутствие совпадения")
    void returnsNoMatchForUncertainOrUnknownSpecies() {
        // Подготовка доступного изображения без чтения содержимого до запроса модели.
        var entity = incident(IncidentStatus.READY_FOR_ANALYSIS);
        entity.setAttachmentFileIds(List.of(101L));
        when(incidents.findById(42L)).thenReturn(Optional.of(entity));
        when(metadata.findAllById(List.of(101L))).thenReturn(List.of(StoredFileEntity.builder().id(101L).contentType("image/jpeg").build()));
        when(classifier.predict(org.mockito.ArgumentMatchers.<List<Supplier<byte[]>>>any()))
                .thenReturn(new AlienPrediction("grey", 0.25, false), new AlienPrediction("unknown", 0.75, true));
        // Действие для результата ниже порога.
        var uncertain = Allure.step("Распознать при низкой уверенности", () -> service.classify(42L));
        // Проверка отсутствия поиска вида.
        equal("Сравнить низкая уверенность с ожидаемым результатом", IncidentAlienClassificationResponse.StatusEnum.NO_MATCH, uncertain.getStatus());
        equal("Сравнить уверенность низкого результата с ожидаемым результатом", 25.0, uncertain.getConfidence());
        verifyNoInteractions(aliens, alienService, files);
        // Действие для неизвестного ключа вида.
        var unknown = Allure.step("Распознать неизвестный справочнику вид", () -> service.classify(42L));
        // Проверка ответа без вида.
        equal("Сравнить неизвестный вид с ожидаемым результатом", IncidentAlienClassificationResponse.StatusEnum.NO_MATCH, unknown.getStatus());
        equal("Проверить отсутствие данных вида", null, unknown.getAlien());
        verify(aliens).findByClassificationKey("unknown");
        verifyNoInteractions(alienService, files);
    }

    @Test
    @DisplayName("Неподходящий статус и отсутствие изображений отклоняются до вызова модели")
    void rejectsWrongStatusAndMissingImages() {
        // Подготовка черновика и инцидента с неподдерживаемым вложением.
        when(incidents.findById(42L)).thenReturn(Optional.of(incident(IncidentStatus.DRAFT)));
        // Действие.
        var status = Allure.step("Распознать черновик", () -> assertThrows(BaseException.class, () -> service.classify(42L)));
        var missing = Allure.step("Распознать отсутствующий инцидент", () -> assertThrows(BaseException.class, () -> service.classify(99L)));
        // Проверка раннего отказа.
        equal("Сравнить неподходящий статус с ожидаемым результатом", "incident.invalid_alien_link", status.getMessage());
        equal("Сравнить отсутствующий инцидент с ожидаемым результатом", "incident.not_found", missing.getMessage());
        verifyNoInteractions(metadata, files, classifier);
        // Подготовка инцидента без доступных PNG/JPEG и действие.
        var ready = incident(IncidentStatus.READY_FOR_ANALYSIS);
        when(incidents.findById(42L)).thenReturn(Optional.of(ready));
        when(metadata.findAllById(ready.getAttachmentFileIds())).thenReturn(List.of(
                StoredFileEntity.builder().id(101L).contentType("text/plain").build()));
        var images = Allure.step("Распознать без изображений", () -> assertThrows(BaseException.class, () -> service.classify(42L)));
        // Проверка отказа без запуска модели и сохранения.
        equal("Сравнить причину отсутствия изображений с ожидаемым результатом", "validation.error", images.getMessage());
        verifyNoInteractions(files, classifier, aliens, alienService);
        verify(incidents, never()).save(any());
    }
}
