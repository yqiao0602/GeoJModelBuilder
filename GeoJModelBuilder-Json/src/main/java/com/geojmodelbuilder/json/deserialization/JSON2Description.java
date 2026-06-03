package com.geojmodelbuilder.json.deserialization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.geojmodelbuilder.core.IDataFlow;
import com.geojmodelbuilder.core.desc.*;
import com.geojmodelbuilder.core.desc.impl.*;
import com.geojmodelbuilder.core.impl.DataFlowImpl;
import com.geojmodelbuilder.core.impl.ExecEnv;
import com.geojmodelbuilder.core.impl.WPSEnv;
import com.geojmodelbuilder.json.util.JsonUtilFactory;

import java.io.File;
import java.io.IOException;
import java.util.Iterator;

/**
 * JSON 到 WorkflowDesc 的反序列化器
 * <p>
 * 将符合 WPS 2.0 + JSON 语义的描述文档，解析成 {@link WorkflowDesc} 包含的流程描述模型。
 */
public class JSON2Description {

    private final ObjectMapper mapper = JsonUtilFactory.getMapper();
    private String errInfo = "";

    /**
     * 从 JSON 字符串解析
     */
    public WorkflowDesc parse(String jsonText) {
        try {
            JsonNode root = mapper.readTree(jsonText);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("JSON 反序列化失败", e);
        }
    }

    /**
     * 从 JSON 文件解析
     */
    public WorkflowDesc parse(File jsonFile) {
        try {
            JsonNode root = mapper.readTree(jsonFile);
            return parseNode(root);
        } catch (IOException e) {
            throw new RuntimeException("读取 JSON 文件失败", e);
        }
    }

    /**
     * 核心解析逻辑
     */
    private WorkflowDesc parseNode(JsonNode root) {
        WorkflowDesc wf = new WorkflowDesc();

        // 工作流元信息
        wf.setID(root.path("id").asText(null));
        wf.setName(root.path("name").asText(null));
        wf.setTitle(root.path("title").asText(null));
        wf.setDescription(root.path("description").asText(null));

        // 执行环境（可选）
        JsonNode envNode = root.path("execEnv");
        if (!envNode.isMissingNode()) {
            ExecEnv env;
            // 如果包含 URL/模式，则认为是 WPSEnv
            if (envNode.has("url") || envNode.has("mode")) {
                WPSEnv wps = new WPSEnv();
                wps.setUrl(envNode.path("url").asText(null));
                wps.setMode(envNode.path("mode").asText(null));
                wps.setVersion(envNode.path("version").asText(null));
                env = wps;
            } else {
                env = new ExecEnv();
                env.setVersion(envNode.path("version").asText(null));
                env.setExecType(envNode.path("execType").asText(null));
                env.setId(envNode.path("id").asText(null));
            }
            wf.setExecEnv(env);
        }

        // 解析流程描述数组
        ArrayNode procs = (ArrayNode) root.path("processes");
        for (Iterator<JsonNode> it = procs.elements(); it.hasNext(); ) {
            JsonNode p = it.next();
            ProcessDesc pd = new ProcessDesc();

            pd.setID(p.path("id").asText(null));
            pd.setName(p.path("name").asText(null));
            pd.setTitle(p.path("title").asText(null));
            pd.setDescription(p.path("description").asText(null));

            // 流程执行环境
            JsonNode pEnvNode = p.path("execEnv");
            if (!pEnvNode.isMissingNode()) {
                ExecEnv penv;
                if (pEnvNode.has("url") || pEnvNode.has("mode")) {
                    WPSEnv wps = new WPSEnv();
                    wps.setUrl(pEnvNode.path("url").asText(null));
                    wps.setMode(pEnvNode.path("mode").asText(null));
                    wps.setVersion(pEnvNode.path("version").asText(null));
                    penv = wps;
                } else {
                    penv = new ExecEnv();
                    penv.setVersion(pEnvNode.path("version").asText(null));
                    penv.setExecType(pEnvNode.path("execType").asText(null));
                    penv.setId(pEnvNode.path("id").asText(null));
                }
                pd.setExecEnv(penv);
            }

            // 输入参数描述
            ArrayNode ins = (ArrayNode) p.path("inputs");
            for (Iterator<JsonNode> inIt = ins.elements(); inIt.hasNext(); ) {
                JsonNode inNode = inIt.next();
                InputParameterDesc ip = new InputParameterDesc();
                ip.setName(inNode.path("name").asText(null));
                ip.setTitle(inNode.path("title").asText(null));
                ip.setDescription(inNode.path("description").asText(null));
                // 数据类型
                String dt = inNode.path("dataType").asText();
                ip.setDataType(WPSDataType.valueOf(dt));
                // 格式列表
                ArrayNode fmts = (ArrayNode) inNode.path("formats");
                for (Iterator<JsonNode> fIt = fmts.elements(); fIt.hasNext(); ) {
                    JsonNode f = fIt.next();
                    WPSDataFormat fmt = new WPSDataFormat();
                    fmt.setMimeType(f.path("mimeType").asText(null));
                    fmt.setEncoding(f.path("encoding").asText(null));
                    fmt.setDefaultF(f.path("isDefault").asBoolean(false));
                    ip.addFormat(fmt);
                }
                // 元数据
                ArrayNode metas = (ArrayNode) inNode.path("metadata");
                for (Iterator<JsonNode> mIt = metas.elements(); mIt.hasNext(); ) {
                    JsonNode m = mIt.next();
                    Metadata md = new Metadata();
                    md.setRole(m.path("role").asText(null));
                    md.setHref(m.path("href").asText(null));
                    ip.addMeta(md);
                }
                pd.addInput(ip);
            }

            // 输出参数描述
            ArrayNode outs = (ArrayNode) p.path("outputs");
            for (Iterator<JsonNode> oIt = outs.elements(); oIt.hasNext(); ) {
                JsonNode outNode = oIt.next();
                OutputParameterDesc op = new OutputParameterDesc();
                op.setName(outNode.path("name").asText(null));
                op.setTitle(outNode.path("title").asText(null));
                op.setDescription(outNode.path("description").asText(null));
                String dt = outNode.path("dataType").asText();
                op.setDataType(WPSDataType.valueOf(dt));
                ArrayNode ofmts = (ArrayNode) outNode.path("formats");
                for (Iterator<JsonNode> fIt = ofmts.elements(); fIt.hasNext(); ) {
                    JsonNode f = fIt.next();
                    WPSDataFormat fmt = new WPSDataFormat();
                    fmt.setMimeType(f.path("mimeType").asText(null));
                    fmt.setEncoding(f.path("encoding").asText(null));
                    fmt.setDefaultF(f.path("isDefault").asBoolean(false));
                    op.addFormat(fmt);
                }
                pd.addOutput(op);
            }

            wf.addProcess(pd);
        }

        // 可选：解析流程间链接（如果描述中包含 links 数组）
        ArrayNode links = (ArrayNode) root.path("links");
        if (links != null) {
            for (Iterator<JsonNode> lIt = links.elements(); lIt.hasNext(); ) {
                JsonNode l = lIt.next();
                String srcId = l.path("sourceProcess").asText();
                String srcVar = l.path("sourceVariable").asText();
                String tarId = l.path("targetProcess").asText();
                String tarVar = l.path("targetVariable").asText();
                IProcessDesc src = wf.getProcesses().stream()
                        .filter(p -> p.getID().equals(srcId)).findFirst().orElse(null);
                IProcessDesc tar = wf.getProcesses().stream()
                        .filter(p -> p.getID().equals(tarId)).findFirst().orElse(null);
                if (src != null && tar != null) {
                    IDataFlow df = new DataFlowImpl(src, src.getOutput(srcVar),
                            tar, tar.getInput(tarVar));
                    src.addLink(df);
                    tar.addLink(df);
                }
            }
        }

        return wf;
    }

    /**
     * 错误信息（可选）
     */
    public String getErrInfo() {
        return errInfo;
    }
}
