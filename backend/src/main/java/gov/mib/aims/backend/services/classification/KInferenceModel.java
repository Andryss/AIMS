package gov.mib.aims.backend.services.classification;

import io.kinference.core.CoreBackend;
import io.kinference.core.KIEngine;
import io.kinference.core.data.tensor.KITensor;
import io.kinference.core.data.tensor.TensorExtensionsKt;
import io.kinference.core.model.KIModel;
import io.kinference.data.ONNXData;
import io.kinference.ndarray.arrays.FloatNDArray;
import io.kinference.protobuf.message.ModelProto;
import io.kinference.protobuf.message.TensorProto;
import io.kinference.protobuf.message.ValueInfoProto;
import io.kinference.utils.AllocationMode;
import io.kinference.utils.PredictionConfigs;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlinx.coroutines.CoroutineScope;
import kotlinx.coroutines.CoroutineScopeKt;
import kotlinx.coroutines.CoroutineStart;
import kotlinx.coroutines.Dispatchers;
import kotlinx.coroutines.SupervisorKt;
import kotlinx.coroutines.future.FutureKt;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Синхронный Java-адаптер KInference; сервис управляет запросами и жизненным циклом модели.
 */
public final class KInferenceModel implements AutoCloseable {

    private static final int BATCH_SIZE = 1;

    private final String inputName;
    private final String outputName;
    private final int[] inputShape;
    private final int inputSize;
    private final int classCount;
    private final CoroutineScope scope;
    private final KIModel model;

    public KInferenceModel(byte[] weights, String inputName, String outputName,
                           int[] inputShape, int classCount, int threads) {
        this.inputName = inputName;
        this.outputName = outputName;
        this.inputShape = inputShape.clone();
        this.inputSize = Arrays.stream(inputShape).reduce(1, Math::multiplyExact);
        this.classCount = classCount;
        int parallelism = Math.max(1, Math.min(threads, Runtime.getRuntime().availableProcessors()));
        scope = CoroutineScopeKt.CoroutineScope(SupervisorKt.SupervisorJob(null)
                .plus(Dispatchers.getDefault().limitedParallelism(parallelism, null)));
        try {
            ModelProto schema = execute(continuation -> ModelProto.Companion.decode(
                    KIEngine.INSTANCE.protoReader(weights), continuation));
            var graph = schema.getGraph();
            require(graph != null && graph.getInput().size() == 1 && graph.getOutput().size() == 1,
                    "Invalid classifier input/output count");
            validate(graph.getInput().get(0), inputName, this.inputShape);
            validate(graph.getOutput().get(0), outputName, new int[]{BATCH_SIZE, classCount});
            var config = PredictionConfigs.INSTANCE.customPredictionConfig(
                    parallelism, AllocationMode.NoAllocation, 0, Long.MAX_VALUE);
            // KIEngine.loadModel(optimize=false) без повторного декодирования проверенной схемы.
            model = execute(continuation -> KIModel.Companion.invoke(schema, config, continuation));
        } catch (RuntimeException | Error failure) {
            CoroutineScopeKt.cancel(scope, null);
            throw failure;
        }
    }

    /**
     * Вычисляет logits и освобождает тензоры до возврата в вызывающий сервис.
     */
    public float[] predict(float[] pixels) {
        require(pixels.length == inputSize, "Invalid classifier input size");
        FloatNDArray values = execute(continuation -> FloatNDArray.Companion.invokeShapeInlineInt(
                inputShape, index -> pixels[index.getValue()], continuation));
        var input = TensorExtensionsKt.asTensor(values, inputName, null);
        try {
            Map<String, ? extends ONNXData<?, CoreBackend>> outputs = execute(continuation ->
                    model.predict(List.of(input), false, continuation));
            try {
                var output = outputs.get(outputName);
                require(output instanceof KITensor && ((KITensor) output).getData() instanceof FloatNDArray,
                        "Invalid classifier output type");
                var data = (FloatNDArray) ((KITensor) output).getData();
                require(Arrays.equals(data.getShape(), new int[]{BATCH_SIZE, classCount}),
                        "Invalid classifier output shape");
                return data.getArray().toArray();
            } finally {
                outputs.values().forEach(ONNXData::close);
            }
        } finally {
            input.close();
        }
    }

    @Override
    public void close() {
        try {
            model.close();
        } finally {
            CoroutineScopeKt.cancel(scope, null);
        }
    }

    private <T> T execute(Function<Continuation<? super T>, Object> operation) {
        // join() сохраняет разрешение запроса до конца вычислений, даже при прерывании вызывающего потока.
        return FutureKt.<T>future(scope, EmptyCoroutineContext.INSTANCE, CoroutineStart.DEFAULT,
                (ignored, continuation) -> operation.apply(continuation)).join();
    }

    private void validate(ValueInfoProto value, String name, int[] expectedShape) {
        var tensor = value.getType() == null ? null : value.getType().getTensorType();
        var dimensions = tensor == null || tensor.getShape() == null ? null : tensor.getShape().getDim();
        require(name.equals(value.getName()) && tensor != null && tensor.getElem_type() == TensorProto.DataType.FLOAT
                && dimensions != null && dimensions.size() == expectedShape.length,
                "Invalid classifier tensor name, type or shape");
        Long batch = dimensions.get(0).getDimValue();
        require(batch == null || batch == -1 || batch == BATCH_SIZE, "Invalid classifier batch dimension");
        for (int index = 1; index < expectedShape.length; index++) {
            require(Long.valueOf(expectedShape[index]).equals(dimensions.get(index).getDimValue()),
                    "Invalid classifier tensor dimensions");
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalStateException(message);
        }
    }
}
