package com.geojmodelbuilder.server.entities;

import javax.persistence.*;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * WPSServiceSimple 是一个用于描述 WPS 服务基本信息的实体类，
 * 映射到数据库表 wps_service，用于持久化 WPS 服务元数据。
 * <p>
 * 此版本已针对 WPS 2.0 特性进行增强，包含了执行模式、响应格式、服务提供者等新字段。
 */
@Entity
@Table(name = "wps_service")
public class WPSServiceSimple implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 服务主键 ID，由数据库自动生成
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /**
     * 服务 URL 地址，用于访问该 WPS 服务的 endpoint（如：http://localhost:5000/wps）
     */
    private String url;

    /**
     * WPS 版本号，如 "1.0.0" 或 "2.0.0"
     */
    private String version;

    /**
     * 服务所包含的流程列表
     * mappedBy = "service" 表示由 WPSProcessSimple 中的 `service` 字段维护关联关系
     */
    @OneToMany(mappedBy = "service", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private Set<WPSProcessSimple> processes = new HashSet<>();


    // ==============================
    // 新增字段（WPS 2.0 扩展特性）
    // ==============================

    /**
     * 是否支持异步执行（WPS 2.0 中支持异步执行任务）
     * 新增（WPS 2.0）
     */
    private boolean supportAsync;

    /**
     * 是否支持同步执行（通常默认支持）
     * 新增（WPS 2.0）
     */
    private boolean supportSync;

    /**
     * 服务提供者名称（例如单位名、组织名）
     * 可用于元信息展示或服务管理
     * 新增（WPS 2.0）
     */
    private String providerName;

    /**
     * 服务总体描述信息（服务级别）
     * 新增（WPS 2.0）
     */
    @Column(length = 1024)
    private String description;

    /**
     * 支持的响应格式（如 "application/json", "application/xml"）
     * 用于客户端根据格式进行协商
     * 新增（WPS 2.0）
     */
    @ElementCollection(fetch = FetchType.EAGER)
    private List<String> supportedResponseFormats = new ArrayList<>();

    // ==============================
    // Getter / Setter 方法
    // ==============================

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public Set<WPSProcessSimple> getProcesses() {
        return processes;
    }

    public void setProcesses(Set<WPSProcessSimple> processes) {
        this.processes = processes;
    }

    // ==== 新增字段 Getter / Setter（WPS 2.0） ====

    public boolean isSupportAsync() {
        return supportAsync;
    }

    public void setSupportAsync(boolean supportAsync) {
        this.supportAsync = supportAsync;
    }

    public boolean isSupportSync() {
        return supportSync;
    }

    public void setSupportSync(boolean supportSync) {
        this.supportSync = supportSync;
    }

    public String getProviderName() {
        return providerName;
    }

    public void setProviderName(String providerName) {
        this.providerName = providerName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<String> getSupportedResponseFormats() {
        return supportedResponseFormats;
    }

    public void setSupportedResponseFormats(List<String> supportedResponseFormats) {
        this.supportedResponseFormats = supportedResponseFormats;
    }
}
