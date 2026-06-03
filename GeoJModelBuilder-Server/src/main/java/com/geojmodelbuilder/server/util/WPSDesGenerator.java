package com.geojmodelbuilder.server.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.instance.impl.InputParameter;
import com.geojmodelbuilder.core.instance.impl.OutputParameter;
import com.geojmodelbuilder.core.resource.ogc.wps.WPSProcess;
import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Process;
import com.geojmodelbuilder.server.entities.DesInputParameter;
import com.geojmodelbuilder.server.entities.DesOutputParameter;
import com.geojmodelbuilder.server.entities.DesProcessInstance;

public class WPSDesGenerator {

    /**
     * 将 WPS 1.0 WPSProcess 对象转换为 DesProcessInstance 对象
     *
     * @param wpsProcess WPS 1.0 流程实例对象
     * @return 转换后的 DesProcessInstance 对象
     */
    public static DesProcessInstance DesInstance(WPSProcess wpsProcess) {
        DesProcessInstance desInstance = new DesProcessInstance();
        desInstance.setName(wpsProcess.getName());
        desInstance.setId(wpsProcess.getID());
        desInstance.setDescription(wpsProcess.getDescription());
        desInstance.setTitle(wpsProcess.getTitle());

        for (IInputParameter input : wpsProcess.getInputs()) {
            DesInputParameter desInputParameter = new DesInputParameter();
            desInputParameter.setId(input.getID());
            desInputParameter.setTitle(input.getName());
            desInputParameter.setDescription(((InputParameter) input).getDescription());
            desInstance.addInput(desInputParameter);
        }

        for (IOutputParameter output : wpsProcess.getOutputs()) {
            DesOutputParameter desOutputParameter = new DesOutputParameter();
            desOutputParameter.setId(output.getID());
            desOutputParameter.setTitle(output.getName());
            desOutputParameter.setDescription(((OutputParameter) output).getDescription());
            desInstance.addOutput(desOutputParameter);
        }

        return desInstance;
    }

    /**
     * 将 WPS 2.0 WPS2Process 对象转换为 DesProcessInstance 对象。
     * 同时会提取服务端的 jobControlOptions 和 outputTransmission 等 WPS 2.0 特有元数据。
     *
     * @param wps2Process WPS 2.0 流程实例对象
     * @return 转换后的 DesProcessInstance 对象
     */
    public static DesProcessInstance desInstance(WPS2Process wps2Process) {
        DesProcessInstance desInstance = new DesProcessInstance();
        desInstance.setName(wps2Process.getProcessId());
        desInstance.setId(wps2Process.getProcessId());
        desInstance.setTitle(wps2Process.getTitle());
        desInstance.setDescription(wps2Process.getDescription());

        // 从 JSON 描述中提取 WPS 2.0 特有字段
        JsonNode descNode = wps2Process.getJsonDescription();
        if (descNode != null) {
            // jobControlOptions
            JsonNode jobControlOptions = descNode.path("jobControlOptions");
            if (jobControlOptions.isArray()) {
                for (JsonNode opt : jobControlOptions) {
                    desInstance.addJobControlOption(opt.asText());
                }
            }

            // outputTransmission
            JsonNode outputTransmission = descNode.path("outputTransmission");
            if (outputTransmission.isArray()) {
                for (JsonNode t : outputTransmission) {
                    desInstance.addOutputTransmission(t.asText());
                }
            }
        }

        // 输入参数
        for (IInputParameter input : wps2Process.getInputs()) {
            DesProcessInstance.ParamInfo pi = new DesProcessInstance.ParamInfo();
            pi.setId(input.getName());
            pi.setTitle(input.getName());
            pi.setDescription(input.getDescription());
            if (input.getData() != null) {
                pi.setType(input.getData().getType());
            }
            desInstance.addInput(pi);
        }

        // 输出参数
        for (IOutputParameter output : wps2Process.getOutputs()) {
            DesProcessInstance.ParamInfo pi = new DesProcessInstance.ParamInfo();
            pi.setId(output.getName());
            pi.setTitle(output.getName());
            pi.setDescription(output.getDescription());
            if (output.getData() != null) {
                pi.setType(output.getData().getType());
            }
            desInstance.addOutput(pi);
        }

        return desInstance;
    }
}
