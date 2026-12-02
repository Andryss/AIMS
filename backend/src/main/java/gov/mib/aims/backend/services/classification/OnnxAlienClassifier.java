package gov.mib.aims.backend.services.classification;

import com.fasterxml.jackson.databind.ObjectMapper;
import gov.mib.aims.backend.config.AlienClassifierProperties;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.model.AlienPrediction;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Локальная ONNX-модель в KInference на JVM с ограничением запросов без очереди ожидания.
 */
@Service
@Slf4j
public class OnnxAlienClassifier implements AlienClassifier, AutoCloseable {

    private static final int BATCH_SIZE = 1;

    private final AlienClassifierProperties properties;
    private final ObjectMapper mapper;
    private final AlienImagePreprocessor preprocessor;
    private final Semaphore requests;
    private volatile LoadedModel loaded;
    private volatile Throwable initializationFailure;

    public OnnxAlienClassifier(AlienClassifierProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        this.preprocessor = new AlienImagePreprocessor(properties);
        this.requests = new Semaphore(properties.getMaxConcurrentRequests());
    }

    /**
     * Проверяет комплект и открывает сессию. Ошибка модели не мешает запуску приложения.
     */
    @PostConstruct
    public void start() {
        try {
            var model = AlienClassifierModel.load(properties.getModelPath(), mapper);
            var session = new KInferenceModel(model.weights(), model.input(), model.output(),
                    new int[]{BATCH_SIZE, AlienImagePreprocessor.CHANNEL_COUNT,
                            AlienImagePreprocessor.CROP_SIZE, AlienImagePreprocessor.CROP_SIZE},
                    model.keys().size(), properties.getThreads());
            loaded = new LoadedModel(session, model);
            initializationFailure = null;
            log.info("Alien classifier loaded: engine=KInference, {} classes", model.keys().size());
        } catch (Exception | LinkageError e) {
            initializationFailure = e;
            log.warn("Alien classifier initialization failed: model={}, os={}, arch={}, java={}",
                    properties.getModelPath().getDescription(), System.getProperty("os.name"),
                    System.getProperty("os.arch"), System.getProperty("java.version"), e);
        }
    }

    @Override
    public AlienPrediction predict(List<Supplier<byte[]>> images) {
        if (!requests.tryAcquire()) {
            log.warn("Alien classifier unavailable: reason=concurrency_limit, maxConcurrentRequests={}",
                    properties.getMaxConcurrentRequests());
            throw Errors.classifierUnavailable();
        }
        try {
            LoadedModel current = loaded;
            if (current == null) {
                log.warn("Alien classifier unavailable: reason=model_not_loaded, model={}",
                        properties.getModelPath().getDescription(), initializationFailure);
                throw Errors.classifierUnavailable();
            }
            var scores = new AlienClassificationScores(current.model().keys().size());
            for (var image : images) {
                float[] pixels;
                try {
                    pixels = preprocessor.prepare(image.get());
                } catch (BaseException e) {
                    if (e.getCode() != 400 && e.getCode() != 404) {
                        log.warn("Alien classifier image read failed", e);
                        throw Errors.classifierUnavailable();
                    }
                    log.info("Skipping unavailable or unsupported incident image: {}", e.getMessage());
                    continue;
                } catch (RuntimeException e) {
                    log.warn("Alien classifier image read failed", e);
                    throw Errors.classifierUnavailable();
                }
                try {
                    scores.add(current.session().predict(pixels));
                } catch (RuntimeException | LinkageError e) {
                    log.warn("Alien classifier execution failed", e);
                    throw Errors.classifierUnavailable();
                }
            }
            if (scores.isEmpty()) {
                throw Errors.validationError("В инциденте нет доступных изображений PNG или JPEG");
            }
            return scores.prediction(current.model().keys(), current.model().threshold());
        } finally {
            requests.release();
        }
    }

    @Override
    @PreDestroy
    public void close() {
        requests.acquireUninterruptibly(properties.getMaxConcurrentRequests());
        try {
            LoadedModel current = loaded;
            loaded = null;
            if (current != null) {
                current.session().close();
            }
        } catch (RuntimeException e) {
            log.warn("Failed to close alien classifier", e);
        } finally {
            requests.release(properties.getMaxConcurrentRequests());
        }
    }

    private record LoadedModel(KInferenceModel session, AlienClassifierModel model) {
    }
}
