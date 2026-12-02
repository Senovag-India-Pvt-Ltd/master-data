package com.sericulture.masterdata.model.entity;

import com.sericulture.masterdata.configaudit.ConfigAudited;
import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;

@ConfigAudited(value = "Component", permission = "Admin_Master_Service_Component")
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class ScComponent extends BaseEntity implements Serializable {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sc_component_seq")
    @SequenceGenerator(name = "sc_component_seq", sequenceName = "sc_component_seq", allocationSize = 1)
    @Column(name = "sc_component_id")
    private Long scComponentId;

    @Column(name = "dbt_code", unique = true)
    private String dbtCode;

    @Size(min = 2, max = 250, message = "Sc Component name should be more than 1 characters.")
    @Column(name = "sc_component_name", unique = true)
    private String scComponentName;

    @Column(name = "sc_sub_scheme_details_id")
    private Long scSubSchemeDetailsId;

    @Column(name = "sc_component_name_in_kannada", unique = true)
    private String scComponentNameInKannada;

    // How often a farmer may apply under this component: MONTHLY, YEARLY, or
    // ONE_TIME. Null/blank means no extra gate is applied on submission.
    @Column(name = "payment_frequency")
    private String paymentFrequency;
}
