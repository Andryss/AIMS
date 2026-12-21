package gov.mib.aims.backend.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Feature("Преобразование данных")
@DisplayName("Тестирование класса ObjectMapperWrapper")
class ObjectMapperWrapperTest extends BaseFunctionalTest {
    @Mock private ObjectMapper mapper;
    @InjectMocks private ObjectMapperWrapper wrapper;

    @Test
    @DisplayName("Сериализация и чтение передают значения JSON-преобразователю")
    void delegatesSerialization() throws Exception {
        // Подготовка.
        Map<String, Object> input = Map.of("id", 7);
        String json = "{\"id\":7}";
        var tree = JsonNodeFactory.instance.objectNode().put("id", 7);
        when(mapper.writeValueAsString(input)).thenReturn(json);
        when(mapper.readValue(json, Map.class)).thenReturn(input);
        when(mapper.readValue(eq(json), any(TypeReference.class))).thenReturn(input);
        when(mapper.readTree(json)).thenReturn(tree);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Вызов и проверки всех представлений одного документа.
        Allure.step("Записать и прочитать документ с идентификатором 7", () -> {
            equal("Сравнить JSON при мягкой сериализации", json, wrapper.writeValueAsString(input));
            equal("Сравнить JSON при строгой сериализации", json, wrapper.writeValueAsStringOrThrow(input));
            equal("Сравнить чтение по классу с исходными данными", input, wrapper.readValue(json, Map.class));
            equal("Сравнить чтение по типу с исходными данными", input, wrapper.readValue(json, new TypeReference<Map<String, Object>>() { }));
            equal("Сравнить чтение map с исходными данными", input, wrapper.readMap(json));
            equal("Сравнить прочитанное дерево с исходным", tree, wrapper.readTree(json));
            wrapper.writeValue(out, input);
            verify(mapper).writeValue(out, input);
        });
    }

    @Test
    @DisplayName("Ошибки чтения JSON передаются вызывающему коду без подмены причины")
    void propagatesReadFailures() throws Exception {
        // Подготовка ошибки библиотечного преобразователя.
        String input = "{invalid-json";
        JsonProcessingException cause = new JsonProcessingException("invalid JSON") { };
        when(mapper.readValue(input, Map.class)).thenThrow(cause);
        when(mapper.readValue(eq(input), any(TypeReference.class))).thenThrow(cause);
        when(mapper.readTree(input)).thenThrow(cause);
        // Вызовы и проверки всех способов чтения.
        Allure.step("Проверить передачу ошибки чтения по классу", () ->
                assertSame(cause, assertThrows(JsonProcessingException.class,
                        () -> wrapper.readValue(input, Map.class))));
        Allure.step("Проверить передачу ошибки чтения по TypeReference", () ->
                assertSame(cause, assertThrows(JsonProcessingException.class,
                        () -> wrapper.readValue(input, new TypeReference<Map<String, Object>>() { }))));
        Allure.step("Проверить передачу ошибки чтения словаря", () ->
                assertSame(cause, assertThrows(JsonProcessingException.class, () -> wrapper.readMap(input))));
        Allure.step("Проверить передачу ошибки чтения дерева", () ->
                assertSame(cause, assertThrows(JsonProcessingException.class, () -> wrapper.readTree(input))));
    }

    @Test
    @DisplayName("Ошибка JSON сохраняет причину в строгом режиме и возвращает строку в мягком")
    void handlesSerializationFailure() throws Exception {
        // Подготовка.
        Object value = "not-json";
        JsonProcessingException cause = new JsonProcessingException("test failure") { };
        when(mapper.writeValueAsString(value)).thenThrow(cause);
        // Вызов и проверки.
        Allure.step("Проверить оба режима после ошибки сериализации", () -> {
            equal("Сравнить запасное представление с исходной строкой", "not-json", wrapper.writeValueAsString(value));
            var error = assertThrows(IllegalStateException.class, () -> wrapper.writeValueAsStringOrThrow(value));
            equal("Сравнить причину строгой ошибки с ошибкой Jackson", cause, error.getCause());
        });
    }
}
