package com.geojmodelbuilder.server.util;

import cn.edu.whu.geos.xpso.x10.ProcessExecutionDocument;
import com.geojmodelbuilder.core.instance.IWorkflowInstance;
import com.geojmodelbuilder.core.instance.IProcessInstance;
import com.geojmodelbuilder.core.provenance.IProcessProv;
import com.geojmodelbuilder.core.provenance.IWorkflowProv;
import com.geojmodelbuilder.engine.impl.WorkflowExecutor;
import com.geojmodelbuilder.json.serialization.Instance2JSON;
import com.geojmodelbuilder.server.entities.ExecutedProcessInfo;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfo;
import com.geojmodelbuilder.xml.serialization.Instance2XML;

/**
 * ExecutedWorkflowInfoUtil 工具类：
 * - 负责把 WorkflowExecutor 中的信息，打包到 ExecutedWorkflowInfo 实体中
 * - 提供“排除 XML”与“排除 JSON”方法，便于列表查询时不返回过大字段
 */
public class ExecutedWorkflowInfoUtil {

    /**
     * 生成执行工作流信息对象 ExecutedWorkflowInfo
     * <p>
     * 如果 executor.getEngine().getWorkflowTrace() 使用的是 WPS 1.0/XML 模式，
     * 则继续调用 Instance2XML 保存 xmlText；否则使用 Instance2JSON 保存 jsonText。
     *
     * @param taskId   任务 ID
     * @param executor WorkflowExecutor
     * @return 返回填充完成的 ExecutedWorkflowInfo
     */
    public ExecutedWorkflowInfo generate(String taskId, WorkflowExecutor executor) {
        // 1. 从 executor 中取出当前正在执行的工作流实例
        IWorkflowInstance workflowInstance = executor.getEngine().getWorkflow();
        IWorkflowProv workflowProv = executor.getEngine().getWorkflowTrace();

        // 2. 创建一个新的 ExecutedWorkflowInfo
        ExecutedWorkflowInfo workflowInfo = new ExecutedWorkflowInfo();

        // 3. 通用属性
        workflowInfo.setTitle(workflowInstance.getName());
        workflowInfo.setDescription(workflowInstance.getDescription());
        workflowInfo.setTaskId(taskId);
        workflowInfo.setIdentifier(workflowInstance.getID());
        workflowInfo.setSucceeded(workflowProv.getStatus());
        workflowInfo.setStartTime(workflowProv.getStartTime());
        workflowInfo.setEndTime(workflowProv.getEndTime());

        // 4. 根据 version 决定使用 XML 还是 JSON
        //    假设 executor 或者 workflowProv 中包含 version 信息；如果没有，可按项目约定强制区分。
        String version = executor.getEngine().isWPS2Mode() ? "2.0" : "1.0";
        workflowInfo.setVersion(version);

        if ("2.0".equals(version)) {
            // WPS 2.0/JSON 模式：调用 Instance2JSON 将完整的工作流实例序列化为 JSON
            IWorkflowInstance inst = executor.getEngine().getWorkflow();
            String jsonPayload = new Instance2JSON(inst).toJsonText();
            workflowInfo.setJsonText(jsonPayload);

            // 清空 XML 相关字段，避免重复或冗余
            workflowInfo.setXmlText(null);
        } else {
            // WPS 1.0/XML 模式：调用 Instance2XML 将完整实例序列化为 XML
            String xmlPayload = new Instance2XML(workflowInstance).xmlText();
            workflowInfo.setXmlText(xmlPayload);

            // 清空 JSON 相关字段
            workflowInfo.setJsonText(null);
        }


        // 5. 根据各流程的执行痕迹，构建 ExecutedProcessInfo 列表
        for (IProcessProv processProv : workflowProv.getProcesses()) {
            ExecutedProcessInfo executedProcessInfo = new ExecutedProcessInfo();
            executedProcessInfo.setTaskId(taskId);
            executedProcessInfo.setProcessId(processProv.getProcess().getID());
            executedProcessInfo.setStartTime(processProv.getStartTime());
            executedProcessInfo.setEndTime(processProv.getEndTime());
            executedProcessInfo.setSucceeded(processProv.getStatus());
            executedProcessInfo.setErrInfo(processProv.getErrInfo());

            // 如果当前流程实例是 IProcessInstance，则尝试提取“输出”“XML 描述”等
            if (processProv.getProcess() instanceof IProcessInstance) {
                IProcessInstance procInst = (IProcessInstance) processProv.getProcess();
                if (!procInst.getOutputs().isEmpty()) {
                    Object raw = procInst.getOutputs().get(0).getData().getValue();
                    if (raw != null) {
                        executedProcessInfo.setOutput(raw.toString());
                    }
                }
            }

            // 如果是 WPS 1.0/XML 模式，可以继续从 Instance2XML 获取单个流程的 XML 文本
            if ("1.0".equals(version)) {
                Instance2XML instance2XML = new Instance2XML(workflowInstance);

                ProcessExecutionDocument processDoc = instance2XML.getProcessDoc(processProv.getProcess().getID());

                String procXml = processDoc.xmlText(instance2XML.getXmlOptions());

                executedProcessInfo.setXmlText(procXml);
            } else {
                // WPS 2.0/JSON 模式下，不再单独存储每个流程的 XML
                executedProcessInfo.setXmlText(null);
            }

            workflowInfo.getProcessInfos().add(executedProcessInfo);
        }

        return workflowInfo;
    }

    /**
     * 排除掉 ExecutedWorkflowInfo 中所有的 XML 大字段
     * （在“列表”或“基础信息”接口中使用）
     */
    public static void excludeXML(ExecutedWorkflowInfo workflow) {
        if (workflow == null) return;
        workflow.setXmlText(null);
        for (ExecutedProcessInfo executedProcessInfo : workflow.getProcessInfos()) {
            executedProcessInfo.setXmlText(null);
        }
    }

    /**
     * 排除掉 ExecutedWorkflowInfo 中所有的 JSON 大字段
     * （在“列表”或“基础信息”接口中使用）
     */
    public static void excludeJSON(ExecutedWorkflowInfo workflow) {
        if (workflow == null) return;
        workflow.setJsonText(null);
        // 如果每个子流程中也保存了 JSON（可选），这里也可以一并清空：
        for (ExecutedProcessInfo executedProcessInfo : workflow.getProcessInfos()) {
            executedProcessInfo.setJsonText(null);  // 如果子节点有 json 字段
        }
    }
}
