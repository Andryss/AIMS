package gov.mib.aims.backend.repository;

import gov.mib.aims.backend.entity.TenderEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Поиск тендеров на закупку оборудования.
 */
public interface TenderRepository extends JpaRepository<TenderEntity, Long> {

    /**
     * Блокирует выбранный тендер до конца транзакции перед изменением его состояния,
     * предложений или поставки. Разные тендеры изменяются независимо.
     */
    @Query(value = "SELECT * FROM tender WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<TenderEntity> findByIdForUpdate(@Param("id") Long id);

    /**
     * Ищет тендеры по условиям закупки и точным фильтрам.
     */
    @Query(value = """
            SELECT * FROM tender
            WHERE strpos(lower(coalesce(conditions, '')), :q) > 0
              AND (CAST(:status AS text) IS NULL OR status = :status)
              AND (CAST(:type AS text) IS NULL OR equipment_type = :type)
              AND (CAST(:incident AS bigint) IS NULL OR incident_id = :incident)
              AND (CAST(:movement AS bigint) IS NULL OR equipment_movement_id = :movement)
            ORDER BY created_at DESC, id DESC
            """, nativeQuery = true)
    Page<TenderEntity> search(@Param("q") String q, @Param("status") String status,
                             @Param("type") String type, @Param("incident") Long incidentId,
                             @Param("movement") Long movementId, Pageable pageable);
}
