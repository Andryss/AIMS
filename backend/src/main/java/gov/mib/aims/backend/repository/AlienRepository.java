package gov.mib.aims.backend.repository;

import gov.mib.aims.backend.entity.AlienEntity;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Репозиторий справочника инопланетян.
 */
public interface AlienRepository extends JpaRepository<AlienEntity, Long> {

    /**
     * Обновляет карточку без предварительного чтения; неуказанные фотографии остаются прежними.
     */
    @Modifying
    @Query(value = """
            UPDATE alien SET name = :name, description = :description, threat_level = :threat,
                photo_file_ids = COALESCE(CAST(:photos AS jsonb), photo_file_ids)
            WHERE id = :id
            """, nativeQuery = true)
    int updateDetails(@Param("id") Long id, @Param("name") String name,
                      @Param("description") String description, @Param("threat") Short threatLevel,
                      @Param("photos") String photoFileIds);

    /**
     * Находит вид по внутреннему ключу обученной модели.
     */
    Optional<AlienEntity> findByClassificationKey(String classificationKey);

    /**
     * Поиск по названию и описанию (name-match выше description-match).
     *
     * @param query поисковая подстрока в нижнем регистре
     * @param pageable параметры страницы
     * @return страница справочника
     */
    @Query(value = """
            SELECT * FROM alien
            WHERE strpos(lower(name), :query) > 0 OR strpos(lower(description), :query) > 0
            ORDER BY CASE WHEN strpos(lower(name), :query) > 0 THEN 0 ELSE 1 END, lower(name), id
            """, nativeQuery = true)
    Page<AlienEntity> search(@Param("query") String query, Pageable pageable);
}
