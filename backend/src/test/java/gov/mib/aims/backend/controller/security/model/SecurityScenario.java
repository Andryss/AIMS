package gov.mib.aims.backend.controller.security.model;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import org.springframework.http.HttpMethod;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;

public record SecurityScenario<D>(String name, String feature, Endpoint endpoint, Preparation<D> prepareData,
                           BiConsumer<D, SecurityRequest.Builder> request,
                           Map<SecurityActor, Integer> expectedStatuses) {

    public record Endpoint(HttpMethod method, String path) {
        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    @FunctionalInterface
    public interface Preparation<D> {
        public D prepare(SecurityTestData data) throws Exception;
    }

    public static <D> Builder<D> named(String name) {
        return new Builder<>(name);
    }

    public static class Builder<D> {
        private final String name;
        private String feature;
        private Endpoint endpoint;
        private Preparation<D> prepareData;
        private BiConsumer<D, SecurityRequest.Builder> request;
        private final Map<SecurityActor, Integer> expectedStatuses = new EnumMap<>(SecurityActor.class);

        private Builder(String name) {
            this.name = name;
        }

        public Builder<D> feature(String feature) {
            this.feature = feature;
            return this;
        }

        public Builder<D> endpoint(HttpMethod method, String path) {
            this.endpoint = new Endpoint(method, path);
            return this;
        }

        public Builder<D> prepareData(Preparation<D> prepareData) {
            this.prepareData = prepareData;
            return this;
        }

        public Builder<D> request(BiConsumer<D, SecurityRequest.Builder> request) {
            this.request = request;
            return this;
        }

        public Builder<D> expectStatus(int status, SecurityActor... actors) {
            for (SecurityActor actor : actors) {
                if (expectedStatuses.putIfAbsent(actor, status) != null) {
                    throw new IllegalArgumentException(name + ": повтор ожидания для " + actor);
                }
            }
            return this;
        }

        public SecurityScenario<D> build() {
            return new SecurityScenario<>(name, feature, endpoint, prepareData, request, Map.copyOf(expectedStatuses));
        }
    }
}
