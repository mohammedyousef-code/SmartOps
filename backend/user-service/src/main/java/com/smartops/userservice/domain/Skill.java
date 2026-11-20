package com.smartops.userservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;

@Entity
@Table(name = "skills")
public class Skill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String label;

    protected Skill() {
        // requis par JPA
    }

    public Skill(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    /** Le code est unique et immuable : il sert d'identité métier. */
    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Skill other && Objects.equals(code, other.code));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(code);
    }
}
