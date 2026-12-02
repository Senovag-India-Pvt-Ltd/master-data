package com.sericulture.masterdata.model.entity;

import com.sericulture.masterdata.configaudit.ConfigAudited;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
@ConfigAudited(value = "Configure IMCB/MERM", permission = "Admin_Master_Service_Calculation_Imcb")
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class ConfigureImcb  extends BaseEntity implements Serializable {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "configure_silk_incentive_seq")
    @SequenceGenerator(name = "configure_silk_incentive_seq", sequenceName = "configure_silk_incentive_seq", allocationSize = 1)
    @Column(name = "imcb_id")
    private Long imcbId;

    @Column(name = "imcb_table")
    private String imcbTable;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "component_id")
    private Long componentId;

    @Column(name = "component_type_id")
    private Long componentTypeId;

    @Column(name = "unit_cost")
    private Float unitCost;

    @Column(name = "min")
    private Float min;

    @Column(name = "max")
    private Float max;
}

