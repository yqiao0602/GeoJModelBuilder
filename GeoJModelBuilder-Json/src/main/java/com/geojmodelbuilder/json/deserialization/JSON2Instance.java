package com.geojmodelbuilder.json.deserialization;

import java.io.File;
import java.io.IOException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.geojmodelbuilder.core.instance.impl.WorkflowInstance;
import com.geojmodelbuilder.core.instance.IProcessInstance;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.impl.DataFlowImpl;
import com.geojmodelbuilder.core.IDataFlow;

import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Process;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

/**
 * JSON 到 WorkflowInstance 的反序列化器
 * <p>
 * 该类用于将符合 GeoJModelBuilder 规范的 JSON 文档或字符串解析为
 * 内存中的工作流执行实例对象，包括流程实例、输入输出参数及其数据内容，
 * 以及流程之间的数据连接关系。
 */
public class JSON2Instance {
    private String errInfo = "";
    private ObjectMapper mapper = JsonUtilFactory.getMapper();

    /**
     * 从 JSON 字符串中解析出 WorkflowInstance 对象
     *
     * @param jsonText JSON 文本
     * @return 构建完成的 WorkflowInstance，解析失败时抛出异常
     */
    public WorkflowInstance parse(String jsonText) {
        try {
            JsonNode root = mapper.readTree(jsonText);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("解析 JSON 失败", e);
        }
    }

    /**
     * 从 JSON 文件中解析出 WorkflowInstance 对象
     *
     * @param jsonFile JSON 文件
     * @return 构建完成的 WorkflowInstance
     */
    public WorkflowInstance parse(File jsonFile) {
        try {
            JsonNode root = mapper.readTree(jsonFile);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("解析 JSON 文件失败", e);
        }
    }

    /**
     * 从根节点构建 WorkflowInstance 对象
     */
    private WorkflowInstance parseNode(JsonNode root) {
        WorkflowInstance workflowInstance = new WorkflowInstance();
        workflowInstance.setID(root.path("id").asText());
        workflowInstance.setName(root.path("name").asText());
        workflowInstance.setDescription(root.path("description").asText());

        // 解析流程
        for (JsonNode p : root.path("processes")) {
            IProcessInstance proc;
            String type = p.path("type").asText(null);

            if ("WPS2".equalsIgnoreCase(type)) {
                String baseUrl = p.path("baseUrl").asText();
                String pid = p.path("processId").asText();
                WPS2Process wps2 = new WPS2Process(baseUrl, pid);
                wps2.setTitle(p.path("title").asText(null));
                proc = wps2;
            } else {
                // 其他类型暂未支持，跳过
                continue;
            }

            proc.setID(p.path("id").asText());
            proc.setName(p.path("name").asText());

            // inputs
            for (JsonNode inN : p.path("inputs")) {
                String inputName = textOr(inN, "id", "name");
                if (inputName == null || inputName.isEmpty()) {
                    continue;
                }
                boolean isComplex = inN.hasNonNull("href");
                IInputParameter in = ((WPS2Process) proc).createInput(inputName, !isComplex);
                if (isComplex) {
                    JsonNode href = inN.path("href");
                    if (!href.isMissingNode() && !href.isNull()) {
                        in.getData().setValue(href.asText());
                    }
                } else {
                    JsonNode val = inN.path("value");
                    if (!val.isMissingNode() && !val.isNull()) {
                        in.getData().setValue(val.isValueNode() ? val.asText() : val.toString());
                    }
                }
                if (inN.has("type") && !inN.path("type").asText().isEmpty()) {
                    in.getData().setType(inN.path("type").asText());
                }
            }
            // outputs
            for (JsonNode outN : p.path("outputs")) {
                String outputName = textOr(outN, "id", "name");
                if (outputName == null || outputName.isEmpty()) {
                    continue;
                }
                boolean isComplex = outN.hasNonNull("href");
                IOutputParameter out = ((WPS2Process) proc).createOutput(outputName, !isComplex);
                if (isComplex) {
                    JsonNode href = outN.path("href");
                    if (!href.isMissingNode() && !href.isNull()) {
                        out.getData().setValue(href.asText());
                    }
                } else {
                    JsonNode val = outN.path("value");
                    if (!val.isMissingNode() && !val.isNull()) {
                        out.getData().setValue(val.isValueNode() ? val.asText() : val.toString());
                    }
                }
                if (outN.has("type") && !outN.path("type").asText().isEmpty()) {
                    out.getData().setType(outN.path("type").asText());
                }
            }

        workflowInstance.addProcess(proc);
        }

        // 解析流程间的数据流链接
        for (JsonNode lNode : root.path("links")) {
            String srcId = lNode.path("sourceProcess").asText();
            String srcVar = lNode.path("sourceVariable").asText();
            String tarId = lNode.path("targetProcess").asText();
            String tarVar = lNode.path("targetVariable").asText();

            // 查找流程实例
            IProcessInstance srcProc = searchById(workflowInstance, srcId);
            IProcessInstance tarProc = searchById(workflowInstance, tarId);

            // 获取对应端口
            IOutputParameter outParam = srcProc.getOutput(srcVar);
            IInputParameter inParam = tarProc.getInput(tarVar);

            // 创建并添加数据流连接
            IDataFlow df = new DataFlowImpl(srcProc, outParam, tarProc, inParam);
            srcProc.addLink(df);
            tarProc.addLink(df);
        }

        return workflowInstance;
    }

    /**
     * 根据流程 ID 查找 IProcessInstance
     */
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

    private IProcessInstance searchById(WorkflowInstance wf, String id) {
        for (IProcessInstance proc : wf.getProcesses()) {
            if (proc.getID().equals(id)) return proc;
        }
        return null;
    }

    /**
     * 获取解析过程中的错误信息
     */
    public String getErrInfo() {
        return errInfo.toString();
    }
}
