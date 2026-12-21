package gov.mib.aims.backend.services.user;

import gov.mib.aims.backend.entity.AppUserEntity;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.generated.model.*;
import gov.mib.aims.backend.repository.AppUserRepository;
import gov.mib.aims.backend.services.mapping.UserMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import java.util.List;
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

@Feature("Управление пользователями")
@DisplayName("Тестирование класса UserServiceImpl")
class UserServiceImplTest extends BaseFunctionalTest {
    @Mock private UserMapper mapper;
    @Mock private AppUserRepository users;
    @InjectMocks private UserServiceImpl service;

    @Test
    @DisplayName("Поиск очищает запрос и выбирает фильтр роли")
    void searchesWithAndWithoutRole() {
        // Подготовка двух результатов поиска.
        var user = AppUserEntity.builder().id(7L).login("agent").build();
        var summary = new UserSummary().id(7L);
        when(users.searchByLogin("ag", 20)).thenReturn(List.of(user));
        when(users.searchByLoginAndRoleName("ag", "AGENT", 20)).thenReturn(List.of(user));
        when(mapper.toSummary(user)).thenReturn(summary);
        snapshot("Пользователь", user);
        // Действие.
        var all = Allure.step("Найти пользователей без роли", () -> service.searchUsers("  ag  ", " "));
        var agents = Allure.step("Найти агентов", () -> service.searchUsers("  ag  ", "  AGENT  "));
        // Проверка результатов обоих путей.
        equal("Сравнить пользователей без фильтра с ожидаемым результатом", List.of(summary), all.getItems());
        equal("Сравнить агентов с ожидаемым результатом", List.of(summary), agents.getItems());
    }

    @Test
    @DisplayName("Короткий поисковый запрос отклоняется без чтения пользователей")
    void rejectsShortQuery() {
        // Подготовка некорректного запроса.
        snapshot("Запрос", " a ");
        // Действие.
        var error = Allure.step("Найти по одной букве", () -> assertThrows(BaseException.class,
                () -> service.searchUsers(" a ", null)));
        // Проверка отказа.
        equal("Сравнить причину отказа с ожидаемым результатом", "validation.error", error.getMessage());
        verifyNoInteractions(users, mapper);
    }

    @Test
    @DisplayName("Пакетный запрос сохраняет порядок и повторы, пропуская отсутствующих пользователей")
    void ordersBatchAndSkipsMissing() {
        // Подготовка ответа хранилища в другом порядке.
        var first = AppUserEntity.builder().id(7L).build();
        var second = AppUserEntity.builder().id(8L).build();
        var ids = List.of(8L, 99L, 7L, 8L);
        var firstSummary = new UserSummary().id(7L);
        var secondSummary = new UserSummary().id(8L);
        when(users.findAllById(ids)).thenReturn(List.of(first, second));
        when(mapper.toSummary(first)).thenReturn(firstSummary);
        when(mapper.toSummary(second)).thenReturn(secondSummary);
        snapshot("Запрошенные идентификаторы", ids);
        // Действие.
        var result = Allure.step("Получить пользователей пакетом", () -> service.batchUsers(new BatchUsersRequest().ids(ids)));
        // Проверка порядка и пропуска отсутствующего пользователя.
        equal("Сравнить пользователей в порядке запроса с ожидаемым результатом", List.of(secondSummary, firstSummary, secondSummary), result.getItems());
    }

    @Test
    @DisplayName("Пустой пакет возвращает пустой ответ, превышение лимита отклоняется")
    void handlesEmptyAndOversizedBatch() {
        // Подготовка пустого пакета и превышения лимита.
        var excessive = java.util.stream.LongStream.rangeClosed(1, 101).boxed().toList();
        // Действие.
        var empty = Allure.step("Получить пустой пакет", () -> service.batchUsers(new BatchUsersRequest().ids(null)));
        var error = Allure.step("Превысить лимит пакета", () -> assertThrows(BaseException.class,
                () -> service.batchUsers(new BatchUsersRequest().ids(excessive))));
        // Проверка результатов до обращения к хранилищу.
        equal("Сравнить пустой ответ с ожидаемым результатом", List.of(), empty.getItems());
        equal("Сравнить код превышения лимита с ожидаемым результатом", 400, error.getCode());
        verifyNoInteractions(users, mapper);
    }
}
