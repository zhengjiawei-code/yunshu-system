package com.yunshu.modules.customer.vo;

import lombok.Data;

@Data
public class RouteOptionVO {

    /** 1=短驳/干线 2=外转/直达 */
    private Integer routeScope;

    private Long routeId;

    private String routeName;

    private String routeCode;
}
