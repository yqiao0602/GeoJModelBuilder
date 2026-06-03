package com.geojmodelbuilder.json.serialization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

import java.io.File;
import java.io.IOException;
import java.util.List;

import com.geojmodelbuilder.core.desc.IWorkflowDesc;
import com.geojmodelbuilder.core.desc.IProcessDesc;
import com.geojmodelbuilder.core.desc.IInputParameterDesc;
import com.geojmodelbuilder.core.desc.IOutputParameterDesc;
import com.geojmodelbuilder.core.desc.WPSDataType;
import com.geojmodelbuilder.core.desc.WPSDataFormat;
import com.geojmodelbuilder.core.impl.ExecEnv;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

/**
 * 将工作流描述信息对象（IWorkflowDesc）及其子流程描述转换为 JSON 文档。
 * 支持 OGC API - Processes (WPS 2.0) 架构，使用 HTTP+JSON 语义。
 */
public class Description2JSON {
    private final IWorkflowDesc workflowDesc;
    private final ObjectMapper mapper;
    private ObjectNode root;

    /**
     * 构造函数：初始化工作流描述和 JSON 根节点
     *
     * @param workflowDesc 提供工作流描述信息的接口对象
     */
    public Description2JSON(IWorkflowDesc workflowDesc) {
        this.workflowDesc = workflowDesc;
        this.mapper = JsonUtilFactory.getMapper();
        this.root = mapper.createObjectNode();
    }

    /**
     * 构建 JSON 结构：元信息、流程描述及参数定义
     */
    private void buildJson() {
        // 工作流级元信息
        root.put("id", workflowDesc.getID());
        root.put("name", workflowDesc.getName());
        root.put("title", workflowDesc.getTitle());
        root.put("description", workflowDesc.getDescription());

        // 执行环境信息
        ExecEnv env = workflowDesc.getExecEnv();
        if (env != null) {
            ObjectNode envNode = mapper.createObjectNode();
            envNode.put("version", env.getVersion());
            envNode.put("execType", env.getExecType());
            // 如果它实际上是 WPS 的执行环境，就提取 URL 和 mode
            if (env instanceof com.geojmodelbuilder.core.impl.WPSEnv wpsEnv) {
                envNode.put("url", wpsEnv.getUrl());
                envNode.put("mode", wpsEnv.getMode());
            }
            root.set("execEnv", envNode);
        }

        // 流程数组
        ArrayNode processes = mapper.createArrayNode();
        for (IProcessDesc proc : workflowDesc.getProcesses()) {
            ObjectNode pNode = mapper.createObjectNode();
            pNode.put("id", proc.getID());
            pNode.put("name", proc.getName());
            pNode.put("title", proc.getTitle());
            pNode.put("description", proc.getDescription());

            // 流程执行环境
            ExecEnv pEnv = proc.getExecEnv();
            if (pEnv != null) {
                ObjectNode penv = mapper.createObjectNode();
                penv.put("version", pEnv.getVersion());
                penv.put("execType", pEnv.getExecType());
                if (pEnv instanceof com.geojmodelbuilder.core.impl.WPSEnv pw) {
                    penv.put("url", pw.getUrl());
                    penv.put("mode", pw.getMode());
                }
                pNode.set("execEnv", penv);
            }

            // 输入参数描述
            ArrayNode inputs = mapper.createArrayNode();
            for (IInputParameterDesc in : proc.getInputs()) {
                ObjectNode inNode = mapper.createObjectNode();
                inNode.put("name", in.getName());
                inNode.put("title", in.getTitle());
                inNode.put("description", in.getDescription());
                // 数据类型
                WPSDataType dt = in.getDataType();
                inNode.put("dataType", dt.name());
                // 支持格式列表
                ArrayNode fmts = mapper.createArrayNode();
                for (WPSDataFormat fmt : in.getFormats()) {
                    ObjectNode f = mapper.createObjectNode();
                    f.put("mimeType", fmt.getMimeType());
                    f.put("encoding", fmt.getEncoding());
                    f.put("default", fmt.isDefaultF());
                    fmts.add(f);
                }
                inNode.set("formats", fmts);
                inputs.add(inNode);
            }
            pNode.set("inputs", inputs);

            // 输出参数描述
            ArrayNode outputs = mapper.createArrayNode();
            for (IOutputParameterDesc out : proc.getOutputs()) {
                ObjectNode outNode = mapper.createObjectNode();
                outNode.put("name", out.getName());
                outNode.put("title", out.getTitle());
                outNode.put("description", out.getDescription());
                WPSDataType dt = out.getDataType();
                outNode.put("dataType", dt.name());
                ArrayNode ofmts = mapper.createArrayNode();
                for (WPSDataFormat fmt : out.getFormats()) {
                    ObjectNode f = mapper.createObjectNode();
                    f.put("mimeType", fmt.getMimeType());
                    f.put("encoding", fmt.getEncoding());
                    f.put("default", fmt.isDefaultF());
                    ofmts.add(f);
                }
                outNode.set("formats", ofmts);
                outputs.add(outNode);
            }
            pNode.set("outputs", outputs);

            processes.add(pNode);
        }
        root.set("processes", processes);
    }

    /**
     * 返回格式化的 JSON 字符串
     */
    public String toJsonText() {
        buildJson();
        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root);
        } catch (IOException e) {
            throw new RuntimeException("JSON 序列化失败", e);
        }
    }

    /**
     * 将 JSON 写入指定文件
     */
    public void save(String filePath) {
        buildJson();
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(new File(filePath), root);
        } catch (IOException e) {
            throw new RuntimeException("保存 JSON 文件失败", e);
        }
    }
}
