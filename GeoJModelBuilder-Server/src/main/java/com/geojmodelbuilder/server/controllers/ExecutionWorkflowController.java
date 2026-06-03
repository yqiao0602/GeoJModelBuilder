package com.geojmodelbuilder.server.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.geojmodelbuilder.core.IProcess;
import com.geojmodelbuilder.core.instance.IWorkflowInstance;
import com.geojmodelbuilder.core.instance.impl.WorkflowInstance;
import com.geojmodelbuilder.core.utils.IDGenerator;
import com.geojmodelbuilder.engine.IListener;
import com.geojmodelbuilder.engine.IProcessEvent;
import com.geojmodelbuilder.engine.IProcessEvent.EventType;
import com.geojmodelbuilder.engine.impl.WorkflowExecutor;
import com.geojmodelbuilder.engine.impl.WorkflowExecutor.ExecutorStatus;
import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.AbstractExecutedResource;
import com.geojmodelbuilder.server.entities.AbstractResource;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfo;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfoRepository;
import com.geojmodelbuilder.server.util.ExecutedWorkflowInfoUtil;
import com.geojmodelbuilder.xml.deserialization.XML2Instance;

@RestController
@RequestMapping(path = "/workflow/execution")
public class ExecutionWorkflowController implements IListener {
    // 注入已执行工作流信息的仓库
    @Autowired
    private ExecutedWorkflowInfoRepository execrepoitory;

    /**
     * 运行中的工作流池
     * 存储当前正在运行的工作流执行器的映射表
     * 键是工作流的唯一标识符，值是对应的WorkflowExecutor实例
     * 使用HashMap实现，因为它提供了快速的查找和插入操作，这对于频繁查询运行中的工作流非常有用
     */
    private static final Map<String, WorkflowExecutor> RunningPool = new ConcurrentHashMap<>();

    /**
     * 执行工作流
     * <p>
     * 该方法接收一个XML格式的字符串，将其解析为工作流实例，并开始执行，解析成功将生成一个唯一标识符，
     * 创建并运行工作流执行器，然后将其添加到运行池中
     *
     * @param xmlText XML格式的字符串，包含工作流的信息
     * @return ServerResponse对象，包含HTTP状态码、操作结果描述和数据（如果是成功，包含UUID）
     */
    @PostMapping("/submit")
    public ServerResponse add(@RequestBody String xmlText) {
        // 将XML转换为工作流实例
        XML2Instance xml2Instance = new XML2Instance();
        WorkflowInstance workflowInstance = xml2Instance.parse(xmlText);

        // 如果转换失败，返回错误信息
        if (workflowInstance == null) {
            String err = xml2Instance.getErrInfo();
            return new ServerResponse(400, "失败", err);
        }

        // 生成唯一标识符
        String uuid = IDGenerator.uuid();
        // 创建并运行工作流执行器
        WorkflowExecutor executor = new WorkflowExecutor(workflowInstance);
        executor.run();
        // 订阅停止事件
        executor.getEngine().subscribe(this, EventType.Stopped);
        // 添加到运行池中
        RunningPool.put(uuid, executor);

        // 返回成功响应
        return new ServerResponse(200, "成功", uuid);
    }


    /**
     * 使用指定UUID执行工作流
     *
     * @param xmlText 表示工作流的XML文本
     * @param uuid    工作流的唯一标识符
     * @return 执行结果
     */
    @PostMapping("/submit/{uuid}")
    public ServerResponse add2(@RequestBody String xmlText, @PathVariable String uuid) {
        // 将XML转换为工作流实例
        XML2Instance xml2Instance = new XML2Instance();
        WorkflowInstance workflowInstance = xml2Instance.parse(xmlText);

        // 如果转换失败，返回错误信息
        if (workflowInstance == null) {
            String err = xml2Instance.getErrInfo();
            return new ServerResponse(400, "失败", err);
        }

        // 创建并运行工作流执行器
        WorkflowExecutor executor = new WorkflowExecutor(workflowInstance);
        executor.run();
        // 订阅停止事件
        executor.getEngine().subscribe(this, EventType.Stopped);
        // 添加到运行池中
        RunningPool.put(uuid, executor);

        // 返回成功响应
        return new ServerResponse(200, "成功", uuid);
    }


    /**
     * 返回所有正在运行的工作流
     * <p>
     * 此方法遍历正在运行的工作流池（RunningPool），为每个工作流创建一个RunningResource对象，
     * 设置其属性，并将这些对象收集到一个列表中，最终返回包含这些资源的ServerResponse对象
     *
     * @return ServerResponse 包含正在运行的工作流资源列表的响应对象
     */
    @GetMapping("/running/all")
    public ServerResponse Running() {
        // 创建一个列表，用于存储正在运行的工作流资源
        List<RunningResource> workflows = new ArrayList<ExecutionWorkflowController.RunningResource>();

        // 遍历正在运行的工作流池中的每个工作流
        for (String key : RunningPool.keySet()) {
            // 创建一个新的正在运行的工作流资源对象
            RunningResource resource = new ExecutionWorkflowController.RunningResource();
            // 设置资源的UUID
            resource.setUuid(key);

            // 从工作流池中获取执行器
            WorkflowExecutor executor = RunningPool.get(key);
            // 从执行器中获取工作流实例
            IWorkflowInstance workflowInstance = executor.getEngine().getWorkflow();

            // 设置资源的标识符
            resource.setIdentifier(workflowInstance.getID());
            // 设置资源的标题
            resource.setTitle(workflowInstance.getName());
            // 设置资源的描述
            resource.setDescription(workflowInstance.getDescription());
            // 将资源添加到列表中
            workflows.add(resource);
        }
        // 创建并返回包含正在运行的工作流资源列表的服务器响应对象
        return new ServerResponse(200, "成功", workflows);
    }

    /**
     * 查询执行器的状态信息
     * 根据提供的UUID，从运行池中获取执行器对象，并收集其执行过程信息
     * 如果执行器不存在，尝试从历史记录中获取对应任务信息
     *
     * @param uuid 任务的唯一标识符
     * @return 返回包含执行器状态信息的响应对象
     */
    @GetMapping("/status/{uuid}")
    public ServerResponse status(@PathVariable String uuid) {
        // 从运行池中获取执行器
        WorkflowExecutor executor = RunningPool.get(uuid);
        // 初始化执行资源对象，用于收集执行过程信息
        AbstractExecutedResource resource = new AbstractExecutedResource();

        // 如果执行器存在，收集执行过程信息
        if (executor != null) {
            // 获取已执行的进程列表，并设置执行状态为运行中
            List<IProcess> processes = executor.getExecutedProcess();
            resource.setStatus(ExecutorStatus.RUNNING);
            // 遍历已成功执行的进程，记录成功信息
            for (IProcess process : processes) {
                resource.addSuccess(process.getName());
            }

            // 获取失败的进程列表，记录失败信息
            processes = executor.getFailedIProcess();
            for (IProcess process : processes) {
                resource.addFailure(process.getName());
            }

            // 获取正在运行的进程列表，记录运行中信息
            processes = executor.getRunning();
            for (IProcess process : processes) {
                resource.addRunning(process.getName());
            }

            // 返回包含执行状态信息的响应对象
            return new ServerResponse(200, ExecutorStatus.RUNNING.toString(), resource);
        }

        // 如果执行器不存在，尝试从历史记录中获取对应任务信息
        ExecutedWorkflowInfo workflowInfo = execrepoitory.findWorkflowByTaskId(uuid);
        // 如果任务信息不存在，返回错误响应
        if (workflowInfo == null)
            return new ServerResponse(400, "没有该ID的任务信息", "");

        // 根据任务信息设置执行状态
        if (workflowInfo.isSucceeded())
            resource.setStatus(ExecutorStatus.SUCCEEDED);
        else {
            resource.setStatus(ExecutorStatus.FAILED);
        }

        // 设置资源信息，包括标题和描述
        // resource.setId(workflowInfo.getId());
        resource.setTitle(workflowInfo.getTitle());
        resource.setDescription(workflowInfo.getDescription());

        // 返回包含执行状态信息的响应对象
        return new ServerResponse(200, resource.getStatus().toString(), resource);
    }


    /**
     * 另一个检查工作流执行状态的方法
     * <p>
     * 根据UUID获取服务器状态信息
     * 首先尝试从运行池中获取与UUID关联的执行器如果执行器存在，它将收集执行成功、失败和正在运行的进程信息
     * 如果执行器不存在，它将尝试从执行库中查找相应的workflow信息，并根据其状态更新资源状态
     *
     * @param uuid 唯一标识符，用于识别特定的任务或workflow
     * @return 返回一个包含执行状态和相关资源信息的ServerResponse对象
     */
    @GetMapping("/status2/{uuid}")
    public ServerResponse status2(@PathVariable String uuid) {
        // 尝试从运行池中获取执行器
        WorkflowExecutor executor = RunningPool.get(uuid);
        AbstractExecutedResource resource = new AbstractExecutedResource();
        if (executor != null) {
            // 收集执行成功的进程信息
            List<IProcess> processes = executor.getExecutedProcess();
            resource.setStatus(ExecutorStatus.RUNNING);
            for (IProcess process : processes) {
                resource.addSuccess(process.getID());
            }

            // 收集失败的进程信息
            processes = executor.getFailedIProcess();
            for (IProcess process : processes) {
                resource.addFailure(process.getID());
            }

            // 收集正在运行的进程信息
            processes = executor.getRunning();
            for (IProcess process : processes) {
                resource.addRunning(process.getID());
            }

            // 检查是否所有进程都已成功完成
            int finishedNo = executor.getEngine().getWorkflow().getProcesses().size();
            if (finishedNo == resource.getSuccessList().size()) {
                if (RunningPool.containsKey(uuid))
                    RunningPool.remove(uuid);
            }

            // 返回包含运行信息的响应
            return new ServerResponse(200, ExecutorStatus.RUNNING.toString(), resource);
        }

        // 如果执行器不存在，尝试从执行库中查找workflow信息
        ExecutedWorkflowInfo workflowInfo = execrepoitory.findWorkflowByTaskId(uuid);
        if (workflowInfo == null)
            return new ServerResponse(400, "没有该ID的任务信息", "");

        // 根据workflow信息更新资源状态
        if (workflowInfo.isSucceeded())
            resource.setStatus(ExecutorStatus.SUCCEEDED);
        else {
            resource.setStatus(ExecutorStatus.FAILED);
        }

        // 更新资源的标题和描述
        // resource.setId(workflowInfo.getId());
        resource.setTitle(workflowInfo.getTitle());
        resource.setDescription(workflowInfo.getDescription());
        // 返回包含资源信息的响应
        return new ServerResponse(200, resource.getStatus().toString(), resource);
    }


    /**
     * 停止一个正在运行的任务
     *
     * @param uuid 任务的唯一标识符
     * @return ServerResponse对象，包含停止任务的结果信息
     */
    @GetMapping("/stop/{uuid}")
    public ServerResponse stop(@PathVariable String uuid) {
        // 从运行池中获取任务执行器
        WorkflowExecutor executor = RunningPool.get(uuid);
        // 从运行池中移除该任务
        RunningPool.remove(uuid);
        // 创建一个抽象的执行资源对象，用于记录任务停止的信息
        AbstractExecutedResource resource = new AbstractExecutedResource();

        // 如果执行器为空，则返回错误响应，表明任务不在运行中
        if (executor == null)
            return new ServerResponse(400, "此任务不在运行中", "");

        // 释放执行器的引擎资源
        executor.getEngine().dispose();

        // 获取成功执行的进程列表
        List<IProcess> processes = executor.getExecutedProcess();
        // sresource.setStatus(ExecutorStatus.RUNNING);
        // 遍历成功执行的进程，记录到资源对象中
        for (IProcess process : processes) {
            resource.addSuccess(process.getName());
        }

        // 获取失败的进程列表
        processes = executor.getFailedIProcess();
        // 遍历失败的进程，记录到资源对象中
        for (IProcess process : processes) {
            resource.addFailure(process.getName());
        }

        // 返回成功响应，表明任务已停止，并附带任务执行结果信息
        return new ServerResponse(200, "已停止", resource);
    }


    /**
     * 同步方法，用于更新运行中的工作流执行器状态
     * 此方法确保在同一时间内只有一个线程可以执行更新操作，避免并发问题
     */
    public synchronized void update() {
        // 遍历当前正在运行的工作流执行器集合
        for (String key : RunningPool.keySet()) {
            // 获取指定key的工作流执行器实例
            WorkflowExecutor executor = RunningPool.get(key);
            // 检查执行器状态，如果不在运行中，则进行保存并从运行池中移除
            if (executor.getStatus() != WorkflowExecutor.ExecutorStatus.RUNNING) {
                // 保存已完成或异常的工作流执行器状态
                this.save(key, executor);
                // 从运行池中移除已完成或异常的执行器实例
                RunningPool.remove(key);
            }
        }
    }


    /**
     * 保存执行中的工作流信息
     *
     * @param uuid     唯一标识符，用于标识特定的工作流实例
     * @param executor 工作流执行器，包含执行工作流所需的信息和逻辑
     * @return 布尔值，表示工作流信息是否成功保存在此方法中，始终返回true
     */
    public boolean save(String uuid, WorkflowExecutor executor) {
        // 创建并初始化执行中的工作流信息对象
        ExecutedWorkflowInfo workflowInfo = new ExecutedWorkflowInfoUtil().generate(uuid, executor);
        // 将执行中的工作流信息保存到数据存储中
        execrepoitory.save(workflowInfo);
        // 表示工作流信息已成功保存
        return true;
    }


    /**
     * 事件监听回调方法
     * 当特定事件发生时，该方法会被调用
     *
     * @param arg0 IProcessEvent类型的参数，代表事件对象
     */
    @Override
    public void onEvent(IProcessEvent arg0) {
        // 更新当前对象的状态或执行其他操作
        this.update();
    }

    /**
     * 表示运行中资源的内部类
     * 这个类继承自AbstractResource，用于表示一个在运行中的资源
     * 主要通过uuid来唯一标识一个资源
     */
    public class RunningResource extends AbstractResource {
        // 资源的唯一标识符
        private String uuid;

        /**
         * 获取资源的唯一标识符
         *
         * @return 返回资源的uuid
         */
        public String getUuid() {
            return uuid;
        }

        /**
         * 设置资源的唯一标识符
         *
         * @param uuid 要设置的资源uuid
         */
        public void setUuid(String uuid) {
            this.uuid = uuid;
        }
    }
}

