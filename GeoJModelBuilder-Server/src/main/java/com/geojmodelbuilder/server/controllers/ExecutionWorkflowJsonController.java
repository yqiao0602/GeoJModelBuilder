package com.geojmodelbuilder.server.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import com.geojmodelbuilder.core.instance.IWorkflowInstance;
import com.geojmodelbuilder.core.instance.impl.WorkflowInstance;
import com.geojmodelbuilder.core.IProcess;
import com.geojmodelbuilder.engine.impl.WorkflowExecutor;
import com.geojmodelbuilder.engine.impl.WorkflowExecutor.ExecutorStatus;
import com.geojmodelbuilder.json.deserialization.JSON2Instance;
import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.AbstractResource;
import com.geojmodelbuilder.server.entities.AbstractExecutedResource;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfo;
import com.geojmodelbuilder.server.util.ExecutedWorkflowInfoUtil;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfoRepository;
import com.geojmodelbuilder.core.utils.IDGenerator;
import com.geojmodelbuilder.engine.IProcessEvent;
import com.geojmodelbuilder.engine.IProcessEvent.EventType;
import com.geojmodelbuilder.engine.IListener;

/**
 * @author qiaoyun
 * @since 2025-06
 * <p>
 * ExecutionWorkflowController 用于接收客户端提交的 WPS 2.0 JSON 工作流实例，
 * 启动执行并提供运行状态查询接口。实现了 IListener，用来监听引擎停止事件并持久化结果。
 */
@RestController
@RequestMapping(path = "/workflow/jsonexecution")
public class ExecutionWorkflowJsonController implements IListener {

    @Autowired
    private ExecutedWorkflowInfoRepository execrepoitory;

    /**
     * 运行中的工作流池：Key = 用户提交时的 UUID，Value = 对应的 WorkflowExecutor
     */
    private static final Map<String, WorkflowExecutor> RunningPool = new ConcurrentHashMap<>();

    /**
     * 提交一个新的工作流实例（JSON 格式），并立即开始执行
     * <p>
     * 客户端示例：
     * POST /workflow/execution/submit
     * Content-Type: application/json
     * <p>
     * 请求体（示例）：
     * {
     * "id": "inst1",
     * "name": "示例工作流实例",
     * "description": "这是一个 WPS2.0 实例",
     * "processes": [
     * {
     * "id": "procA",
     * "name": "流程 A",
     * "inputs": [
     * { "name":"in1", "value":"42" },
     * { "name":"in2", "href":"http://.../data.geojson" }
     * ],
     * "outputs": [
     * { "name":"outA" }
     * ]
     * }
     * ],
     * "links": [
     * {
     * "sourceProcess":"procA",
     * "sourceVariable":"outA",
     * "targetProcess":"procB",
     * "targetVariable":"inX"
     * }
     * ]
     * }
     */
    @PostMapping("/submit")
    public ServerResponse submit(@RequestBody String jsonText) {
        // 1. JSON → WorkflowInstance
        JSON2Instance json2Instance = new JSON2Instance();
        WorkflowInstance workflowInstance;
        try {
            workflowInstance = json2Instance.parse(jsonText);
        } catch (Exception e) {
            return new ServerResponse(400, "JSON 解析失败", e.getMessage());
        }
        if (workflowInstance == null) {
            String err = json2Instance.getErrInfo();
            return new ServerResponse(400, "失败", err);
        }

        // 2. 生成唯一 UUID
        String uuid = IDGenerator.uuid();

        // 3. 创建并启动 WorkflowExecutor
        WorkflowExecutor executor = new WorkflowExecutor(workflowInstance);
        executor.run();
        // 订阅“引擎停止”事件
        executor.getEngine().subscribe(this, EventType.Stopped);
        // 加入运行池
        RunningPool.put(uuid, executor);

        return new ServerResponse(200, "成功", uuid);
    }

    /**
     * 使用已有 UUID 执行单次提交（覆盖或重新提交场景）
     * <p>
     * 客户端示例：
     * POST /workflow/execution/submit/{uuid}
     * Content-Type: application/json
     * <p>
     * 路径参数 uuid：此次提交指定的唯一标识
     */
    @PostMapping("/submit/{uuid}")
    public ServerResponse submitWithUuid(@RequestBody String jsonText, @PathVariable String uuid) {
        // 1. JSON → WorkflowInstance
        JSON2Instance json2Instance = new JSON2Instance();
        WorkflowInstance workflowInstance;
        try {
            workflowInstance = json2Instance.parse(jsonText);
        } catch (Exception e) {
            return new ServerResponse(400, "JSON 解析失败", e.getMessage());
        }
        if (workflowInstance == null) {
            String err = json2Instance.getErrInfo();
            return new ServerResponse(400, "失败", err);
        }

        // 2. 创建并运行执行器
        WorkflowExecutor executor = new WorkflowExecutor(workflowInstance);
        executor.run();
        executor.getEngine().subscribe(this, EventType.Stopped);

        // 3. 放入运行池（覆盖旧的或是新加入）
        RunningPool.put(uuid, executor);

        return new ServerResponse(200, "成功", uuid);
    }

    /**
     * 获取所有当前正在运行的工作流实例列表
     * <p>
     * 客户端示例：
     * GET /workflow/execution/running/all
     */
    @GetMapping("/running/all")
    public ServerResponse runningAll() {
        List<RunningResource> workflows = new ArrayList<>();
        for (String key : RunningPool.keySet()) {
            RunningResource resource = new RunningResource();
            resource.setUuid(key);

            WorkflowExecutor executor = RunningPool.get(key);
            IWorkflowInstance workflowInstance = executor.getEngine().getWorkflow();
            resource.setIdentifier(workflowInstance.getID());
            resource.setTitle(workflowInstance.getName());
            resource.setDescription(workflowInstance.getDescription());
            workflows.add(resource);
        }
        return new ServerResponse(200, "成功", workflows);
    }

    /**
     * 查询某个运行中或已完成任务的状态
     *
     * @param uuid 提交时返回的唯一标识
     */
    @GetMapping("/status/{uuid}")
    public ServerResponse status(@PathVariable String uuid) {
        WorkflowExecutor executor = RunningPool.get(uuid);
        AbstractExecutedResource resource = new AbstractExecutedResource();

        if (executor != null) {
            // Executor 仍在运行中
            List<IProcess> successList = executor.getExecutedProcess();
            resource.setStatus(ExecutorStatus.RUNNING);
            for (IProcess process : successList) {
                resource.addSuccess(process.getName());
            }
            List<IProcess> failedList = executor.getFailedIProcess();
            for (IProcess process : failedList) {
                resource.addFailure(process.getName());
            }
            List<IProcess> runningList = executor.getRunning();
            for (IProcess process : runningList) {
                resource.addRunning(process.getName());
            }
            return new ServerResponse(200, "RUNNING", resource);
        }

        // 如果不在运行池，就去查询历史记录
        ExecutedWorkflowInfo workflowInfo = execrepoitory.findWorkflowByTaskId(uuid);
        if (workflowInfo == null) {
            return new ServerResponse(400, "没有该ID的任务信息", "");
        }
        if (workflowInfo.isSucceeded()) {
            resource.setStatus(ExecutorStatus.SUCCEEDED);
        } else {
            resource.setStatus(ExecutorStatus.FAILED);
        }
        resource.setTitle(workflowInfo.getTitle());
        resource.setDescription(workflowInfo.getDescription());
        return new ServerResponse(200, resource.getStatus().toString(), resource);
    }

    /**
     * 另一个查询状态接口（与 status 类似，略有差别）
     */
    @GetMapping("/status2/{uuid}")
    public ServerResponse status2(@PathVariable String uuid) {
        WorkflowExecutor executor = RunningPool.get(uuid);
        AbstractExecutedResource resource = new AbstractExecutedResource();

        if (executor != null) {
            List<IProcess> successList = executor.getExecutedProcess();
            resource.setStatus(ExecutorStatus.RUNNING);
            for (IProcess process : successList) {
                resource.addSuccess(process.getID());
            }
            List<IProcess> failedList = executor.getFailedIProcess();
            for (IProcess process : failedList) {
                resource.addFailure(process.getID());
            }
            List<IProcess> runningList = executor.getRunning();
            for (IProcess process : runningList) {
                resource.addRunning(process.getID());
            }
            // 如果全部子流程都完成，移出运行池
            int totalProcs = executor.getEngine().getWorkflow().getProcesses().size();
            if (resource.getSuccessList().size() == totalProcs) {
                RunningPool.remove(uuid);
            }
            return new ServerResponse(200, "RUNNING", resource);
        }

        ExecutedWorkflowInfo workflowInfo = execrepoitory.findWorkflowByTaskId(uuid);
        if (workflowInfo == null) {
            return new ServerResponse(400, "没有该ID的任务信息", "");
        }
        if (workflowInfo.isSucceeded()) {
            resource.setStatus(ExecutorStatus.SUCCEEDED);
        } else {
            resource.setStatus(ExecutorStatus.FAILED);
        }
        resource.setTitle(workflowInfo.getTitle());
        resource.setDescription(workflowInfo.getDescription());
        return new ServerResponse(200, resource.getStatus().toString(), resource);
    }

    /**
     * 停止正在运行的任务
     *
     * @param uuid 提交时返回的唯一标识
     */
    @GetMapping("/stop/{uuid}")
    public ServerResponse stop(@PathVariable String uuid) {
        WorkflowExecutor executor = RunningPool.remove(uuid);
        AbstractExecutedResource resource = new AbstractExecutedResource();

        if (executor == null) {
            return new ServerResponse(400, "此任务不在运行中", "");
        }

        // 释放引擎资源
        executor.getEngine().dispose();

        // 收集已执行与失败进程
        for (IProcess process : executor.getExecutedProcess()) {
            resource.addSuccess(process.getName());
        }
        for (IProcess process : executor.getFailedIProcess()) {
            resource.addFailure(process.getName());
        }
        return new ServerResponse(200, "已停止", resource);
    }

    /**
     * 当引擎发出“Stopped”事件时触发，依次持久化已完成的工作流信息
     */
    @Override
    public synchronized void onEvent(IProcessEvent event) {
        // 遍历所有已停止的执行器，将其结果持久化
        List<String> toRemove = new ArrayList<>();
        for (Map.Entry<String, WorkflowExecutor> entry : RunningPool.entrySet()) {
            String uuid = entry.getKey();
            WorkflowExecutor executor = entry.getValue();
            if (executor.getStatus() != WorkflowExecutor.ExecutorStatus.RUNNING) {
                // 保存到数据库
                this.save(uuid, executor);
                toRemove.add(uuid);
            }
        }
        // 从运行池中移除已完成的
        for (String uuid : toRemove) {
            RunningPool.remove(uuid);
        }
    }

    /**
     * 将已执行完毕或失败的工作流执行信息保存到数据库
     */
    public boolean save(String uuid, WorkflowExecutor executor) {
        ExecutedWorkflowInfo workflowInfo = new ExecutedWorkflowInfoUtil().generate(uuid, executor);
        execrepoitory.save(workflowInfo);
        return true;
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
