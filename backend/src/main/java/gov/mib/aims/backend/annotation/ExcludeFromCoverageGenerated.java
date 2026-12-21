package gov.mib.aims.backend.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Исключает класс из расчёта покрытия JaCoCo с указанием причины.
 * Слово Generated в имени и сохранение в байткоде нужны встроенному фильтру JaCoCo.
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface ExcludeFromCoverageGenerated {

    /** Причина исключения класса из области измерения покрытия. */
    String value();
}
