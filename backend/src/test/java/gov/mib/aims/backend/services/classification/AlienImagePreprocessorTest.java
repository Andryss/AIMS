package gov.mib.aims.backend.services.classification;

import gov.mib.aims.backend.config.AlienClassifierProperties;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Map;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.exception;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Совпадение RGB, EXIF, масштабирования и нормализации с эталонами Python.
 */
@Feature("Классификация изображений")
@DisplayName("Тестирование класса AlienImagePreprocessor")
class AlienImagePreprocessorTest extends BaseFunctionalTest {

    @ParameterizedTest(name = "Изображение: {0}")
    @DisplayName("RGB, ориентация, масштаб и нормализация совпадают с эталонным тензором")
    @ValueSource(strings = {"source-01.png", "source-02.png", "source-03.png", "portrait.png",
            "grayscale.png", "grayscale16.png", "rgba.png", "oriented.jpg"})
    void matchesExportedTensor(String image) throws Exception {
        // Подготовка исходного изображения и экспортированного эталона.
        var processor = new AlienImagePreprocessor(new AlienClassifierProperties());
        byte[] bytes = getClass().getResourceAsStream("/alien-classifier/" + image).readAllBytes();
        String name = image.substring(0, image.lastIndexOf('.'));
        try (var expected = getClass().getResourceAsStream("/alien-classifier/" + name + ".input.f32")) {
            var buffer = ByteBuffer.wrap(expected.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            float[] values = new float[buffer.remaining()];
            buffer.get(values);
            // Действие.
            float[] actual = Allure.step("Подготовить тензор изображения " + image, () -> processor.prepare(bytes));
            // Проверка размера и максимального отклонения от эталона.
            equal("Сравнить размер тензора с экспортированным эталоном", values.length, actual.length);
            double maxError = 0;
            for (int index = 0; index < values.length; index++) {
                maxError = Math.max(maxError, Math.abs(values[index] - actual[index]));
            }
            double actualError = maxError;
            Allure.step("Проверить максимальное отклонение тензора меньше 0.000001", () -> {
                snapshot("Эталонная точность и фактическая ошибка",
                        Map.of("maximumAllowedError", 0.000001, "actualMaximumError", actualError));
                assertThat(actualError).as(image).isLessThan(0.000001);
            });
        }
    }

    @Test
    @DisplayName("Сжатые метаданные PNG пропускаются без распаковки и избыточных выделений памяти")
    void skipsCompressedPngMetadataWithoutInflatingIt() throws Exception {
        // Подготовка PNG со сжатыми метаданными и эталонного тензора без метаданных.
        var source = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(1, 1,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "PNG", source);
        byte[] png = source.toByteArray();
        var text = new java.io.ByteArrayOutputStream();
        text.write(new byte[]{'n', 'o', 't', 'e', 0, 0});
        try (var deflate = new java.util.zip.DeflaterOutputStream(text)) {
            byte[] block = new byte[4096];
            for (int index = 0; index < 8192; index++) {
                deflate.write(block);
            }
        }
        byte[] data = text.toByteArray();
        byte[] type = {'z', 'T', 'X', 't'};
        var crc = new java.util.zip.CRC32();
        crc.update(type);
        crc.update(data);
        var encoded = new java.io.ByteArrayOutputStream();
        encoded.write(png, 0, 33);
        encoded.write(ByteBuffer.allocate(4).putInt(data.length).array());
        encoded.write(type);
        encoded.write(data);
        encoded.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
        encoded.write(png, 33, png.length - 33);
        byte[] input = encoded.toByteArray();
        var processor = new AlienImagePreprocessor(new AlienClassifierProperties());
        float[] expected = processor.prepare(png);
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().getId();
        // Действие: участок измерения памяти должен включать только обработку изображения.
        Allure.step("Подготовить PNG со сжатыми метаданными и измерить выделенную память");
        long before = bean.getThreadAllocatedBytes(thread);
        float[] result = processor.prepare(input);
        long allocated = bean.getThreadAllocatedBytes(thread) - before;

        // Проверка идентичности тензора и сохранения ограничения памяти.
        equal("Проверить точное совпадение тензоров PNG с метаданными и без них",
                true, Arrays.equals(expected, result));
        Allure.step("Проверить выделение менее 8 МиБ памяти", () -> {
            snapshot("Лимит и фактическое выделение памяти",
                    Map.of("maximumAllowedBytes", 8 * 1024 * 1024, "actualAllocatedBytes", allocated));
            assertThat(allocated).isLessThan(8 * 1024 * 1024);
        });
    }

    @ParameterizedTest(name = "Некорректный вариант изображения: {0}")
    @DisplayName("Повреждённые изображения и изображения сверх лимитов отклоняются с кодом 400")
    @ValueSource(strings = {"corrupt", "oversized", "too-many-pixels"})
    void rejectsInvalidOrOversizedImages(String variant) throws Exception {
        // Подготовка повреждённого изображения либо ограничения размера/числа пикселей.
        var properties = new AlienClassifierProperties();
        byte[] bytes = getClass().getResourceAsStream("/alien-classifier/source-01.png").readAllBytes();
        if (variant.equals("corrupt")) {
            bytes = new byte[]{1, 2, 3};
        } else if (variant.equals("oversized")) {
            properties.setMaxImageBytes(1);
        } else {
            properties.setMaxPixels(1);
        }
        byte[] content = bytes;
        var processor = new AlienImagePreprocessor(properties);
        // Действие.
        var error = Allure.step("Отклонить изображение: " + variant,
                () -> assertThrows(BaseException.class, () -> processor.prepare(content)));
        // Проверка исходного бизнес-кода.
        equal("Сравнить код отклонения изображения с 400", 400, error.getCode());
        exception(error);
    }
}
