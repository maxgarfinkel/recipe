package com.maxgarfinkel.recipes.unit;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
public class Unit {

    @Id
    @Getter
    private Long id;

    private String name;
    private String abbreviation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "base")
    private Unit base;

    // V1 made the column DECIMAL (Postgres numeric); a plain Double would map to float8 and fail ddl-auto=validate.
    @Column(name = "basefactor", columnDefinition = "numeric")
    private Double baseFactor;

    public UnitDto toDto() {
        if (base == null) {
            return new UnitDto(id, name, abbreviation, null, baseFactor);
        }
        return new UnitDto(id, name, abbreviation, base.toDto(), baseFactor);
    }
}
