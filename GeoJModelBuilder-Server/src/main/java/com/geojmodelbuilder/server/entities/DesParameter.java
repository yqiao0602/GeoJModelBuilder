/**
 * Copyright (C) 2013 - 2016 Wuhan University
 * <p>
 * This program is free software; you can redistribute and/or modify it under
 * the terms of the GNU General Public License version 2 as published by the
 * Free Software Foundation.
 * <p>
 * This program is distributed WITHOUT ANY WARRANTY; even without the implied
 * WARRANTY OF MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 */
package com.geojmodelbuilder.server.entities;

import com.geojmodelbuilder.core.instance.IProcessInstance;

/**
 * @author Mingda Zhang
 *
 */

/**
 * DES（离散事件系统）流程参数的抽象类
 * 该类定义了DES流程参数的基本属性和方法
 */
public abstract class DesParameter {
    // 参数名称
    private String name;
    // 移除了owner属性，因为在此代码片段中未使用
    private String id; // 参数唯一标识符
    private String description; // 参数描述

    /**
     * 设置参数的名称
     *
     * @param name 参数的名称
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * 获取参数的名称
     *
     * @return 返回参数的名称
     */
    public String getName() {
        return this.name;
    }

    /**
     * 获取参数的所有者
     * 此方法用于返回拥有此参数的流程实例
     * 目前未实现，始终返回null
     *
     * @return 参数的所有者，或null（如果不适用）
     */
    public IProcessInstance getOwner() {
        return null;
    }

    /**
     * 设置参数的唯一标识符
     *
     * @param id 参数的唯一标识符
     */
    public void setID(String id) {
        this.id = id;
    }

    /**
     * 获取参数的唯一标识符
     *
     * @return 返回参数的唯一标识符
     */
    public String getID() {
        return this.id;
    }

    /**
     * 获取参数的描述信息
     *
     * @return 返回参数的描述
     */
    public String getDescription() {
        return description;
    }

    /**
     * 设置参数的描述信息
     *
     * @param description 要设置的参数描述
     */
    public void setDescription(String description) {
        this.description = description;
    }
}

