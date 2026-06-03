package com.geojmodelbuilder.server.entities;

import java.io.Serializable;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;

/**
 * TemplateWorkflowInfo 是一个实体类，用于表示模板工作流的信息。
 * 该类通过 JPA 注解映射到数据库表 "template_workflow_info"，
 * 主要用于存储和管理工作流模板的基本信息和 XML 定义。
 * <p>
 * 该类继承自 AbstractResource，并实现了 Serializable 接口，
 * 表示它可以被序列化，适用于网络传输或持久化存储。
 */
@Entity
@Table(name = "template_workflow_info")
public class TemplateWorkflowInfo extends AbstractResource implements Serializable {

    /**
     * 序列化版本号，用于保证不同版本之间的兼容性
     */
    private static final long serialVersionUID = 1L;

    /**
     * 数据库主键ID，唯一标识每一条模板工作流记录
     * GenerationType.IDENTITY 表示由数据库自动递增生成主键
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /**
     * 获取模板工作流的唯一标识符（主键）
     *
     * @return 返回 Integer 类型的主键ID
     */
    public Integer getId() {
        return id;
    }

    /**
     * 设置模板工作流的唯一标识符（主键）
     *
     * @param id 要设置的主键ID
     */
    public void setId(Integer id) {
        this.id = id;
    }

    /**
     * 存储工作流定义的XML文本内容
     * 使用 @Lob 注解表示这是一个大文本字段
     * length=512 表示最大可存储长度为 512 字符
     * nullable=false 表示该字段不允许为空
     */
    @Lob
    @Column(nullable = false, length = 512)
    private String xmlText;

    /**
     * 获取当前模板工作流的XML定义文本
     *
     * @return 返回工作流定义的XML字符串
     */
    public String getXmlText() {
        return xmlText;
    }

    /**
     * 设置当前模板工作流的XML定义文本
     *
     * @param xmlText 要设置的XML字符串
     */
    public void setXmlText(String xmlText) {
        this.xmlText = xmlText;
    }


    // 新增的 JSON 描述字段
    @Lob
    @Column(length = 8192)  // 根据 JSON 大小适当调整
    private String jsonText;

    // getter & setter for jsonText
    public String getJsonText() {
        return jsonText;
    }

    public void setJsonText(String jsonText) {
        this.jsonText = jsonText;
    }
}

