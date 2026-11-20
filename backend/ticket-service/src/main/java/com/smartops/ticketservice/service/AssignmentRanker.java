package com.smartops.ticketservice.service;

import com.smartops.ticketservice.client.TechnicianInfo;
import com.smartops.ticketservice.dto.CandidateResponse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Classement des techniciens candidats (pur, testable). Critères : compétence requise par la catégorie (50),
 * même département (20), disponibilité (20 / 5), charge de travail (jusqu'à 30, pénalité si surchargé).
 * Les techniciens hors service sont exclus. Ce n'est qu'une suggestion : l'administrateur décide.
 */
public final class AssignmentRanker {

    private AssignmentRanker() {
    }

    public static List<CandidateResponse> rank(List<TechnicianInfo> technicians, Map<Long, Long> activeByTechnician,
                                               String requiredSkill, Long ticketDepartmentId) {
        List<CandidateResponse> result = new ArrayList<>();
        for (TechnicianInfo tech : technicians) {
            if ("OFF_DUTY".equals(tech.availability())) {
                continue;
            }
            long active = activeByTechnician.getOrDefault(tech.userId(), 0L);
            int max = Math.max(1, tech.maxConcurrentTickets());
            List<String> reasons = new ArrayList<>();
            int score = 0;

            boolean skillMatch = requiredSkill != null && tech.skills() != null && tech.skills().contains(requiredSkill);
            if (requiredSkill != null) {
                if (skillMatch) {
                    score += 50;
                    reasons.add("Possède la compétence " + requiredSkill);
                } else {
                    reasons.add("Ne possède pas la compétence " + requiredSkill);
                }
            }
            if (ticketDepartmentId != null && ticketDepartmentId.equals(tech.departmentId())) {
                score += 20;
                reasons.add("Même département que le ticket");
            }
            if ("AVAILABLE".equals(tech.availability())) {
                score += 20;
                reasons.add("Disponible");
            } else {
                score += 5;
                reasons.add("Occupé");
            }
            double load = (double) active / max;
            score += (int) Math.round(Math.max(0, 1 - load) * 30);
            reasons.add("Charge actuelle : " + active + "/" + max);
            if (active >= max) {
                score -= 20;
                reasons.add("Charge maximale atteinte");
            }
            result.add(new CandidateResponse(tech.userId(), tech.email(), tech.firstName(), tech.lastName(),
                    tech.availability(), active, tech.maxConcurrentTickets(), score, skillMatch, reasons));
        }
        result.sort(Comparator.comparingInt(CandidateResponse::score).reversed()
                .thenComparingLong(CandidateResponse::activeTickets)
                .thenComparing(CandidateResponse::technicianId));
        return result;
    }
}
