package gov.mib.aims.backend.controller.security.cases;

import gov.mib.aims.backend.controller.security.model.SecurityScenario;

import java.util.List;
import java.util.stream.Stream;

/** Сценарии HTTP-запросов и явные ожидания доступа по ролям. */
public class SecurityAccessCases {
    public static List<SecurityScenario<?>> cases() {
        return Stream.of(
                AuthAccessCases.cases(),
                UsersAccessCases.cases(),
                FilesAccessCases.cases(),
                NotificationsAccessCases.cases(),
                AliensAccessCases.cases(),
                IncidentsAccessCases.cases(),
                CleanupAccessCases.cases(),
                EquipmentAccessCases.cases(),
                EquipmentMovementsAccessCases.cases(),
                TendersAccessCases.cases(),
                DetentionRequestsAccessCases.cases(),
                MonitoringAccessCases.cases(),
                IncidentStatisticsAccessCases.cases(),
                EquipmentStatisticsAccessCases.cases(),
                DetentionStatisticsAccessCases.cases())
                .flatMap(List::stream)
                .toList();
    }
}
