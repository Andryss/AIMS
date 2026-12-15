package gov.mib.aims.backend.repository;

import gov.mib.aims.backend.entity.NotificationEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Репозиторий уведомлений.
 */
public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {

    /**
     * Список уведомлений получателя, от новых к старым.
     *
     * @param recipientUserId id получателя
     * @param pageable пагинация
     * @return страница уведомлений
     */
    Page<NotificationEntity> findByRecipientUserIdOrderByCreatedAtDesc(
            Long recipientUserId,
            Pageable pageable
    );

    /**
     * Количество непрочитанных уведомлений получателя.
     *
     * @param recipientUserId id получателя
     * @return число непрочитанных
     */
    long countByRecipientUserIdAndReadAtIsNull(Long recipientUserId);

    /**
     * Блокирует уведомление получателя перед проверкой отметки о прочтении.
     *
     * @param id id уведомления
     * @param recipientUserId id получателя
     * @return уведомление, если найдено
     */
    @Query(value = """
            SELECT * FROM notification WHERE id = :id AND recipient_user_id = :recipient FOR UPDATE
            """, nativeQuery = true)
    Optional<NotificationEntity> findByIdAndRecipientUserIdForUpdate(@Param("id") Long id,
                                                                   @Param("recipient") Long recipientUserId);
}
