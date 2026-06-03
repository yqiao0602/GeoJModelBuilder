package com.geojmodelbuilder.server.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import com.geojmodelbuilder.core.template.IWorkflowTemplate;
import com.geojmodelbuilder.json.deserialization.JSON2Template;
import com.geojmodelbuilder.engine.impl.WorkflowExecutor;
import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.AbstractResource;
import com.geojmodelbuilder.server.entities.TemplateWorkflowInfo;
import com.geojmodelbuilder.server.entities.TemplateWorkflowInfoRepository;

/**
 * @author qiaoyun
 * @since 2025-06
 * <p>
 * 针对 WPS 2.0 / OGC API – Processes JSON 模式的 Template Workflow 控制器。
 * 与原 XML 版控制器的主要区别在于：
 * - 所有“模板”以 JSON 文本形式进行传输、存储与返回；
 * - 反序列化阶段使用 {@code JSON2Template} 将 JSON 转为 {@code IWorkflowTemplate}；
 * - 持久化时保存原始的 {@code jsonText} 字段。
 * <p>
 * 该控制器负责接收、管理和分发基于 JSON 的工作流模板数据。
 */
@RestController
@RequestMapping(path = "/workflow/jsontemplate")
public class TemplateWorkflowJsonController {

    @Autowired
    private TemplateWorkflowInfoRepository repository;

    /**
     * 用于存储 WorkflowExecutor 实例的映射表（key = 模板 identifier）
     */
    private static final Map<String, WorkflowExecutor> executors = new ConcurrentHashMap<>();

    /**
     * 新增一个模板工作流（JSON 格式）
     * <p>
     * 客户端 POST 请求示例：
     * POST /workflow/template/json/add
     * Content-Type: application/json
     * <p>
     * 请求体（示例）：
     * {
     * "id": "myTemplate1",
     * "name": "示例工作流",
     * "description": "这是一个 WPS 2.0 的流程模板",
     * "processes": [
     * {
     * "id": "procA", "name": "处理 A",
     * "inputs":["in1","in2"], "outputs":["outA"]
     * },
     * { ... }
     * ],
     * "links": [
     * {
     * "sourceProcess":"procA","sourceVariable":"outA",
     * "targetProcess":"procB","targetVariable":"inX"
     * }
     * ]
     * }
     */
    @PostMapping("/add")
    public ServerResponse add(@RequestBody String jsonText) {
        // 1. 将 JSON 反序列化为 IWorkflowTemplate
        JSON2Template parser = new JSON2Template();
        IWorkflowTemplate workflowTemplate;
        try {
            workflowTemplate = parser.parse(jsonText);
        } catch (Exception e) {
            // 反序列化失败，返回错误信息
            return new ServerResponse(400, "JSON 解析失败", e.getMessage());
        }

        // 2. 检查是否成功得到一个 Template 实例
        if (workflowTemplate == null) {
            return new ServerResponse(400, "失败", "解析 JSON 后获得的 workflowTemplate 为 null");
        }

        // 3. 生成一个唯一的 executorKey（可使用 workflowTemplate 自身 ID 或 UUID）
        String identifier = workflowTemplate.getID();
        if (identifier == null || identifier.trim().isEmpty()) {
            // 如果模板本身没有 ID，则自行生成一个 UUID
            identifier = java.util.UUID.randomUUID().toString();
            workflowTemplate.setID(identifier);
        }

        // 4. 将该模板的执行器加入到映射表中，以便后续可以调用
//        executors.put(identifier, new WorkflowExecutor(workflowTemplate));

        // 5. 构造并保存实体 TemplateWorkflowInfo
        TemplateWorkflowInfo info = new TemplateWorkflowInfo();
        info.setIdentifier(identifier);
        info.setTitle(workflowTemplate.getName());
        info.setDescription(workflowTemplate.getDescription());
        info.setJsonText(jsonText);
        repository.save(info);

        // 6. 返回成功响应，携带数据库主键 id 或 identifier
        return new ServerResponse(200, "成功", info.getId());
    }

    /**
     * 更新已有模板工作流（JSON 格式）
     * <p>
     * 客户端 PUT/POST 请求示例：
     * POST /workflow/template/json/update/{identifier}
     * Content-Type: application/json
     * <p>
     * 路径参数 identifier：要更新模板的唯一 ID（对应 workflowTemplate.getID()）
     * 请求体：新的 JSON 文本
     */
    @PostMapping("/update/{identifier}")
    public ServerResponse update(@PathVariable String identifier, @RequestBody String jsonText) {
        // 1. 根据 identifier 从数据库查找原有模板
        TemplateWorkflowInfo persisted = repository.findWorkflowById(identifier);
        if (persisted == null) {
            return new ServerResponse(400, "失败", "没有该 identifier 的模板");
        }

        // 2. 将新 JSON 反序列化为 IWorkflowTemplate
        JSON2Template parser = new JSON2Template();
        IWorkflowTemplate newTemplate;
        try {
            newTemplate = parser.parse(jsonText);
        } catch (Exception e) {
            return new ServerResponse(400, "JSON 解析失败", e.getMessage());
        }
        if (newTemplate == null) {
            return new ServerResponse(400, "失败", "解析 JSON 后获得的 workflowTemplate 为 null");
        }

        // 3. 更新执行器映射：如果存在旧的执行器则替换
        //        if (executors.containsKey(identifier)) {
        //            executors.put(identifier, new WorkflowExecutor(newTemplate));
        //        } else {
        //            // 如果之前没放过，则新建一个
        //            executors.put(identifier, new WorkflowExecutor(newTemplate));
        //        }

        // 4. 更新持久化的 TemplateWorkflowInfo
        persisted.setTitle(newTemplate.getName());
        persisted.setDescription(newTemplate.getDescription());
        persisted.setJsonText(jsonText);
        repository.save(persisted);

        return new ServerResponse(200, "成功", persisted.getId());
    }

    /**
     * 查询所有模板工作流（只返回基本元信息，不返回 JSON 本身）
     * <p>
     * 客户端 GET 请求：
     * GET /workflow/template/json/all
     */
    @GetMapping("/all")
    public ServerResponse all() {
        List<AbstractResource> list = new ArrayList<>();
        Iterable<TemplateWorkflowInfo> allInfos = repository.findAll();
        for (TemplateWorkflowInfo info : allInfos) {
            AbstractResource res = new AbstractResource();
            res.setIdentifier(info.getIdentifier());
            res.setTitle(info.getTitle());
            res.setDescription(info.getDescription());
            list.add(res);
        }
        return new ServerResponse(200, "成功", list);
    }

    /**
     * 查询某个模板工作流的 JSON 文本内容
     * <p>
     * 客户端 GET 请求示例：
     * GET /workflow/template/json/detail?identifier=yourTemplateId
     * <p>
     * 或者使用 path 变量：
     * GET /workflow/template/json/detail/{id}
     */
    @GetMapping("/detail")
    public Object detail(@RequestParam("identifier") String identifier) {
        TemplateWorkflowInfo info = repository.findWorkflowById(identifier);
        if (info == null) {
            return new ServerResponse(400, "无数据", "没有该 identifier 的记录");
        }
        // 直接返回存储在数据库中的 JSON 文本
        return info.getJsonText();
    }

    @GetMapping("/detail/{id}")
    public Object detailById(@PathVariable Integer id) {
        Optional<TemplateWorkflowInfo> opt = repository.findById(id);
        if (!opt.isPresent()) {
            return new ServerResponse(400, "无数据", "没有该 ID 的记录");
        }
        return opt.get().getJsonText();
    }

    /**
     * 查询某个模板的元信息（不返回 JSON 本身，只返回 identifier、title、description）
     * <p>
     * 客户端 GET 请求：
     * GET /workflow/template/json/description/{identifier}
     */
    @GetMapping("/description/{identifier}")
    public ServerResponse description(@PathVariable String identifier) {
        TemplateWorkflowInfo info = repository.findWorkflowById(identifier);
        if (info == null) {
            return new ServerResponse(400, "无数据", "没有该 identifier 的记录");
        }
        AbstractResource res = new AbstractResource();
        res.setIdentifier(info.getIdentifier());
        res.setTitle(info.getTitle());
        res.setDescription(info.getDescription());
        return new ServerResponse(200, "成功", res);
    }
}
