package com.smartops.userservice.repository;

import com.smartops.userservice.domain.TechnicianProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TechnicianProfileRepository
        extends JpaRepository<TechnicianProfile, Long>, JpaSpecificationExecutor<TechnicianProfile> {
}
