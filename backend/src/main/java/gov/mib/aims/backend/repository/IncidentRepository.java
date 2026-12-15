package gov.mib.aims.backend.repository;

import gov.mib.aims.backend.entity.IncidentEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Репозиторий инцидентов.
 */
public interface IncidentRepository extends JpaRepository<IncidentEntity, Long> {

    /**
     * Блокирует инцидент перед проверкой и изменением его состояния или связанных заявок.
     */
    @Query(value = "SELECT * FROM incident WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<IncidentEntity> findByIdForUpdate(@Param("id") Long id);

    /**
     * Возвращает страницу инцидентов, отсортированную по дате создания (новые первые).
     */
    Page<IncidentEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
