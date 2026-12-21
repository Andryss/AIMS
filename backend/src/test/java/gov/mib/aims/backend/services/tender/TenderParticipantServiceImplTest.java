package gov.mib.aims.backend.services.tender;

import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.entity.TenderParticipantEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.TenderParticipantStatus;
import gov.mib.aims.backend.model.TenderStatus;
import gov.mib.aims.backend.repository.TenderParticipantRepository;
import gov.mib.aims.backend.repository.TenderRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.mapping.TenderParticipantMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Feature("Работа с тендерами")
@DisplayName("Тестирование класса TenderParticipantServiceImpl")
class TenderParticipantServiceImplTest extends BaseFunctionalTest {
    private static final Instant NOW = Instant.parse("2026-11-24T09:00:00Z");
    @Mock private TenderRepository tenderRepository;
    @Mock private TenderParticipantRepository participantRepository;
    @Mock private CurrentUserService currentUserService;
    @Mock private TenderParticipantMapper mapper;
    @Mock private TenderHistoryService historyService;
    @Mock private ChronoService chronoService;
    @InjectMocks private TenderParticipantServiceImpl service;

    @Test
    @DisplayName("Новое предложение сохраняется с автором и обновляет историю тендера")
    void createsParticipant() {
        // Подготовка данных.
        var tender = prepareTender(TenderStatus.COLLECTING_OFFERS);
        when(currentUserService.getCurrentUserId()).thenReturn(5L);
        when(chronoService.now()).thenReturn(NOW);
        var mapped = new TenderParticipantResponse().id(9L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Добавить предложение поставщика", () -> service.create(8L, request()));
        // Проверка сохранённого участника и истории.
        ArgumentCaptor<TenderParticipantEntity> saved = ArgumentCaptor.forClass(TenderParticipantEntity.class);
        Allure.step("Получить сохранённое предложение и проверить историю", () -> {
            verify(participantRepository).saveAndFlush(saved.capture()); verify(historyService).record(tender, null);
        });
        var entity = saved.getValue(); snapshot("Созданное предложение", entity);
        equal("Проверить связь с тендером", 8L, entity.getTenderId());
        equal("Проверить автора", 5L, entity.getCreatedByUserId());
        equal("Проверить участие без победы", TenderParticipantStatus.PARTICIPATING, entity.getStatus());
        equal("Проверить нормализованное название", "Поставщик", entity.getName());
        equal("Проверить нормализованный текст", "Предложение", entity.getProposal());
        equal("Проверить дату предложения", NOW, entity.getUpdatedAt());
        equal("Проверить обновление даты тендера", NOW, tender.getUpdatedAt());
        equal("Проверить ответ", mapped, result);
    }

    @Test
    @DisplayName("Изменение предложения сохраняет автора и принадлежность тендеру")
    void updatesParticipant() {
        // Подготовка данных.
        var tender = prepareTender(TenderStatus.COLLECTING_OFFERS);
        var participant = new TenderParticipantEntity(); participant.setId(9L); participant.setTenderId(8L);
        participant.setCreatedByUserId(5L); participant.setStatus(TenderParticipantStatus.PARTICIPATING);
        when(participantRepository.findByIdAndTenderId(9L, 8L)).thenReturn(Optional.of(participant));
        when(chronoService.now()).thenReturn(NOW);
        // Выполнение действия.
        Allure.step("Изменить текст предложения в период сбора", () -> service.update(8L, 9L, request()));
        // Проверка состояния.
        snapshot("Обновлённое предложение", participant);
        equal("Проверить изменённый текст", "Предложение", participant.getProposal());
        equal("Проверить сохранение автора", 5L, participant.getCreatedByUserId());
        equal("Проверить сохранение тендера", 8L, participant.getTenderId());
        equal("Проверить дату изменения", NOW, participant.getUpdatedAt());
        Allure.step("Проверить сохранение и историю тендера", () -> {
            verify(participantRepository).saveAndFlush(participant); verify(historyService).record(tender, null);
        });
    }

    @Test
    @DisplayName("После выбора победителя новое предложение не сохраняется")
    void rejectsOffersOutsideCollection() {
        // Подготовка данных.
        var tender = prepareTender(TenderStatus.AWAITING_DELIVERY);
        var before = snapshot("Исходный тендер", tender);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться добавить предложение после выбора победителя", () -> assertThrows(
                BaseException.class, () -> service.create(8L, request())));
        // Проверка отказа.
        assertRejected(error, "tender.conflict");
        equal("Проверить сохранение состояния тендера", before, snapshot("Тендер после отказа", tender));
    }

    @Test
    @DisplayName("Предложение другого тендера нельзя изменить по указанной ссылке")
    void rejectsParticipantOutsideTender() {
        // Подготовка данных.
        prepareTender(TenderStatus.COLLECTING_OFFERS);
        when(participantRepository.findByIdAndTenderId(9L, 8L)).thenReturn(Optional.empty());
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться изменить предложение вне тендера", () -> assertThrows(
                BaseException.class, () -> service.update(8L, 9L, request())));
        // Проверка отказа.
        assertRejected(error, "tender_participant.not_found");
    }

    @Test
    @DisplayName("Пустой текст предложения не сохраняется и не обновляет тендер")
    void rejectsBlankProposal() {
        // Подготовка данных.
        var tender = prepareTender(TenderStatus.COLLECTING_OFFERS);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться добавить пустое предложение", () -> assertThrows(
                BaseException.class, () -> service.create(8L, request().proposal(" "))));
        // Проверка отказа.
        assertRejected(error, "validation.error");
        equal("Проверить отсутствие даты изменения тендера", null, tender.getUpdatedAt());
    }

    @Test
    @DisplayName("Список предложений читается с пагинацией существующего тендера")
    void listsParticipants() {
        // Подготовка данных.
        when(tenderRepository.existsById(8L)).thenReturn(true);
        Page<TenderParticipantEntity> page = new PageImpl<>(List.of(new TenderParticipantEntity()));
        when(participantRepository.findByTenderIdOrderByCreatedAtAscIdAsc(8L, PageRequest.of(1, 5))).thenReturn(page);
        var mapped = new TenderParticipantListResponse().totalElements(1L);
        when(mapper.toListResponse(page)).thenReturn(mapped);
        // Выполнение действия.
        var result = Allure.step("Прочитать вторую страницу предложений", () -> service.list(8L, 1, 5));
        // Проверка результата и пагинации.
        equal("Проверить список предложений", mapped, result);
        Allure.step("Проверить тендер и страницу поиска", () -> verify(participantRepository)
                .findByTenderIdOrderByCreatedAtAscIdAsc(8L, PageRequest.of(1, 5)));
    }

    @Test
    @DisplayName("Отсутствующий тендер не вызывает чтение его предложений")
    void rejectsMissingTenderList() {
        // Подготовка данных: тендер отсутствует.
        when(tenderRepository.existsById(8L)).thenReturn(false);
        // Выполнение действия.
        BaseException error = Allure.step("Попытаться открыть предложения отсутствующего тендера", () -> assertThrows(
                BaseException.class, () -> service.list(8L, 0, 10)));
        // Проверка отказа.
        equal("Проверить отсутствие тендера", "tender.not_found", error.getMessage());
        Allure.step("Проверить отсутствие чтения предложений", () -> verifyNoInteractions(participantRepository, mapper));
    }

    private TenderEntity prepareTender(TenderStatus status) {
        var entity = new TenderEntity(); entity.setId(8L); entity.setStatus(status);
        when(tenderRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(entity)); return entity;
    }

    private SaveTenderParticipantRequest request() {
        return new SaveTenderParticipantRequest().name(" Поставщик ").proposal(" Предложение ");
    }

    private void assertRejected(BaseException error, String message) {
        exception(error); equal("Проверить причину отказа", message, error.getMessage());
        Allure.step("Проверить отсутствие сохранения и аудита", () -> {
            verify(participantRepository, never()).saveAndFlush(any()); verifyNoInteractions(historyService, mapper, chronoService);
        });
    }
}
