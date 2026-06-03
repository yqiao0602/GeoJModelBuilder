package com.geojmodelbuilder.server.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.geojmodelbuilder.core.instance.impl.WorkflowInstance;
import com.geojmodelbuilder.core.utils.IDGenerator;
import com.geojmodelbuilder.engine.impl.WorkflowExecutor;
import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.AbstractResource;
import com.geojmodelbuilder.server.entities.TemplateWorkflowInfo;
import com.geojmodelbuilder.server.entities.TemplateWorkflowInfoRepository;
import com.geojmodelbuilder.xml.deserialization.XML2Instance;

@RestController
@RequestMapping(path = "/workflow/template")
public class TemplateWorkflowController {
    // 注入工作流信息的仓库
    @Autowired
    private TemplateWorkflowInfoRepository repository;

    // 用于存储工作流执行器的映射表
    private static final Map<String, WorkflowExecutor> executor = new ConcurrentHashMap<>();

    /**
     * 提交一个新的模板工作流
     *
     * @param xmlText 表示工作流的XML文本
     * @return 返回提交结果
     */
    @PostMapping("/add")
    public ServerResponse add(@RequestBody String xmlText) {
        // 将XML转换为工作流实例
        XML2Instance xml2Instance = new XML2Instance();
        WorkflowInstance workflowInstance = xml2Instance.parse(xmlText);

        // 如果解析失败，返回错误信息
        if (workflowInstance == null) {
            String err = xml2Instance.getErrInfo();
            return new ServerResponse(400, "失败", err);
        }

        // 将解析后的工作流添加到执行器映射表中
        String uuid = IDGenerator.uuid();
        executor.put(uuid, new WorkflowExecutor(workflowInstance));

        // 创建并填充工作流信息对象
        TemplateWorkflowInfo workflowInfo = new TemplateWorkflowInfo();
        workflowInfo.setTitle(workflowInstance.getName());
        workflowInfo.setDescription(workflowInstance.getDescription());
        workflowInfo.setIdentifier(workflowInstance.getID());
        workflowInfo.setXmlText(xmlText);

        // 将工作流信息保存到仓库中
        repository.save(workflowInfo);

        // 返回包含工作流ID的成功响应
        return new ServerResponse(200, "成功", workflowInfo.getId());
    }

    /**
     * 更新现有的模板工作流
     *
     * @param xmlText    表示更新后的工作流的XML文本
     * @param identifier 工作流的唯一标识符
     * @return 返回更新结果
     */
    @PostMapping("/update/{identifier}")
    public ServerResponse update(@RequestBody String xmlText, @PathVariable String identifier) {
        // 根据标识符获取工作流信息
        TemplateWorkflowInfo workflowInfo = repository.findWorkflowById(identifier);
        if (workflowInfo == null)
            return new ServerResponse(400, "失败", "没有该ID的工作流");

        // 将XML转换为工作流实例
        XML2Instance xml2Instance = new XML2Instance();
        WorkflowInstance workflowInstance = xml2Instance.parse(xmlText);

        // 如果解析失败，返回错误信息
        if (workflowInstance == null) {
            String err = xml2Instance.getErrInfo();
            return new ServerResponse(400, "XML解析失败", err);
        }

        // 更新工作流信息
        workflowInfo.setTitle(workflowInstance.getName());
        workflowInfo.setDescription(workflowInstance.getDescription());
        workflowInfo.setIdentifier(workflowInstance.getID());
        workflowInfo.setXmlText(xmlText);

        // 将更新后的工作流信息保存到仓库中
        repository.save(workflowInfo);

        // 返回包含工作流ID的成功响应
        return new ServerResponse(200, "成功", workflowInfo.getId());
    }

    /**
     * 获取所有模板工作流
     *
     * @return 返回所有模板工作流的列表
     */
    @GetMapping("/all")
    public ServerResponse all() {
        // 获取所有工作流信息
        Iterable<TemplateWorkflowInfo> allWorkflowInfos = repository.findAll();

        // 将工作流信息转换为资源列表
        List<AbstractResource> workflows = new ArrayList<AbstractResource>();
        for (TemplateWorkflowInfo workflowInfo : allWorkflowInfos) {
            AbstractResource resource = new AbstractResource();
            //resource.setId(workflowInfo.getId());
            resource.setIdentifier(workflowInfo.getIdentifier());
            resource.setTitle(workflowInfo.getTitle());
            resource.setDescription(workflowInfo.getDescription());
            workflows.add(resource);
        }

        // 返回包含工作流列表的成功响应
        return new ServerResponse(200, "成功", workflows);
    }

    /**
     * 返回表示工作流的XML内容
     *
     * @param identifier 工作流的标识符
     * @return 返回工作流的XML内容
     */
    @GetMapping("/detail/")
    public Object detail(@RequestParam("identifier") String identifier) {
        // 根据标识符获取工作流并返回XML文本
        TemplateWorkflowInfo workflow = repository.findWorkflowById(identifier);
        if (workflow != null)
            return workflow.getXmlText();

        // 如果未找到工作流，返回默认响应
        return new ServerResponse(200, "无数据", "没有该ID的记录");
    }

    /**
     * 返回表示工作流的XML内容
     *
     * @param id 工作流的唯一标识符
     * @return 返回工作流的XML内容
     */
    @GetMapping("/detail/{id}")
    public Object detail(@PathVariable Integer id) {
        // 根据ID获取工作流并返回XML文本
        Optional<TemplateWorkflowInfo> workflow = repository.findById(id);
        if (workflow.isPresent())
            return workflow.get().getXmlText();

        // 如果未找到工作流，返回默认响应
        return new ServerResponse(200, "无数据", "没有该ID的记录");
    }

    /**
     * 返回工作流的描述信息
     *
     * @param identifier 工作流的唯一标识符
     * @return 返回工作流的描述信息
     */
    @GetMapping("/description/{identifier}")
    public ServerResponse description(@PathVariable String identifier) {
        // 根据标识符获取工作流信息
        TemplateWorkflowInfo workflowInfo = repository.findWorkflowById(identifier);
        if (workflowInfo == null)
            return new ServerResponse(400, "没有该ID的工作流", null);

        // 创建并填充包含工作流描述信息的资源对象
        AbstractResource resource = new AbstractResource();
        //resource.setId(workflowInfo.getId());
        resource.setIdentifier(workflowInfo.getIdentifier());
        resource.setTitle(workflowInfo.getTitle());
        resource.setDescription(workflowInfo.getDescription());

        // 返回包含工作流描述信息的成功响应
        return new ServerResponse(200, "成功", resource);
    }
}
