package com.sericulture.masterdata.model.entity;

import com.sericulture.masterdata.configaudit.ConfigAudited;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@ConfigAudited(value = "ARM Calculation", permission = "Admin_Master_Service_Calculation_ARM")
@Entity
@Table(name = "arm_calculation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ArmCalculation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "arm_calculation_seq")
    @SequenceGenerator(name = "arm_calculation_seq", sequenceName = "arm_calculation_seq", allocationSize = 1)
    @Column(name = "arm_calculation_id")
    private Long armCalculationId;

    @Column(name = "sc_category_id")
    private Long scCategoryId;

    @Column(name = "component_id")
    private Long componentId;

    @Column(name = "component_type_id")
    private Long componentTypeId;

    @Column(name = "equipment_name", length = 500)
    private String equipmentName;

    @Column(name = "quantity", precision = 10, scale = 2)
    private BigDecimal quantity;

    @Column(name = "unit_rate", precision = 18, scale = 2)
    private BigDecimal unitRate;

    @Column(name = "unit_cost", precision = 18, scale = 2)
    private BigDecimal unitCost;

    @Column(name = "central_percentage", precision = 5, scale = 2)
    private BigDecimal centralPercentage;

    @Column(name = "state_percentage", precision = 5, scale = 2)
    private BigDecimal statePercentage;

    @Column(name = "advance_percentage", precision = 5, scale = 2)
    private BigDecimal advancePercentage;

    @Column(name = "first_payment", precision = 5, scale = 2)
    private BigDecimal firstPayment;

    @Column(name = "final_payment", precision = 5, scale = 2)
    private BigDecimal finalPayment;

    @Column(name = "arm_ends", length = 50)
    private String armEnds;

    @Column(name = "project_cost_min", precision = 18, scale = 2)
    private BigDecimal projectCostMin;

    @Column(name = "project_cost_max", precision = 18, scale = 2)
    private BigDecimal projectCostMax;
}
