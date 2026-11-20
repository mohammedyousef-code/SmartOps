package com.smartops.ticketservice.service;

import com.smartops.ticketservice.client.TechnicianInfo;
import com.smartops.ticketservice.client.UserServiceClient;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.dto.CandidateResponse;
import com.smartops.ticketservice.dto.TicketResponse;
import com.smartops.ticketservice.support.CurrentUser;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Orchestration de l'assignation. L'appel au user-service est fait HORS transaction (pas de connexion
 * à la base retenue pendant un appel réseau). Si le user-service est indisponible : 503 explicite,
 * le reste du service continue de fonctionner.
 */
@Service
public class AssignmentService {

    private final UserServiceClient userClient;
    private final TicketService ticketService;
    private final TicketWorkflowService workflow;

    public AssignmentService(UserServiceClient userClient, TicketService ticketService,
                             TicketWorkflowService workflow) {
        this.userClient = userClient;
        this.ticketService = ticketService;
        this.workflow = workflow;
    }

    public TicketResponse assign(Long ticketId, Long technicianId, String bearerToken, CurrentUser admin) {
        TechnicianInfo technician = userClient.getTechnician(technicianId, bearerToken);
        return workflow.applyAssignment(ticketId, technician, admin);
    }

    public List<CandidateResponse> candidates(Long ticketId, String bearerToken) {
        Ticket ticket = ticketService.findEntity(ticketId);
        List<TechnicianInfo> technicians = userClient.listTechnicians(bearerToken);
        return AssignmentRanker.rank(technicians, ticketService.activeWorkload(),
                ticket.getCategory().getRequiredSkillCode(), ticket.getDepartmentId());
    }
}
