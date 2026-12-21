package gov.mib.aims.backend.services.tender;

import gov.mib.aims.backend.entity.TenderEntity;
import gov.mib.aims.backend.entity.TenderParticipantEntity;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.model.TenderParticipantStatus;
import gov.mib.aims.backend.repository.EquipmentRepository;
import gov.mib.aims.backend.repository.TenderParticipantRepository;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.mapping.TenderMapper;
import gov.mib.aims.backend.services.mapping.TenderParticipantMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Работа с тендерами")
@DisplayName("Тестирование класса TenderHistoryService")
class TenderHistoryServiceTest extends BaseFunctionalTest {
    @Mock private TenderParticipantRepository participantRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private TenderParticipantMapper participantMapper;
    @Mock private TenderMapper tenderMapper;
    @Mock private EntityHistoryService historyService;
    @InjectMocks private TenderHistoryService service;

    @Test
    @DisplayName("История содержит победителя, упорядоченные предложения и принятые экземпляры")
    void recordsCompleteSnapshot() {
        // Подготовка данных.
        var tender = new TenderEntity(); tender.setId(8L);
        var first = participant(1L, TenderParticipantStatus.PARTICIPATING);
        var winner = participant(2L, TenderParticipantStatus.WINNER);
        var firstResponse = new TenderParticipantResponse().id(1L);
        var winnerResponse = new TenderParticipantResponse().id(2L);
        var response = new TenderResponse().id(8L).winnerParticipantId(2L);
        when(participantRepository.findByTenderIdOrderByCreatedAtAscIdAsc(8L)).thenReturn(List.of(first, winner));
        when(participantMapper.toResponse(first)).thenReturn(firstResponse);
        when(participantMapper.toResponse(winner)).thenReturn(winnerResponse);
        when(tenderMapper.toResponse(tender, 2L)).thenReturn(response);
        when(equipmentRepository.findIdsBySourceTenderId(8L)).thenReturn(List.of(11L, 12L));
        // Выполнение действия.
        var result = Allure.step("Записать историю принятого тендера с причиной", () -> service.record(tender, "  Поставка принята  "));
        // Проверка снимка.
        var saved = captureHistory(); snapshot("Снимок тендера", saved);
        equal("Проверить ответ тендера", response, result);
        equal("Проверить карточку тендера в истории", response, saved.getTender());
        equal("Проверить порядок предложений", List.of(firstResponse, winnerResponse), saved.getParticipants());
        equal("Проверить принятые экземпляры", List.of(11L, 12L), saved.getReceivedEquipmentIds());
        equal("Проверить нормализацию комментария", "Поставка принята", saved.getTransitionComment());
        Allure.step("Проверить выбор победителя для карточки", () -> verify(tenderMapper).toResponse(tender, 2L));
    }

    @Test
    @DisplayName("Тендер без предложений сохраняет пустые списки и отсутствие победителя")
    void recordsTenderWithoutParticipants() {
        // Подготовка данных.
        var tender = new TenderEntity(); tender.setId(8L);
        var response = new TenderResponse().id(8L);
        when(tenderMapper.toResponse(tender, null)).thenReturn(response);
        // Выполнение действия.
        Allure.step("Записать первоначальное состояние тендера", () -> service.record(tender, "  "));
        // Проверка снимка.
        var saved = captureHistory();
        equal("Проверить отсутствие участников", List.of(), saved.getParticipants());
        equal("Проверить отсутствие поставки", List.of(), saved.getReceivedEquipmentIds());
        equal("Проверить нормализацию пустой причины перехода", "", saved.getTransitionComment());
        Allure.step("Проверить отсутствие победителя и преобразования участников", () -> {
            verify(tenderMapper).toResponse(tender, null); verifyNoInteractions(participantMapper);
        });
    }

    private TenderHistorySnapshot captureHistory() {
        ArgumentCaptor<TenderHistorySnapshot> captor = ArgumentCaptor.forClass(TenderHistorySnapshot.class);
        Allure.step("Получить записанный снимок тендера", () -> verify(historyService)
                .recordChange(eq(EntityType.TENDER), eq(8L), captor.capture()));
        return captor.getValue();
    }

    private TenderParticipantEntity participant(Long id, TenderParticipantStatus status) {
        var entity = new TenderParticipantEntity(); entity.setId(id); entity.setTenderId(8L); entity.setStatus(status); return entity;
    }
}
