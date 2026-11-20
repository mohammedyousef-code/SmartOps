package com.smartops.ticketservice.service;

import com.smartops.ticketservice.client.TechnicianInfo;
import com.smartops.ticketservice.dto.CandidateResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AssignmentRankerTest {

    private static TechnicianInfo tech(long id, long departmentId, String availability, int max, String... skills) {
        return new TechnicianInfo(id, "t" + id + "@x.com", "T" + id, "Test", departmentId, availability, max, List.of(skills));
    }

    @Test
    void ranksBySkillDepartmentAvailabilityAndWorkload() {
        List<TechnicianInfo> technicians = List.of(
                tech(3, 2, "BUSY", 5, "NETWORK_ADMINISTRATION"),        // compétent mais surchargé
                tech(2, 1, "AVAILABLE", 5, "SOFTWARE_SUPPORT"),         // libre mais sans la compétence
                tech(1, 1, "AVAILABLE", 5, "NETWORK_ADMINISTRATION"),   // idéal
                tech(4, 1, "OFF_DUTY", 5, "NETWORK_ADMINISTRATION"));   // exclu

        List<CandidateResponse> ranked = AssignmentRanker.rank(technicians, Map.of(3L, 5L),
                "NETWORK_ADMINISTRATION", 1L);

        assertThat(ranked).extracting(CandidateResponse::technicianId).containsExactly(1L, 2L, 3L);
        assertThat(ranked.get(0).matchesRequiredSkill()).isTrue();
        assertThat(ranked.get(1).matchesRequiredSkill()).isFalse();
    }

    @Test
    void offDutyTechniciansAreExcluded() {
        List<CandidateResponse> ranked = AssignmentRanker.rank(
                List.of(tech(4, 1, "OFF_DUTY", 5, "NETWORK_ADMINISTRATION")), Map.of(), "NETWORK_ADMINISTRATION", 1L);

        assertThat(ranked).isEmpty();
    }

    @Test
    void lessLoadedTechnicianWinsWhenOtherCriteriaAreEqual() {
        List<TechnicianInfo> technicians = List.of(
                tech(1, 1, "AVAILABLE", 5, "NETWORK_ADMINISTRATION"),
                tech(2, 1, "AVAILABLE", 5, "NETWORK_ADMINISTRATION"));

        List<CandidateResponse> ranked = AssignmentRanker.rank(technicians, Map.of(1L, 4L, 2L, 1L),
                "NETWORK_ADMINISTRATION", 1L);

        assertThat(ranked.get(0).technicianId()).isEqualTo(2L);
        assertThat(ranked.get(0).activeTickets()).isEqualTo(1L);
    }

    @Test
    void categoryWithoutRequiredSkillStillRanksByAvailabilityAndLoad() {
        List<TechnicianInfo> technicians = List.of(
                tech(1, 1, "BUSY", 5),
                tech(2, 1, "AVAILABLE", 5));

        List<CandidateResponse> ranked = AssignmentRanker.rank(technicians, Map.of(), null, 1L);

        assertThat(ranked.get(0).technicianId()).isEqualTo(2L);
    }
}
