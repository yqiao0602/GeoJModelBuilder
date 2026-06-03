package com.geojmodelbuilder.server.entities;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;

/**
 * WPSProcessSimple 实体类表示一个 WPS 流程的持久化对象。
 * 同时兼容 WPS 1.0（存储 XML 描述）和 WPS 2.0（存储 JSON 描述）。
 * 两种版本共用此表：WPS 1.0 使用 xmlText 字段，WPS 2.0 使用 jsonText 字段。
 */
@Entity
public class WPSProcessSimple {

    /**
     * 数据库主键 ID，由数据库自动生成（自增）
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /**
     * 流程名称，作为业务标识
     */
    private String name;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    /**
     * 所属服务 ID，表示当前流程属于哪个 WPS 服务
     */
    @Column(name = "serviceid")
    private Integer ServiceId;

    /**
     * WPS 1.0 流程的 XML 描述文本（WPS 2.0 时不使用）
     * 使用 @Lob 存储大文本，length 使用默认数据库上限
     */
    @Lob
    @Column(length = 32768)
    private String xmlText;

    /**
     * 多对一关联：多个流程属于同一个 WPS 服务
     */
    @ManyToOne(cascade = CascadeType.ALL, optional = false)
    @JoinColumn(name = "serviceid", referencedColumnName = "id", insertable = false, updatable = false)
    private WPSServiceSimple service;

    public Integer getServiceId() {
        return ServiceId;
    }

    public void setServiceId(Integer serviceId) {
        ServiceId = serviceId;
    }

    public String getXmlText() {
        return xmlText;
    }

    public void setXmlText(String xmlText) {
        this.xmlText = xmlText;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * WPS 2.0 流程的 JSON 描述文本（WPS 1.0 时不使用）
     */
    @Lob
    @Column(length = 32768)
    private String jsonText;

    public String getJsonText() {
        return jsonText;
    }

    public void setJsonText(String jsonText) {
        this.jsonText = jsonText;
    }
}
