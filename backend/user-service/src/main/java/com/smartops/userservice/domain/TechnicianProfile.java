package com.smartops.userservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "technician_profiles")
public class TechnicianProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Availability availability = Availability.AVAILABLE;

    @Column(name = "max_concurrent_tickets", nullable = false)
    private int maxConcurrentTickets = 5;

    @ManyToMany
    @JoinTable(name = "technician_skills",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id"))
    private Set<Skill> skills = new HashSet<>();

    protected TechnicianProfile() {
        // requis par JPA
    }

    public TechnicianProfile(User user) {
        this.user = user;
    }

    public Long getUserId() { return userId; }
    public User getUser() { return user; }
    public Availability getAvailability() { return availability; }
    public void setAvailability(Availability availability) { this.availability = availability; }
    public int getMaxConcurrentTickets() { return maxConcurrentTickets; }
    public void setMaxConcurrentTickets(int maxConcurrentTickets) { this.maxConcurrentTickets = maxConcurrentTickets; }
    public Set<Skill> getSkills() { return skills; }
    public void setSkills(Set<Skill> skills) { this.skills = skills; }
}
