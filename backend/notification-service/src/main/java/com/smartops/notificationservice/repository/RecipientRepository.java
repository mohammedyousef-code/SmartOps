package com.smartops.notificationservice.repository;

import com.smartops.notificationservice.domain.Recipient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecipientRepository extends JpaRepository<Recipient, Long> {

    List<Recipient> findByRoleAndActiveTrue(String role);
}
