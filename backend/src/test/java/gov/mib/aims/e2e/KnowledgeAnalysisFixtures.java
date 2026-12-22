package gov.mib.aims.e2e;

import gov.mib.aims.backend.entity.AlienEntity;
import gov.mib.aims.backend.entity.IncidentEntity;
import gov.mib.aims.backend.model.EntityType;
import gov.mib.aims.backend.repository.AlienRepository;
import gov.mib.aims.backend.repository.IncidentRepository;
import gov.mib.aims.backend.services.history.EntityHistoryService;
import gov.mib.aims.backend.services.mapping.IncidentSnapshotMapper;
import gov.mib.aims.e2e.E2EFixtures.Account;
import gov.mib.aims.e2e.E2EFixtures.PreparedIncident;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Objects;

/** Предусловия анализа: настоящая фотография и канонический вид встроенной модели. */
@Transactional
@RequiredArgsConstructor
public class KnowledgeAnalysisFixtures {
    private final AlienRepository aliens;
    private final IncidentRepository incidents;
    private final EntityHistoryService history;
    private final IncidentSnapshotMapper snapshots;

    /** Изображение с эталонным распознаванием starfield_angler, confidence 96.12965%. */
    public Path classificationImage() {
        try {
            return Path.of(Objects.requireNonNull(getClass().getResource("/alien-classifier/source-01.png")).toURI());
        } catch (URISyntaxException error) {
            throw new IllegalStateException("Некорректный путь эталонной фотографии", error);
        }
    }

    /** Каноническая запись отсутствует в минимальном seed и необходима реальному распознаванию. */
    public AlienEntity classificationAlien() {
        return aliens.findByClassificationKey("starfield_angler").orElseGet(() -> aliens.saveAndFlush(
                AlienEntity.builder().name("Удильщик").description("Описание")
                        .threatLevel((short) 3).classificationKey("starfield_angler").build()));
    }

    /** Подготавливает начальную угрозу до действий UI, синхронизируя исходную историю. */
    public void initialThreat(PreparedIncident prepared, Account author) {
        IncidentEntity incident = incidents.findById(prepared.id()).orElseThrow();
        incident.setThreatLevel(1);
        incident.setVictimCount(0);
        incidents.saveAndFlush(incident);
        history.recordChange(EntityType.INCIDENT, incident.getId(), snapshots.toStorage(incident), author.id());
    }
}
