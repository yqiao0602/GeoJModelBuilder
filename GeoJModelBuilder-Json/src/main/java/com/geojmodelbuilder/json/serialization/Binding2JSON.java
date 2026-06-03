package com.geojmodelbuilder.json.serialization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;
import com.geojmodelbuilder.core.instance.IWorkflowInstance;
import com.geojmodelbuilder.core.instance.IProcessInstance;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.template.IWorkflowTemplate;
import com.geojmodelbuilder.core.template.IProcessTemplate;
import com.geojmodelbuilder.core.template.IInputPort;
import com.geojmodelbuilder.core.template.IOutPutPort;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * 将工作流模板与其实例之间的绑定关系输出为 JSON。
 * 输出结构示例：
 * {
 * "templateId": "tmpl-001",
 * "bindings": [
 * {
 * "instanceId": "inst-01",
 * "processBindings": [
 * {
 * "processTemplateId": "procA",
 * "processInstanceId": "procA-inst01",
 * "variableBindings": [
 * { "from": "in1", "to": "paramX" },
 * { "from": "out1", "to": "resultY" }
 * ]
 * },
 * ...
 * ]
 * },
 * ...
 * ]
 * }
 */
public class Binding2JSON {
    private final IWorkflowTemplate workflowTemplate;
    private final ObjectMapper mapper;
    private ObjectNode root;

    public Binding2JSON(IWorkflowTemplate workflowTemplate) {
        this.workflowTemplate = workflowTemplate;
        this.mapper = JsonUtilFactory.getMapper();
        this.root = mapper.createObjectNode();
    }

    /**
     * 构建整个绑定关系的 JSON 对象
     */
    private void buildJson() {
        root.put("templateId", workflowTemplate.getID());

        ArrayNode bindingsArr = mapper.createArrayNode();
        List<IWorkflowInstance> instances = workflowTemplate.getInstances();
        for (IWorkflowInstance wfInst : instances) {
            ObjectNode instNode = mapper.createObjectNode();
            instNode.put("instanceId", wfInst.getID());

            ArrayNode procBindings = mapper.createArrayNode();
            for (IProcessTemplate procTmpl : workflowTemplate.getProcesses()) {
                int idx = instances.indexOf(wfInst);
                // 如果某流程实例少于 idx +1 个实例，跳过
                if (procTmpl.getInstances().size() <= idx) continue;
                IProcessInstance procInst = procTmpl.getInstances().get(idx);

                ObjectNode pb = mapper.createObjectNode();
                pb.put("processTemplateId", procTmpl.getID());
                pb.put("processInstanceId", procInst.getID());

                ArrayNode varBinds = mapper.createArrayNode();
                // 输入端口绑定
                for (IInputPort inPort : procTmpl.getInputs()) {
                    if (inPort.getInstances().size() <= idx) continue;
                    IInputParameter inParam = inPort.getInstances().get(idx);
                    ObjectNode vb = mapper.createObjectNode();
                    vb.put("from", inPort.getName());
                    vb.put("to", inParam.getName());
                    varBinds.add(vb);
                }
                // 输出端口绑定
                for (IOutPutPort outPort : procTmpl.getOutputs()) {
                    if (outPort.getInstances().size() <= idx) continue;
                    IOutputParameter outParam = outPort.getInstances().get(idx);
                    ObjectNode vb = mapper.createObjectNode();
                    vb.put("from", outPort.getName());
                    vb.put("to", outParam.getName());
                    varBinds.add(vb);
                }
                pb.set("variableBindings", varBinds);
                procBindings.add(pb);
            }
            instNode.set("processBindings", procBindings);
            bindingsArr.add(instNode);
        }
        root.set("bindings", bindingsArr);
    }

    /**
     * 获取格式化后的 JSON 文本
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
     * 将 JSON 写入文件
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
