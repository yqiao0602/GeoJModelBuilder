package com.geojmodelbuilder.server.controllers;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.opengis.wps.x100.InputDescriptionType;
import net.opengis.wps.x100.OutputDescriptionType;
import net.opengis.wps.x100.ProcessDescriptionType;
import net.opengis.wps.x100.ProcessDescriptionType.DataInputs;
import net.opengis.wps.x100.ProcessDescriptionsDocument;

import org.apache.xmlbeans.XmlException;
import org.apache.xmlbeans.XmlOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.geojmodelbuilder.core.data.IData;
import com.geojmodelbuilder.core.data.impl.ComplexData;
import com.geojmodelbuilder.core.data.impl.LiteralData;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.resource.ogc.wps.WPSProcess;
import com.geojmodelbuilder.core.resource.ogc.wps.WPService;
import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.DesProcessInstance;
import com.geojmodelbuilder.server.entities.WPSProcessRepository;
import com.geojmodelbuilder.server.entities.WPSProcessSimple;
import com.geojmodelbuilder.server.entities.WPSServiceRepository;
import com.geojmodelbuilder.server.entities.WPSServiceSimple;
import com.geojmodelbuilder.server.util.WPSDesGenerator;

@RestController
@RequestMapping(path = "/service")
public class WPSServiceController {
    // 注入WPSServiceRepository，用于操作WPS服务数据
    @Autowired
    private WPSServiceRepository wpsRepository;

    // 注入WPSProcessRepository，用于操作WPS流程数据
    @Autowired
    private WPSProcessRepository processRepository;

    /**
     * 添加一个新的WPS服务
     * <p>
     * 通过传入的服务URL和版本号，解析该服务下的所有流程，并将服务和流程信息保存到数据库中
     *
     * @param url     表示WPS服务地址的URL
     * @param version 表示WPS服务的版本号
     * @return 返回一个ServerResponse对象，包含操作结果的状态码、描述和返回数据
     */
    @GetMapping("/add")
    public ServerResponse add(@RequestParam("url") String url, @RequestParam("version") String version) {
        // 创建一个新的WPService实例并设置URL和版本号
        WPService wps = new WPService();
        wps.setUrl(url);
        wps.setVersion(version);
        wps.getProcesses(); // 初始化流程列表

        // 解析WPS服务，如果失败则返回错误响应
        boolean flag = wps.parseService();
        if (!flag)
            return new ServerResponse(400, "失败", "无法解析该服务");

        // 创建一个新的WPSServiceSimple实例并设置相关属性
        WPSServiceSimple wpsService = new WPSServiceSimple();
        wpsService.setUrl(url);
        wpsService.setVersion(version);

        // 遍历获取到的所有流程，转换为WPSProcessSimple对象并保存XML文本
        List<WPSProcessSimple> processList = new ArrayList<WPSProcessSimple>();
        for (WPSProcess process : wps.getProcesses()) {
            WPSProcessSimple simpleProcess = new WPSProcessSimple();
            ProcessDescriptionsDocument doc = ProcessDescriptionsDocument.Factory.newInstance();
            doc.addNewProcessDescriptions().setProcessDescriptionArray(new ProcessDescriptionType[]{process.getProcessDescriptionType()});
            simpleProcess.setXmlText(doc.xmlText(new XmlOptions().setSavePrettyPrint())); // 设置格式化后的XML文本
            simpleProcess.setName(process.getName()); // 设置流程名称
            wpsService.getProcesses().add(simpleProcess); // 将流程添加到服务中
            processList.add(simpleProcess); // 加入临时列表
        }

        // 保存服务信息到数据库
        wpsRepository.save(wpsService);
        Integer serviceId = wpsService.getId(); // 获取刚保存的服务ID

        // 保存每个流程信息并设置外键关联到服务ID
        for (WPSProcessSimple processSimple : processList) {
            processSimple.setServiceId(serviceId);
            processRepository.save(processSimple);
        }

        // 返回成功响应，携带服务ID
        return new ServerResponse(200, "成功", wpsService.getId());
    }

    /**
     * 获取所有WPS服务信息
     *
     * @return 返回包含所有流程列表的ServerResponse对象，如果没有可用的服务则返回提示信息
     */
    @GetMapping("/all")
    public ServerResponse all() {
        // 从仓库中获取所有服务信息
        Iterable<WPSServiceSimple> allServices = wpsRepository.findAll();

        // 检查获取到的服务是否为空
        if (allServices == null)
            // 如果为空，返回一个提示没有可用服务的响应
            return new ServerResponse(200, "成功", "当前没有可用的服务");

        // 遍历获取到的所有服务
        for (WPSServiceSimple service : allServices) {
            // 遍历每个服务中的流程
            for (WPSProcessSimple process : service.getProcesses()) {
                // 移除流程中的XML文本字段以减少响应数据量
                process.setXmlText("");
            }
        }

        // 返回包含所有服务信息的成功响应
        return new ServerResponse(200, "成功", allServices);
    }

    /**
     * 通过服务的URL和流程名称获取该流程对应的XML文本内容
     *
     * @param url  WPS服务的URL地址
     * @param name 流程的名称
     * @return 返回ServerResponse对象，包含流程的XML文本或错误信息
     */
    @GetMapping("/process/detail")
    public Object process(@RequestParam("url") String url, @RequestParam("name") String name) {
        // 根据提供的URL从数据库中查找对应的服务
        WPSServiceSimple service = wpsRepository.findServiceByUrl(url);
        if (service == null)
            // 如果未找到对应的服务，返回错误响应
            return new ServerResponse(400, "there is no such service", "");

        WPSProcessSimple processSimple = null;
        // 遍历服务的所有流程，查找与给定名称匹配的流程
        for (WPSProcessSimple process : service.getProcesses()) {
            if (process.getName().equals(name)) {
                processSimple = process;
                break;
            }
        }

        // 如果未找到指定名称的流程，返回错误响应
        if (processSimple == null)
            return new ServerResponse(400, "there is no such process", "");

        // 返回查找到的流程的XML文本内容
        return processSimple.getXmlText();
    }

    /**
     * 通过流程名称获取对应的XML文本内容
     *
     * @param name 流程的名称
     * @return 返回ServerResponse对象，包含流程的XML文本或错误信息
     */
    @GetMapping("/process/detail/{name}")
    public Object process(@PathVariable String name) {
        // 根据名称查找流程对象
        WPSProcessSimple process = processRepository.findProcessByName(name);
        if (process == null)
            // 如果未找到流程，返回错误响应
            return new ServerResponse(400, "there is no such process", "");

        // 返回流程的XML文本内容
        return process.getXmlText();
    }

    /**
     * 执行指定名称的流程，并传入输入参数
     *
     * @param name   流程的名称
     * @param inputs 输入参数
     * @return 返回ServerResponse对象，包含执行结果或错误信息
     */
    @PostMapping("/process/execution/{name}")
    public Object process_execution(@PathVariable String name, @RequestBody String inputs) {
        String outputformat = "outputformat"; // 定义输出格式的键名

        // 查找要执行的流程对象
        WPSProcessSimple process = processRepository.findProcessByName(name);
        if (process == null)
            // 如果未找到该流程，返回错误响应
            return new ServerResponse(400, "there is no such process", "");

        // 将输入字符串转换成Map结构以便处理
        Map<String, String> inputMap = new HashMap<>();
        String[] pairs = inputs.split(",");
        for (int i = 0; i < pairs.length; i++) {
            String pair = pairs[i];
            String[] keyValue = pair.split("=");
            inputMap.put(keyValue[0], keyValue[1]);
        }

        // 查找该流程所属的服务
        Optional<WPSServiceSimple> wpsOptional = wpsRepository.findById(process.getServiceId());
        if (!wpsOptional.isPresent())
            // 如果未找到该流程所属的服务，返回错误响应
            return new ServerResponse(400, "there is no service that contains this process ", "");

        WPSServiceSimple wps = wpsOptional.get();

        // 创建一个WPSProcess实例并设置服务的URL
        WPSProcess wpsProcess = new WPSProcess(name);
        wpsProcess.setWPSUrl(wps.getUrl());

        ProcessDescriptionsDocument processDescriptionDoc = null;
        try {
            // 解析流程描述的XML文本
            processDescriptionDoc = ProcessDescriptionsDocument.Factory.parse(process.getXmlText());
        } catch (XmlException e) {
            // 如果解析失败，打印异常堆栈并返回错误响应
            e.printStackTrace();
            return new ServerResponse(400, "fail to parse the description xml", process.getXmlText());
        }

        // 获取流程描述类型
        ProcessDescriptionType processDescriptionType = processDescriptionDoc.getProcessDescriptions().getProcessDescriptionArray(0);
        wpsProcess.setProcessDescriptionType(processDescriptionType);

        // 遍历输入参数映射，设置每个输入项的数据
        for (String inputname : inputMap.keySet()) {
            if (inputname.equalsIgnoreCase(outputformat))
                continue;

            String value = inputMap.get(inputname);
            IData data = null;
            IInputParameter inputParam = wpsProcess.getInput(inputname);
            if (inputParam == null)
                // 如果找不到对应的输入项，返回错误响应
                return new ServerResponse(400, "there is no input named ", inputname);

            String[] values = value.split("@");
            if (value.startsWith("http") || value.startsWith("Http")) {
                // 如果值是HTTP链接，则创建ComplexData类型数据
                data = new ComplexData();
                data.setValue(values[0]);
                data.setType(values[1]);
            } else {
                // 否则创建LiteralData类型数据
                data = new LiteralData();
                data.setValue(values[0]);
            }
            inputParam.setData(data);
            inputParam.setName(inputname);
        }

        // 设置每个输出项的数据格式
        OutputDescriptionType[] outputDescriptionTypes = processDescriptionType.getProcessOutputs().getOutputArray();
        for (OutputDescriptionType output : outputDescriptionTypes) {
            String outname = output.getIdentifier().getStringValue().trim();
            IOutputParameter outputParam = wpsProcess.getOutput(outname);
            IData data = new ComplexData();
            data.setType(inputMap.get(outputformat));
            outputParam.setData(data);
        }

        // 检查流程是否可以执行
        if (!wpsProcess.canExecute())
            return new ServerResponse(400, "cannot execute this process", wpsProcess.getErrInfo());

        // 执行流程
        if (!wpsProcess.execute())
            return new ServerResponse(400, "fail to execute this process", wpsProcess.getErrInfo());

        // 收集执行后的输出结果
        List<IOutputParameter> outputs = wpsProcess.getOutputs();
        Map<String, String> outputMap = new HashMap<>();
        for (IOutputParameter outparam : outputs) {
            outputMap.put(outparam.getName(), outparam.getData().getValue().toString());
        }

        // 返回成功响应，并携带执行结果
        return new ServerResponse(200, "success", outputMap);
    }


    /**
     * 获取指定名称流程的输入和输出信息
     *
     * @param name 流程的名称
     * @return 返回ServerResponse对象，包含流程的输入输出信息或错误信息
     */
    @GetMapping("/process/inout/{name}")
    public Object processInOut(@PathVariable String name) {
        // 根据名称查找对应的流程对象
        WPSProcessSimple process = processRepository.findProcessByName(name);
        if (process == null)
            return new ServerResponse(400, "there is no such process", "");

        ProcessDescriptionsDocument processDescriptionDoc = null;
        try {
            // 解析流程描述的XML文本
            processDescriptionDoc = ProcessDescriptionsDocument.Factory.parse(process.getXmlText());
        } catch (XmlException e) {
            // 如果解析失败，打印异常并返回错误响应
            e.printStackTrace();
            return new ServerResponse(400, "fail to parse the xml", process.getXmlText());
        }

        // 创建用于封装输入输出信息的对象
        ProcessSimple processSimple = new ProcessSimple();

        // 获取流程描述类型
        ProcessDescriptionType processDescriptionType = processDescriptionDoc.getProcessDescriptions().getProcessDescriptionArray(0);

        // 设置流程名称
        String processName = processDescriptionType.getIdentifier().getStringValue().trim();
        processSimple.setName(processName);

        // 设置流程描述
        String processDesc = processDescriptionType.getAbstract().getStringValue().trim();
        processSimple.setDescription(processDesc);

        // 获取流程的所有输入项，并添加到ProcessSimple对象中
        DataInputs dataInputs = processDescriptionType.getDataInputs();
        InputDescriptionType[] inputDescriptionTypes = dataInputs.getInputArray();
        for (InputDescriptionType input : inputDescriptionTypes) {
            String inputname = input.getIdentifier().getStringValue().trim();
            processSimple.addInput(inputname);
        }

        // 获取流程的所有输出项，并添加到ProcessSimple对象中
        OutputDescriptionType[] outputDescriptionTypes = processDescriptionType.getProcessOutputs().getOutputArray();
        for (OutputDescriptionType output : outputDescriptionTypes) {
            String outname = output.getIdentifier().getStringValue().trim();
            processSimple.addOutput(outname);
        }

        // 返回成功响应，携带流程的输入输出信息
        return new ServerResponse(200, "success", processSimple);
    }

    /**
     * 获取指定名称流程的详细信息
     *
     * @param name 流程的名称
     * @return 返回ServerResponse对象，包含流程的详细信息或错误信息
     */
    @GetMapping("/process/info/{name}")
    public Object processinfo(@PathVariable String name) {
        // 根据名称查找流程对象
        WPSProcessSimple process = processRepository.findProcessByName(name);
        if (process == null)
            return new ServerResponse(400, "there is no such process", "");

        ProcessDescriptionsDocument processDescriptionDoc = null;
        try {
            // 解析流程描述的XML文本
            processDescriptionDoc = ProcessDescriptionsDocument.Factory.parse(process.getXmlText());
        } catch (XmlException e) {
            // 如果解析失败，打印异常并返回错误响应
            e.printStackTrace();
            return new ServerResponse(400, "fail to parse the xml", process.getXmlText());
        }

        // 获取流程描述类型
        ProcessDescriptionType processDescriptionType = processDescriptionDoc.getProcessDescriptions().getProcessDescriptionArray(0);

        // 创建WPSProcess实例并设置流程描述类型
        WPSProcess wpsProcess = new WPSProcess(name);
        wpsProcess.setProcessDescriptionType(processDescriptionType);

        // 使用WPSDesGenerator生成流程的实例化描述信息
        DesProcessInstance instance2 = WPSDesGenerator.DesInstance(wpsProcess);

        // 返回成功响应，携带流程实例信息
        return new ServerResponse(200, "success", instance2);
    }

    /**
     * 更新指定名称流程的XML文本内容
     *
     * @param name    流程的名称
     * @param xmlText 新的XML文本内容
     * @return 返回ServerResponse对象，表示操作结果
     */
    @PostMapping("/process/update/{name}")
    public Object processupdate(@PathVariable String name, @RequestBody String xmlText) {
        // 查找要更新的流程对象
        WPSProcessSimple process = processRepository.findProcessByName(name);
        if (process == null)
            return new ServerResponse(400, "there is no such process", "");

        try {
            // 验证新的XML文本是否合法
            ProcessDescriptionsDocument.Factory.parse(xmlText);
        } catch (XmlException e) {
            // 如果解析失败，打印异常并返回错误响应
            e.printStackTrace();
            return new ServerResponse(400, "fail to parse the xml", e.getMessage());
        }

        // 更新流程的XML文本内容
        process.setXmlText(xmlText);

        // 保存更新后的流程数据
        processRepository.save(process);

        // 返回成功响应，携带流程名称
        return new ServerResponse(200, "success", process.getName());
    }

    /**
     * 批量更新流程的XML文本内容
     *
     * @param dir 包含XML文件的目录路径
     * @return 返回ServerResponse对象，表示批量更新的结果
     */
    @GetMapping("/process/update/batch")
    public Object processupdate_batch(@RequestParam String dir) {
        // 将字符串路径转换为File对象
        File folder = new File(dir);

        // 检查路径是否是一个有效目录
        if (!folder.isDirectory()) {
            return new ServerResponse(400, "please input a direction", null);
        }

        // 获取目录下所有文件
        File[] files = folder.listFiles();

        // 遍历每个文件
        for (File file : files) {
            if (file.isDirectory())
                continue;

            // 获取文件名（不带扩展名）作为流程名称
            String fileName = file.getName();
            System.out.println(fileName);
            String name = fileName.substring(0, fileName.indexOf("."));

            WPSProcessSimple process = null;
            try {
                // 查找对应名称的流程对象
                process = processRepository.findProcessByName(name);
                if (process == null)
                    continue;
            } catch (Exception e) {
                // 处理查找过程中的异常
                System.err.println(e.getMessage());
            }

            ProcessDescriptionsDocument document = null;
            try {
                // 解析XML文件
                document = ProcessDescriptionsDocument.Factory.parse(file);
            } catch (XmlException | IOException e) {
                // 如果解析失败，打印异常并返回错误响应
                e.printStackTrace();
                return new ServerResponse(400, "fail to parse the xml", e.getMessage());
            }

            // 设置流程的XML文本内容
            process.setXmlText(document.xmlText());

            // 保存更新后的流程数据
            processRepository.save(process);
        }

        // 返回批量更新成功的响应
        return new ServerResponse(200, "success", null);
    }

    /**
     * 用于封装流程输入输出信息的内部类
     */
    public class ProcessSimple {
        private String description; // 流程的描述信息
        private String name;       // 流程的名称
        private List<String> inputs = new ArrayList<String>();  // 流程的输入项列表
        private List<String> outputs = new ArrayList<String>(); // 流程的输出项列表

        /**
         * 添加一个输入项
         *
         * @param name 输入项名称
         */
        public void addInput(String name) {
            if (!this.inputs.contains(name))
                this.inputs.add(name);
        }

        /**
         * 添加一个输出项
         *
         * @param name 输出项名称
         */
        public void addOutput(String name) {
            if (!this.outputs.contains(name))
                this.outputs.add(name);
        }

        /**
         * 设置流程的描述信息
         *
         * @param description 描述信息
         */
        public void setDescription(String description) {
            this.description = description;
        }

        /**
         * 设置流程的名称
         *
         * @param name 流程名称
         */
        public void setName(String name) {
            this.name = name;
        }

        /**
         * 获取流程的名称
         *
         * @return 流程名称
         */
        public String getName() {
            return this.name;
        }

        /**
         * 获取流程的描述信息
         *
         * @return 描述信息
         */
        public String getDescription() {
            return this.description;
        }

        /**
         * 获取所有输入项
         *
         * @return 输入项列表
         */
        public List<String> getInputs() {
            return this.inputs;
        }

        /**
         * 获取所有输出项
         *
         * @return 输出项列表
         */
        public List<String> getOutputs() {
            return this.outputs;
        }
    }
}
