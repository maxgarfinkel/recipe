package com.maxgarfinkel.recipes.unit;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/unit")
public class UnitController {

    private final UnitService unitService;

    @GetMapping("/")
    public List<UnitDto> getAllUnits() {
        return unitService.getUnitsAsDtos();
    }
}
