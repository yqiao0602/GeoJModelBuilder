package com.geojmodelbuilder.json.serialization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import com.geojmodelbuilder.core.instance.IWorkflowInstance;
import com.geojmodelbuilder.core.instance.IProcessInstance;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.data.IData;
import com.geojmodelbuilder.core.data.IComplexData;
import com.geojmodelbuilder.core.data.ILiteralData;
import com.geojmodelbuilder.core.ILink;
import com.geojmodelbuilder.core.IDataFlow;
import com.geojmodelbuilder.core.IExchange;
import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Process;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

/**
 * 将工作流实例（IWorkflowInstance）及其子流程序列化为 JSON 文档的工具类。
 */
public class Instance2JSON {
    private IWorkflowInstance workflowInstance;
    private ObjectMapper mapper = JsonUtilFactory.getMapper();
    private ObjectNode root;

    /**
     * 构造函数：初始化工作流实例及 JSON 根节点
     *
     * @param workflowInstance 提供工作流运行时数据的接口对象
     */
    public Instance2JSON(IWorkflowInstance workflowInstance) {
        this.workflowInstance = workflowInstance;
        this.root = mapper.createObjectNode();
    }

    /**
     * 构建 JSON 结构，包括元信息、流程执行及链接
     */
    private void buildJson() {
        // 基本元信息
        root.put("id", workflowInstance.getID());
        root.put("name", workflowInstance.getName());
        root.put("description", workflowInstance.getDescription());

        // 流程列表
        ArrayNode procs = mapper.createArrayNode();
        for (IProcessInstance proc : workflowInstance.getProcesses()) {
            ObjectNode p = mapper.createObjectNode();
            // 通用字段
            p.put("id", proc.getID());
            p.put("name", proc.getName());
            // 如果是 WPS2Process，就多输出 type/baseUrl/processId
            if (proc instanceof WPS2Process) {
                WPS2Process wps2 = (WPS2Process) proc;
                p.put("type", "WPS2");
                p.put("processId", wps2.getProcessId());
                p.put("baseUrl", wps2.getBaseUrl());
                p.put("title", wps2.getTitle());
            }
            // inputs/outputs 同旧逻辑，但遍历 proc.getInputs()
            ArrayNode ins = mapper.createArrayNode();
            for (IInputParameter in : proc.getInputs()) {
                ObjectNode inN = mapper.createObjectNode();
                String inputName = in.getName();
                inN.put("id", inputName);
                inN.put("name", inputName);
                IData data = in.getData();
                if (data instanceof IComplexData) {
                    Object value = data.getValue();
                    if (value != null) {
                        inN.put("href", value.toString());
                    }
                    if (data.getType() != null) {
                        inN.put("type", data.getType());
                    }
                } else if (data != null) {
                    Object value = data.getValue();
                    if (value != null) {
                        inN.putPOJO("value", value);
                    }
                    if (data.getType() != null) {
                        inN.put("type", data.getType());
                    }
                }
                ins.add(inN);
            }
            p.set("inputs", ins);

            ArrayNode outs = mapper.createArrayNode();
            for (IOutputParameter out : proc.getOutputs()) {
                ObjectNode outN = mapper.createObjectNode();
                String outputName = out.getName();
                outN.put("id", outputName);
                outN.put("name", outputName);
                IData data = out.getData();
                if (data instanceof IComplexData) {
                    Object value = data.getValue();
                    if (value != null) {
                        outN.put("href", value.toString());
                    }
                    if (data.getType() != null) {
                        outN.put("type", data.getType());
                    }
                } else if (data != null) {
                    Object value = data.getValue();
                    if (value != null) {
                        outN.putPOJO("value", value);
                    }
                    if (data.getType() != null) {
                        outN.put("type", data.getType());
                    }
                }
                outs.add(outN);
            }
            p.set("outputs", outs);

            procs.add(p);
        }
        root.set("processes", procs);

        // 构建链接数组
        ArrayNode links = mapper.createArrayNode();
        for (IProcessInstance procInst : workflowInstance.getProcesses()) {
            List<? extends ILink> linkList = procInst.getLinks();
            for (ILink link : linkList) {
                if (!(link instanceof IDataFlow)) continue;
                ObjectNode lNode = mapper.createObjectNode();
                IDataFlow df = (IDataFlow) link;
                IExchange src = df.getSourceExchange();
                IExchange tar = df.getTargetExchange();
                lNode.put("sourceProcess", df.getSourceProcess().getID());
                lNode.put("sourceVariable", src.getName());
                lNode.put("targetProcess", df.getTargetProcess().getID());
                lNode.put("targetVariable", tar.getName());
                links.add(lNode);
            }
        }
        root.set("links", links);
    }

    /**
     * 返回格式化的 JSON 字符串
     *
     * @return JSON 文本
     */
    public String toJsonText() {
        buildJson();
        try {
            return mapper.writeValueAsString(root);
        } catch (IOException e) {
            throw new RuntimeException("JSON 序列化失败", e);
        }
    }

    /**
     * 将 JSON 写入指定文件
     *
     * @param filePath 目标文件路径
     */
    public void save(String filePath) {
        buildJson();
        try {
            mapper.writeValue(new File(filePath), root);
        } catch (IOException e) {
            throw new RuntimeException("保存 JSON 文件失败", e);
        }
    }
}
