package com.geojmodelbuilder.server.entities;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;

/**
 * User 实体类表示系统中的用户对象
 * 该类通过 JPA 注解映射到数据库表（默认为 user），用于存储和管理用户的基本信息
 */
@Entity
public class User {

    /**
     * 数据库主键ID，唯一标识每一个用户对象
     * GenerationType.AUTO 表示由JPA根据底层数据库自动选择生成策略（如自增、序列等）
     */
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Integer id;

    /**
     * 用户的姓名字段
     */
    private String name;

    /**
     * 用户的电子邮件地址字段
     */
    private String email;

    /**
     * 获取用户的唯一标识符（主键ID）
     *
     * @return 返回 Integer 类型的用户ID
     */
    public Integer getId() {
        return id;
    }

    /**
     * 设置用户的唯一标识符（主键ID）
     *
     * @param id 要设置的用户ID
     */
    public void setId(Integer id) {
        this.id = id;
    }

    /**
     * 获取用户的姓名
     *
     * @return 返回 String 类型的用户姓名
     */
    public String getName() {
        return name;
    }

    /**
     * 设置用户的姓名
     *
     * @param name 要设置的用户姓名字符串
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取用户的电子邮件地址
     *
     * @return 返回 String 类型的电子邮件地址
     */
    public String getEmail() {
        return email;
    }

    /**
     * 设置用户的电子邮件地址
     *
     * @param email 要设置的电子邮件地址字符串
     */
    public void setEmail(String email) {
        this.email = email;
    }
}
