package com.geojmodelbuilder.server.controllers;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfo;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfoRepository;
import com.geojmodelbuilder.server.util.ExecutedWorkflowInfoUtil;

@RestController
@RequestMapping(path = "/workflow/executed")
/**
 * 已执行工作流的控制器类，提供与工作流执行详情和信息相关的接口
 */
public class ExecutedWorkflowController {
    // 注入已执行工作流信息的仓库
    @Autowired
    private ExecutedWorkflowInfoRepository execrepoitory;

    /**
     * 通过任务ID（uuid）获取工作流执行的详情
     *
     * @param uuid 任务的唯一标识符
     * @return 返回工作流执行的详情，包括XML内容等
     */
    @GetMapping("/detail")
    public Object detail(@RequestParam("uuid") String uuid) {
        ExecutedWorkflowInfo workflowInfo = execrepoitory.findWorkflowByTaskId(uuid);
        if (workflowInfo == null)
            return new ServerResponse(400, "没有该ID的任务", "");

        // 用于将XML内容解析为工作流实例
        /*
        XML2Instance xml2Instance = new XML2Instance();
        IWorkflowInstance workflowInstance = xml2Instance.parse(workflowInfo.getXmlText());
        return workflowInstance;
        */

        // 直接返回工作流信息对象
        return workflowInfo;
        // 返回XML文本内容
        // return workflowInfo.getXmlText();
    }

    /**
     * 通过任务ID（uuid）获取工作流执行的详情，使用路径变量传递参数
     *
     * @param uuid 任务的唯一标识符
     * @return 返回工作流执行的详情，包括XML内容等
     */
    @GetMapping("/detail/{uuid}")
    public Object detail2(@PathVariable("uuid") String uuid) {
        ExecutedWorkflowInfo workflowInfo = execrepoitory.findWorkflowByTaskId(uuid);
        if (workflowInfo == null)
            return new ServerResponse(400, "没有该ID的任务", "");

        //用于将XML内容解析为工作流实例
        /*
        XML2Instance xml2Instance = new XML2Instance();
        IWorkflowInstance workflowInstance = xml2Instance.parse(workflowInfo.getXmlText());
        return workflowInstance;
        */

        // 直接返回工作流信息对象
        return workflowInfo;
        // 返回XML文本内容
        // return workflowInfo.getXmlText();
    }

    /**
     * 根据UUID获取任务信息
     * 此方法首先尝试通过提供的UUID从数据库中查找相应的任务信息如果找到相应的任务信息
     *
     * @param uuid 任务的唯一标识符
     * @return 包含任务信息或错误消息的ServerResponse对象
     */
    @GetMapping("/info")
    public ServerResponse info(@RequestParam("uuid") String uuid) {
        // 通过UUID从数据库中查找任务信息
        ExecutedWorkflowInfo workflowInfo = execrepoitory.findWorkflowByTaskId(uuid);
        // 检查找到的任务信息是否为空
        if (workflowInfo == null)
            // 如果为空，返回错误响应，指示没有找到对应ID的任务
            return new ServerResponse(400, "没有该ID的任务", "");

        // 排除XML内容以避免返回大量数据
        ExecutedWorkflowInfoUtil.excludeXML(workflowInfo);
        // 返回成功响应，包含处理后的任务信息
        return new ServerResponse(200, "成功", workflowInfo);
    }

    /**
     * 获取所有执行流程信息
     * 此方法从数据库中检索所有执行过的流程信息，并进行处理后返回
     * 主要步骤包括从数据库中获取所有数据，遍历这些数据排除掉不需要的XML信息，并将处理后的信息列表封装到一个服务器响应对象中返回
     *
     * @return ServerResponse 包含执行流程信息列表的服务器响应对象
     */
    @GetMapping("/all")
    public ServerResponse all() {
        // 从执行流程信息的仓库中查找所有记录
        Iterable<ExecutedWorkflowInfo> workflows = execrepoitory.findAll();

        // 创建一个列表用于存储处理后的执行流程信息
        List<ExecutedWorkflowInfo> list = new ArrayList<ExecutedWorkflowInfo>();
        // 遍历所有执行流程信息
        for (ExecutedWorkflowInfo workflow : workflows) {
            // 排除执行流程信息中的XML数据
            ExecutedWorkflowInfoUtil.excludeXML(workflow);
            // 将处理后的执行流程信息添加到列表中
            list.add(workflow);
        }

        // 返回包含所有执行流程信息的服务器响应
        return new ServerResponse(200, "成功", list);
    }

    /**
     * 根据引用ID获取所有执行的工作流信息
     * 此方法首先通过传入的引用ID从数据库中查找所有相关的工作流信息
     * 如果找到相关工作流信息，则遍历这些信息并排除XML数据，然后返回成功响应和工作流列表
     *
     * @param refid 引用ID，用于查询执行的工作流信息
     * @return 包含执行工作流信息列表的ServerResponse对象
     */
    @GetMapping("/{refid}/all")
    public ServerResponse refIdall(@PathVariable String refid) {
        // 根据引用ID查找所有执行的工作流信息
        Iterable<ExecutedWorkflowInfo> workflows = execrepoitory.findWorkflowByRefId(refid);

        // 检查找到的工作流信息是否为空
        if (workflows == null) {
            // 如果为空，返回错误响应，提示没有找到对应引用ID的任务
            return new ServerResponse(400, "没有该引用ID的任务", "");
        }

        // 创建一个列表，用于存储处理后的工作流信息
        List<ExecutedWorkflowInfo> list = new ArrayList<ExecutedWorkflowInfo>();
        // 遍历找到的工作流信息
        for (ExecutedWorkflowInfo workflow : workflows) {
            // 排除工作流信息中的XML数据
            ExecutedWorkflowInfoUtil.excludeXML(workflow);
            // 将处理后的工作流信息添加到列表中
            list.add(workflow);
        }

        // 返回成功响应，包含处理后的工作流信息列表
        return new ServerResponse(200, "成功", list);
    }
}
