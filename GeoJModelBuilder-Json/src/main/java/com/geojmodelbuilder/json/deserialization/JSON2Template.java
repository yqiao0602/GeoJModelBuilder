package com.geojmodelbuilder.json.deserialization;

import java.io.File;
import java.io.IOException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.geojmodelbuilder.core.template.impl.WorkflowTemplate;
import com.geojmodelbuilder.core.template.impl.ProcessTemplate;
import com.geojmodelbuilder.core.template.impl.InputPort;
import com.geojmodelbuilder.core.template.impl.OutputPort;
import com.geojmodelbuilder.core.impl.DataFlowImpl;
import com.geojmodelbuilder.core.template.IProcessTemplate;
import com.geojmodelbuilder.core.template.IInputPort;
import com.geojmodelbuilder.core.template.IOutPutPort;
import com.geojmodelbuilder.core.template.IWorkflowTemplate;
import com.geojmodelbuilder.core.ILink;
import com.geojmodelbuilder.core.IDataFlow;
import com.geojmodelbuilder.core.IExchange;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

/**
 * 将 JSON 文档反序列化为 WorkflowTemplate 对象的工具类。
 */
public class JSON2Template {

    private ObjectMapper mapper = JsonUtilFactory.getMapper();
    private String errInfo = "";

    public IWorkflowTemplate parse(String jsonText) {
        try {
            JsonNode root = mapper.readTree(jsonText);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("解析 JSON 失败", e);
        }
    }

    public IWorkflowTemplate parse(File jsonFile) {
        try {
            JsonNode root = mapper.readTree(jsonFile);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("解析 JSON 文件失败", e);
        }
    }

    private IWorkflowTemplate parseNode(JsonNode root) {
        WorkflowTemplate wf = new WorkflowTemplate();
        wf.setID(root.path("id").asText(null));
        wf.setName(root.path("name").asText(null));
        wf.setDescription(root.path("description").asText(null));

        for (JsonNode pNode : root.path("processes")) {
            ProcessTemplate pt = new ProcessTemplate();
            pt.setID(pNode.path("id").asText());
            pt.setName(pNode.path("name").asText());
            for (JsonNode in : pNode.path("inputs")) {
                pt.addInput(new InputPort(pt, in.asText()));
            }
            for (JsonNode out : pNode.path("outputs")) {
                pt.addOutput(new OutputPort(pt, out.asText()));
            }
            wf.addProcess(pt);
        }

        // 遍历 JSON 中的 "links" 数组，解析每个数据流链接的定义
        for (JsonNode lNode : root.path("links")) {
            // 从 JSON 节点获取源流程 ID 和源变量名称
            String srcId = lNode.path("sourceProcess").asText();
            String srcVar = lNode.path("sourceVariable").asText();
            // 从 JSON 节点获取目标流程 ID 和目标变量名称
            String tarId = lNode.path("targetProcess").asText();
            String tarVar = lNode.path("targetVariable").asText();

            // 根据流程 ID 查找对应的 IProcessTemplate 对象
            IProcessTemplate src = wf.getProcessById(srcId);
            IProcessTemplate tar = wf.getProcessById(tarId);
            // 获取源流程的输出端口和目标流程的输入端口
            // 数据流方向：src.output → tar.input
            IOutPutPort outPort = src.getOutput(srcVar);
            IInputPort inPort = tar.getInput(tarVar);
            // 创建一个表示从 src.outPort 到 tar.inPort 的数据流对象
            IDataFlow df = new DataFlowImpl(src, outPort, tar, inPort);
            // 在源流程和目标流程模板中注册此数据流链接
            ((ProcessTemplate) src).addLink(df);
            ((ProcessTemplate) tar).addLink(df);
        }
        return wf;
    }
}
