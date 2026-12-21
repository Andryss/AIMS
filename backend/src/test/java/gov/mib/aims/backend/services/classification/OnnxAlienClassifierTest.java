package gov.mib.aims.backend.services.classification;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import gov.mib.aims.backend.config.AlienClassifierProperties;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.support.BaseFunctionalTest;
import io.qameta.allure.Allure;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.UrlResource;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

import static gov.mib.aims.backend.support.AllureTestDataWriter.equal;
import static gov.mib.aims.backend.support.AllureTestDataWriter.exception;
import static gov.mib.aims.backend.support.AllureTestDataWriter.snapshot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Выполнение компактной ONNX-модели, проверка комплекта и загрузки ресурсов из JAR.
 */
@Feature("Классификация изображений")
@DisplayName("Тестирование класса OnnxAlienClassifier")
class OnnxAlienClassifierTest extends BaseFunctionalTest {

    @TempDir
    private Path directory;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("Встроенная модель загружается с настройками по умолчанию и определяет известный вид")
    void loadsBundledModelWithoutConfiguration() throws Exception {
        // Подготовка классификатора с настройками по умолчанию.
        try (var classifier = new OnnxAlienClassifier(new AlienClassifierProperties(), mapper)) {
            // Действие.
            Allure.step("Загрузить встроенную модель", classifier::start);
            var result = Allure.step("Классифицировать эталонное изображение", () -> classifier.predict(this::image));
            // Проверка решения модели.
            equal("Проверить достижение порога уверенности", true, result.matched());
            equal("Сравнить распознанный вид со starfield_angler", "starfield_angler", result.classificationKey());
        }
    }

    @Test
    @DisplayName("Модель и соседние метаданные читаются из JAR-ресурса")
    void readsModelAndSiblingMetadataFromJarResources() throws Exception {
        // Подготовка комплекта модели в ZIP/JAR-ресурсе.
        var properties = bundle();
        Path jar = directory.resolve("classifier.jar");
        try (var archive = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
            for (String name : new String[]{"model.onnx", "labels.json", "preprocessing.json", "model-manifest.json"}) {
                archive.putNextEntry(new java.util.zip.ZipEntry("model/" + name));
                Files.copy(directory.resolve(name), archive);
                archive.closeEntry();
            }
        }
        properties.setModelPath(new UrlResource("jar:" + jar.toUri() + "!/model/model.onnx"));
        equal("Проверить загрузку из ресурса без обычного файла", false, properties.getModelPath().isFile());
        try (var classifier = new OnnxAlienClassifier(properties, mapper)) {
            // Действие.
            Allure.step("Загрузить модель и метаданные из JAR", classifier::start);
            var result = Allure.step("Классифицировать изображение моделью из JAR", () -> classifier.predict(this::image));
            // Проверка класса модели из тестового комплекта.
            equal("Сравнить распознанный вид со starfield_0", "starfield_0", result.classificationKey());
        }
    }

    @Test
    @DisplayName("Модель выполняется на CPU и возвращает лучший класс с ожидаемой уверенностью")
    void runsOnCpuAndReturnsBestCandidate() throws Exception {
        // Подготовка тестовой модели и изображения.
        var properties = bundle();
        try (var classifier = new OnnxAlienClassifier(properties, mapper)) {
            Allure.step("Загрузить тестовую модель для CPU", classifier::start);
            byte[] image = getClass().getResourceAsStream("/alien-classifier/source-01.png").readAllBytes();
            // Действие.
            var result = Allure.step("Классифицировать изображение на CPU", () -> classifier.predict(() -> image));
            // Проверка класса, порога и диапазона уверенности.
            equal("Проверить достижение порога уверенности", true, result.matched());
            equal("Сравнить лучший класс со starfield_0", "starfield_0", result.classificationKey());
            Allure.step("Проверить уверенность в диапазоне от 0.98 до 0.99", () -> {
                snapshot("Диапазон и фактическая уверенность", Map.of("min", 0.98, "max", 0.99, "actual", result.score()));
                assertThat(result.score()).isBetween(0.98, 0.99);
            });
        }
    }

    @Test
    @DisplayName("Уверенность ниже порога из манифеста возвращает отсутствие совпадения")
    void returnsNoMatchBelowManifestThreshold() throws Exception {
        // Подготовка манифеста с порогом 0.999.
        var properties = bundle();
        ObjectNode manifest = (ObjectNode) mapper.readTree(directory.resolve("model-manifest.json").toFile());
        ((ObjectNode) manifest.get("decision")).put("threshold", 0.999);
        mapper.writeValue(directory.resolve("model-manifest.json").toFile(), manifest);
        try (var classifier = new OnnxAlienClassifier(properties, mapper)) {
            Allure.step("Загрузить модель с порогом 0.999", classifier::start);
            // Действие.
            var result = Allure.step("Классифицировать изображение при повышенном пороге", () -> classifier.predict(this::image));
            // Проверка применения порога из манифеста.
            equal("Проверить отсутствие совпадения ниже порога 0.999", false, result.matched());
        }
    }

    @ParameterizedTest(name = "Причина недоступности модели: {0}")
    @DisplayName("Некорректный комплект модели сохраняет работу приложения, а классификация отвечает кодом 503")
    @ValueSource(strings = {"missing", "hash", "labels", "threshold", "shape", "key-type", "index-type"})
    void leavesApplicationAvailableWhenModelCannotBeUsed(String variant) throws Exception {
        // Подготовка комплекта с выбранным нарушением структуры или целостности.
        var properties = bundle();
        if (variant.equals("missing")) {
            Files.delete(directory.resolve("model.onnx"));
        } else if (variant.equals("hash")) {
            Files.write(directory.resolve("model.onnx"), new byte[]{1});
        } else if (variant.equals("labels") || variant.endsWith("-type")) {
            var labels = mapper.readTree(directory.resolve("labels.json").toFile());
            if (variant.equals("key-type")) {
                ((ObjectNode) labels.get(1)).putNull("classificationKey");
            } else if (variant.equals("index-type")) {
                ((ObjectNode) labels.get(1)).put("index", 1.5);
            } else {
                ((ObjectNode) labels.get(1)).put("classificationKey", "starfield_0");
            }
            mapper.writeValue(directory.resolve("labels.json").toFile(), labels);
            updateHash("labels.json");
        } else {
            ObjectNode manifest = (ObjectNode) mapper.readTree(directory.resolve("model-manifest.json").toFile());
            if (variant.equals("threshold")) {
                ((ObjectNode) manifest.get("decision")).put("threshold", -1);
            } else {
                manifest.put("classCount", 49);
            }
            mapper.writeValue(directory.resolve("model-manifest.json").toFile(), manifest);
        }
        try (var classifier = new OnnxAlienClassifier(properties, mapper)) {
            // Действие: ошибка модели не должна прерывать запуск приложения.
            Allure.step("Запустить классификатор с некорректным комплектом: " + variant, classifier::start);
            // Проверка отказа классификации.
            assertFailure(503, "Отклонить классификацию при недоступной модели: " + variant,
                    () -> classifier.predict(() -> new byte[]{1}));
        }
    }

    @Test
    @DisplayName("Причина ошибки загрузки повторно журналируется при запросе классификации")
    void logsInitializationFailureAgainWhenPredictionIsRequested() throws Exception {
        // Подготовка отсутствующей модели и перехвата журнала.
        var properties = bundle();
        Files.delete(directory.resolve("model.onnx"));
        var logger = (Logger) LoggerFactory.getLogger(OnnxAlienClassifier.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try (var classifier = new OnnxAlienClassifier(properties, mapper)) {
            // Действие: попытаться загрузить отсутствующую модель.
            Allure.step("Запустить классификатор с отсутствующим файлом модели", classifier::start);
            var initializationLog = appender.list.get(0);
            // Проверка диагностического контекста и исходной ошибки.
            Allure.step("Проверить ошибку модели, стек и окружение в журнале загрузки", () -> {
                snapshot("Сообщение загрузки", initializationLog.getFormattedMessage());
                assertThat(initializationLog.getThrowableProxy()).isNotNull();
                assertThat(initializationLog.getThrowableProxy().getMessage()).contains("model.onnx");
                assertThat(initializationLog.getThrowableProxy().getStackTraceElementProxyArray()).isNotEmpty();
                assertThat(initializationLog.getFormattedMessage()).contains(
                        properties.getModelPath().getDescription(), System.getProperty("os.name"),
                        System.getProperty("os.arch"), System.getProperty("java.version"));
            });

            appender.list.clear();
            assertFailure(503, "Отклонить запрос без чтения изображения при незагруженной модели", () -> classifier.predict(() -> {
                throw new AssertionError("Unavailable model must not read the file");
            }));
            equal("Сравнить число записей журнала запроса с 1", 1, appender.list.size());
            var requestLog = appender.list.get(0);
            Allure.step("Проверить причину model_not_loaded и исходную ошибку в журнале запроса", () -> {
                snapshot("Сообщение запроса", requestLog.getFormattedMessage());
                assertThat(requestLog.getFormattedMessage()).contains("reason=model_not_loaded");
                assertThat(requestLog.getThrowableProxy()).isNotNull();
                assertThat(requestLog.getThrowableProxy().getMessage()).contains("model.onnx");
            });
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    @DisplayName("Занятый классификатор отклоняет параллельный запрос до чтения его изображения")
    void rejectsBusyRequestsBeforeReadingTheirFiles() throws Exception {
        // Подготовка модели с единственным разрешённым запросом и перехвата журнала.
        var logger = (Logger) LoggerFactory.getLogger(OnnxAlienClassifier.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try (var classifier = new OnnxAlienClassifier(bundle(), mapper)) {
            Allure.step("Загрузить модель с ограничением параллелизма", classifier::start);
            appender.list.clear();
            // Действие: во время чтения первого изображения отправить второй запрос.
            var prediction = Allure.step("Классифицировать изображение при вложенном параллельном запросе", () -> classifier.predict(() -> {
                assertFailure(503, "Отклонить занятый запрос до чтения его изображения", () -> classifier.predict(() -> {
                    throw new AssertionError("Busy request must not read the file");
                }));
                return image();
            }));
            // Проверка завершения первого запроса и причины отказа второго.
            equal("Проверить успешную классификацию первого запроса", true, prediction.matched());
            equal("Сравнить число диагностических сообщений с 1", 1, appender.list.size());
            Allure.step("Проверить причину concurrency_limit и лимит 1 в журнале", () -> {
                snapshot("Сообщение ограничения параллелизма", appender.list.get(0).getFormattedMessage());
                assertThat(appender.list.get(0).getFormattedMessage()).contains("reason=concurrency_limit");
                assertThat(appender.list.get(0).getFormattedMessage()).contains("maxConcurrentRequests=1");
            });
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    @DisplayName("Классификатор читает все изображения и пропускает недоступные и пустые файлы")
    void processesAllImagesAndSkipsUnreadableOnes() throws Exception {
        // Подготовка источников с отсутствующим, пустым и корректным изображением.
        try (var classifier = new OnnxAlienClassifier(bundle(), mapper)) {
            Allure.step("Загрузить модель для нескольких изображений", classifier::start);
            var reads = new java.util.concurrent.atomic.AtomicInteger();
            java.util.List<java.util.function.Supplier<byte[]>> images = java.util.stream.IntStream.range(0, 3)
                    .mapToObj(index -> (java.util.function.Supplier<byte[]>) () -> {
                        reads.incrementAndGet();
                        if (index == 0) {
                            throw gov.mib.aims.backend.exception.Errors.fileNotFound();
                        }
                        return index == 1 ? new byte[0] : image();
                    }).toList();
            // Действие.
            var result = Allure.step("Классифицировать список из трёх изображений", () -> classifier.predict(images));
            // Проверка результата по доступному изображению и полного обхода списка.
            equal("Проверить успешную классификацию по доступному изображению", true, result.matched());
            equal("Сравнить число обращений к изображениям с 3", 3, reads.get());
        }
    }

    @Test
    @DisplayName("Ошибка хранилища возвращает код 503 и освобождает разрешение для следующего запроса")
    void reportsStorageReadFailureAsUnavailableAndReleasesPermit() throws Exception {
        // Подготовка модели и источника изображения с ошибкой хранилища.
        try (var classifier = new OnnxAlienClassifier(bundle(), mapper)) {
            Allure.step("Загрузить модель перед сбоем хранилища", classifier::start);
            // Действие и проверка отказа первого запроса.
            assertFailure(503, "Классифицировать изображение при сбое хранилища", () -> classifier.predict(() -> {
                throw new IllegalStateException("Storage read failed");
            }));
            // Проверка освобождения разрешения после ошибки.
            var result = Allure.step("Классифицировать корректное изображение после ошибки", () -> classifier.predict(this::image));
            equal("Проверить доступность следующего запроса", true, result.matched());
        }
    }

    @Test
    @DisplayName("Пустое изображение отклоняется с кодом 400, а некорректный выход модели с кодом 503")
    void reportsInvalidOutputBatchAsUnavailable() throws Exception {
        // Подготовка модели с некорректным выходным батчем.
        var properties = bundle();
        try (var model = getClass().getResourceAsStream("/alien-classifier/empty-batch.onnx")) {
            Files.copy(model, directory.resolve("model.onnx"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        updateHash("model.onnx");
        try (var classifier = new OnnxAlienClassifier(properties, mapper)) {
            Allure.step("Загрузить модель с пустым выходным батчем", classifier::start);
            // Действие и проверка различения ошибки входа и ошибки inference.
            assertFailure(400, "Отклонить пустое изображение до inference", () -> classifier.predict(() -> new byte[0]));
            assertFailure(503, "Обработать некорректный выход модели", () -> classifier.predict(this::image));
        }
    }

    @Test
    @DisplayName("Закрытая сессия модели отклоняет новые запросы с кодом 503")
    void rejectsRequestsAfterClosingSession() throws Exception {
        // Подготовка закрытой сессии модели.
        var classifier = new OnnxAlienClassifier(bundle(), mapper);
        Allure.step("Загрузить модель перед закрытием", classifier::start);
        Allure.step("Закрыть сессию модели", classifier::close);
        // Действие и проверка отказа обращения к закрытой сессии.
        assertFailure(503, "Отклонить запрос после закрытия сессии", () -> classifier.predict(() -> new byte[]{1}));
    }

    @ParameterizedTest(name = "Эталонное изображение: {0}")
    @DisplayName("Предсказанный класс и уверенность модели совпадают с эталонным экспортом Python")
    @ValueSource(strings = {"source-01.png", "source-02.png", "source-03.png", "portrait.png",
            "grayscale.png", "rgba.png", "oriented.jpg"})
    void matchesPythonPredictionAndScore(String image) throws Exception {
        // Подготовка изображения, эталонных логитов и таблицы классов модели.
        var properties = new AlienClassifierProperties();
        byte[] bytes = getClass().getResourceAsStream("/alien-classifier/" + image).readAllBytes();
        String name = image.substring(0, image.lastIndexOf('.'));
        byte[] expected;
        try (var stream = getClass().getResourceAsStream("/alien-classifier/" + name + ".logits.f32")) {
            expected = stream.readAllBytes();
        }
        var values = ByteBuffer.wrap(expected).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] logits = new float[values.remaining()];
        values.get(logits);
        int best = 0;
        for (int index = 1; index < logits.length; index++) {
            if (logits[index] > logits[best]) {
                best = index;
            }
        }
        double sum = 0;
        for (float value : logits) {
            sum += Math.exp((double) value - logits[best]);
        }
        AlienClassifierModel.Label[] labels;
        try (var stream = properties.getModelPath().createRelative("labels.json").getInputStream()) {
            labels = new ObjectMapper().readValue(stream, AlienClassifierModel.Label[].class);
        }
        String expectedKey = labels[best].classificationKey();
        double expectedScore = 1 / sum;
        try (var classifier = new OnnxAlienClassifier(properties, new ObjectMapper())) {
            // Действие: выполнить настоящий inference встроенной модели.
            Allure.step("Загрузить эталонную модель классификации", classifier::start);
            var prediction = Allure.step("Классифицировать эталонное изображение " + image,
                    () -> classifier.predict(() -> bytes));
            // Проверка класса и численной точности softmax.
            equal("Сравнить предсказанный класс с классом эталонного экспорта", expectedKey,
                    prediction.classificationKey());
            Allure.step("Сравнить уверенность модели с эталоном при допуске 0.0001", () -> {
                snapshot("Эталонная и фактическая уверенности",
                        Map.of("expected", expectedScore, "actual", prediction.score()));
                assertThat(prediction.score()).isCloseTo(expectedScore, org.assertj.core.data.Offset.offset(0.0001));
            });
        }
    }

    private void assertFailure(int expectedCode, String action, org.junit.jupiter.api.function.Executable request) {
        var error = Allure.step(action, () -> assertThrows(BaseException.class, request));
        equal("Сравнить код отказа с " + expectedCode, expectedCode, error.getCode());
        exception(error);
    }

    private byte[] image() {
        try (var stream = getClass().getResourceAsStream("/alien-classifier/source-01.png")) {
            return stream.readAllBytes();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private AlienClassifierProperties bundle() throws Exception {
        for (String name : new String[]{"model.onnx", "labels.json", "preprocessing.json", "model-manifest.json"}) {
            String resource = name.equals("preprocessing.json") ? "/alien-classifier/" + name
                    : "/alien-classifier/model/" + name;
            try (var stream = getClass().getResourceAsStream(resource)) {
                Files.copy(stream, directory.resolve(name));
            }
        }
        var properties = new AlienClassifierProperties();
        properties.setModelPath(new FileSystemResource(directory.resolve("model.onnx")));
        return properties;
    }

    private void updateHash(String name) throws Exception {
        ObjectNode manifest = (ObjectNode) mapper.readTree(directory.resolve("model-manifest.json").toFile());
        ((ObjectNode) manifest.get("files")).put(name, HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(directory.resolve(name)))));
        mapper.writeValue(directory.resolve("model-manifest.json").toFile(), manifest);
    }
}
