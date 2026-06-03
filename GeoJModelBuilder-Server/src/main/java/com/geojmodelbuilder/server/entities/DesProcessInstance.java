package com.geojmodelbuilder.server.entities;

import java.util.ArrayList;
import java.util.List;

/**
 * DesProcessInstance类代表一个过程实例的描述
 * 它封装了与过程实例相关的基本信息，如ID、名称、描述和标题，
 * 以及输入参数、输出参数、作业控制策略、关键词等元数据信息。
 */

/**
 * DesProcessInstance类代表一个过程实例的描述
 * 它封装了与过程实例相关的基本信息，如ID、名称、描述和标题，以及输入和输出参数
 */
public class DesProcessInstance {

    private String id;
    private String name;
    private String description;
    private String title;
    private String version;

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }


    private List<ParamInfo> inputs;
    private List<ParamInfo> outputs;

    private List<String> jobControlOptions;
    private List<String> outputTransmission;

    public DesProcessInstance() {
        this.inputs = new ArrayList<>();
        this.outputs = new ArrayList<>();
        this.jobControlOptions = new ArrayList<>();
        this.outputTransmission = new ArrayList<>();
    }

    public void addInput(ParamInfo input) {
        this.inputs.add(input);
    }

    public void addOutput(ParamInfo output) {
        this.outputs.add(output);
    }

    public void addJobControlOption(String option) {
        this.jobControlOptions.add(option);
    }

    public void addOutputTransmission(String transmission) {
        this.outputTransmission.add(transmission);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public List<ParamInfo> getInputs() {
        return inputs;
    }

    public void setInputs(List<ParamInfo> inputs) {
        this.inputs = inputs;
    }

    public List<ParamInfo> getOutputs() {
        return outputs;
    }

    public void setOutputs(List<ParamInfo> outputs) {
        this.outputs = outputs;
    }

    public List<String> getJobControlOptions() {
        return jobControlOptions;
    }

    public void setJobControlOptions(List<String> jobControlOptions) {
        this.jobControlOptions = jobControlOptions;
    }

    public List<String> getOutputTransmission() {
        return outputTransmission;
    }

    public void setOutputTransmission(List<String> outputTransmission) {
        this.outputTransmission = outputTransmission;
    }

    /**
     * 用于封装输入输出参数的通用类
     */
    public static class ParamInfo {
        private String id;
        private String title;
        private String description;
        private String type;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }
    }
}