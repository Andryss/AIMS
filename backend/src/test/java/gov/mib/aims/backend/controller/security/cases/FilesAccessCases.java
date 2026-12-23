package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.data.SecurityTestData;
import gov.mib.aims.backend.controller.security.model.SecurityScenario;
import gov.mib.aims.backend.generated.model.BatchFilesRequest;

import java.util.List;
import org.springframework.core.io.Resource;

import static gov.mib.aims.backend.controller.security.data.SecurityTestData.*;
import static gov.mib.aims.backend.controller.security.model.SecurityActor.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

public class FilesAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return List.of(
                upload(),
                batch(),
                download());
    }

    private static SecurityScenario<Resource> upload() {
        return SecurityScenario.<Resource>named("Загрузка PNG-файла")
                .feature("Работа с файлами")
                .endpoint(POST, "/api/v1/files")
                .prepareData(SecurityTestData::loadUploadFile)
                .request((data, request) -> request
                        .file("file", data))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, STOREKEEPER, TENDER_MANAGER, MANAGEMENT, PRISON_GUARD)
                .build();
    }

    private static SecurityScenario<StoredFile> batch() {
        return SecurityScenario.<StoredFile>named("Получение метаданных сохранённого файла")
                .feature("Работа с файлами")
                .endpoint(POST, "/api/v1/files/batch")
                .prepareData(SecurityTestData::createStoredFile)
                .request((data, request) -> request
                        .jsonBody(new BatchFilesRequest()
                                .ids(List.of(data.id()))))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, MANAGEMENT, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, STOREKEEPER, TENDER_MANAGER, PRISON_GUARD)
                .build();
    }

    private static SecurityScenario<StoredFile> download() {
        return SecurityScenario.<StoredFile>named("Скачивание сохранённого PNG-файла")
                .feature("Работа с файлами")
                .endpoint(GET, "/api/v1/files/{id}")
                .prepareData(SecurityTestData::createStoredFile)
                .request((data, request) -> request
                        .pathParam("id", data.id()))
                .expectStatus(200, OPERATOR, ANALYST, ADMIN, AGENT, MANAGEMENT, CLEANER)
                .expectStatus(401, ANONYMOUS, INTEGRATION)
                .expectStatus(403, STOREKEEPER, TENDER_MANAGER, PRISON_GUARD)
                .build();
    }
}
