package gov.mib.aims.backend.services.classification;

import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Feature("Классификация изображений")
@DisplayName("Тестирование класса KInferenceModel")
class KInferenceModelTest extends BaseFunctionalTest {
    @Test
    @DisplayName("Прямое вычисление модели совпадает с эталонными logits")
    void matchesReferenceInference() throws Exception {
        // Подготовка: зафиксированные веса, вход и эталон экспортированного комплекта.
        byte[] weights = bytes("model.onnx");
        float[] input = floats("source-01.input.f32");
        float[] expected = floats("source-01.logits.f32");
        try (var model = new KInferenceModel(weights, "images", "logits", new int[]{1, 3, 224, 224}, 50, 1)) {
            // Вызов.
            float[] actual = Allure.step("Вычислить logits по эталонному тензору изображения", () -> model.predict(input));
            // Проверки.
            snapshot("Эталонные logits", expected);
            snapshot("Фактические logits", actual);
            equal("Сравнить число выходов с 50", 50, actual.length);
            Allure.step("Сравнить каждый logit с эталоном с допуском 0.001", () -> {
                for (int index = 0; index < expected.length; index++) {
                    assertThat(actual[index]).as("logit %s", index).isCloseTo(expected[index], offset(0.001f));
                }
            });
            Allure.step("Проверить отказ для тензора неверного размера", () ->
                    assertThrows(IllegalStateException.class, () -> model.predict(new float[1])));
        }
    }

    private byte[] bytes(String name) throws Exception {
        try (var stream = getClass().getResourceAsStream("/alien-classifier/" + name)) {
            return stream.readAllBytes();
        }
    }

    private float[] floats(String name) throws Exception {
        var buffer = ByteBuffer.wrap(bytes(name)).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] values = new float[buffer.remaining()];
        buffer.get(values);
        return values;
    }
}
