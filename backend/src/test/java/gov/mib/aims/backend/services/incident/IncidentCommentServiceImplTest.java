package gov.mib.aims.backend.services.incident;

import gov.mib.aims.backend.entity.IncidentCommentEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.repository.IncidentCommentRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.ChronoService;
import gov.mib.aims.backend.services.auth.CurrentUserService;
import gov.mib.aims.backend.services.mapping.IncidentCommentMapper;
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

@Feature("Работа с инцидентами")
@DisplayName("Тестирование класса IncidentCommentServiceImpl")
class IncidentCommentServiceImplTest extends BaseFunctionalTest {
    @Mock private IncidentCommentMapper mapper;
    @Mock private IncidentCommentRepository comments;
    @Mock private IncidentRepository incidents;
    @Mock private CurrentUserService currentUser;
    @Mock private ChronoService time;
    @InjectMocks private IncidentCommentServiceImpl service;

    @Test
    @DisplayName("Комментарий сохраняется с очищенным текстом, автором и временем")
    void createsComment() {
        // Подготовка существующего инцидента и автора.
        when(incidents.existsById(42L)).thenReturn(true);
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        var now = java.time.Instant.parse("2026-11-24T09:00:00Z");
        when(time.now()).thenReturn(now);
        when(comments.save(any())).thenAnswer(call -> call.getArgument(0));
        var mapped = new IncidentCommentResponse().id(10L);
        when(mapper.toResponse(any())).thenReturn(mapped);
        var request = new CreateIncidentCommentRequest().text("  Уточнено место  ");
        snapshot("Запрос", request);
        // Действие.
        var result = Allure.step("Создать комментарий", () -> service.create(42L, request));
        // Проверка фактически сохраняемых данных и ответа.
        var captured = org.mockito.ArgumentCaptor.forClass(IncidentCommentEntity.class);
        verify(comments).save(captured.capture());
        equal("Сравнить инцидент комментария с ожидаемым результатом", 42L, captured.getValue().getIncidentId());
        equal("Сравнить текст комментария с ожидаемым результатом", "Уточнено место", captured.getValue().getText());
        equal("Сравнить автора комментария с ожидаемым результатом", 7L, captured.getValue().getAuthorUserId());
        equal("Сравнить время комментария с ожидаемым результатом", now, captured.getValue().getCreatedAt());
        equal("Сравнить публичный ответ с ожидаемым результатом", mapped, result);
    }

    @Test
    @DisplayName("Пустой комментарий смены статуса пропускается, заполненный сохраняется")
    void handlesStatusChangeComment() {
        // Подготовка пустых комментариев.
        // Действие.
        Allure.step("Пропустить пустые комментарии", () -> {
            service.createFromStatusChange(42L, null);
            service.createFromStatusChange(42L, "  ");
        });
        // Проверка отсутствия чтения и записи.
        verifyNoInteractions(comments, incidents, currentUser, time, mapper);
        // Подготовка текста и действие.
        when(incidents.existsById(42L)).thenReturn(true);
        when(currentUser.getCurrentUserId()).thenReturn(7L);
        Allure.step("Создать комментарий перехода", () -> service.createFromStatusChange(42L, "  Готово  "));
        // Проверка нормализованного текста.
        var captured = org.mockito.ArgumentCaptor.forClass(IncidentCommentEntity.class);
        verify(comments).save(captured.capture());
        equal("Сравнить текст перехода с ожидаемым результатом", "Готово", captured.getValue().getText());
        equal("Сравнить автора перехода с ожидаемым результатом", 7L, captured.getValue().getAuthorUserId());
    }

    @Test
    @DisplayName("Комментарии читаются в хронологическом порядке, отсутствующий инцидент отклоняется")
    void listsAndRejectsMissingIncident() {
        // Подготовка страницы комментариев.
        when(incidents.existsById(42L)).thenReturn(true);
        Page<IncidentCommentEntity> page = new PageImpl<>(List.of(IncidentCommentEntity.builder().id(10L).text("Текст").build()));
        when(comments.findByIncidentIdOrderByCreatedAtAscIdAsc(42L, PageRequest.of(0, 10))).thenReturn(page);
        var mapped = new IncidentCommentListResponse();
        when(mapper.toListResponse(page)).thenReturn(mapped);
        // Действие.
        var result = Allure.step("Прочитать комментарии", () -> service.list(42L, 0, 10));
        var error = Allure.step("Прочитать комментарии отсутствующего инцидента", () -> assertThrows(BaseException.class,
                () -> service.list(99L, 0, 10)));
        // Проверка результата и отсутствия лишних чтений.
        equal("Сравнить страницу комментариев с ожидаемым результатом", mapped, result);
        equal("Сравнить причину отказа с ожидаемым результатом", "incident.not_found", error.getMessage());
        verify(comments, never()).findByIncidentIdOrderByCreatedAtAscIdAsc(eq(99L), any());
    }
}
