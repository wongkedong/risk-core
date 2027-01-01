package com.risk.platform.meta.dto;

import java.time.LocalDate;

/**
 * 组合主数据条目（来源 ClickHouse dwd_ptl_info 白名单列）。
 */
public class PortfolioItemDto {

    private String portId;
    private String portName;
    private String portRe;
    private String portType;
    private String ccy;
    private String managers;
    private String dealDept;
    private LocalDate vdate;
    private LocalDate mdate;
    private String parentPortId;
    private String portStat;

    public String getPortId() {
        return portId;
    }

    public void setPortId(String portId) {
        this.portId = portId;
    }

    public String getPortName() {
        return portName;
    }

    public void setPortName(String portName) {
        this.portName = portName;
    }

    public String getPortRe() {
        return portRe;
    }

    public void setPortRe(String portRe) {
        this.portRe = portRe;
    }

    public String getPortType() {
        return portType;
    }

    public void setPortType(String portType) {
        this.portType = portType;
    }

    public String getCcy() {
        return ccy;
    }

    public void setCcy(String ccy) {
        this.ccy = ccy;
    }

    public String getManagers() {
        return managers;
    }

    public void setManagers(String managers) {
        this.managers = managers;
    }

    public String getDealDept() {
        return dealDept;
    }

    public void setDealDept(String dealDept) {
        this.dealDept = dealDept;
    }

    public LocalDate getVdate() {
        return vdate;
    }

    public void setVdate(LocalDate vdate) {
        this.vdate = vdate;
    }

    public LocalDate getMdate() {
        return mdate;
    }

    public void setMdate(LocalDate mdate) {
        this.mdate = mdate;
    }

    public String getParentPortId() {
        return parentPortId;
    }

    public void setParentPortId(String parentPortId) {
        this.parentPortId = parentPortId;
    }

    public String getPortStat() {
        return portStat;
    }

    public void setPortStat(String portStat) {
        this.portStat = portStat;
    }
}
