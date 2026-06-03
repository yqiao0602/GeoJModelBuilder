package com.geojmodelbuilder.server.entities;

import javax.persistence.MappedSuperclass;

/**
 * AbstractResource类是一个抽象的资源类，用于表示系统中的各种资源
 * 它提供了资源的基本属性，如标识符、标题和描述
 * 该类被标记为@MappedSuperclass，表示它是一个映射超级类，其属性可以被子类继承并在持久化时映射到数据库表中
 */
@MappedSuperclass
public class AbstractResource {

    /**
     * 资源的唯一标识符，用于在系统中唯一识别一个资源
     */
    private String identifier;

    /**
     * 资源的标题，用于简短描述资源的内容或名称
     */
    private String title;

    /**
     * 资源的描述，提供资源的详细信息或用途
     */
    private String description;

    /**
     * 获取资源的标识符
     *
     * @return 资源的标识符字符串
     */
    public String getIdentifier() {
        return identifier;
    }

    /**
     * 设置资源的标识符
     *
     * @param identifier 要设置的资源标识符字符串
     */
    public void setIdentifier(String identifier) {
        this.identifier = identifier;
    }

    /**
     * 获取资源的标题
     *
     * @return 资源的标题字符串
     */
    public String getTitle() {
        return title;
    }

    /**
     * 设置资源的标题
     *
     * @param title 要设置的资源标题字符串
     */
    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * 获取资源的描述
     *
     * @return 资源的描述字符串
     */
    public String getDescription() {
        return description;
    }

    /**
     * 设置资源的描述
     *
     * @param description 要设置的资源描述字符串
     */
    public void setDescription(String description) {
        this.description = description;
    }
}
