package com.geojmodelbuilder.json.serialization;

import java.io.File;
import java.io.IOException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

import com.geojmodelbuilder.core.template.IWorkflowTemplate;
import com.geojmodelbuilder.core.template.IProcessTemplate;
import com.geojmodelbuilder.core.template.IInputPort;
import com.geojmodelbuilder.core.template.IOutPutPort;
import com.geojmodelbuilder.core.ILink;
import com.geojmodelbuilder.core.IDataFlow;
import com.geojmodelbuilder.core.IExchange;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

/**
 * 将工作流模板对象 [IWorkflowTemplate] 转换为 JSON 文档的工具类。
 */
public class Template2JSON {

    private IWorkflowTemplate workflowTemplate;
    private ObjectMapper mapper = JsonUtilFactory.getMapper();
    private ObjectNode root;

    public Template2JSON(IWorkflowTemplate workflowTemplate) {
        this.workflowTemplate = workflowTemplate;
        this.root = mapper.createObjectNode();
    }

    /**
     * 构建 JSON 树结构
     */
    private void buildJson() {
        root.put("id", workflowTemplate.getID());
        root.put("name", workflowTemplate.getName());
        root.put("description", workflowTemplate.getDescription());

        ArrayNode processes = mapper.createArrayNode();
        for (IProcessTemplate proc : workflowTemplate.getProcesses()) {
            ObjectNode pNode = mapper.createObjectNode();
            String pid = proc.getID();
            pNode.put("id", pid == null ? java.util.UUID.randomUUID().toString() : pid);
            pNode.put("name", proc.getName());

            ArrayNode inputs = mapper.createArrayNode();
            for (IInputPort in : proc.getInputs()) {
                inputs.add(in.getName());
            }
            pNode.set("inputs", inputs);

            ArrayNode outputs = mapper.createArrayNode();
            for (IOutPutPort out : proc.getOutputs()) {
                outputs.add(out.getName());
            }
            pNode.set("outputs", outputs);

            processes.add(pNode);
        }
        root.set("processes", processes);

        ArrayNode links = mapper.createArrayNode();
        for (IProcessTemplate proc : workflowTemplate.getProcesses()) {
            for (ILink link : proc.getLinks()) {
                if (!(link instanceof IDataFlow)) continue;
                IDataFlow df = (IDataFlow) link;
                ObjectNode lNode = mapper.createObjectNode();
                String srcId = df.getSourceProcess().getID();
                String srcVar = df.getSourceExchange().getName();
                String tarId = df.getTargetProcess().getID();
                String tarVar = df.getTargetExchange().getName();
                lNode.put("sourceProcess", srcId);
                lNode.put("sourceVariable", srcVar);
                lNode.put("targetProcess", tarId);
                lNode.put("targetVariable", tarVar);
                links.add(lNode);
            }
        }
        root.set("links", links);
    }

    /**
     * 获取构建完成的 JSON 文本字符串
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
     * 将 JSON 文本保存到文件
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