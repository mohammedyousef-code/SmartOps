package com.smartops.ticketservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "required_skill_code", length = 50)
    private String requiredSkillCode;

    @Column(nullable = false)
    private boolean active = true;

    protected Category() {
    }

    public Category(String code, String name, String requiredSkillCode) {
        this.code = code;
        this.name = name;
        this.requiredSkillCode = requiredSkillCode;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRequiredSkillCode() { return requiredSkillCode; }
    public void setRequiredSkillCode(String requiredSkillCode) { this.requiredSkillCode = requiredSkillCode; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
