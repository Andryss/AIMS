package gov.mib.aims.backend.services.classification;

import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

/**
 * Взвешивание полных распределений вместо голосования только за лучшие классы.
 */
@Feature("Классификация изображений")
@DisplayName("Тестирование класса AlienClassificationScores")
class AlienClassificationScoresTest extends BaseFunctionalTest {

    @ParameterizedTest(name = "Уверенности изображений: {0} и {1}; ожидаемая итоговая уверенность: {2}")
    @DisplayName("Распределения взвешиваются по уверенности лучшего класса каждого изображения")
    @CsvSource({"0.9,0.2,0.5705882353", "0.9,0.7,0.8125", "0.5,0.5,0.5"})
    void weightsEachDistributionByItsBestConfidence(double first, double second, double expected) {
        // Подготовка двух полных распределений и порога решения.
        var scores = new AlienClassificationScores(2);
        snapshot("Исходные уверенности и ожидаемый результат",
                Map.of("first", first, "second", second, "expected", expected, "threshold", 0.6));
        // Действие: накопить распределения и получить общее решение.
        var result = Allure.step("Взвесить два распределения и выбрать общий класс", () -> {
            scores.add(new float[]{(float) Math.log(first), (float) Math.log(1 - first)});
            scores.add(new float[]{(float) Math.log(second), (float) Math.log(1 - second)});
            return scores.prediction(List.of("first", "second"), 0.6);
        });
        // Проверка класса, численной точности и применения порога.
        equal("Сравнить лучший класс с first", "first", result.classificationKey());
        Allure.step("Сравнить итоговую уверенность с эталоном при допуске 0.000001", () -> {
            snapshot("Ожидаемая и фактическая уверенности", Map.of("expected", expected, "actual", result.score()));
            assertThat(result.score()).isCloseTo(expected, offset(0.000001));
        });
        equal("Проверить применение порога 0.6", expected >= 0.6, result.matched());
    }
}
