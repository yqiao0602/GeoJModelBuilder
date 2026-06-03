package com.geojmodelbuilder.server.controllers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.data.impl.ComplexData;
import com.geojmodelbuilder.core.data.impl.LiteralData;
import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Process;
import com.geojmodelbuilder.core.resource.ogc.wps2.WPS2Service;
import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.*;
import com.geojmodelbuilder.server.util.WPSDesGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/*
 *  @author qiaoyun
 *  @since 2025-06
 *
 */
@RestController
@RequestMapping(path = "/service2")
public class WPS2ServiceController {

    @Autowired
    private WPSServiceRepository wpsRepository;

    @Autowired
    private WPSProcessRepository processRepository;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 创建 WPS2Service 客户端的工厂方法。
     * 提取为 package-private 方法，便于测试时 mock/stub。
     */
    WPS2Service createWPS2Service(String serviceUrl) {
        return new WPS2Service(serviceUrl);
    }

    /**
     * 1. 添加一个新的 WPS 2.0 服务——改用 WPS2Service 统一拉取、解析流程列表
     */
    @GetMapping("/add")
    @Transactional
    public ServerResponse add(@RequestParam("url") String serviceUrl) {
        // 1.1 调用 WPS2Service 去拉取远端 /processes 列表并初始化所有 WPS2Process
        WPS2Service client = createWPS2Service(serviceUrl);
        boolean parsed = client.parseService();
        if (!parsed) {
            return new ServerResponse(400, "失败", client.getErrors());
        }

        // 1.2 解析 landing page 获取服务元数据
        client.parseLandingPage();

        // 1.3 保存这个 Service 到数据库
        WPSServiceSimple svc = new WPSServiceSimple();
        svc.setUrl(serviceUrl);
        svc.setVersion("2.0");
        svc.setProviderName(client.getProviderName());
        svc.setDescription(client.getServiceDescription());
        svc.setSupportAsync(client.isSupportAsync());
        svc.setSupportSync(client.isSupportSync());
        svc.setSupportedResponseFormats(client.getSupportedFormats());
        wpsRepository.save(svc);
        Integer serviceId = svc.getId();

        // 1.3 遍历 WPS2Service.getProcesses()，将每个流程的 JSON 描述文本存入 WPSProcessSimple
        List<WPSProcessSimple> toSave = new ArrayList<>();
        for (WPS2Process proc : client.getProcesses()) {
            WPSProcessSimple simple = new WPSProcessSimple();
            simple.setServiceId(serviceId);
            simple.setName(proc.getProcessId());

            // proc.loadDescription() 已经在 parseService() 里做过，但为了保险，再次确保 description 不为空
            // 实际上 WPS2Service.parseService() 已经完成了 proc.loadDescription()
            // 正确用法：getJsonDescription() 返回 JsonNode
            JsonNode descNode = proc.getJsonDescription();
            if (descNode != null) {
                try {
                    String jsonText = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(descNode);
                    simple.setJsonText(jsonText);
                } catch (JsonProcessingException e) {
                    // 序列化有异常时，使用 toString() 作为后备
                    simple.setJsonText(descNode.toString());
                }
            } else {
                // 万一 description 为空，就放个空字符串
                simple.setJsonText("");
            }
            toSave.add(simple);
        }

        // 1.4 一次性批量保存所有流程
        processRepository.saveAll(toSave);

        return new ServerResponse(200, "成功", serviceId);
    }

    /**
     * 2. 获取所有 WPS 2.0 服务信息（仅返回服务基本信息和流程列表，但清空每个流程的 JSON 描述字段）
     */
    @GetMapping("/all")
    public ServerResponse all() {
        Iterable<WPSServiceSimple> allServices = wpsRepository.findAll();
        if (allServices == null) {
            return new ServerResponse(200, "成功", "当前没有可用的服务");
        }

        for (WPSServiceSimple service : allServices) {
            Set<WPSProcessSimple> procs = service.getProcesses();
            if (procs == null) continue;
            for (WPSProcessSimple proc : procs) {
                // 清空 JSON 文本字段，减小响应体
                proc.setJsonText(null);
            }
        }

        return new ServerResponse(200, "成功", allServices);
    }

    /**
     * 3. 通过服务的 URL + 流程名称 获取该流程的 JSON 描述文本
     */
    @GetMapping("/process/detail")
    public ServerResponse processByUrlAndName(@RequestParam("url") String url,
                                              @RequestParam("name") String name) {
        WPSServiceSimple service = wpsRepository.findServiceByUrl(url);
        if (service == null) {
            return new ServerResponse(400, "服务不存在", "");
        }
        for (WPSProcessSimple process : service.getProcesses()) {
            if (process.getName().equals(name)) {
                return new ServerResponse(200, "成功", process.getJsonText());
            }
        }
        return new ServerResponse(400, "未找到对应流程", "");
    }

    /**
     * 4. 通过流程名称获取该流程的 JSON 描述文本
     */
    @GetMapping("/process/detail/{name}")
    public ServerResponse processByName(@PathVariable String name) {
        WPSProcessSimple process = processRepository.findProcessByName(name);
        if (process == null) {
            return new ServerResponse(400, "未找到对应流程", "");
        }
        return new ServerResponse(200, "成功", process.getJsonText());
    }

    /**
     * 5. 执行流程（WPS 2.0 / OGC API – Processes 的 JSON 执行模式）
     *
     * @param name   流程名称
     * @param inputs 请求体中包含所有输入参数，格式例如 key=value@type, key2=value2@type2
     * @return 返回执行结果（JSON）
     */
    @PostMapping("/process/execution/{name}")
    public ServerResponse processExecution(@PathVariable String name, @RequestBody String inputs) {
        // 5.1 先从 DB 中拿到该流程对应的 WPSProcessSimple，确认它在哪个 Service 里
        WPSProcessSimple processSimple = processRepository.findProcessByName(name);
        if (processSimple == null) {
            return new ServerResponse(400, "流程不存在", "");
        }
        Optional<WPSServiceSimple> serviceOpt = wpsRepository.findById(processSimple.getServiceId());
        if (!serviceOpt.isPresent()) {
            return new ServerResponse(400, "流程所属服务不存在", "");
        }
        WPSServiceSimple service = serviceOpt.get();

        // 5.2 优先从 DB 缓存的 jsonText 重建 WPS2Process，避免每次执行都拉取远端
        WPS2Process proc = buildProcessFromCache(service.getUrl(), name, processSimple.getJsonText());
        if (proc == null || proc.getJsonDescription() == null) {
            // DB 缓存不可用时，回退到远端拉取
            WPS2Service client = createWPS2Service(service.getUrl());
            if (!client.parseService()) {
                return new ServerResponse(500, "无法加载远端服务", client.getErrors());
            }
            proc = client.getProcessById(name);
            if (proc == null) {
                return new ServerResponse(400, "远端未找到该流程", "");
            }
            proc.loadDescription();
            if (proc.getJsonDescription() == null) {
                return new ServerResponse(500, "无法加载流程描述", proc.getErrors());
            }
        }

        // 5.3 解析 inputs 字符串到 Map<paramName, rawValue>
        Map<String, String> inputMap = new HashMap<>();
        for (String pair : inputs.split(",")) {
            String[] kv = pair.split("=");
            if (kv.length != 2) continue;
            inputMap.put(kv[0].trim(), kv[1].trim());
        }

        // 5.4 根据解析到的 inputMap，为每一个输入参数填充参数值

        for (Map.Entry<String, String> entry : inputMap.entrySet()) {

            String inputName = entry.getKey();

            String raw = entry.getValue();

            String[] parts = raw.split("@", 2);

            String valuePart = parts[0].trim();

            boolean isLiteral = !looksLikeUrl(valuePart);


            IInputParameter ip = proc.getInput(inputName);

            if (ip == null) {

                ip = proc.createInput(inputName, isLiteral);

            } else {

                boolean currentLiteral = !(ip.getData() instanceof ComplexData);

                if (currentLiteral != isLiteral) {

                    ip.setData(isLiteral ? new LiteralData() : new ComplexData());

                }

            }


            if (ip == null) {

                return new ServerResponse(400, "未为 " + inputName + " 配置输入槽位", "");

            }


            if (isLiteral) {

                ip.getData().setValue(valuePart);

                if (parts.length == 2 && !parts[1].trim().isEmpty()) {

                    ip.getData().setType(parts[1].trim());

                }

            } else {

                ip.getData().setValue(valuePart);

                String mime = parts.length == 2 ? parts[1].trim() : null;

                if (mime != null && mime.isEmpty()) {

                    mime = null;

                }

                ip.getData().setType(mime);

            }

        }


        // 5.5 走与工作流引擎一致的统一执行入口，保证提交、轮询、拉取结果和输出回填逻辑一致
        if (!proc.execute()) {
            return new ServerResponse(500, "流程执行失败", proc.getErrInfo());
        }

        // 5.7 将所有输出拼成一个 Map<String, String> 返回前端
        Map<String, Object> outputMap = new HashMap<>();
        for (IOutputParameter out : proc.getOutputs()) {
            Object val = out.getData().getValue();
            outputMap.put(out.getName(), (val == null ? "" : val.toString()));
        }
        return new ServerResponse(200, "流程执行成功", outputMap);
    }

    /**
     * 6. 获取指定流程的 Inputs/Outputs 定义——改用 WPS2Service/WPS2Process 解析而非手动 HTTP GET
     */
    @GetMapping("/process/inout/{name}")
    public ServerResponse processInOut(@PathVariable String name) {
        // 6.1 从 DB 拿到流程所属 Service
        WPSProcessSimple processSimple = processRepository.findProcessByName(name);
        if (processSimple == null) {
            return new ServerResponse(400, "流程不存在", "");
        }
        Optional<WPSServiceSimple> serviceOpt = wpsRepository.findById(processSimple.getServiceId());
        if (!serviceOpt.isPresent()) {
            return new ServerResponse(400, "流程所属服务不存在", "");
        }
        WPSServiceSimple wps = serviceOpt.get();

        // 6.2 用 WPS2Service 加载远端流程，再从 proc.getDescription() 里提取 inputs/outputs 字段
        WPS2Service client = createWPS2Service(wps.getUrl());
        if (!client.parseService()) {
            return new ServerResponse(500, "无法加载远端服务", client.getErrors());
        }
        WPS2Process proc = client.getProcessById(name);
        if (proc == null) {
            return new ServerResponse(400, "远端未找到该流程", "");
        }
        proc.loadDescription();
        if (proc.getJsonDescription() == null) {
            return new ServerResponse(500, "无法加载流程描述", proc.getErrors());
        }
        JsonNode descNode = proc.getJsonDescription();

        // 6.3 构造一个简单的 DTO ProcessSimple，收集 inputs 和 outputs
        ProcessSimple dto = new ProcessSimple();
        dto.setName(descNode.path("id").asText());
        dto.setDescription(descNode.path("description").asText(""));
        for (IInputParameter input : proc.getInputs()) {
            dto.addInput(input.getName());
        }
        for (IOutputParameter output : proc.getOutputs()) {
            dto.addOutput(output.getName());
        }

        return new ServerResponse(200, "成功", dto);
    }

    /**
     * 7. 获取指定流程的详细信息，包括 jobControlOptions、outputTransmission、inputs/outputs 的完整描述
     */
    @GetMapping("/process/info/{name}")
    public ServerResponse processInfo(@PathVariable String name) {
        WPSProcessSimple processSimple = processRepository.findProcessByName(name);
        if (processSimple == null) {
            return new ServerResponse(400, "流程不存在", "");
        }
        Optional<WPSServiceSimple> serviceOpt = wpsRepository.findById(processSimple.getServiceId());
        if (!serviceOpt.isPresent()) {
            return new ServerResponse(400, "流程所属服务不存在", "");
        }
        WPSServiceSimple wps = serviceOpt.get();

        WPS2Service client = createWPS2Service(wps.getUrl());
        if (!client.parseService()) {
            return new ServerResponse(500, "无法加载远端服务", client.getErrors());
        }
        WPS2Process proc = client.getProcessById(name);
        if (proc == null) {
            return new ServerResponse(400, "远端未找到该流程", "");
        }
        proc.loadDescription();
        if (proc.getJsonDescription() == null) {
            return new ServerResponse(500, "无法加载流程描述", proc.getErrors());
        }

        // 使用 WPSDesGenerator 统一生成 DesProcessInstance
        DesProcessInstance instance = WPSDesGenerator.desInstance(proc);
        return new ServerResponse(200, "成功", instance);
    }

    /**
     * 8. 更新指定名称流程的 JSON 描述文本（单个）
     */
    @PostMapping("/process/update/{name}")
    public ServerResponse processUpdate(@PathVariable String name, @RequestBody String jsonText) {
        // 8.1 从 DB 查到要更新的流程对象
        WPSProcessSimple process = processRepository.findProcessByName(name);
        if (process == null) {
            return new ServerResponse(400, "流程不存在", "");
        }

        // 8.2 校验传入的 JSON 至少要包含 id 和 title 字段
        try {
            JsonNode root = MAPPER.readTree(jsonText);
            if (!root.has("id") || !root.has("title")) {
                return new ServerResponse(400,
                        "invalid process JSON: missing required fields 'id' or 'title'", "");
            }
        } catch (IOException e) {
            return new ServerResponse(400, "JSON 解析失败", e.getMessage());
        }

        // 8.3 更新并保存
        process.setJsonText(jsonText);
        processRepository.save(process);
        return new ServerResponse(200, "成功", process.getName());
    }

    /**
     * 从 DB 缓存的 JSON 文本重建 WPS2Process，避免每次执行都拉取远端。
     *
     * @param serviceUrl 服务地址
     * @param processName 流程名称
     * @param jsonText DB 中缓存的 JSON 描述（可能为 null）
     * @return 重建的 WPS2Process，如果缓存不可用返回 null
     */
    private WPS2Process buildProcessFromCache(String serviceUrl, String processName, String jsonText) {
        if (jsonText == null || jsonText.isEmpty()) {
            return null;
        }
        try {
            JsonNode descNode = MAPPER.readTree(jsonText);
            if (!descNode.has("id") && !descNode.has("inputs")) {
                return null;
            }
            WPS2Process proc = new WPS2Process(serviceUrl, processName);
            // 手动设置 JSON 描述（跳过 HTTP 请求）
            proc.loadDescriptionFromJson(descNode);
            // 回写 title
            String title = descNode.path("title").asText(null);
            if (title != null && !title.isEmpty()) {
                proc.setTitle(title);
            }
            return proc;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * 委托给 WPS2Process.looksLikeUrl（支持更多协议判断）
     */
    private boolean looksLikeUrl(String value) {
        return WPS2Process.looksLikeUrl(value);
    }

    /**
     * 9. 批量更新流程的 JSON 描述文本（从某个目录批量读取 JSON 文件）
     */
    @GetMapping("/process/update/batch")
    public ServerResponse processUpdateBatch(@RequestParam String dir) {
        File folder = new File(dir);
        if (!folder.isDirectory()) {
            return new ServerResponse(400, "请输入目录路径", null);
        }

        File[] files = folder.listFiles();
        if (files == null || files.length == 0) {
            return new ServerResponse(400, "目录为空或无法访问", null);
        }

        for (File file : files) {
            if (file.isDirectory()) continue;
            String fileName = file.getName();
            int dotIndex = fileName.lastIndexOf('.');
            if (dotIndex <= 0) {
                System.err.println("skip invalid file name: " + fileName);
                continue;
            }
            String name = fileName.substring(0, dotIndex);

            WPSProcessSimple process = processRepository.findProcessByName(name);
            if (process == null) {
                System.err.println("process not found: " + name);
                continue;
            }

            String jsonText;
            try {
                jsonText = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                e.printStackTrace();
                return new ServerResponse(400, "读取JSON文件失败: " + fileName, e.getMessage());
            }

            // 校验 JSON
            try {
                JsonNode root = MAPPER.readTree(jsonText);
                if (!root.has("id") || !root.has("title")) {
                    System.err.println("invalid process JSON in file: " + fileName);
                    continue;
                }
                process.setJsonText(jsonText);
                processRepository.save(process);
            } catch (IOException e) {
                e.printStackTrace();
                return new ServerResponse(400, "解析JSON文件失败: " + fileName, e.getMessage());
            }
        }
        return new ServerResponse(200, "success", null);
    }

    /**
     * 10. 用于封装流程的输入/输出列表的简单 DTO
     */
    public static class ProcessSimple {
        private String description;
        private String name;
        private final Set<String> inputs = new LinkedHashSet<>();
        private final Set<String> outputs = new LinkedHashSet<>();

        public ProcessSimple() {
        }

        public String getDescription() {
            return description;
        }

        public ProcessSimple setDescription(String description) {
            this.description = description;
            return this;
        }

        public String getName() {
            return name;
        }

        public ProcessSimple setName(String name) {
            this.name = name;
            return this;
        }

        public ProcessSimple addInput(String name) {
            if (name != null && !name.trim().isEmpty()) {
                this.inputs.add(name);
            }
            return this;
        }

        public ProcessSimple addOutput(String name) {
            if (name != null && !name.trim().isEmpty()) {
                this.outputs.add(name);
            }
            return this;
        }

        public List<String> getInputs() {
            return new ArrayList<>(inputs);
        }

        public List<String> getOutputs() {
            return new ArrayList<>(outputs);
        }
    }
}
