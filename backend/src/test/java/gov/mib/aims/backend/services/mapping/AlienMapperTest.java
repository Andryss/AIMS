package gov.mib.aims.backend.services.mapping;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.generated.model.AlienResponse;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;

@Feature("Работа с инопланетянами")
@DisplayName("Тестирование класса AlienMapper")
class AlienMapperTest extends BaseFunctionalTest {
    private static final Instant AT = Instant.parse("2026-11-24T09:00:00Z");
    private static final OffsetDateTime UTC = AT.atOffset(ZoneOffset.UTC);
    private final AlienMapper mapper = new AlienMapper();

    @Test
    @DisplayName("Каталог видов преобразует уровень угрозы и копирует фотографии")
    void responseAndPage() {
        // Подготовка данных.
        var entity = AlienEntity.builder().id(8L).name("Арктонианец").description("Разумный вид")
                .threatLevel((short) 4).photoFileIds(new ArrayList<>(List.of(11L))).build();
        var page = new PageImpl<>(List.of(entity), PageRequest.of(1, 2), 5);
        snapshot("Исходный вид", entity);
        // Действие.
        var actual = Allure.step("Преобразовать страницу каталога", () -> mapper.toListResponse(page));
        // Проверка значений и независимости списка.
        equal("Сравнить с ожидаемым значением: вид в api", new AlienResponse().id(8L).name("Арктонианец").description("Разумный вид")
                .threatLevel(4).photoFileIds(List.of(11L)), actual.getItems().get(0));
        equal("Сравнить пагинацию со страницей 1, размером 2, пятью записями и тремя страницами", List.of(1, 2, 5L, 3),
                List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
        entity.getPhotoFileIds().add(12L);
        equal("Сравнить с ожидаемым значением: фотографии независимы от сущности", List.of(11L), actual.getItems().get(0).getPhotoFileIds());
    }

    @Test
    @DisplayName("Пустой каталог возвращает пустой список и нулевые итоги")
    void emptyPage() {
        // Подготовка данных.
        Page<AlienEntity> page = Page.empty(PageRequest.of(0, 3));
        // Действие.
        var actual = Allure.step("Преобразовать пустой каталог", () -> mapper.toListResponse(page));
        // Проверка.
        equal("Проверить ожидаемый состав элементов страницы", List.of(), actual.getItems());
        equal("Проверить страницу 0, размер 3 и отсутствие записей и страниц", List.of(0, 3, 0L, 0), List.of(actual.getPage(), actual.getSize(), actual.getTotalElements(), actual.getTotalPages()));
    }
}
