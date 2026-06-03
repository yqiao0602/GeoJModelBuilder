package com.geojmodelbuilder.server.entities;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;

public interface WPSProcessRepository extends CrudRepository<WPSProcessSimple, Integer> {
    /*
     * error ocurred when there are more than one records
     * */

    /**
     * 根据名称查询WPSProcessSimple实体
     * 使用JPQL查询语言来编写查询，提高查询的可读性和维护性
     *
     * @param name WPSProcessSimple实体的名称
     * @return 返回匹配名称的WPSProcessSimple实体，如果没有找到匹配的实体则返回null
     */
    @Query("select w from WPSProcessSimple w where w.name = ?1")
    WPSProcessSimple findProcessByName(String name);

}