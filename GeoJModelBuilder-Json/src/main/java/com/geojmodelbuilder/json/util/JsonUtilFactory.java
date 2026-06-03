package com.geojmodelbuilder.json.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.util.StdDateFormat;

import java.text.DateFormat;
import java.util.Date;

/**
 * 工具工厂，用于JSON序列化/反序列化的通用配置
 */
public class JsonUtilFactory {
    private static final ObjectMapper mapper = createDefaultMapper();

    private static ObjectMapper createDefaultMapper() {
        ObjectMapper om = new ObjectMapper();
        // 使用ISO-8601日期格式
        DateFormat df = new StdDateFormat().withColonInTimeZone(true);
        om.setDateFormat(df);
        // 美化输出
        om.enable(SerializationFeature.INDENT_OUTPUT);
        return om;
    }

    /**
     * 获取全局共享的 ObjectMapper 实例
     *
     * @return 配置好的 ObjectMapper
     */
    public static ObjectMapper getMapper() {
        return mapper;
    }

    /**
     * 将 Date 转为 ISO8601 格式字符串
     */
    public static String toIsoString(Date date) {
        return mapper.getDateFormat().format(date);
    }
}
