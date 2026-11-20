package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    List<Ticket> findByStatusInAndSlaPausedAtIsNullAndSlaBreachedFalse(Collection<TicketStatus> statuses);

    List<Ticket> findByStatusAndResolvedAtBefore(TicketStatus status, Instant before);

    long countByPriorityAndStatusNotIn(Priority priority, Collection<TicketStatus> statuses);

    @Query("select t.status, count(t) from Ticket t group by t.status")
    List<Object[]> countByStatus();

    @Query("select t.priority, count(t) from Ticket t group by t.priority")
    List<Object[]> countByPriority();

    @Query("select t.category.code, count(t) from Ticket t group by t.category.code")
    List<Object[]> countByCategory();

    @Query("select t.departmentId, count(t) from Ticket t where t.departmentId is not null group by t.departmentId")
    List<Object[]> countByDepartment();

    @Query("select t.assignedTo, count(t) from Ticket t "
            + "where t.assignedTo is not null and t.status in :statuses group by t.assignedTo")
    List<Object[]> countActiveByAssignee(@Param("statuses") Collection<TicketStatus> statuses);

    @Query("select t.createdAt, t.resolvedAt from Ticket t where t.resolvedAt is not null")
    List<Object[]> resolutionTimes();

    @Query("select count(t) from Ticket t where t.resolvedAt is not null")
    long countResolved();

    @Query("select count(t) from Ticket t where t.resolvedAt is not null and t.resolvedAt <= t.slaResolutionDue")
    long countResolvedWithinSla();
}
