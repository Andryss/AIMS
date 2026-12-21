package gov.mib.aims.backend.services.classification;

import com.fasterxml.jackson.databind.ObjectMapper;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;

@Feature("Классификация изображений")
@DisplayName("Тестирование класса AlienClassifierModel")
class AlienClassifierModelTest extends BaseFunctionalTest {
    @Test
    @DisplayName("Комплект модели загружается с согласованными метками и правилом решения")
    void loadsVerifiedBundle() throws Exception {
        // Подготовка: библиотечный JSON-кодек и неизменяемые ресурсы модели.
        var resource = new ClassPathResource("alien-classifier/model.onnx");
        double threshold;
        try (var manifest = resource.createRelative("model-manifest.json").getInputStream()) {
            threshold = new ObjectMapper().readTree(manifest).path("decision").path("threshold").asDouble();
        }
        // Вызов.
        var bundle = Allure.step("Прочитать и проверить комплект модели", () ->
                AlienClassifierModel.load(resource, new ObjectMapper()));
        // Проверки фактического содержимого.
        equal("Сравнить число меток с 50", 50, bundle.keys().size());
        equal("Проверить уникальность всех 50 меток", 50L, bundle.keys().stream().distinct().count());
        equal("Сравнить порог решения со значением из model-manifest.json", threshold, bundle.threshold());
        equal("Сравнить имя входа с images", "images", bundle.input());
        equal("Сравнить имя выхода с logits", "logits", bundle.output());
        equal("Проверить наличие весов модели", true, bundle.weights().length > 0);
    }
}
