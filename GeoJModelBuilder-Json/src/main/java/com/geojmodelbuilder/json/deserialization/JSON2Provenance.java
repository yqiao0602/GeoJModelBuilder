package com.geojmodelbuilder.json.deserialization;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.geojmodelbuilder.core.instance.impl.WorkflowInstance;
import com.geojmodelbuilder.core.provenance.IWorkflowProv;
import com.geojmodelbuilder.core.provenance.impl.WorkflowProv;
import com.geojmodelbuilder.core.provenance.impl.ProcessProv;
import com.geojmodelbuilder.core.instance.IWorkflowInstance;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

/**
 * JSON 到 WorkflowProv 的反序列化器
 * 该类将 GeoJModelBuilder 规范的 JSON 文档或字符串解析为
 * 内存中的工作流执行溯源信息对象，包括执行时间、状态和每个流程的执行记录。
 */
public class JSON2Provenance {
    private String errInfo = "";
    private ObjectMapper mapper = JsonUtilFactory.getMapper();

    /**
     * 从 JSON 字符串中解析出 IWorkflowProv 对象
     *
     * @param jsonText JSON 字符串
     * @return 构建完成的 IWorkflowProv 实例
     */
    public IWorkflowProv parse(String jsonText) {
        try {
            JsonNode root = mapper.readTree(jsonText);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("解析 JSON 失败", e);
        }
    }

    /**
     * 从 JSON 文件中解析出 IWorkflowProv 对象
     *
     * @param jsonFile JSON 文件
     * @return 构建完成的 IWorkflowProv 实例
     */
    public IWorkflowProv parse(File jsonFile) {
        try {
            JsonNode root = mapper.readTree(jsonFile);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("解析 JSON 文件失败", e);
        }
    }

    /**
     * 从根节点构建 WorkflowProv 对象
     *
     * @throws RuntimeException 包含 ParseException 信息
     */
    private IWorkflowProv parseNode(JsonNode root) {
        try {
            // 创建一个新的 WorkflowInstance 用于承载执行信息
            IWorkflowInstance wfInst = new WorkflowInstance();
            // 构造 WorkflowProv，传入实例
            WorkflowProv wfProv = new WorkflowProv(wfInst);

            // 解析并设置工作流溯源 ID
            String provId = root.path("workflowProvId").asText(null);
            wfProv.setID(provId);

            // 解析并设置开始/结束时间
            String start = root.path("startTime").asText(null);
            if (start != null)
                wfProv.setStartTime(JsonUtilFactory.getMapper().getDateFormat().parse(start));

            String end = root.path("endTime").asText(null);
            if (end != null)
                wfProv.setEndTime(JsonUtilFactory.getMapper().getDateFormat().parse(end));

            // 解析并设置状态
            boolean status = root.path("status").asBoolean();
            wfProv.setStatus(status);

            // 遍历流程执行信息
            for (JsonNode pNode : root.path("processes")) {
                // 构建 ProcessProv 对象
                ProcessProv procProv = new ProcessProv();
                procProv.setID(pNode.path("processProvId").asText());
                // 设置流程开始/结束时间
                String ps = pNode.path("startTime").asText(null);
                if (ps != null)
                    procProv.setStartTime(JsonUtilFactory.getMapper().getDateFormat().parse(ps));

                String pe = pNode.path("endTime").asText(null);
                if (pe != null)
                    procProv.setEndTime(JsonUtilFactory.getMapper().getDateFormat().parse(pe));

                // 设置流程状态
                procProv.setStatus(pNode.path("status").asBoolean());

                // 注册流程溯源记录
                wfProv.addProcess(procProv);
            }

            // 如果 JSON 中包含 workflowInstance 字段，可以解析实例信息
            JsonNode instNode = root.path("workflowInstance");
            if (!instNode.isMissingNode()) {
                // WorkflowInstance 实现类提供 setID 方法
                ((WorkflowInstance) wfInst).setID(instNode.path("instanceId").asText());
                // TODO: 解析其他实例级别属性
            }

            return wfProv;
        } catch (ParseException e) {
            throw new RuntimeException("日期解析失败", e);
        }
    }

    /**
     * 获取解析过程中累积的错误信息
     *
     * @return 错误信息字符串
     */
    public String getErrInfo() {
        return this.errInfo;
    }
}