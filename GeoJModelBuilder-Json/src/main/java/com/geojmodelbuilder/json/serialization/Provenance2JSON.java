package com.geojmodelbuilder.json.serialization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

import java.io.File;
import java.io.IOException;
import java.util.Date;
import java.util.UUID;

import com.geojmodelbuilder.core.provenance.IWorkflowProv;
import com.geojmodelbuilder.core.provenance.IProcessProv;
import com.geojmodelbuilder.core.instance.IWorkflowInstance;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.IProcess;
import com.geojmodelbuilder.core.data.IData;
import com.geojmodelbuilder.core.data.IReferenceData;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

/**
 * 将工作流溯源信息（IWorkflowProv）转换为 JSON 文档的工具类。
 */
public class Provenance2JSON {
    private IWorkflowProv workflowProv;
    private IWorkflowInstance workflowInst;
    private ObjectMapper mapper = JsonUtilFactory.getMapper();
    private ObjectNode root;

    public Provenance2JSON(IWorkflowProv workflowProv, IWorkflowInstance workflowInst) {
        this.workflowProv = workflowProv;
        this.workflowInst = workflowInst;
        this.root = mapper.createObjectNode();
    }

    /**
     * 构建 JSON 树结构
     */
    private void buildJson() {
        root.put("workflowProvId", workflowProv.getID());
        root.put("startTime", JsonUtilFactory.toIsoString(workflowProv.getStartTime()));
        root.put("endTime", JsonUtilFactory.toIsoString(workflowProv.getEndTime()));
        root.put("status", workflowProv.getStatus());

        ArrayNode processes = mapper.createArrayNode();
        for (IProcessProv procProv : workflowProv.getProcesses()) {
            ObjectNode pNode = mapper.createObjectNode();
            pNode.put("processProvId", procProv.getID());
            pNode.put("startTime", JsonUtilFactory.toIsoString(procProv.getStartTime()));
            pNode.put("endTime", JsonUtilFactory.toIsoString(procProv.getEndTime()));
            pNode.put("status", procProv.getStatus());
            // inputs
            ArrayNode inputs = mapper.createArrayNode();
            for (IInputParameter inParam : procProv.getInputs()) {
                IData data = inParam.getData();
                if (data == null) continue;
                ObjectNode inNode = mapper.createObjectNode();
                inNode.put("name", inParam.getName());
                inNode.put("value", data.getValue().toString());
                if (data instanceof IReferenceData) {
                    IReferenceData ref = (IReferenceData) data;
                    inNode.put("href", ref.getValue().toString());
                    inNode.put("mimeType", ref.getMimeType());
                }
                inputs.add(inNode);
            }
            pNode.set("inputs", inputs);
            // outputs
            ArrayNode outputs = mapper.createArrayNode();
            for (IOutputParameter outParam : procProv.getOutputs()) {
                IData data = outParam.getData();
                if (data == null) continue;
                ObjectNode outNode = mapper.createObjectNode();
                outNode.put("name", outParam.getName());
                outNode.put("value", data.getValue().toString());
                outputs.add(outNode);
            }
            pNode.set("outputs", outputs);
            processes.add(pNode);
        }
        root.set("processes", processes);

        if (workflowInst != null) {
            ObjectNode instNode = mapper.createObjectNode();
            instNode.put("instanceId", workflowInst.getID());
            // additional instance fields if needed
            root.set("workflowInstance", instNode);
        }
    }

    /**
     * 获取 JSON 文本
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
     * 保存为文件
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
