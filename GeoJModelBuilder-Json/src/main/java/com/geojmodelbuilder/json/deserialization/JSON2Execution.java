package com.geojmodelbuilder.json.deserialization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.geojmodelbuilder.core.impl.DataFlowImpl;
import com.geojmodelbuilder.core.data.IData;
import com.geojmodelbuilder.core.data.impl.ComplexData;
import com.geojmodelbuilder.core.data.impl.LiteralData;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.instance.impl.InputParameter;
import com.geojmodelbuilder.core.instance.impl.OutputParameter;
import com.geojmodelbuilder.core.instance.impl.WorkflowInstance;
import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Process;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

import java.io.File;
import java.io.IOException;
import java.util.Iterator;

/**
 * JSON 到 WorkflowInstance 的反序列化器 (执行结果版)
 * <p>
 * 解析符合 Instance2JSON 输出的 JSON，重建流程实例及其参数、链接状态。
 */
public class JSON2Execution {
    private final ObjectMapper mapper = JsonUtilFactory.getMapper();

    /**
     * 从 JSON 字符串解析出 WorkflowInstance
     */
    public WorkflowInstance parse(String jsonText) {
        try {
            JsonNode root = mapper.readTree(jsonText);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("JSON 解析失败", e);
        }
    }

    /**
     * 从 JSON 文件解析出 WorkflowInstance
     */
    public WorkflowInstance parse(File jsonFile) {
        try {
            JsonNode root = mapper.readTree(jsonFile);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("读取 JSON 文件失败", e);
        }
    }

    private WorkflowInstance parseNode(JsonNode root) {
        WorkflowInstance wfInst = new WorkflowInstance();
        // 基本信息
        wfInst.setID(root.path("id").asText(null));
        wfInst.setName(root.path("name").asText(null));
        wfInst.setDescription(root.path("description").asText(null));

        // 解析流程执行块
        Iterator<JsonNode> procIt = root.path("processes").elements();
        while (procIt.hasNext()) {
            JsonNode p = procIt.next();
            String pid = p.path("id").asText();
            String baseUrl = p.path("baseUrl").asText(null); // 基址
            WPS2Process proc = new WPS2Process(baseUrl != null ? baseUrl : "", pid);
            proc.setTitle(p.path("title").asText(null));
            // 解析 inputs
            for (JsonNode in : p.path("inputs")) {
                String name = textOr(in, "id", "name");
                if (name == null || name.isEmpty()) {
                    continue;
                }
                boolean isComplex = in.hasNonNull("href");
                IData data = isComplex ? new ComplexData() : new LiteralData();
                if (isComplex) {
                    JsonNode href = in.path("href");
                    if (!href.isMissingNode() && !href.isNull()) {
                        data.setValue(href.asText());
                    }
                } else {
                    JsonNode val = in.path("value");
                    if (!val.isMissingNode() && !val.isNull()) {
                        data.setValue(val.isValueNode() ? val.asText() : val.toString());
                    }
                }
                if (in.has("type") && !in.path("type").asText().isEmpty()) {
                    data.setType(in.path("type").asText());
                }
                IInputParameter ip = proc.createInput(name, !isComplex);
                ip.setData(data);
            }
            // 解析 outputs
            for (JsonNode out : p.path("outputs")) {
                String name = textOr(out, "id", "name");
                if (name == null || name.isEmpty()) {
                    continue;
                }
                boolean isComplex = out.hasNonNull("href");
                IData data = isComplex ? new ComplexData() : new LiteralData();
                if (isComplex) {
                    JsonNode href = out.path("href");
                    if (!href.isMissingNode() && !href.isNull()) {
                        data.setValue(href.asText());
                    }
                } else {
                    JsonNode val = out.path("value");
                    if (!val.isMissingNode() && !val.isNull()) {
                        data.setValue(val.isValueNode() ? val.asText() : val.toString());
                    }
                }
                if (out.has("type") && !out.path("type").asText().isEmpty()) {
                    data.setType(out.path("type").asText());
                }
                IOutputParameter op = proc.createOutput(name, !isComplex);
                op.setData(data);
            }

            wfInst.addProcess(proc);
        }

        // 重建链接
        Iterator<JsonNode> linkIt = root.path("links").elements();
        while (linkIt.hasNext()) {
            JsonNode l = linkIt.next();
            String srcPid = l.path("sourceProcess").asText();
            String srcVar = l.path("sourceVariable").asText();
            String tarPid = l.path("targetProcess").asText();
            String tarVar = l.path("targetVariable").asText();

            WPS2Process src = (WPS2Process) wfInst.getProcesses()
                    .stream()
                    .filter(p -> p.getID().equals(srcPid))
                    .findFirst()
                    .orElse(null);
            WPS2Process tar = (WPS2Process) wfInst.getProcesses()
                    .stream()
                    .filter(p -> p.getID().equals(tarPid))
                    .findFirst()
                    .orElse(null);
            if (src != null && tar != null) {
                IOutputParameter out = src.getOutputs().stream()
                        .filter(o -> o.getName().equals(srcVar))
                        .findFirst().orElse(null);
                IInputParameter in = tar.getInputs().stream()
                        .filter(i -> i.getName().equals(tarVar))
                        .findFirst().orElse(null);
                if (out != null && in != null) {
                    DataFlowImpl df = new DataFlowImpl(src, out, tar, in);
                    src.addLink(df);
                    tar.addLink(df);
                }
            }
        }

        return wfInst;
    }

    private String textOr(JsonNode node, String... fields) {
        if (node == null) {
            return null;
        }
        for (String field : fields) {
            JsonNode child = node.path(field);
            if (child.isTextual() && !child.asText().isEmpty()) {
                return child.asText();
            }
        }
        return null;
    }
}
